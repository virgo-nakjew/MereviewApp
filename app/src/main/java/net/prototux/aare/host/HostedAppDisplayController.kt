package net.prototux.aare.host

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.SurfaceTexture
import android.os.PowerManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.view.Display
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import net.prototux.aare.launch.AppLauncher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicLong

/**
 * One privileged hosted-app session shared by Dashboard preview and fullscreen.
 * The privileged helper owns the trusted VirtualDisplay; this object owns its Surface and Binder.
 */
class HostedAppDisplayController(
    private val context: Context,
    /** The phone-side car preview must stay visible; only real car sessions may extinguish the panel. */
    private val extinguishEnabled: Boolean = true,
    initialPhoneScreenPowerMode: String = "auto",
) {
    @Volatile private var launcher: AppLauncher? = null
    private var touchThread: HandlerThread? = null
    private var touchHandler: Handler? = null
    private var outputSurface: Surface? = null
    private var outputTexture: SurfaceTexture? = null
    private var wakeLock: PowerManager.WakeLock? = null
    @Volatile private var phoneDisplayForcedOff = false
    @Volatile private var phoneScreenPowerMode = initialPhoneScreenPowerMode.takeIf { it in setOf("auto", "on", "off") } ?: "auto"
    private var phonePowerLauncher: AppLauncher? = null
    private var screenStateReceiver: BroadcastReceiver? = null
    private val attachMutex = Mutex()
    private val attachSequence = AtomicLong(0L)

    @Volatile var hasLaunched: Boolean = false
        private set

    @Volatile var lastAttachFailure: String? = null
        private set

    @Volatile var lastAttachNeedsAccess: Boolean = false
        private set
    @Volatile var displayId: Int = Display.INVALID_DISPLAY
        private set
    @Volatile private var hostedPackageName: String? = null

    /** Connects to Shizuku/root and creates or rebinds the same hosted display. Call from a coroutine. */
    suspend fun attach(texture: SurfaceTexture, width: Int, height: Int, densityDpi: Int, packageName: String): Int {
        val request = attachSequence.incrementAndGet()
        return withContext(Dispatchers.IO) {
            attachMutex.withLock {
            if (request != attachSequence.get()) {
                Log.i(TAG, "discarding stale attach request package=$packageName request=$request latest=${attachSequence.get()}")
                return@withLock Display.INVALID_DISPLAY
            }
            lastAttachFailure = null
            lastAttachNeedsAccess = false
            if (width <= 0 || height <= 0 || packageName.isBlank()) {
                lastAttachFailure = "Invalid hosted-app surface dimensions or package name"
                return@withLock Display.INVALID_DISPLAY
            }
            texture.setDefaultBufferSize(width, height)
            val surface = Surface(texture)

            val current = launcher
            if (current != null) {
                val previousBackend = current.activeBackend
                val accessStillValid = current.refreshAccess()
                if (!accessStillValid || previousBackend != current.activeBackend || displayId == Display.INVALID_DISPLAY) {
                    Log.w(TAG, "privileged access changed or expired (old=$previousBackend new=${current.activeBackend}); rebuilding hosted display")
                    releaseInternal()
                }
            }
            val refreshed = launcher
            if (refreshed != null && refreshed.connected && displayId != Display.INVALID_DISPLAY) {
                val current = refreshed
                val oldSurface = outputSurface
                val oldTexture = outputTexture
                return@withContext try {
                    // A SurfaceTexture can be recreated after a view hand-off or display lifecycle
                    // event. Never assume a void Binder call actually rebound the output surface.
                    // If rebinding fails, restart the hosted display once on the new valid Surface.
                    // Binder connectivity alone does not prove that Android still owns a live
                    // VirtualDisplay. A system-stopped display can leave the old Binder callable
                    // and make resize/launch look successful while the car output stays black.
                    val hostAlive = current.isDisplayAlive()
                    Log.i(TAG, "reattach display=$displayId hostAlive=$hostAlive surfaceValid=${surface.isValid}")
                    val rebound = hostAlive && current.resize(surface, width, height, densityDpi)
                    // A different hosted app may have taken focus while the Dashboard was away.
                    // Reorder Maps back to the front on this same display instead of creating a
                    // second VirtualDisplay or merely rebinding a now-obscured surface.
                    if (!rebound || !current.launch(packageName)) {
                        // A task may have been removed or moved off this display by Android.
                        // A mere reorder then reports failure and leaves Maps permanently blank.
                        // Recreate the hosted display once on the same surface as a recovery path.
                        Log.w(TAG, "could not restore $packageName on display id=$displayId; recreating hosted task")
                        val recoveredId = current.start(surface, width, height, densityDpi, packageName)
                        if (recoveredId == Display.INVALID_DISPLAY || recoveredId < 0) {
                            throw IllegalStateException("could not relaunch $packageName on hosted display")
                        }
                        displayId = recoveredId
                        hasLaunched = true
                        hostedPackageName = packageName
                        active = this@HostedAppDisplayController
                    } else {
                        hostedPackageName = packageName
                        active = this@HostedAppDisplayController
                    }
                    outputSurface = surface
                    outputTexture = texture
                    runCatching { oldSurface?.release() }
                    if (oldTexture !== texture) runCatching { oldTexture?.release() }
                    Log.i(TAG, "rebound privileged display id=$displayId ${width}x$height")
                    displayId
                } catch (t: Throwable) {
                    runCatching { surface.release() }
                    Log.e(TAG, "failed to rebind hosted display", t)
                    Display.INVALID_DISPLAY
                }
            }

            releaseInternal()
            val next = AppLauncher(context.applicationContext)
            if (!next.connect()) {
                next.stop()
                surface.release()
                lastAttachFailure = next.lastConnectionFailure ?: "Neither Shizuku nor root launch-host could connect"
                lastAttachNeedsAccess = next.lastConnectionNeedsAccess
                Log.e(TAG, "privileged launch-host connection failed: $lastAttachFailure")
                return@withContext Display.INVALID_DISPLAY
            }
            val id = next.start(surface, width, height, densityDpi, packageName)
            if (id == Display.INVALID_DISPLAY || id < 0) {
                next.stop()
                surface.release()
                lastAttachFailure = next.lastStartFailure ?: "Privileged host connected, but display/app launch failed for $packageName"
                Log.e(TAG, lastAttachFailure!!)
                return@withContext Display.INVALID_DISPLAY
            }

            launcher = next
            outputSurface = surface
            outputTexture = texture
            displayId = id
            hostedPackageName = packageName
            hasLaunched = true
            active = this@HostedAppDisplayController
            acquireCpuLock()
            Log.i(TAG, "started privileged hosted display id=$id package=$packageName")
            id
            }
        }
    }

    /** Resizes the existing display without racing a Surface rebind or session release. */
    suspend fun resize(width: Int, height: Int, densityDpi: Int) {
        if (width <= 0 || height <= 0) return
        withContext(Dispatchers.IO) {
            attachMutex.withLock {
                val surface = outputSurface ?: return@withLock
                if (!surface.isValid) {
                    Log.w(TAG, "ignoring resize because hosted output Surface is invalid")
                    return@withLock
                }
                if (launcher?.resize(surface, width, height, densityDpi) != true) {
                    Log.w(TAG, "hosted display resize failed for display=$displayId")
                }
            }
        }
    }

    /** Marshal native MotionEvents away from the car UI thread without changing event order. */
    fun injectMotion(event: MotionEvent) {
        if (displayId == Display.INVALID_DISPLAY) return
        // The most recently touched split slot owns keyboard and Back routing.
        if (event.actionMasked == MotionEvent.ACTION_DOWN || event.actionMasked == MotionEvent.ACTION_POINTER_DOWN) {
            active = this
        }
        val copy = MotionEvent.obtain(event)
        val handler = touchHandler()
        if (!handler.post {
                try { launcher?.motion(copy) } finally { copy.recycle() }
            }) copy.recycle()
    }

    private fun touchHandler(): Handler {
        touchHandler?.let { return it }
        synchronized(this) {
            touchHandler?.let { return it }
            val thread = HandlerThread("Mereview-touch", Process.THREAD_PRIORITY_DISPLAY).apply { start() }
            touchThread = thread
            return Handler(thread.looper).also { touchHandler = it }
        }
    }

    fun sendKey(keyCode: Int) {
        if (displayId == Display.INVALID_DISPLAY) return
        val now = SystemClock.uptimeMillis()
        launcher?.key(now, KeyEvent.ACTION_DOWN, keyCode)
        launcher?.key(now + 1, KeyEvent.ACTION_UP, keyCode)
    }

    fun typeText(text: String) {
        if (displayId != Display.INVALID_DISPLAY) launcher?.typeText(text)
    }

    /** Mutes/unmutes the hosted package; Android applies PLAY_AUDIO per package UID. */
    fun setAudioMuted(packageName: String, muted: Boolean): Boolean =
        displayId != Display.INVALID_DISPLAY && launcher?.setPackageAudioMuted(packageName, muted) == true

    fun imeTargetDisplayId(): Int =
        if (displayId != Display.INVALID_DISPLAY) launcher?.imeTargetDisplayId() ?: -1 else -1

    fun sendBack() = sendKey(KeyEvent.KEYCODE_BACK)

    /**
     * Apply the car-side physical phone screen choice. "auto" keeps the existing
     * Extinguish behavior while a hosted display is active; manual choices work
     * even before a hosted app has been opened.
     */
    suspend fun setPhoneScreenPowerMode(mode: String): Boolean = withContext(Dispatchers.IO) {
        attachMutex.withLock {
            phoneScreenPowerMode = mode.takeIf { it in setOf("auto", "on", "off") } ?: "auto"
            if (!extinguishEnabled) return@withLock false
            when (phoneScreenPowerMode) {
                "on" -> {
                    acquirePhoneScreenWakeLock()
                    val ok = setPhysicalPhoneScreenPower(true)
                    if (ok) phoneDisplayForcedOff = false
                    ok
                }
                "off" -> {
                    acquirePhoneScreenWakeLock()
                    val keepAwakeConfirmed = wakeLock?.isHeld == true
                    phoneDisplayForcedOff = keepAwakeConfirmed && setPhysicalPhoneScreenPower(false)
                    phoneDisplayForcedOff
                }
                else -> {
                    if (displayId != Display.INVALID_DISPLAY && launcher?.connected == true) {
                        acquireCpuLock()
                        phoneDisplayForcedOff
                    } else {
                        restorePhoneDisplay()
                        closePhonePowerLauncher()
                        true
                    }
                }
            }
        }
    }

    /** Keep Android logically awake while switching off only the physical phone panel. */
    @Suppress("DEPRECATION")
    private fun acquireCpuLock() {
        if (!extinguishEnabled) {
            Log.i(TAG, "Extinguish skipped for on-phone car preview")
            return
        }
        if (phoneScreenPowerMode == "on") {
            acquirePhoneScreenWakeLock()
            if (setPhysicalPhoneScreenPower(true)) phoneDisplayForcedOff = false
            return
        }
        acquirePhoneScreenWakeLock()
        val keepAwakeConfirmed = wakeLock?.isHeld == true
        phoneDisplayForcedOff = keepAwakeConfirmed && setPhysicalPhoneScreenPower(false)
        if (phoneDisplayForcedOff) {
            Log.i(TAG, "Extinguish-compatible phone screen-off activated (mode=$phoneScreenPowerMode)")
        } else {
            Log.w(TAG, if (keepAwakeConfirmed) "physical phone screen-off unavailable; keeping phone awake with screen on" else "phone wake lock unavailable; leaving physical screen on for safety")
        }
    }

    @Suppress("DEPRECATION")
    private fun acquirePhoneScreenWakeLock() {
        if (wakeLock?.isHeld != true) {
            runCatching {
                val pm = context.getSystemService(PowerManager::class.java)
                wakeLock = pm.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    "Mereview:HostedDisplayAwake",
                ).apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }.onFailure { Log.w(TAG, "could not keep phone awake for hosted display", it) }
        }
        if (screenStateReceiver == null) {
            runCatching {
                val receiver = object : BroadcastReceiver() {
                    override fun onReceive(ctx: Context?, intent: Intent?) {
                        if (intent?.action == Intent.ACTION_SCREEN_ON && phoneDisplayForcedOff) {
                            val restored = setPhysicalPhoneScreenPower(true)
                            if (restored) {
                                phoneDisplayForcedOff = false
                                Log.i(TAG, "physical phone display restored after SCREEN_ON")
                            } else {
                                Log.w(TAG, "SCREEN_ON received but physical display restore failed")
                            }
                        }
                    }
                }
                val filter = IntentFilter(Intent.ACTION_SCREEN_ON)
                if (android.os.Build.VERSION.SDK_INT >= 33) {
                    context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
                } else {
                    @Suppress("UnspecifiedRegisterReceiverFlag")
                    context.registerReceiver(receiver, filter)
                }
                screenStateReceiver = receiver
            }.onFailure { Log.w(TAG, "could not register phone screen wake receiver", it) }
        }
    }

    private fun setPhysicalPhoneScreenPower(screenOn: Boolean): Boolean {
        val activeLauncher = launcher?.takeIf { it.connected }
        if (activeLauncher != null) return activeLauncher.setPhoneScreenPower(screenOn)
        val helper = phonePowerLauncher?.takeIf { it.connected } ?: run {
            phonePowerLauncher?.stop()
            val created = AppLauncher(context.applicationContext)
            if (!created.connect()) {
                Log.w(TAG, "could not connect privileged helper for physical screen control: ${created.lastConnectionFailure}")
                created.stop()
                return false
            }
            phonePowerLauncher = created
            created
        }
        return helper.setPhoneScreenPower(screenOn)
    }

    private fun releasePhoneScreenWakeLock() {
        if (phoneDisplayForcedOff) {
            val restored = setPhysicalPhoneScreenPower(true)
            Log.i(TAG, "restore physical phone display result=$restored")
        }
        phoneDisplayForcedOff = false
        screenStateReceiver?.let { receiver ->
            runCatching { context.unregisterReceiver(receiver) }
                .onFailure { Log.w(TAG, "could not unregister phone screen receiver", it) }
        }
        screenStateReceiver = null
        runCatching { wakeLock?.let { if (it.isHeld) it.release() } }
        wakeLock = null
    }

    private fun restorePhoneDisplay() {
        releasePhoneScreenWakeLock()
    }

    private fun closePhonePowerLauncher() {
        val helper = phonePowerLauncher ?: return
        if (helper !== launcher) runCatching { helper.stop() }
        phonePowerLauncher = null
    }

    fun release() {
        releaseInternal()
        touchThread?.quitSafely()
        touchThread = null
        touchHandler = null
    }

    private fun releaseInternal() {
        val oldId = displayId
        displayId = Display.INVALID_DISPLAY
        hostedPackageName = null
        if (active === this) active = null
        restorePhoneDisplay()
        closePhonePowerLauncher()
        runCatching { launcher?.stop() }
        launcher = null
        runCatching { outputSurface?.release() }
        outputSurface = null
        runCatching { outputTexture?.release() }
        outputTexture = null
        runCatching { wakeLock?.let { if (it.isHeld) it.release() } }
        wakeLock = null
        hasLaunched = false
        if (oldId != Display.INVALID_DISPLAY) Log.i(TAG, "released hosted display id=$oldId")
    }

    companion object {
        private const val TAG = "MereviewHostedApp"
        @Volatile private var active: HostedAppDisplayController? = null

        /** Display currently hosting this package, used to route editable-field events to the car keyboard. */
        fun activeDisplayIdFor(packageName: String): Int {
            val target = activeHostedTarget() ?: return Display.INVALID_DISPLAY
            return if (target.second == packageName) target.first else Display.INVALID_DISPLAY
        }

        /** Exact active VirtualDisplay/package pair for keyboard input routing. */
        fun activeHostedTarget(): Pair<Int, String>? {
            val current = active ?: return null
            val id = current.displayId
            val packageName = current.hostedPackageName
            if (id == Display.INVALID_DISPLAY || packageName.isNullOrBlank()) return null
            return id to packageName
        }

        fun sendBackToActiveApp(): Boolean {
            val current = active ?: return false
            if (current.displayId == Display.INVALID_DISPLAY) return false
            current.sendBack()
            return true
        }

        fun releaseActive() {
            active?.release()
        }
    }
}
