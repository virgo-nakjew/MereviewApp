package net.prototux.aare.ui.car

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import net.prototux.aare.host.templates.CarKeyboard
import net.prototux.aare.host.templates.KeyboardMode
import net.prototux.aare.host.templates.KeyboardSink
import net.prototux.aare.mirror.MirrorTouchService
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.os.Bundle
import android.widget.Toast
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Wraps the projected car UI and provides temporary Home/Back controls while an app is open.
 * Pointer events are observed in the Initial pass and never consumed, so the hosted app still
 * receives its original touch input. The controls are removed from hit testing when hidden.
 *
 * The controls can be repositioned by long-pressing the dedicated grip beside the buttons.
 * Keeping drag input separate from clickable buttons prevents pointer-event competition.
 * Their normalized position is stored in app preferences, so it survives app restarts and adapts
 * to head units with a different display size.
 */
@Composable
internal fun SmartNavigationLayer(
    state: CarUiState,
    actions: CarActions,
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    val context = LocalContext.current
    val preferences = remember(context) {
        context.applicationContext.getSharedPreferences("smart_navigation", android.content.Context.MODE_PRIVATE)
    }
    val density = LocalDensity.current
    val marginPx = with(density) { 14.dp.roundToPx() }

    var touchSerial by remember { mutableIntStateOf(0) }
    var controlsVisible by remember { mutableStateOf(false) }
    var keyboardVisible by remember { mutableStateOf(false) }
    val hostedKeyboardSink = remember { object : KeyboardSink {
        override fun type(text: String) = MirrorTouchService.typeHostedText(text)
        override fun backspace() = MirrorTouchService.backspaceHostedText()
        override fun submit() = MirrorTouchService.submitHostedText()
        override fun hide() { keyboardVisible = false }
    } }

    val speechRecognizer = remember(context) {
        if (SpeechRecognizer.isRecognitionAvailable(context)) SpeechRecognizer.createSpeechRecognizer(context) else null
    }
    DisposableEffect(speechRecognizer) {
        onDispose { runCatching { speechRecognizer?.destroy() } }
    }
    val startVoiceTyping: () -> Unit = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(context, "กรุณาอนุญาตสิทธิ์ไมโครโฟนให้ Mereview", Toast.LENGTH_LONG).show()
        } else if (speechRecognizer == null) {
            Toast.makeText(context, "อุปกรณ์ไม่รองรับการพิมพ์ด้วยเสียง", Toast.LENGTH_SHORT).show()
        } else {
            speechRecognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) { Toast.makeText(context, "ไม่สามารถรับเสียงได้ ($error)", Toast.LENGTH_SHORT).show() }
                override fun onResults(results: Bundle?) {
                    results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        ?.takeIf { it.isNotBlank() }?.let { spoken -> MirrorTouchService.typeHostedText(spoken) }
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "th-TH")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "th-TH")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            }
            runCatching { speechRecognizer.startListening(intent) }
                .onFailure { Toast.makeText(context, "เริ่มฟังเสียงไม่สำเร็จ", Toast.LENGTH_SHORT).show() }
        }
    }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var controlsSize by remember { mutableStateOf(IntSize.Zero) }
    var positionX by remember {
        mutableStateOf(preferences.getFloat("position_x", 1f).coerceIn(0f, 1f))
    }
    var positionY by remember {
        mutableStateOf(preferences.getFloat("position_y", 0f).coerceIn(0f, 1f))
    }
    val onTouch = rememberUpdatedState { touchSerial++ }
    val currentPositionX = rememberUpdatedState(positionX)
    val currentPositionY = rememberUpdatedState(positionY)

    val hostedGenericApp = (state.screen as? CarScreen.App)?.let { state.app(it.appId)?.kind == CarAppKind.GENERIC_APP } == true
    val phoneImeVisible by MirrorTouchService.phoneImeVisible.collectAsState()
    LaunchedEffect(hostedGenericApp, phoneImeVisible) {
        // Mirror the phone IME's visibility only while a generic hosted app is on the car.
        keyboardVisible = hostedGenericApp && phoneImeVisible
    }
    LaunchedEffect(state.screen, hostedGenericApp) { if (!hostedGenericApp) keyboardVisible = false }
    LaunchedEffect(state.screen, touchSerial) {
        if (state.screen is CarScreen.App && touchSerial > 0) {
            controlsVisible = true
            delay(3_000)
            controlsVisible = false
        } else {
            controlsVisible = false
        }
    }

    Box(
        modifier.fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.any { it.pressed }) onTouch.value()
                    }
                }
            },
    ) {
        content(Modifier.fillMaxSize())
        AnimatedVisibility(
            visible = state.screen is CarScreen.App && controlsVisible,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(220)),
            modifier = Modifier.align(Alignment.TopStart),
        ) {
            val maxX = (containerSize.width - controlsSize.width - marginPx * 2).coerceAtLeast(0)
            val maxY = (containerSize.height - controlsSize.height - marginPx * 2).coerceAtLeast(0)
            Column(
                modifier = Modifier.onSizeChanged { controlsSize = it }.offset {
                    IntOffset(marginPx + (maxX * positionX).roundToInt(), marginPx + (maxY * positionY).roundToInt())
                },
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    FloatingNavigationButton("Back", onClick = actions::back) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    FloatingNavigationButton("Home", onClick = actions::goHome) {
                        Icon(Icons.Rounded.Home, contentDescription = "Home", tint = Color.White)
                    }
                }
                if (hostedGenericApp) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        FloatingNavigationButton("Keyboard", onClick = { keyboardVisible = !keyboardVisible }) {
                            Icon(Icons.Rounded.Keyboard, contentDescription = "Keyboard", tint = Color.White)
                        }
                        FloatingNavigationButton("Voice typing", onClick = startVoiceTyping) {
                            Icon(Icons.Rounded.Mic, contentDescription = "Voice typing", tint = Color.White)
                        }
                    }
                }
                Box(
                    modifier = Modifier.size(width = 34.dp, height = 38.dp).clip(CircleShape).background(Color(0xE620242A))
                        .pointerInput(containerSize, controlsSize, marginPx) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { onTouch.value() },
                                onDragEnd = { preferences.edit().putFloat("position_x", currentPositionX.value).putFloat("position_y", currentPositionY.value).apply() },
                                onDragCancel = { preferences.edit().putFloat("position_x", currentPositionX.value).putFloat("position_y", currentPositionY.value).apply() },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val rangeX = (containerSize.width - controlsSize.width - marginPx * 2).coerceAtLeast(1)
                                    val rangeY = (containerSize.height - controlsSize.height - marginPx * 2).coerceAtLeast(1)
                                    positionX = (currentPositionX.value + dragAmount.x / rangeX).coerceIn(0f, 1f)
                                    positionY = (currentPositionY.value + dragAmount.y / rangeY).coerceIn(0f, 1f)
                                    onTouch.value()
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) { androidx.compose.material3.Text("⋮", color = Color.White, fontSize = 24.sp) }
            }
        }
        AnimatedVisibility(
            visible = hostedGenericApp && keyboardVisible,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(160)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            CarKeyboard(KeyboardMode.Text, hostedKeyboardSink, Icons.AutoMirrored.Rounded.KeyboardReturn,
                modifier = Modifier.fillMaxWidth(), keyHeight = 42.dp, extendedSymbols = true)
        }
    }
}

@Composable
private fun FloatingNavigationButton(
    description: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    Box(
        Modifier.size(50.dp)
            .clip(CircleShape)
            .background(Color(0xE620242A))
            .clickable(onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        icon()
    }
}
