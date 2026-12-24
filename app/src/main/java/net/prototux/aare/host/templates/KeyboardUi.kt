package net.prototux.aare.host.templates

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardCapslock
import androidx.compose.material.icons.rounded.KeyboardHide
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SpaceBar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import net.prototux.aare.R
import net.prototux.aare.ui.car.carFocusHighlight
import net.prototux.aare.ui.theme.LocalCarDimens
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Layout of the on-screen keyboard, from InputSignInMethod.KEYBOARD_* or search. */
enum class KeyboardMode { Text, Email, Number, Phone }

/** The edit operations the keyboard produces. */
interface KeyboardSink {
    fun type(text: String)
    fun backspace()
    fun submit()
    fun hide()
}

private sealed interface Key {
    val weight: Float

    data class Char(val c: String, override val weight: Float = 1f) : Key
    data class Fn(val kind: FnKind, override val weight: Float) : Key
    data class Gap(override val weight: Float) : Key
}

private enum class FnKind { Shift, CapsLock, Backspace, Symbols, Letters, NextSymbolsPage, Space, Submit, Hide }

private val LETTERS = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
private val SYMBOLS = listOf("1234567890", "@#&_-+()", "*\"':;!?")
private val EXTENDED_SYMBOL_PAGES = listOf(
    listOf("1234567890", "!@#$%&*()", "-_=+[]{}", ";:'\",./?\\"),
    listOf("฿€£¥§©®™°•", "\u0060~^|<>_ =+", "ฯ฿๏๚๛ฯๆฯ"),
    listOf("ฃฅฤฦฯๆ๚๛", "ะาิีึืุูเแโใไ", "่้๊๋์ํ๎ัำ๐๑๒๓๔๕๖๗๘๙"),
)

/**
 * A car-sized on-screen keyboard. The app is drawn on a virtual display streamed to the car,
 * where the phone's IME cannot appear, so text entry needs its own keyboard.
 */
@Composable
fun CarKeyboard(mode: KeyboardMode, sink: KeyboardSink, submitIcon: ImageVector, modifier: Modifier = Modifier, keyHeight: Dp = 28.dp, extendedSymbols: Boolean = false) {
    var symbols by remember { mutableStateOf(false) }
    var symbolPage by remember { mutableStateOf(0) }
    var language by remember { mutableStateOf("TH") }
    var shift by remember { mutableStateOf(false) }
    var capsLock by remember { mutableStateOf(false) }
    val bg = Color(0xFF121B27)
    val keyBg = Color(0xFF273544)
    val keyText = Color(0xFFF2F6FA)
    val accent = Color(0xFF20E83F)
    val thaiRows = listOf("ๅ/-ภถุึคตจขช", "ๆไำพะัีรนยบล", "ฟหกดเ้่าสวง", "ผปแอิืทมใฝ")
    val thaiShiftRows = listOf("+๑๒๓๔ู฿๕๖๗๘๙", "๐\"ฎฑธํ๊ณฯญฐ,", "ฤฆฏโฌ็๋ษศซ.", "()ฉฮฺ์?ฒฬฦ")
    val symbolPages = listOf(
        listOf("1234567890", "!@#$%&*()", "-_=+[]{}", ";:'\",./?\\"),
        listOf("฿€£¥§©®™°•", "\u0060~^|<>_ =+", "ฯ฿๏๚๛ฯๆฯ"),
        listOf("ฃฅฤฦฯๆ๚๛", "ะาิีึืุูเแโใไ", "่้๊๋์ํ๎ัำ๐๑๒๓๔๕๖๗๘๙")
    )
    @Composable
    fun key(label: String, keyModifier: Modifier, height: Dp = 27.dp, highlighted: Boolean = false, repeat: Boolean = false, action: () -> Unit) {
        KeyCap(keyModifier.height(height), if (highlighted) accent else keyBg, onClick = action, repeatOnHold = repeat) {
            Text(label, color = if (highlighted) Color(0xFF07130A) else keyText,
                fontSize = 16.sp, lineHeight = 20.sp, textAlign = TextAlign.Center,
                maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
        }
    }
    Column(modifier.fillMaxWidth().background(bg).padding(horizontal = 4.dp, vertical = 3.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (mode == KeyboardMode.Number || mode == KeyboardMode.Phone) "แป้นตัวเลข" else if (language == "TH") "แป้นพิมพ์ไทย" else "English keyboard",
                color = accent, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            if (mode != KeyboardMode.Number && mode != KeyboardMode.Phone) {
                key(if (language == "TH") "TH ✓ / EN" else "TH / EN ✓", Modifier.width(88.dp), height = 25.dp) {
                    language = if (language == "TH") "EN" else "TH"; symbols = false; shift = false
                }
                key("ปิด", Modifier.width(46.dp), height = 25.dp) { sink.hide() }
            }
        }
        if (mode == KeyboardMode.Number || mode == KeyboardMode.Phone) {
            val nums = listOf("1 2 3", "4 5 6", "7 8 9", if (mode == KeyboardMode.Phone) "+ 0 #" else ". 0 -")
            nums.forEachIndexed { index, row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    row.split(" ").forEach { label -> key(label, Modifier.weight(1f), height = keyHeight) { sink.type(label) } }
                    if (index == 0) key("⌫", Modifier.weight(1f), height = keyHeight, repeat = true) { sink.backspace() }
                    if (index == 1) key("Enter", Modifier.weight(1f), height = keyHeight, highlighted = true) { sink.submit() }
                    if (index == 2) key("ปิด", Modifier.weight(1f), height = keyHeight) { sink.hide() }
                }
            }
        } else {
            if (symbols) {
                symbolPages[symbolPage.coerceIn(0, symbolPages.lastIndex)].forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        row.forEach { label -> key(label.toString(), Modifier.weight(1f), height = 29.dp) { sink.type(label.toString()) } }
                    }
                }
            } else {
                val rows = if (language == "TH") thaiRows else listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
                val shifted = if (language == "TH") thaiShiftRows else listOf("QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM")
                rows.forEachIndexed { index, row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        row.forEachIndexed { col, char ->
                            val label = if (shift || capsLock) shifted.getOrNull(index)?.getOrNull(col)?.toString() ?: char.toString() else char.toString()
                            key(label, Modifier.weight(1f), height = 29.dp) {
                                sink.type(label)
                                if (shift && !capsLock) shift = false
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                key(if (symbols) "ABC" else "?123", Modifier.weight(1.15f), height = 30.dp) { symbols = !symbols; symbolPage = 0; shift = false }
                if (symbols) {
                    key("หน้า ${symbolPage + 1}/3", Modifier.weight(1.05f), height = 30.dp) { symbolPage = (symbolPage + 1) % symbolPages.size }
                } else {
                    key("⇧", Modifier.weight(0.85f), height = 30.dp, highlighted = shift) { shift = !shift }
                    key("Caps", Modifier.weight(0.95f), height = 30.dp, highlighted = capsLock) { capsLock = !capsLock }
                }
                key("เว้นวรรค", Modifier.weight(3.2f), height = 30.dp) { sink.type(" ") }
                key("⌫", Modifier.weight(1.0f), height = 30.dp, repeat = true) { sink.backspace() }
                key("Enter ↵", Modifier.weight(1.2f), height = 30.dp, highlighted = true) { sink.submit() }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                key("ซ่อนแป้นพิมพ์", Modifier.weight(1.25f), height = 24.dp) { sink.hide() }
            }
        }
    }
}

private fun fnIcon(kind: FnKind, submit: ImageVector): ImageVector = when (kind) {
    FnKind.Shift -> Icons.Rounded.KeyboardCapslock
    FnKind.CapsLock -> Icons.Rounded.KeyboardCapslock
    FnKind.Backspace -> Icons.AutoMirrored.Rounded.Backspace
    FnKind.Space -> Icons.Rounded.SpaceBar
    FnKind.Submit -> submit
    FnKind.Hide -> Icons.Rounded.KeyboardHide
    else -> Icons.AutoMirrored.Rounded.KeyboardReturn
}

@Composable
private fun KeyCap(
    modifier: Modifier,
    bg: Color,
    onClick: () -> Unit,
    repeatOnHold: Boolean = false,
    content: @Composable () -> Unit,
) {
    val repeatScope = rememberCoroutineScope()
    val interaction = if (repeatOnHold) {
        Modifier.pointerInput(onClick, repeatScope) {
            detectTapGestures(
                onPress = {
                    onClick()
                    val repeatJob = repeatScope.launch {
                        delay(450)
                        while (isActive) {
                            onClick()
                            delay(70)
                        }
                    }
                    try {
                        awaitRelease()
                    } finally {
                        repeatJob.cancel()
                    }
                },
            )
        }
    } else {
        Modifier.clickable(onClick = onClick)
    }
    Box(
        modifier.clip(RoundedCornerShape(14.dp)).background(bg)
            .carFocusHighlight(RoundedCornerShape(14.dp)).then(interaction),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/**
 * A read-only text field look: the text (or hint), a blinking caret while the keyboard is open,
 * and a clear button. Tapping it asks for the keyboard via [onFocus].
 */
@Composable
internal fun CarTextField(
    value: String,
    hint: String,
    editing: Boolean,
    onFocus: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = Icons.Rounded.Search,
    password: Boolean = false,
    error: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val d = LocalCarDimens.current
    // animate only while editing: the car display is a video stream, idle frames are free
    val caretAlpha = if (editing) {
        val alpha by rememberInfiniteTransition(label = "caret").animateFloat(
            initialValue = 1f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(tween(530), RepeatMode.Reverse),
            label = "caret",
        )
        alpha
    } else {
        1f
    }
    val border = when {
        error -> scheme.error
        editing -> scheme.primary
        else -> Color.Transparent
    }
    Row(
        modifier.height(d.touchTarget - 4.dp).clip(RoundedCornerShape(percent = 50)).background(border)
            .padding(2.dp).clip(RoundedCornerShape(percent = 50)).background(scheme.surfaceContainerHigh)
            .carFocusHighlight(RoundedCornerShape(percent = 50)).clickable(onClick = onFocus).padding(start = 22.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            Icon(leadingIcon, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(32.dp))
            Spacer(Modifier.width(14.dp))
        }
        val shown = if (password) "•".repeat(value.length) else value
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            if (shown.isEmpty() && !editing) {
                Text(hint, style = MaterialTheme.typography.titleMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else {
                // keep the end (where the caret is) visible for long text
                Text(
                    shown.takeLast(60),
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (editing) Box(Modifier.padding(start = 2.dp).width(3.dp).height(30.dp).alpha(caretAlpha).background(scheme.primary))
                if (shown.isEmpty()) {
                    Text(hint, style = MaterialTheme.typography.titleMedium, color = scheme.onSurfaceVariant.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
        if (value.isNotEmpty()) {
            Box(
                Modifier.size(56.dp).clip(RoundedCornerShape(percent = 50))
                    .carFocusHighlight(CircleShape).clickable(onClick = onClear),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Close, stringResource(R.string.common_clear), tint = scheme.onSurfaceVariant, modifier = Modifier.size(28.dp))
            }
        }
    }
}
