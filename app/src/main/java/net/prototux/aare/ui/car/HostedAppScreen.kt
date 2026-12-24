package net.prototux.aare.ui.car

import android.content.Intent
import android.graphics.SurfaceTexture
import android.view.Display
import android.util.Log
import android.view.MotionEvent
import android.view.TextureView
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import net.prototux.aare.host.HostedAppDisplayController
import kotlin.math.hypot

/** Renders a third-party Activity from the shared privileged VirtualDisplay session. */
@Composable
internal fun HostedAppScreen(
    app: CarAppEntry,
    modifier: Modifier = Modifier,
    sharedController: HostedAppDisplayController? = null,
    previewMode: Boolean = false,
    onPreviewTap: (() -> Unit)? = null,
    onTouchActivity: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ownedController = remember(app.id) { sharedController ?: HostedAppDisplayController(context.applicationContext) }
    val controller = sharedController ?: ownedController
    var displayId by remember(app.id) { mutableIntStateOf(Display.INVALID_DISPLAY) }
    var message by remember(app.id) { mutableStateOf("Starting ${app.label}…") }
    var needsAccess by remember(app.id) { mutableStateOf(false) }

    DisposableEffect(controller, sharedController) {
        onDispose { if (sharedController == null) controller.release() }
    }

    Box(modifier.fillMaxSize().background(Color.Black)) {
        key(app.id) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { viewContext ->
                    TextureView(viewContext).apply {
                        isOpaque = true
                        var previewDown: MotionEvent? = null
                        var previewForwarding = false
                        var previewStartX = 0f
                        var previewStartY = 0f
                        // TextureView can report its final pane size while attach() is still
                        // creating the VirtualDisplay. Keep the newest size and apply it after
                        // the session exists, before exposing its display ID to touch routing.
                        var latestSurfaceWidth = width
                        var latestSurfaceHeight = height
                        // A user may tap as soon as the Split Screen layout appears, while the
                        // privileged display is still being created. Keep that complete event
                        // sequence and replay it once the slot's display ID is ready.
                        val pendingMotionEvents = ArrayList<MotionEvent>()
                        // Input routing becomes valid as soon as the privileged host returns
                        // a display ID. Waiting for TextureView's first updated frame can deadlock
                        // touch on some devices: the frame may itself depend on a successful input
                        // or focus transition. Do not gate input on presentation callbacks.
                        fun replayPendingMotionEvents() {
                            if (displayId == Display.INVALID_DISPLAY) return
                            pendingMotionEvents.forEach(controller::injectMotion)
                            pendingMotionEvents.forEach { it.recycle() }
                            pendingMotionEvents.clear()
                        }
    
                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                                message = "Opening ${app.label}…"
                                scope.launch {
                                    val densityDpi = viewContext.resources.displayMetrics.densityDpi
                                    Log.i("MereviewHostedApp", "attach package=${app.packageName} surface=${width}x${height} latest=${latestSurfaceWidth}x${latestSurfaceHeight} densityDpi=$densityDpi density=${viewContext.resources.displayMetrics.density}")
                                    if (latestSurfaceWidth <= 0) latestSurfaceWidth = width
                                    if (latestSurfaceHeight <= 0) latestSurfaceHeight = height
                                    val attachWidth = latestSurfaceWidth.takeIf { it > 0 } ?: width
                                    val attachHeight = latestSurfaceHeight.takeIf { it > 0 } ?: height
                                    val id = controller.attach(
                                        surface, attachWidth, attachHeight, densityDpi, app.packageName,
                                    )
                                    // Always issue one post-attach resize, even when the dimensions
                                    // are unchanged. Some Android builds do not publish the new
                                    // VirtualDisplay input viewport to the first touch stream until
                                    // resize() runs after the display session has been registered.
                                    // This mirrors the resize that used to happen only after the
                                    // user manually expanded and collapsed the pane.
                                    if (id != Display.INVALID_DISPLAY) {
                                        val finalWidth = latestSurfaceWidth.takeIf { it > 0 } ?: width
                                        val finalHeight = latestSurfaceHeight.takeIf { it > 0 } ?: height
                                        controller.resize(finalWidth, finalHeight, densityDpi)
                                    }
                                    displayId = id
                                    needsAccess = id == Display.INVALID_DISPLAY && controller.lastAttachNeedsAccess
                                    if (id == Display.INVALID_DISPLAY) {
                                        pendingMotionEvents.forEach { it.recycle() }
                                        pendingMotionEvents.clear()
                                    } else {
                                        replayPendingMotionEvents()
                                    }
                                    message = if (id == Display.INVALID_DISPLAY) {
                                        "Cannot open ${app.label}: ${controller.lastAttachFailure ?: "hosted display could not start"}"
                                    } else {
                                        "Waiting for ${app.label} display…"
                                    }
                                }
                            }
    
                            override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                                latestSurfaceWidth = width
                                latestSurfaceHeight = height
                                Log.i("MereviewHostedApp", "resize package=${app.packageName} surface=${width}x${height} densityDpi=${viewContext.resources.displayMetrics.densityDpi}")
                                surface.setDefaultBufferSize(width, height)
                                scope.launch(Dispatchers.IO) {
                                    controller.resize(width, height, viewContext.resources.displayMetrics.densityDpi)
                                }
                            }
    
                            override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                                // Keep the SurfaceTexture alive while Dashboard/fullscreen hands off the view.
                                displayId = Display.INVALID_DISPLAY
                                return false
                            }
    
                            override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
                                if (message.startsWith("Waiting for ")) message = ""
                            }
                        }
    
                        setOnTouchListener { _: View, event: MotionEvent ->
                            onTouchActivity?.invoke()
                            if (displayId == Display.INVALID_DISPLAY) {
                                if (!previewMode) {
                                    if (pendingMotionEvents.size >= 48) pendingMotionEvents.removeAt(0).recycle()
                                    pendingMotionEvents.add(MotionEvent.obtain(event))
                                    replayPendingMotionEvents()
                                }
                                return@setOnTouchListener true
                            }
    
                            if (!previewMode) {
                                // Native MotionEvent is forwarded immediately: down, every move, and all
                                // pointer transitions. This preserves timing and true multi-touch.
                                controller.injectMotion(event)
                                return@setOnTouchListener true
                            }
    
                            // Dashboard preview: a simple tap expands the same session. As soon as the
                            // user drags or adds a second pointer, stream the original event sequence.
                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN -> {
                                    previewDown?.recycle()
                                    previewDown = MotionEvent.obtain(event)
                                    previewForwarding = false
                                    previewStartX = event.x
                                    previewStartY = event.y
                                }
                                MotionEvent.ACTION_MOVE -> {
                                    if (!previewForwarding &&
                                        hypot((event.x - previewStartX).toDouble(), (event.y - previewStartY).toDouble()) >= 8.0
                                    ) {
                                        previewDown?.let(controller::injectMotion)
                                        previewForwarding = true
                                    }
                                    if (previewForwarding) controller.injectMotion(event)
                                }
                                MotionEvent.ACTION_POINTER_DOWN -> {
                                    if (!previewForwarding) {
                                        previewDown?.let(controller::injectMotion)
                                        previewForwarding = true
                                    }
                                    controller.injectMotion(event)
                                }
                                MotionEvent.ACTION_POINTER_UP -> if (previewForwarding) controller.injectMotion(event)
                                MotionEvent.ACTION_UP -> {
                                    if (previewForwarding) controller.injectMotion(event)
                                    else onPreviewTap?.invoke()
                                    previewDown?.recycle()
                                    previewDown = null
                                    previewForwarding = false
                                }
                                MotionEvent.ACTION_CANCEL -> {
                                    if (previewForwarding) controller.injectMotion(event)
                                    previewDown?.recycle()
                                    previewDown = null
                                    previewForwarding = false
                                }
                            }
                            true
                        }
                    }
                },
            )
        }

        if (message.isNotBlank()) {
            androidx.compose.foundation.layout.Column(
                modifier = Modifier.align(Alignment.Center).background(Color(0xCC202124)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = message,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (needsAccess) {
                    Button(onClick = {
                        val intent = Intent(context, net.prototux.aare.ui.MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                            putExtra("mereview_open_access", true)
                        }
                        runCatching { context.startActivity(intent) }
                    }) {
                        Text(stringResource(net.prototux.aare.R.string.mereview_access_open_settings))
                    }
                }
            }
        }
    }
}
