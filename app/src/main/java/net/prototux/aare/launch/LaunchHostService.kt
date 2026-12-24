package net.prototux.aare.launch

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import android.view.InputEvent
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import org.lsposed.hiddenapibypass.HiddenApiBypass
import kotlin.system.exitProcess
import java.util.concurrent.ConcurrentHashMap

/**
 * Runs with Shizuku shell or root privileges. It owns the trusted virtual display and injects
 * native MotionEvents, including multi-pointer events, into that display.
 */
class LaunchHostService : ILaunchHost.Stub {
    private class HostedSession(
        val display: VirtualDisplay,
        val displayId: Int,
        @Volatile var outputSurface: Surface?,
        val wakeLock: PowerManager.WakeLock?,
    )

    /** The Shizuku UserService is shared: never let one split-screen slot stop another slot's display. */
    private val sessions = ConcurrentHashMap<String, HostedSession>()
    /** Last applied pane shape; avoids spawning wm processes for every divider-drag frame. */
    private val hostedDisplayShapes = ConcurrentHashMap<Int, String>()
    private val textInputLock = Any()
    private val sessionStartLock = Any()
    private val injectedContext: Context?
    @Volatile private var display: VirtualDisplay? = null
    @Volatile private var displayId: Int = -1
    @Volatile private var displayWakeLock: PowerManager.WakeLock? = null
    @Volatile private var displayStopped: Boolean = true
    @Volatile private var outputSurface: Surface? = null
    @Volatile private var lastStartError: String = "No start attempt recorded"
    @Volatile private var lastDisplayCreationFailure: String? = null
    @Volatile private var lastLaunchFailure: String? = null
    @Volatile private var lastAmStartFailure: String? = null

    constructor() : this(null)
    constructor(context: Context?) {
        injectedContext = context
        exemptHiddenApis()
    }

    override fun start(surface: Surface, width: Int, height: Int, dpi: Int, packageName: String): Int {
        stop()
        lastStartError = ""
        lastDisplayCreationFailure = null
        lastLaunchFailure = null
        lastAmStartFailure = null
        if (!surface.isValid) {
            lastStartError = "Output Surface is invalid before VirtualDisplay creation"
            Log.e(TAG, lastStartError)
            return -1
        }
        if (width <= 0 || height <= 0 || dpi <= 0 || packageName.isBlank()) {
            lastStartError = "Invalid start arguments: ${width}x$height dpi=$dpi package='$packageName'"
            Log.e(TAG, lastStartError)
            return -1
        }
        val ctx = ownerContext()
        if (ctx == null) {
            lastStartError = "Privileged helper has no usable Android Context"
            Log.e(TAG, lastStartError)
            return -1
        }
        val vd = createDisplay(ctx, surface, width, height, dpi)
        if (vd == null) {
            lastStartError = lastDisplayCreationFailure ?: "DisplayManager.createVirtualDisplay returned null"
            Log.e(TAG, "VirtualDisplay creation failed: $lastStartError")
            return -1
        }
        display = vd
        displayId = vd.display.displayId
        applyHostedOrientationPolicy(displayId, width, height)
        outputSurface = surface
        displayStopped = false
        acquireDisplayWakeLock(ctx, vd.display)
        if (!launch(ctx, packageName, displayId)) {
            lastStartError = "VirtualDisplay id=$displayId created, but launch of $packageName failed: ${lastLaunchFailure ?: lastAmStartFailure ?: "no launch detail"}"
            Log.e(TAG, lastStartError)
            stop()
            return -1
        }
        lastStartError = "OK: displayId=$displayId package=$packageName"
        return displayId
    }


    /**
     * Starts an independent hosted display without touching the legacy single-display session.
     * The keyed API is used by split-screen slots; the older API remains for compatibility.
     */
    override fun startSession(sessionId: String?, surface: Surface?, width: Int, height: Int, dpi: Int, packageName: String?): Int {
        val key = sessionId?.takeIf { it.isNotBlank() } ?: return -1
        val output = surface ?: return -1
        val pkg = packageName?.takeIf { it.isNotBlank() } ?: return -1
        synchronized(sessionStartLock) {
            stopSession(key)
            if (!output.isValid || width <= 0 || height <= 0 || dpi <= 0) return -1
            val ctx = ownerContext() ?: return -1
            val vd = createDisplay(ctx, output, width, height, dpi) ?: return -1
            val id = vd.display.displayId
            applyHostedOrientationPolicy(id, width, height)
            if (!launch(ctx, pkg, id)) {
                resetLandscapePolicy(id)
                focusDisplayBeforeRelease(id)
                runCatching { vd.release() }
                return -1
            }
            val lock = acquireSessionDisplayWakeLock(ctx, vd.display)
            sessions[key] = HostedSession(vd, id, output, lock)
            Log.i(TAG, "started split session=$key display=$id package=$pkg")
            return id
        }
    }

    override fun resizeSession(sessionId: String?, surface: Surface?, width: Int, height: Int, dpi: Int): Boolean {
        val session = sessions[sessionId] ?: return false
        val output = surface ?: return false
        if (!output.isValid || width <= 0 || height <= 0 || dpi <= 0 || !session.display.display.isValid) return false
        return runCatching {
            session.display.resize(width, height, dpi.coerceAtLeast(120))
            session.display.surface = output
            session.outputSurface = output
            applyHostedOrientationPolicy(session.displayId, width, height)
            true
        }.onFailure { Log.w(TAG, "resize split session=$sessionId failed", it) }.getOrDefault(false)
    }

    override fun motionSession(sessionId: String?, event: MotionEvent?) {
        val source = event ?: return
        val key = sessionId ?: return
        val session = sessions[key] ?: run {
            if (source.actionMasked == MotionEvent.ACTION_DOWN) {
                Log.w(TAG, "touch down dropped: no hosted session key=$key")
            }
            return
        }
        source.source = SOURCE_TOUCHSCREEN
        val displayAssigned = setDisplayId(source, session.displayId)
        val injected = inject(source)
        if (source.actionMasked == MotionEvent.ACTION_DOWN || !displayAssigned || !injected) {
            Log.i(TAG, "split touch action=${source.actionMasked} display=${session.displayId} " +
                "xy=${source.x},${source.y} displayAssigned=$displayAssigned injected=$injected")
        }
    }

    override fun typeTextSession(sessionId: String?, text: String?) {
        val session = sessions[sessionId] ?: return
        val value = text?.take(512)?.takeIf { it.isNotEmpty() } ?: return
        // KeyCharacterMap.getEvents() cannot represent Thai/Unicode text reliably.
        // Use Android's normal clipboard-paste path on this slot's focused app.
        // Clipboard writes are serialized because Android has one system clipboard.
        synchronized(textInputLock) {
            runCatching {
                val ctx = ownerContext() ?: error("No privileged context for Unicode text input")
                val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Mereview input", value))
                val now = android.os.SystemClock.uptimeMillis()
                val down = KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_V, 0, KeyEvent.META_CTRL_ON, -1, 0, 0, SOURCE_KEYBOARD)
                val up = KeyEvent(now + 1, now + 1, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_V, 0, KeyEvent.META_CTRL_ON, -1, 0, 0, SOURCE_KEYBOARD)
                setDisplayId(down, session.displayId)
                setDisplayId(up, session.displayId)
                inject(down)
                inject(up)
            }.onFailure { Log.w(TAG, "Unicode clipboard input failed for split session", it) }
        }
    }

    override fun launchSession(sessionId: String?, packageName: String?): Boolean {
        val session = sessions[sessionId] ?: return false
        val pkg = packageName?.takeIf { it.isNotBlank() } ?: return false
        if (!session.display.display.isValid || session.outputSurface?.isValid != true) return false
        return launch(ownerContext() ?: return false, pkg, session.displayId)
    }

    override fun isSessionAlive(sessionId: String?): Boolean {
        val session = sessions[sessionId] ?: return false
        return session.display.display.isValid && session.outputSurface?.isValid == true
    }

    override fun setPackageAudioMuted(packageName: String?, muted: Boolean): Boolean {
        val pkg = packageName?.takeIf {
            it.matches(Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+"))
        } ?: return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            Log.w(TAG, "per-app PLAY_AUDIO mute is unsupported before Android 12: $pkg")
            return false
        }
        val mode = if (muted) "ignore" else "allow"
        return runCatching {
            val process = ProcessBuilder("cmd", "appops", "set", pkg, "PLAY_AUDIO", mode)
                .redirectErrorStream(true)
                .start()
            val finished = process.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                Log.w(TAG, "timed out setting PLAY_AUDIO=$mode for $pkg")
                false
            } else {
                val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
                val commandOk = process.exitValue() == 0 &&
                    !output.contains("Error", ignoreCase = true) &&
                    !output.contains("Unknown", ignoreCase = true)
                if (!commandOk) {
                    Log.w(TAG, "could not set PLAY_AUDIO=$mode for $pkg: $output")
                    false
                } else {
                    // Verify the package's effective PLAY_AUDIO mode instead of trusting
                    // a zero exit code from the appops command alone.
                    val verify = ProcessBuilder("cmd", "appops", "get", pkg, "PLAY_AUDIO")
                        .redirectErrorStream(true)
                        .start()
                    val verifyFinished = verify.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)
                    if (!verifyFinished) {
                        verify.destroyForcibly()
                        Log.w(TAG, "timed out verifying PLAY_AUDIO for $pkg")
                        false
                    } else {
                        val state = verify.inputStream.bufferedReader().use { it.readText() }.trim()
                        val confirmed = if (muted) {
                            state.contains("ignore", ignoreCase = true)
                        } else {
                            state.contains("default", ignoreCase = true) ||
                                state.contains("allow", ignoreCase = true) ||
                                state.contains("No operations", ignoreCase = true)
                        }
                        if (verify.exitValue() == 0 && confirmed) {
                            Log.i(TAG, "verified PLAY_AUDIO=$mode for $pkg: $state")
                            true
                        } else {
                            Log.w(TAG, "PLAY_AUDIO=$mode was not confirmed for $pkg: $state")
                            false
                        }
                    }
                }
            }
        }.onFailure { Log.w(TAG, "setting PLAY_AUDIO=$mode failed for $pkg", it) }.getOrDefault(false)
    }

    /**
     * Reads InputMethodManager's current client display and visibility from the system dump.
     * This detects the real IME request from a hosted app; it does not infer focus from
     * Accessibility events or from taps on our own Compose keyboard.
     */
    override fun getImeTargetDisplayId(): Int {
        return runCatching {
            val command = "dumpsys input_method | grep -E 'mCurClient=|mInputShown=|mShowRequested='"
            val process = ProcessBuilder("sh", "-c", command).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            if (!process.waitFor(1, java.util.concurrent.TimeUnit.SECONDS) || process.exitValue() != 0) {
                Log.w(TAG, "could not read InputMethodManager state")
                return -1
            }
            val displayId = Regex("""mCurClient=ClientState\{[^}]*mSelfReportedDisplayId=(\d+)""")
                .find(output)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: return -1
            // mShowRequested may remain true while a split display is being attached.
            // Only show the in-car keyboard after InputMethodManager confirms it is actually visible.
            val visible = output.contains("mInputShown=true")
            if (visible) displayId else -1
        }.onFailure { Log.w(TAG, "IME visibility probe failed", it) }.getOrDefault(-1)
    }

    override fun stopSession(sessionId: String?) {
        val key = sessionId?.takeIf { it.isNotBlank() } ?: return
        val session = sessions.remove(key) ?: return
        runCatching { session.wakeLock?.let { if (it.isHeld) it.release() } }
        resetLandscapePolicy(session.displayId)
        focusDisplayBeforeRelease(session.displayId)
        runCatching { session.display.release() }
        session.outputSurface = null
        Log.i(TAG, "stopped split session=$key display=${session.displayId}")
    }

    private fun acquireSessionDisplayWakeLock(ctx: Context, target: android.view.Display): PowerManager.WakeLock? =
        runCatching {
            val groupId = target.javaClass.getMethod("getDisplayGroupId").invoke(target) as Int
            val pm = ctx.getSystemService(PowerManager::class.java)
            val factory = pm.javaClass.getMethod(
                "newWakeLock",
                Int::class.javaPrimitiveType,
                String::class.java,
                Int::class.javaPrimitiveType,
            )
            @Suppress("DEPRECATION")
            (factory.invoke(
                pm,
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "Mereview:SplitDisplay:${target.displayId}",
                target.displayId,
            ) as PowerManager.WakeLock).apply {
                setReferenceCounted(false)
                acquire()
            }.also { Log.i(TAG, "acquired split display wake lock display=${target.displayId} group=$groupId") }
        }.onFailure { Log.w(TAG, "split display-scoped wake lock unavailable", it) }.getOrNull()

    override fun getLastStartError(): String = lastStartError

    /**
     * Extinguish-style control: power off only the phone's physical panel while the
     * privileged process keeps the hosted VirtualDisplay running. The physical-display
     * token/power-mode approach is adapted from Moderpach/Extinguish (GPL-3.0):
     * https://github.com/Moderpach/Extinguish
     * This does not
     * call PowerManager.goToSleep() and therefore does not intentionally suspend apps.
     */
    override fun setPhoneScreenPower(screenOn: Boolean): Boolean = runCatching {
        val token = getPrimaryPhysicalDisplayToken()
        val surfaceControl = Class.forName("android.view.SurfaceControl")
        val method = surfaceControl.getMethod(
            "setDisplayPowerMode",
            IBinder::class.java,
            Int::class.javaPrimitiveType,
        )
        method.invoke(null, token, if (screenOn) POWER_MODE_NORMAL else POWER_MODE_OFF)
        Log.i(TAG, "physical phone display power mode=" + if (screenOn) "NORMAL" else "OFF")
        true
    }.onFailure { Log.e(TAG, "could not change physical phone display power", it) }
        .getOrDefault(false)

    private fun getPrimaryPhysicalDisplayToken(): IBinder {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // Android 14 removed SurfaceControl.getInternalDisplayToken(). Extinguish
            // loads the system DisplayControl class from services.jar for the physical token.
            val factory = Class.forName("com.android.internal.os.ClassLoaderFactory")
            val create = factory.getDeclaredMethod(
                "createClassLoader",
                String::class.java, String::class.java, String::class.java,
                ClassLoader::class.java, Int::class.javaPrimitiveType,
                Boolean::class.javaPrimitiveType, String::class.java,
            )
            val loader = create.invoke(
                null, "/system/framework/services.jar", null, null,
                ClassLoader.getSystemClassLoader(), 0, true, null,
            ) as ClassLoader
            val displayControl = loader.loadClass("com.android.server.display.DisplayControl")
            val loadLibrary = Runtime::class.java.getDeclaredMethod(
                "loadLibrary0", Class::class.java, String::class.java,
            )
            loadLibrary.isAccessible = true
            loadLibrary.invoke(Runtime.getRuntime(), displayControl, "android_servers")
            val ids = displayControl.getMethod("getPhysicalDisplayIds").invoke(null) as LongArray
            check(ids.isNotEmpty()) { "No physical display IDs returned" }
            return displayControl.getMethod(
                "getPhysicalDisplayToken", Long::class.javaPrimitiveType,
            ).invoke(null, ids[0]) as IBinder
        }
        val surfaceControl = Class.forName("android.view.SurfaceControl")
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            surfaceControl.getMethod("getInternalDisplayToken").invoke(null) as IBinder
        } else {
            surfaceControl.getMethod(
                "getBuiltInDisplay", Int::class.javaPrimitiveType,
            ).invoke(null, 0) as IBinder
        }
    }

    override fun resize(surface: Surface, width: Int, height: Int, dpi: Int): Boolean {
        val vd = display ?: return false
        if (!isDisplayAlive() || !surface.isValid || width <= 0 || height <= 0) return false
        return runCatching {
            vd.resize(width, height, dpi.coerceAtLeast(120))
            vd.surface = surface
            outputSurface = surface
            applyHostedOrientationPolicy(displayId, width, height)
            isDisplayAlive()
        }.onFailure { Log.w(TAG, "rebind display surface failed", it) }.getOrDefault(false)
    }

    /** True only while the system-owned display and its output Surface are still valid. */
    override fun isDisplayAlive(): Boolean {
        val vd = display ?: return false
        return !displayStopped && displayId >= 0 && vd.display.isValid && outputSurface?.isValid == true
    }

    /** Restore the requested package on the same display without destroying its task. */
    override fun launch(packageName: String): Boolean {
        if (!isDisplayAlive() || packageName.isBlank()) return false
        val ctx = ownerContext() ?: return false
        return launch(ctx, packageName, displayId)
    }

    override fun touch(downTime: Long, eventTime: Long, action: Int, x: Float, y: Float, pointerId: Int) {
        val event = MotionEvent.obtain(downTime, eventTime, action, x, y, 0)
        event.source = SOURCE_TOUCHSCREEN
        setDisplayId(event, displayId)
        inject(event)
        event.recycle()
    }

    override fun motion(event: MotionEvent?) {
        val source = event ?: return
        source.source = SOURCE_TOUCHSCREEN
        setDisplayId(source, displayId)
        inject(source)
    }

    override fun key(eventTime: Long, action: Int, keyCode: Int) {
        val event = KeyEvent(eventTime, eventTime, action, keyCode, 0, 0, -1, 0, 0, SOURCE_KEYBOARD)
        setDisplayId(event, displayId)
        inject(event)
    }

    override fun view(uri: String?, packageName: String?): Boolean {
        if (uri.isNullOrBlank() || displayId < 0) return false
        val ctx = ownerContext() ?: return false
        val viaAm = if (packageName.isNullOrBlank()) {
            amStart(displayId, "-a", Intent.ACTION_VIEW, "-d", uri)
        } else {
            amStart(displayId, "-a", Intent.ACTION_VIEW, "-d", uri, "-p", packageName)
        }
        if (viaAm) return true
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (!packageName.isNullOrBlank()) intent.setPackage(packageName)
            ctx.startActivity(intent, ActivityOptions.makeBasic().setLaunchDisplayId(displayId).toBundle())
            true
        }.onFailure { Log.w(TAG, "view failed: ${it.message}") }.getOrDefault(false)
    }

    /**
     * Let each hosted app's requested orientation reach Android's VirtualDisplay policy.
     * Forcing orientation requests off and pinning rotation 0 makes portrait-only apps keep
     * portrait Activity bounds inside a landscape output (for example 405x720 inside 1280x720).
     * That mismatch can produce oversized content or an initially black/partially drawn frame.
     *
     * The car Surface remains sized by TextureView; Android is responsible for applying the
     * hosted display's orientation transform. Re-apply only when the pane shape changes.
     */
    private fun applyHostedOrientationPolicy(id: Int, width: Int, height: Int) {
        if (id < 0 || width <= 0 || height <= 0) return
        val shape = if (width >= height) "landscape" else "portrait"
        val previous = hostedDisplayShapes[id]
        if (previous == shape || previous == "failed:$shape") return
        val ignored = runWmDisplayCommand(
            "set-ignore-orientation-request", "-d", id.toString(), "true"
        )
        // Lock to natural orientation, not a fixed landscape rotation. This lets a portrait
        // split pane remain portrait while still ignoring an app's conflicting orientation request.
        val rotation = runWmDisplayCommand(
            "user-rotation", "-d", id.toString(), "lock", "0"
        )
        val verified = runWmDisplayCommand(
            "get-ignore-orientation-request", "-d", id.toString()
        )
        val confirmed = verified?.contains("true", ignoreCase = true) == true
        hostedDisplayShapes[id] = if (confirmed && rotation != null) shape else "failed:$shape"
        Log.i(TAG, "hosted orientation display=$id shape=$shape size=${width}x$height " +
            "ignoreOrientation=$confirmed ignoreCommand=${ignored ?: "unsupported"} " +
            "rotationCommand=${rotation ?: "unsupported"}")
    }

    /** Remove only the per-display overrides installed by [applyHostedOrientationPolicy]. */
    private fun resetLandscapePolicy(id: Int) {
        if (id < 0) return
        hostedDisplayShapes.remove(id)
        runWmDisplayCommand("set-ignore-orientation-request", "-d", id.toString(), "false")
        runWmDisplayCommand("user-rotation", "-d", id.toString(), "free")
        Log.i(TAG, "reset hosted display orientation overrides display=$id")
    }

    private fun runWmDisplayCommand(vararg args: String): String? = runCatching {
        val process = ProcessBuilder(listOf("wm") + args).redirectErrorStream(true).start()
        if (!process.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) {
            process.destroyForcibly()
            error("wm command timed out: ${args.joinToString(" ")}")
        }
        val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
        check(process.exitValue() == 0 && !output.contains("Error", ignoreCase = true)) {
            output.ifBlank { "wm command failed: ${args.joinToString(" ")}" }
        }
        output
    }.onFailure {
        Log.w(TAG, "wm ${args.joinToString(" ")} failed: ${it.message}")
    }.getOrNull()

    /**
     * Hand focus to the next top task before removing a hosted display. Removing the display
     * while it still owns focus can leave Android's launcher/Recents focused on a dead display.
     * Prefer another hosted display already above this one; otherwise return focus to the phone.
     */
    private fun focusDisplayBeforeRelease(goneDisplayId: Int) = runCatching {
        if (goneDisplayId < 0) return@runCatching
        val atm = Class.forName("android.app.ActivityTaskManager")
            .getMethod("getService").invoke(null)
        @Suppress("UNCHECKED_CAST")
        val tasks = atm.javaClass.getMethod("getAllRootTaskInfos").invoke(atm) as List<*>
        val displays = tasks.mapNotNull { task ->
            task?.let { it.javaClass.getField("displayId").getInt(it) }
        }
        val nextDisplayId = nextFocusDisplay(displays, goneDisplayId)

        // Prefer ActivityTaskManager where supported. Android 17 removed the old
        // WindowManager fallback, so try the ActivityTaskManager entry point first.
        runCatching {
            atm.javaClass.getMethod("focusTopTask", Int::class.javaPrimitiveType)
                .invoke(atm, nextDisplayId)
        }.getOrElse { first ->
            Log.i(TAG, "focusTopTask unavailable: ${(first.cause ?: first).message}")
            val binder = Class.forName("android.os.ServiceManager")
                .getMethod("getService", String::class.java).invoke(null, "window") as IBinder
            val wm = Class.forName("android.view.IWindowManager\$Stub")
                .getMethod("asInterface", IBinder::class.java).invoke(null, binder)
            wm.javaClass.getMethod("moveDisplayToTopIfAllowed", Int::class.javaPrimitiveType)
                .invoke(wm, nextDisplayId)
        }
        Log.i(TAG, "handed focus to display=$nextDisplayId before releasing display=$goneDisplayId")
    }.onFailure {
        Log.w(TAG, "focus hand-back failed for display=$goneDisplayId: ${(it.cause ?: it).message}", it)
    }

    override fun stop() {
        displayStopped = true
        runCatching { displayWakeLock?.let { if (it.isHeld) it.release() } }
        displayWakeLock = null
        display?.let {
            resetLandscapePolicy(displayId)
            focusDisplayBeforeRelease(displayId)
            runCatching { it.release() }
        }
        display = null
        displayId = -1
        outputSurface = null
    }

    override fun destroy() {
        sessions.keys.toList().forEach(::stopSession)
        stop()
        exitProcess(0)
    }

    private val ownerCtx: Context? by lazy {
        val base = injectedContext ?: systemContext()
        if (android.os.Process.myUid() == SHELL_UID && base != null) {
            runCatching { base.createPackageContext(SHELL_PACKAGE, 0) }.getOrDefault(base)
        } else base
    }

    private fun ownerContext(): Context? = ownerCtx

    private fun createDisplay(ctx: Context, surface: Surface, width: Int, height: Int, dpi: Int): VirtualDisplay? {
        val manager = ctx.getSystemService(DisplayManager::class.java) ?: run {
            lastDisplayCreationFailure = "DisplayManager service is unavailable from helper Context"
            return null
        }
        // Keep the known-working Build #142 creation path: the six-argument overload
        // does not request a callback Handler on a Binder pool thread.
        // Keep the established non-secure VirtualDisplay flags. A secure-display
        // attempt did not change protected-video rendering on the target device and
        // can introduce permission-dependent creation failures.
        val flags = intArrayOf(
            FULL_FLAGS,
            FULL_FLAGS and FLAG_ALWAYS_UNLOCKED.inv(),
            FLAG_PUBLIC or FLAG_PRESENTATION or FLAG_SUPPORTS_TOUCH,
        )
        for (value in flags.distinct()) {
            val result = runCatching {
                manager.createVirtualDisplay("Mereview hosted app", width, height, dpi.coerceAtLeast(120), surface, value)
            }.onFailure {
                lastDisplayCreationFailure = "${it.javaClass.simpleName}: ${it.message}"
                Log.e(TAG, "createVirtualDisplay(flags=$value) failed", it)
            }.getOrNull()
            if (result != null) {
                val groupId = runCatching {
                    result.display.javaClass.getMethod("getDisplayGroupId").invoke(result.display) as Int
                }.getOrDefault(DEFAULT_DISPLAY_GROUP)
                if (groupId == DEFAULT_DISPLAY_GROUP) {
                    // Do not block app launch solely because the device ignored OWN_DISPLAY_GROUP.
                    // The fallback display may follow phone screen power, but remains usable.
                    Log.w(TAG, "hosted display reports default group; screen-off independence may be unavailable")
                }
                lastDisplayCreationFailure = null
                Log.i(TAG, "created independent display id=${result.display.displayId} group=$groupId flags=$value uid=${android.os.Process.myUid()}")
                return result
            }
        }
        if (lastDisplayCreationFailure == null) lastDisplayCreationFailure = "All VirtualDisplay flag combinations returned null"
        return null
    }

    /** Keep only the hosted display group awake, not the phone's default display group. */
    private fun acquireDisplayWakeLock(ctx: Context, target: android.view.Display) {
        runCatching {
            val groupId = target.javaClass.getMethod("getDisplayGroupId").invoke(target) as Int
            // Match the known Build #160 behavior: attempt the display-scoped lock even
            // when Samsung reports group 0. Rejecting group 0 leaves the fallback display
            // tied to phone screen power and guarantees a black car display when the phone sleeps.
            if (groupId == DEFAULT_DISPLAY_GROUP) {
                Log.w(TAG, "hosted display reports default group; attempting display-scoped wake lock anyway")
            }
            val pm = ctx.getSystemService(PowerManager::class.java)
            val factory = pm.javaClass.getMethod(
                "newWakeLock",
                Int::class.javaPrimitiveType,
                String::class.java,
                Int::class.javaPrimitiveType,
            )
            @Suppress("DEPRECATION")
            val lock = factory.invoke(
                pm,
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "Mereview:HostedDisplay:${target.displayId}",
                target.displayId,
            ) as PowerManager.WakeLock
            lock.setReferenceCounted(false)
            lock.acquire()
            displayWakeLock = lock
            Log.i(TAG, "acquired display-scoped wake lock display=${target.displayId} group=$groupId")
        }.onFailure { Log.w(TAG, "display-scoped wake lock unavailable", it) }
    }

    @SuppressLint("QueryPermissionsNeeded")
    private fun launch(ctx: Context, packageName: String, id: Int): Boolean {
        lastLaunchFailure = null
        lastAmStartFailure = null
        val launched = runCatching {
        // Resolve and launch through ActivityManager first. The host process may run as shell,
        // whose PackageManager can return null from getLaunchIntentForPackage even though the
        // app is installed. That previously made Maps impossible to reopen from Dashboard/Menu.
        // MAIN+LAUNCHER+package lets Android resolve the installed launcher Activity and moves
        // its existing task forward without clearing its navigation state.
        if (amStart(
                id,
                "-a", Intent.ACTION_MAIN,
                "-c", Intent.CATEGORY_LAUNCHER,
                "-p", packageName,
                "--activity-reorder-to-front",
            )
        ) return true

        // Fallback for devices where the shell 'am start' resolver is restricted.
        val intent = ctx.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        intent.flags = intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TASK.inv()
        val component = intent.component?.flattenToShortString()
        if (component != null && amStart(id, "-n", component, "--activity-reorder-to-front")) return true
        ctx.startActivity(intent, ActivityOptions.makeBasic().setLaunchDisplayId(id).toBundle())
        true
        }.onFailure {
            lastLaunchFailure = "${it.javaClass.simpleName}: ${it.message}"
            Log.e(TAG, "launch($packageName) failed", it)
        }.getOrDefault(false)
        if (!launched && lastLaunchFailure == null) {
            lastLaunchFailure = lastAmStartFailure ?: "No launcher Activity could be resolved"
        }
        if (launched) logHostedActivityConfiguration(packageName, id)
        return launched
    }

    /**
     * Capture the system-computed task/activity configuration immediately after launch.
     * This is diagnostic only: wm density changes the whole VirtualDisplay, not one Activity.
     */
    private fun logHostedActivityConfiguration(packageName: String, id: Int) {
        runCatching {
            val process = ProcessBuilder("dumpsys", "activity", "activities")
                .redirectErrorStream(true)
                .start()
            if (!process.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) {
                process.destroyForcibly()
                Log.w(TAG, "activity configuration dump timed out display=$id package=$packageName")
                return
            }
            val output = process.inputStream.bufferedReader().use { it.readText() }
            if (process.exitValue() != 0) {
                Log.w(TAG, "activity configuration dump failed display=$id package=$packageName")
                return
            }
            val lines = output.lines()
            val anchor = lines.indexOfLast {
                it.contains(packageName) && (it.contains("ActivityRecord") || it.contains("Hist #"))
            }.takeIf { it >= 0 } ?: lines.indexOfLast { it.contains(packageName) }
            if (anchor < 0) {
                Log.w(TAG, "activity record not found in dump display=$id package=$packageName")
                return
            }
            val excerpt = lines.subList((anchor - 8).coerceAtLeast(0), (anchor + 64).coerceAtMost(lines.size))
            Log.i(TAG, "HOSTED_ACTIVITY_CONFIG display=$id package=$packageName\\n" +
                excerpt.joinToString("\\n").take(12000))
        }.onFailure {
            Log.w(TAG, "could not capture hosted Activity configuration display=$id package=$packageName", it)
        }
    }

    private fun amStart(id: Int, vararg args: String): Boolean = runCatching {
        val command = listOf("am", "start", "--display", id.toString(), "--user", "0") + args
        val process = ProcessBuilder(command).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
        val code = process.waitFor()
        val ok = code == 0 && !output.contains("Error", true) && !output.contains("Exception", true)
        if (!ok) {
            lastAmStartFailure = "am start exit=$code output='$output'"
            Log.w(TAG, lastAmStartFailure!!)
        }
        ok
    }.onFailure {
        lastAmStartFailure = "am start exception ${it.javaClass.simpleName}: ${it.message}"
        Log.e(TAG, lastAmStartFailure!!, it)
    }.getOrDefault(false)

    private fun inject(event: InputEvent): Boolean {
        val manager = inputManager ?: run {
            Log.w(TAG, "injectInputEvent unavailable: InputManager is null")
            return false
        }
        return runCatching {
            manager.javaClass.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
                .invoke(manager, event, INJECT_ASYNC) as? Boolean ?: true
        }.onFailure { Log.w(TAG, "injectInputEvent failed: ${it.message}", it) }.getOrDefault(false)
    }

    private val inputManager: Any? by lazy {
        runCatching { ownerContext()?.getSystemService(android.hardware.input.InputManager::class.java) }.getOrNull()
            ?: runCatching {
                val cls = Class.forName("android.hardware.input.InputManager")
                cls.getMethod("getInstance").invoke(null)
            }.getOrNull()
    }

    private fun setDisplayId(event: InputEvent, id: Int): Boolean {
        if (id < 0) return false
        return runCatching {
            event.javaClass.getMethod("setDisplayId", Int::class.javaPrimitiveType).invoke(event, id)
            true
        }.onFailure { Log.w(TAG, "could not assign input display id=$id", it) }.getOrDefault(false)
    }

    @SuppressLint("PrivateApi")
    private fun systemContext(): Context? = runCatching {
        val cls = Class.forName("android.app.ActivityThread")
        val thread = cls.getMethod("currentActivityThread").invoke(null) ?: cls.getMethod("systemMain").invoke(null)
        cls.getMethod("getSystemContext").invoke(thread) as Context
    }.getOrNull()

    private fun exemptHiddenApis() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) runCatching {
            HiddenApiBypass.addHiddenApiExemptions(
                "Landroid/app/ActivityThread;", "Landroid/hardware/input/InputManager;",
                "Landroid/hardware/display/DisplayManager;", "Landroid/view/Display;", "Landroid/os/PowerManager;",
                "Landroid/view/MotionEvent;", "Landroid/view/KeyEvent;",
                "Landroid/view/SurfaceControl;", "Lcom/android/internal/os/ClassLoaderFactory;",
                "Ljava/lang/Runtime;", "Landroid/os/ServiceManager;", "Landroid/view/IWindowManager",
                "Landroid/app/ActivityTaskManager;", "Landroid/app/IActivityTaskManager;",
                "Landroid/app/TaskInfo;",
            )
        }
    }

    private companion object {
        const val TAG = "MereviewLaunchHost"
        const val POWER_MODE_OFF = 0
        const val POWER_MODE_NORMAL = 2
        const val SOURCE_TOUCHSCREEN = 0x00001002
        const val SOURCE_KEYBOARD = 0x00000101
        const val INJECT_ASYNC = 0
        const val SHELL_UID = 2000
        const val DEFAULT_DISPLAY_GROUP = 0
        const val SHELL_PACKAGE = "com.android.shell"
        const val FLAG_PUBLIC = 1 shl 0
        const val FLAG_PRESENTATION = 1 shl 1
        // Touch support enables app focus and system IME routing on this virtual display.
        const val FLAG_SUPPORTS_TOUCH = 1 shl 6
        const val FLAG_OWN_CONTENT_ONLY = 1 shl 3
        // Do not request system decorations on the hosted-app display. That flag makes
        // Android create a SystemUI navigation bar on the VirtualDisplay (Back/Home at its
        // bottom edge), which is exactly the extra two-button strip visible over Google Maps.
        // The car UI owns navigation controls; hosted apps must occupy the full display.
        const val FLAG_TRUSTED = 1 shl 10
        const val FLAG_OWN_DISPLAY_GROUP = 1 shl 11
        const val FLAG_ALWAYS_UNLOCKED = 1 shl 12
        const val FULL_FLAGS = FLAG_PUBLIC or FLAG_PRESENTATION or FLAG_SUPPORTS_TOUCH or FLAG_TRUSTED or
            FLAG_OWN_DISPLAY_GROUP or FLAG_ALWAYS_UNLOCKED
    }
}

/** Select the next top display after [goneDisplayId] is removed, or the phone display. */
internal fun nextFocusDisplay(displaysTopToBottom: List<Int>, goneDisplayId: Int): Int =
    displaysTopToBottom.firstOrNull { it != goneDisplayId } ?: android.view.Display.DEFAULT_DISPLAY
