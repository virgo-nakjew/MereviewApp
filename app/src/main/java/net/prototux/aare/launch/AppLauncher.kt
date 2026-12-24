package net.prototux.aare.launch

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.os.Build
import android.os.IBinder
import android.util.Log
import android.view.MotionEvent
import android.view.Surface
import net.prototux.aare.BuildConfig
import net.prototux.aare.audio.CaptureMethods
import rikka.shizuku.Shizuku
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.UUID

/** App-side Shizuku/root connector for the privileged hosted-display process. */
class AppLauncher(private val context: Context) {
    /** Stable key for this controller's display inside a shared Shizuku UserService. */
    private val sessionId: String = UUID.randomUUID().toString()
    @Volatile private var host: ILaunchHost? = null
    private val args = Shizuku.UserServiceArgs(ComponentName(context.packageName, LaunchHostService::class.java.name))
        .daemon(false).processNameSuffix("launch").debuggable(BuildConfig.DEBUG).version(BuildConfig.VERSION_CODE)
    private var bound = CountDownLatch(1)
    private var didBind = false
    /** Backend actually holding the current helper; re-evaluated on every hosted-app attach. */
    @Volatile var activeBackend: String = "NONE"
        private set
    private var receiver: BroadcastReceiver? = null
    private var rootProcess: Process? = null

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            host = binder?.takeIf { it.pingBinder() }?.let(ILaunchHost.Stub::asInterface)
            bound.countDown()
        }
        override fun onServiceDisconnected(name: ComponentName?) { host = null }
    }

    /** Last concrete reason the privileged helper could not be connected. */
    @Volatile var lastConnectionFailure: String? = null
        private set

    @Volatile var lastConnectionNeedsAccess: Boolean = false
        private set

    /**
     * Backend policy: always try a working Root session first. If Root is absent,
     * denied, or the Root host fails to start/connect, automatically fall back to
     * Shizuku when its service and permission are available.
     * Must be called off the main thread.
     */
    fun connect(): Boolean {
        lastConnectionFailure = null
        lastConnectionNeedsAccess = false

        if (hasGrantedRoot()) {
            Log.i(TAG, "Root permission is granted; trying Root backend first")
            if (connectRoot()) {
                activeBackend = "ROOT"
                return true
            }
            Log.w(TAG, "Root host failed to connect; trying Shizuku fallback")
            lastConnectionFailure = "Root launch-host failed; checking Shizuku fallback"
        } else {
            Log.i(TAG, "No granted Root session; checking Shizuku")
        }

        val shizukuState = runCatching {
            val ping = Shizuku.pingBinder()
            val preV11 = if (ping) Shizuku.isPreV11() else false
            val permission = if (ping) Shizuku.checkSelfPermission() else Int.MIN_VALUE
            "ping=$ping, preV11=$preV11, permission=$permission, sdk=${Build.VERSION.SDK_INT}"
        }.getOrElse { "Shizuku status check threw ${it.javaClass.simpleName}: ${it.message}" }
        Log.i(TAG, "Shizuku fallback diagnostic: $shizukuState")

        if (CaptureMethods.shizukuAvailable()) {
            Log.i(TAG, "Using Shizuku UserService backend")
            if (connectShizuku()) {
                activeBackend = "SHIZUKU"
                lastConnectionFailure = null
                lastConnectionNeedsAccess = false
                return true
            }
            lastConnectionFailure = "Root host failed or Root is unavailable; Shizuku permission check passed but UserService binding/connection failed"
        } else {
            val ping = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
            val permission = if (ping) runCatching { Shizuku.checkSelfPermission() }.getOrNull() else null
            lastConnectionNeedsAccess = ping && permission != android.content.pm.PackageManager.PERMISSION_GRANTED
            lastConnectionFailure = when {
                Build.VERSION.SDK_INT < Build.VERSION_CODES.S -> "Root host failed or Root is unavailable; Shizuku app launching is blocked by the current Android-version gate (SDK=${Build.VERSION.SDK_INT})"
                !ping -> "Root host failed or Root is unavailable; Shizuku service binder is not connected (pingBinder=false)"
                runCatching { Shizuku.isPreV11() }.getOrDefault(true) -> "Root host failed or Root is unavailable; Shizuku API is older than v11; UserService is unavailable"
                permission != android.content.pm.PackageManager.PERMISSION_GRANTED -> "Root host failed or Root is unavailable; Shizuku permission denied (checkSelfPermission=$permission)"
                else -> "Neither Root nor Shizuku launch backend could be connected"
            }
        }
        Log.e(TAG, lastConnectionFailure!!)
        return false
    }

    /** Checks actual su authorization, not merely whether a root manager is installed. */
    private fun hasGrantedRoot(): Boolean {
        val process = runCatching { ProcessBuilder("su", "-c", "id").redirectErrorStream(true).start() }
            .onFailure { Log.d(TAG, "Root probe unavailable", it) }.getOrNull() ?: return false
        return try {
            if (!process.waitFor(10, TimeUnit.SECONDS)) {
                process.destroy()
                if (!process.waitFor(500, TimeUnit.MILLISECONDS)) process.destroyForcibly()
                false
            } else {
                val output = process.inputStream.bufferedReader().use { it.readText() }
                process.exitValue() == 0 && output.contains("uid=0")
            }
        } catch (e: Exception) {
            runCatching { process.destroyForcibly() }
            Log.w(TAG, "Root probe failed", e)
            false
        }
    }

    /**
     * Re-probe the complete Root -> Shizuku -> no-privilege chain before reusing a hosted session.
     * This is intentionally not a cached first-launch decision: Root can be revoked and Shizuku
     * can stop or lose Mereview's authorization while the app remains installed.
     */
    fun refreshAccess(): Boolean {
        val rootNow = hasGrantedRoot()
        val shizukuNow = CaptureMethods.shizukuAvailable()
        val binderAlive = runCatching { host?.asBinder()?.isBinderAlive == true }.getOrDefault(false)

        if (rootNow && activeBackend == "ROOT" && binderAlive) return true
        if (!rootNow && activeBackend == "SHIZUKU" && shizukuNow && binderAlive) return true

        // The selected backend changed, lost authorization, or its Binder died.
        stopHelperOnly()
        if (rootNow) {
            Log.i(TAG, "Root became available; restoring Root as the primary backend")
            if (connectRoot()) {
                activeBackend = "ROOT"
                lastConnectionFailure = null
                lastConnectionNeedsAccess = false
                return true
            }
            Log.w(TAG, "Root re-check passed but Root helper reconnect failed; trying Shizuku")
        }

        if (shizukuNow && connectShizuku()) {
            activeBackend = "SHIZUKU"
            lastConnectionFailure = null
            lastConnectionNeedsAccess = false
            return true
        }

        activeBackend = "NONE"
        val shizukuPing = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val shizukuPreV11 = shizukuPing && runCatching { Shizuku.isPreV11() }.getOrDefault(true)
        val shizukuPermission = if (shizukuPing) runCatching { Shizuku.checkSelfPermission() }.getOrNull() else null
        lastConnectionNeedsAccess = shizukuPing &&
            !shizukuPreV11 &&
            shizukuPermission != android.content.pm.PackageManager.PERMISSION_GRANTED
        lastConnectionFailure = when {
            rootNow -> "Root is authorized but Root helper could not connect; Shizuku fallback also failed"
            !shizukuPing -> "No Root authorization and Shizuku service is not running"
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S ->
                "No Root authorization; Shizuku VirtualDisplay helper requires Android 12 or newer"
            shizukuPreV11 -> "No Root authorization; Shizuku API v11 or newer is required"
            shizukuPermission != android.content.pm.PackageManager.PERMISSION_GRANTED ->
                "No Root authorization; Shizuku permission has not been granted to Mereview"
            else -> "Neither Root nor Shizuku helper could connect"
        }
        Log.w(TAG, lastConnectionFailure!!)
        return false
    }

    /** Release only the privileged helper; the controller owns Surface/display cleanup. */
    private fun stopHelperOnly() {
        host = null
        if (didBind) runCatching { Shizuku.unbindUserService(args, connection, true) }
        didBind = false
        receiver?.let { runCatching { context.unregisterReceiver(it) } }
        receiver = null
        runCatching { rootProcess?.destroy() }
        rootProcess?.let { process ->
            runCatching { if (!process.waitFor(300, TimeUnit.MILLISECONDS)) process.destroyForcibly() }
        }
        rootProcess = null
        activeBackend = "NONE"
    }

    /** Mirrors F-Auto: availability is checked by CaptureMethods, then bind the UserService. */
    private fun connectShizuku(): Boolean {
        bound = CountDownLatch(1)
        runCatching { Shizuku.bindUserService(args, connection); didBind = true }
            .onFailure { Log.w(TAG, "Shizuku bind failed", it); return false }
        val connected = runCatching { bound.await(8, TimeUnit.SECONDS) && host != null }
            .onFailure { Log.w(TAG, "waiting for Shizuku UserService failed", it) }
            .getOrDefault(false)
        if (!connected) {
            Log.w(TAG, "Shizuku UserService did not connect before timeout")
            if (didBind) runCatching { Shizuku.unbindUserService(args, connection, true) }
            didBind = false
            host = null
        }
        return connected
    }

    private fun connectRoot(): Boolean {
        val latch = CountDownLatch(1)
        val rec = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                host = intent?.getBundleExtra(LaunchMain.EXTRA_BUNDLE)?.getBinder(LaunchMain.EXTRA_BINDER)
                    ?.let(ILaunchHost.Stub::asInterface)
                latch.countDown()
            }
        }
        receiver = rec
        val filter = IntentFilter(LaunchMain.ACTION_HOST)
        if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(rec, filter, Context.RECEIVER_EXPORTED)
        else @Suppress("UnspecifiedRegisterReceiverFlag") context.registerReceiver(rec, filter)
        val command = "CLASSPATH='${context.applicationInfo.sourceDir}' app_process / ${LaunchMain::class.java.name} ${context.packageName}"
        // Keep the known-good Build #160 launch identity: Magisk root via `su -c`.
        // Do not force UID 1000 here; the hosted-display process previously ran as root.
        rootProcess = runCatching { ProcessBuilder("su", "-c", command).start() }
            .onFailure { Log.w(TAG, "root launch-host failed", it) }.getOrNull()
        if (rootProcess == null) {
            receiver?.let { runCatching { context.unregisterReceiver(it) } }
            receiver = null
            return false
        }
        rootProcess?.let { process ->
            Thread { runCatching { process.errorStream.bufferedReader().forEachLine { Log.d(TAG, "launch-host: $it") } } }
                .apply { isDaemon = true; start() }
        }
        val connected = runCatching { latch.await(8, TimeUnit.SECONDS) && host != null }.getOrDefault(false)
        if (!connected) {
            Log.w(TAG, "root launch-host did not return a Binder before timeout")
            host = null
            runCatching { rootProcess?.destroy() }
            runCatching {
                if (rootProcess?.waitFor(500, TimeUnit.MILLISECONDS) == false) rootProcess?.destroyForcibly()
            }
            rootProcess = null
            receiver?.let { runCatching { context.unregisterReceiver(it) } }
            receiver = null
        }
        return connected
    }

    /** True only when a usable Root or Shizuku backend is available for hosted displays. */
    fun hasPrivilegedDisplayAccess(): Boolean = hasGrantedRoot() || CaptureMethods.shizukuAvailable()

    val connected: Boolean get() = host != null

    @Volatile var lastStartFailure: String? = null
        private set

    fun start(surface: Surface, width: Int, height: Int, dpi: Int, packageName: String): Int {
        lastStartFailure = null
        val id = runCatching { host?.startSession(sessionId, surface, width, height, dpi, packageName) ?: -1 }
            .onFailure { Log.w(TAG, "start hosted app failed", it) }
            .getOrElse { -1 }
        if (id < 0) {
            val detail = runCatching { host?.lastStartError }.getOrNull()?.takeIf { it.isNotBlank() }
            lastStartFailure = detail?.let { "Privileged helper start failed: $it (displayId=$id)" }
                ?: "Privileged helper connected, but host did not return a start diagnostic (displayId=$id)"
            Log.e(TAG, lastStartFailure!!)
        }
        return id
    }

    fun resize(surface: Surface, width: Int, height: Int, dpi: Int): Boolean =
        runCatching { host?.resizeSession(sessionId, surface, width, height, dpi) == true }
            .onFailure { Log.w(TAG, "resize hosted display failed", it) }
            .getOrDefault(false)

    fun isDisplayAlive(): Boolean =
        runCatching { host?.isSessionAlive(sessionId) == true }
            .onFailure { Log.w(TAG, "check hosted display health failed", it) }
            .getOrDefault(false)

    /** Extinguish-style physical phone panel control; VirtualDisplay remains untouched. */
    fun setPhoneScreenPower(screenOn: Boolean): Boolean =
        runCatching { host?.setPhoneScreenPower(screenOn) == true }
            .onFailure { Log.w(TAG, "set phone screen power failed", it) }
            .getOrDefault(false)

    /** Bring an already-hosted app back to the foreground on its existing Virtual Display. */
    fun launch(packageName: String): Boolean =
        runCatching { host?.launchSession(sessionId, packageName) == true }
            .onFailure { Log.w(TAG, "restore hosted app failed ($packageName)", it) }
            .getOrDefault(false)

    fun motion(event: MotionEvent) {
        runCatching { host?.motionSession(sessionId, event) }
            .onFailure { Log.w(TAG, "motion injection failed", it) }
    }

    fun key(eventTime: Long, action: Int, keyCode: Int) {
        runCatching { host?.key(eventTime, action, keyCode) }
    }

    /** Inject Unicode text into this session's focused app window. */
    fun typeText(text: String) {
        if (text.isNotEmpty()) runCatching { host?.typeTextSession(sessionId, text) }
    }

    /** Apply Android's package-wide PLAY_AUDIO App Op through the selected privileged backend. */
    fun setPackageAudioMuted(packageName: String, muted: Boolean): Boolean =
        runCatching { host?.setPackageAudioMuted(packageName, muted) == true }
            .onFailure { Log.w(TAG, "set app audio mute failed ($packageName)", it) }
            .getOrDefault(false)

    fun imeTargetDisplayId(): Int =
        runCatching { host?.imeTargetDisplayId ?: -1 }
            .onFailure { Log.w(TAG, "read IME target display failed", it) }
            .getOrDefault(-1)

    fun stop() {
        runCatching { host?.stopSession(sessionId) }
        stopHelperOnly()
    }

    companion object { private const val TAG = "MereviewAppLauncher" }
}
