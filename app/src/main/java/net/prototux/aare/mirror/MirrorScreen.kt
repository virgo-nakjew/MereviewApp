package net.prototux.aare.mirror

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.core.content.ContextCompat
import net.prototux.aare.R
import net.prototux.aare.host.CarRuntime
import net.prototux.aare.media.Placeholder
import net.prototux.aare.notify.CarNotificationListener

/**
 * The phone's screen on the car screen, for apps AARE can't host (Google Maps, Waze…). Touches
 * go back to the phone through [MirrorTouchService]. While driving it only shows a navigation
 * app, which needs [MirrorTouchService] to know the app in front. It is paused, with no frames
 * sent and no touch replayed, while the phone is locked.
 */
@Composable
internal fun MirrorScreen(runtime: CarRuntime, driving: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val guidance by CarNotificationListener.guidance.collectAsState()
    val foreground by MirrorTouchService.foregroundApp.collectAsState()
    val phoneOrientationRevision by MirrorTouchService.phoneOrientationRevision.collectAsState()
    val navApps = KNOWN_NAVIGATION + listOfNotNull(guidance?.packageName) + runtime.navigationPackages()
    // Driving: only when the app in front is known to be a navigation app. An unknown one (no
    // accessibility service) could be anything, a video included, even while a route is guiding.
    val locked = rememberKeyguardLocked()
    val allowed = !locked && (!driving || (foreground != null && foreground in navApps))
    var mirroring by remember { mutableStateOf(true) }
    var displayProfileError by remember { mutableStateOf<String?>(null) }
    val frameStats = remember { MirrorFrameStats() }

    // Re-apply the Phone Screen display profile whenever the foreground app changes.
    // Some OEM builds still allow an app's requested orientation to rotate the physical
    // display despite the user-rotation lock. Reasserting the car-screen profile on the
    // next foreground-app transition restores the expected orientation after that app exits.
    LaunchedEffect(runtime.screenWidthDp, runtime.screenHeightDp, runtime.densityDpi, foreground, phoneOrientationRevision) {
        val targetWidth = runtime.screenWidthDp * runtime.densityDpi / 160
        val targetHeight = runtime.screenHeightDp * runtime.densityDpi / 160
        // HOME on Samsung can emit several window changes while the launcher is animating.
        // LaunchedEffect is cancelled/restarted by each revision, so this delay acts as a
        // debounce: reassert only after the window transitions have settled.
        // Rotation-only commands avoid repeating the slower size/density overrides.
        if (phoneOrientationRevision > 0) kotlinx.coroutines.delay(500)
        val result = withContext(Dispatchers.IO) {
            if (PhoneScreenDisplayProfile.isActive(context) && phoneOrientationRevision > 0) {
                PhoneScreenDisplayProfile.reassertOrientation(context, targetWidth, targetHeight)
            } else {
                PhoneScreenDisplayProfile.apply(context, targetWidth, targetHeight, runtime.densityDpi)
            }
        }
        displayProfileError = result.exceptionOrNull()?.message
    }

    DisposableEffect(Unit) {
        val back: () -> Boolean = { MirrorTouchService.instance?.back() == true }
        runtime.screenBack = back
        // The next screen installs its own handler before this one fades out: leave that one alone.
        onDispose {
            if (runtime.screenBack === back) runtime.screenBack = null
            PhoneMirror.detach()
            PhoneScreenDisplayProfile.restoreAsync(context)
        }
    }

    Box(modifier.background(Color.Black)) {
        if (allowed) {
            AndroidView(
                factory = { ctx ->
                    var surface: Surface? = null
                    TextureView(ctx).apply {
                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                                frameStats.reset(w, h)
                                surface = Surface(st)
                                mirroring = PhoneMirror.attach(runtime.projection(), surface!!, w, h, runtime.densityDpi)
                            }
                            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                                surface?.let { mirroring = PhoneMirror.attach(runtime.projection(), it, w, h, runtime.densityDpi) }
                            }
                            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                                PhoneMirror.detach()
                                surface?.release(); surface = null
                                return true
                            }
                            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {
                                frameStats.onFrame()
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            // Touches are caught above the mirror and replayed on the phone.
            Box(Modifier.fillMaxSize().pointerInput(context) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val touch = MirrorTouchService.instance
                    val phone = PhoneMirror.phoneScreenSize(context)
                    val transform = MirrorTouchTransform(size.width, size.height, phone.x, phone.y)
                    val first = transform.map(down.position.x, down.position.y, clamp = false)
                    var started = false
                    var finished = false
                    if (touch != null && first != null) {
                        touch.beginTouch(first.first, first.second, down.uptimeMillis)
                        started = true
                    }
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (started) {
                                transform.map(change.position.x, change.position.y, clamp = true)?.let { (x, y) ->
                                    touch?.moveTouch(x, y, change.uptimeMillis)
                                }
                                change.consume()
                            }
                            if (!change.pressed) {
                                if (started) touch?.endTouch()
                                finished = true
                                break
                            }
                        }
                    } finally {
                        if (started && !finished) touch?.endTouch()
                    }
                }
            })
        }
        when {
            locked -> Placeholder(stringResource(R.string.mirror_locked_placeholder),
                loading = false, icon = Icons.Rounded.Lock)
            !allowed -> Placeholder(
                if (MirrorTouchService.instance == null) stringResource(R.string.mirror_driving_no_accessibility)
                else stringResource(R.string.mirror_driving_nav_only),
                loading = false, icon = Icons.Rounded.PauseCircle)
            !mirroring -> Placeholder(stringResource(R.string.mirror_need_car_audio),
                loading = false, icon = Icons.Rounded.PhoneAndroid, modifier = Modifier.background(Color.Black))
            MirrorTouchService.instance == null -> Placeholder(stringResource(R.string.mirror_need_accessibility),
                loading = false, icon = Icons.Rounded.TouchApp, modifier = Modifier.fillMaxSize())
        }
    }
}


/** Lightweight frame-delivery telemetry for the MediaProjection -> VirtualDisplay -> TextureView path.
 * It observes frames reaching this TextureView; it does not claim to measure USB or panel scan-out.
 */
private class MirrorFrameStats {
    private var windowStartNs = 0L
    private var lastFrameNs = 0L
    private var frames = 0
    private var totalIntervalNs = 0L
    private var maxIntervalNs = 0L
    private var stalls = 0
    private var surfaceWidth = 0
    private var surfaceHeight = 0

    fun reset(width: Int, height: Int) {
        surfaceWidth = width
        surfaceHeight = height
        windowStartNs = SystemClock.elapsedRealtimeNanos()
        lastFrameNs = 0L
        frames = 0
        totalIntervalNs = 0L
        maxIntervalNs = 0L
        stalls = 0
        Log.i(TAG, "surface attached ${width}x${height}; measuring incoming frame cadence")
    }

    fun onFrame() {
        val now = SystemClock.elapsedRealtimeNanos()
        if (lastFrameNs != 0L) {
            val interval = now - lastFrameNs
            totalIntervalNs += interval
            if (interval > maxIntervalNs) maxIntervalNs = interval
            if (interval >= STALL_NS) stalls++
        }
        lastFrameNs = now
        frames++
        val elapsed = now - windowStartNs
        if (elapsed >= REPORT_WINDOW_NS) {
            val fps = frames * 1_000_000_000.0 / elapsed.coerceAtLeast(1L)
            val intervals = (frames - 1).coerceAtLeast(1)
            val avgMs = totalIntervalNs / intervals / 1_000_000.0
            val maxMs = maxIntervalNs / 1_000_000.0
            Log.i(TAG, "incoming fps=${"%.1f".format(java.util.Locale.US, fps)}, avgFrameMs=${"%.1f".format(java.util.Locale.US, avgMs)}, maxGapMs=${"%.1f".format(java.util.Locale.US, maxMs)}, gaps>=100ms=$stalls, surface=${surfaceWidth}x${surfaceHeight}")
            windowStartNs = now
            frames = 0
            totalIntervalNs = 0L
            maxIntervalNs = 0L
            stalls = 0
        }
    }

    private companion object {
        const val TAG = "AareMirrorFrames"
        const val REPORT_WINDOW_NS = 5_000_000_000L
        const val STALL_NS = 100_000_000L
    }
}

/** Whether the phone is locked (lock screen up or screen off), kept current from the screen and unlock broadcasts. */
@Composable
private fun rememberKeyguardLocked(): Boolean {
    val context = LocalContext.current
    val keyguard = remember { context.getSystemService(KeyguardManager::class.java) }
    var locked by remember { mutableStateOf(keyguard.isKeyguardLocked) }
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { locked = keyguard.isKeyguardLocked }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        locked = keyguard.isKeyguardLocked
        onDispose { context.unregisterReceiver(receiver) }
    }
    return locked
}

/** Maps the visible phone image in the car view back to physical phone pixels. */
private class MirrorTouchTransform(viewW: Int, viewH: Int, phoneW: Int, phoneH: Int) {
    private val scale = minOf(viewW.toFloat() / phoneW.coerceAtLeast(1), viewH.toFloat() / phoneH.coerceAtLeast(1))
    private val offsetX = (viewW - phoneW * scale) / 2f
    private val offsetY = (viewH - phoneH * scale) / 2f
    private val maxX = (phoneW - 1).coerceAtLeast(0).toFloat()
    private val maxY = (phoneH - 1).coerceAtLeast(0).toFloat()

    /** Returns null for a down in the letterbox; subsequent moves are clamped to the screen edge. */
    fun map(x: Float, y: Float, clamp: Boolean): Pair<Float, Float>? {
        if (scale <= 0f) return null
        val px = (x - offsetX) / scale
        val py = (y - offsetY) / scale
        if (!clamp && (px < 0f || py < 0f || px > maxX || py > maxY)) return null
        return px.coerceIn(0f, maxX) to py.coerceIn(0f, maxY)
    }
}

/** Navigation apps that can't be hosted, recognised even before they post guidance. */
private val KNOWN_NAVIGATION = setOf(
    "com.google.android.apps.maps",
    "com.waze",
    "com.here.app.maps",
    "com.sygic.aura",
    "com.tomtom.gplay.navapp",
)
