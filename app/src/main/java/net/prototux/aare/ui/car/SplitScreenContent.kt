package net.prototux.aare.ui.car

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.prototux.aare.host.templates.CarKeyboard
import net.prototux.aare.host.templates.KeyboardMode
import net.prototux.aare.host.templates.KeyboardSink
import android.view.KeyEvent
import kotlin.math.roundToInt

private data class SplitOption(val id: String, val label: String, val count: Int)
private val splitOptions = listOf(
    SplitOption("two-left-right", "2 ช่อง · ซ้าย / ขวา", 2),
    SplitOption("two-top-bottom", "2 ช่อง · บน / ล่าง", 2),
    SplitOption("three-left-one", "3 ช่อง · ซ้าย 1 / ขวา 2", 3),
    SplitOption("three-right-one", "3 ช่อง · ขวา 1 / ซ้าย 2", 3),
    SplitOption("three-top-one", "3 ช่อง · บน 1 / ล่าง 2", 3),
    SplitOption("three-bottom-one", "3 ช่อง · บน 2 / ล่าง 1", 3),
    SplitOption("three-left-center-right", "3 ช่อง · ซ้าย / กลาง / ขวา", 3),
    SplitOption("three-top-middle-bottom", "3 ช่อง · บน / กลาง / ล่าง", 3),
)

@Composable
internal fun SplitScreenContent(
    state: CarUiState,
    mutedPackages: Map<String, Boolean>,
    onRenderApp: @Composable (CarAppEntry, Int, Modifier, () -> Unit) -> Unit,
    onExit: () -> Unit,
    onTypeText: (Int, String) -> Unit,
    onKey: (Int, Int) -> Unit,
    onSetMute: (Int, String, Boolean, (Boolean) -> Unit) -> Unit,
    onVoiceInput: (Int, (Boolean) -> Unit) -> Unit,
    onImeTargetSlot: suspend () -> Int,
) {
    when {
        state.splitAppIds.isEmpty() -> LayoutPicker(state)
        state.splitSelectingSlot < state.splitAppIds.size -> AppPicker(state)
        else -> RunningSplit(state, mutedPackages, onRenderApp, onExit, onTypeText, onKey, onSetMute, onVoiceInput, onImeTargetSlot)
    }
}

@Composable
private fun LayoutPicker(state: CarUiState) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(22.dp)) {
        Text("แบ่งจอ", style = MaterialTheme.typography.headlineMedium)
        Text("เลือกรูปแบบการแบ่งพื้นที่แสดงผล", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(210.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(splitOptions, key = { it.id }) { option ->
                Column(
                    Modifier.clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                        .clickable {
                            state.splitLayoutId = option.id
                            state.splitSelectingSlot = 0
                            state.splitExpandedSlot = null
                            state.splitRatios.clear()
                            state.splitRatios.add(if (option.id == "three-left-center-right" || option.id == "three-top-middle-bottom") 1f / 3f else 0.5f)
                            state.splitRatios.add(0.5f)
                            state.splitAppIds.clear()
                            repeat(option.count) { state.splitAppIds.add("") }
                        }.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    LayoutPreview(option.id, Modifier.fillMaxWidth().height(112.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(option.label, style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}

@Composable
private fun LayoutPreview(id: String, modifier: Modifier) {
    val gap = 4.dp
    val colors = listOf(
        MaterialTheme.colorScheme.primary.copy(alpha = .75f),
        MaterialTheme.colorScheme.secondary.copy(alpha = .75f),
        MaterialTheme.colorScheme.tertiary.copy(alpha = .75f),
    )
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFF15191F)).padding(5.dp)) {
        when (id) {
            "two-top-bottom" -> Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                Pane(colors[0], Modifier.weight(1f), "1"); Pane(colors[1], Modifier.weight(1f), "2")
            }
            "three-left-one" -> Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                Pane(colors[0], Modifier.weight(1f), "1")
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(gap)) {
                    Pane(colors[1], Modifier.weight(1f), "2"); Pane(colors[2], Modifier.weight(1f), "3")
                }
            }
            "three-right-one" -> Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(gap)) {
                    Pane(colors[1], Modifier.weight(1f), "2"); Pane(colors[2], Modifier.weight(1f), "3")
                }
                Pane(colors[0], Modifier.weight(1f), "1")
            }
            "three-top-one" -> Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                Pane(colors[0], Modifier.weight(1f), "1")
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Pane(colors[1], Modifier.weight(1f), "2"); Pane(colors[2], Modifier.weight(1f), "3")
                }
            }
            "three-bottom-one" -> Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Pane(colors[0], Modifier.weight(1f), "1"); Pane(colors[1], Modifier.weight(1f), "2")
                }
                Pane(colors[2], Modifier.weight(1f), "3")
            }
            "three-left-center-right" -> Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                Pane(colors[0], Modifier.weight(1f), "1")
                Pane(colors[1], Modifier.weight(1f), "2")
                Pane(colors[2], Modifier.weight(1f), "3")
            }
            "three-top-middle-bottom" -> Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                Pane(colors[0], Modifier.weight(1f), "1")
                Pane(colors[1], Modifier.weight(1f), "2")
                Pane(colors[2], Modifier.weight(1f), "3")
            }
            else -> Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                Pane(colors[0], Modifier.weight(1f), "1"); Pane(colors[1], Modifier.weight(1f), "2")
            }
        }
    }
}

@Composable
private fun Pane(color: Color, modifier: Modifier, number: String) {
    Box(modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)).background(color), contentAlignment = Alignment.Center) {
        Text(number, color = Color.White, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun AppPicker(state: CarUiState) {
    val slot = state.splitSelectingSlot
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(22.dp)) {
        Text("เลือกแอปสำหรับช่องที่ ${slot + 1}", style = MaterialTheme.typography.headlineSmall)
        Text("เลือกทีละช่องจนครบทุกช่อง", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))
        val apps = state.splitApps
        if (apps.isEmpty()) {
            Text("ไม่พบแอปที่เปิดใช้งานจากหน้าแอปของมือถือได้", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(150.dp),
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(apps, key = { it.id }) { app ->
                Column(
                    Modifier.clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
                        .clickable {
                            state.splitAppIds[slot] = app.id
                            state.splitSelectingSlot++
                        }.padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AppIcon(app, 58)
                    Spacer(Modifier.height(8.dp))
                    Text(app.label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
        Row(
            Modifier.clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable { if (slot == 0) state.splitAppIds.clear() else state.splitSelectingSlot-- }
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.ArrowBack, null); Spacer(Modifier.width(6.dp)); Text("ย้อนกลับ")
        }
    }
}

@Composable
private fun RunningSplit(
    state: CarUiState,
    mutedPackages: Map<String, Boolean>,
    onRenderApp: @Composable (CarAppEntry, Int, Modifier, () -> Unit) -> Unit,
    onExit: () -> Unit,
    onTypeText: (Int, String) -> Unit,
    onKey: (Int, Int) -> Unit,
    onSetMute: (Int, String, Boolean, (Boolean) -> Unit) -> Unit,
    onVoiceInput: (Int, (Boolean) -> Unit) -> Unit,
    onImeTargetSlot: suspend () -> Int,
) {
    var activeSlot by remember { mutableIntStateOf(0) }
    var keyboardVisible by remember { mutableStateOf(false) }
    var manualKeyboardVisible by remember { mutableStateOf(false) }
    var ignoreImeUntilHidden by remember { mutableStateOf(false) }
    var nativeImeDismissed by remember { mutableStateOf(false) }
    var listeningSlot by remember { mutableIntStateOf(-1) }
    var muteUnavailable by remember { mutableStateOf(false) }

    // Poll the system IME state from the privileged helper. The target display ID identifies
    // which split pane requested text input, even when Android draws its IME on the phone.
    LaunchedEffect(Unit) {
        while (true) {
            val targetSlot = withContext(Dispatchers.IO) {
                runCatching { onImeTargetSlot() }.getOrDefault(-1)
            }
            if (targetSlot >= 0) {
                activeSlot = targetSlot
                if (!ignoreImeUntilHidden) {
                    keyboardVisible = true
                    // The hosted app has requested Android's system IME. Replace it with
                    // Mereview's keyboard and send Back once so the native IME is dismissed.
                    // Keep our keyboard open independently of the system IME visibility.
                    if (!nativeImeDismissed) {
                        manualKeyboardVisible = true
                        nativeImeDismissed = true
                        onKey(targetSlot, KeyEvent.KEYCODE_BACK)
                    }
                }
            } else {
                nativeImeDismissed = false
                ignoreImeUntilHidden = false
                if (!manualKeyboardVisible) keyboardVisible = false
            }
            delay(350)
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val expanded = state.splitExpandedSlot
        val gap = 2.dp
        @Composable
        fun slot(index: Int, modifier: Modifier) {
            val app = state.app(state.splitAppIds.getOrNull(index))
            var activity by remember(index) { mutableIntStateOf(0) }
            Box(modifier.clip(RoundedCornerShape(2.dp)).background(Color.Black)) {
                if (app != null) {
                    onRenderApp(app, index, Modifier.fillMaxSize()) { activity++; activeSlot = index }
                    SplitSlotControls(
                        index,
                        expanded == index,
                        activity,
                        muted = mutedPackages[app.packageName] == true,
                        listening = listeningSlot == index,
                        hostedControls = app.kind == CarAppKind.GENERIC_APP,
                        onActivity = { activity++; activeSlot = index },
                        onKeyboard = {
                            activeSlot = index
                            manualKeyboardVisible = true
                            ignoreImeUntilHidden = false
                            keyboardVisible = true
                        },
                        onMic = {
                            activeSlot = index
                            onVoiceInput(index) { listening ->
                                listeningSlot = if (listening) index else -1
                            }
                        },
                        onMute = { desired ->
                            activeSlot = index
                            onSetMute(index, app.packageName, desired) { success ->
                                muteUnavailable = !success
                            }
                        },
                    ) {
                        state.splitExpandedSlot = if (expanded == index) null else index
                    }
                }
            }
        }
        if (expanded != null && expanded in state.splitAppIds.indices) {
            slot(expanded, Modifier.fillMaxSize())
        } else when (state.splitLayoutId) {
            "two-top-bottom" -> AdjustableColumn(state, 0, Modifier.fillMaxSize(),
                first = { slot(0, Modifier.fillMaxSize()) },
                second = { slot(1, Modifier.fillMaxSize()) })
            "three-left-one" -> AdjustableRow(state, 0, Modifier.fillMaxSize(),
                first = { slot(0, Modifier.fillMaxSize()) },
                second = {
                    AdjustableColumn(state, 1, Modifier.fillMaxSize(),
                        first = { slot(1, Modifier.fillMaxSize()) },
                        second = { slot(2, Modifier.fillMaxSize()) })
                })
            "three-right-one" -> AdjustableRow(state, 0, Modifier.fillMaxSize(),
                first = {
                    AdjustableColumn(state, 1, Modifier.fillMaxSize(),
                        first = { slot(1, Modifier.fillMaxSize()) },
                        second = { slot(2, Modifier.fillMaxSize()) })
                },
                second = { slot(0, Modifier.fillMaxSize()) })
            "three-top-one" -> AdjustableColumn(state, 0, Modifier.fillMaxSize(),
                first = { slot(0, Modifier.fillMaxSize()) },
                second = {
                    AdjustableRow(state, 1, Modifier.fillMaxSize(),
                        first = { slot(1, Modifier.fillMaxSize()) },
                        second = { slot(2, Modifier.fillMaxSize()) })
                })
            "three-bottom-one" -> AdjustableColumn(state, 0, Modifier.fillMaxSize(),
                first = {
                    AdjustableRow(state, 1, Modifier.fillMaxSize(),
                        first = { slot(0, Modifier.fillMaxSize()) },
                        second = { slot(1, Modifier.fillMaxSize()) })
                },
                second = { slot(2, Modifier.fillMaxSize()) })
            "three-left-center-right" -> AdjustableRow(state, 0, Modifier.fillMaxSize(),
                first = { slot(0, Modifier.fillMaxSize()) },
                second = {
                    AdjustableRow(state, 1, Modifier.fillMaxSize(),
                        first = { slot(1, Modifier.fillMaxSize()) },
                        second = { slot(2, Modifier.fillMaxSize()) })
                })
            "three-top-middle-bottom" -> AdjustableColumn(state, 0, Modifier.fillMaxSize(),
                first = { slot(0, Modifier.fillMaxSize()) },
                second = {
                    AdjustableColumn(state, 1, Modifier.fillMaxSize(),
                        first = { slot(1, Modifier.fillMaxSize()) },
                        second = { slot(2, Modifier.fillMaxSize()) })
                })
            else -> AdjustableRow(state, 0, Modifier.fillMaxSize(),
                first = { slot(0, Modifier.fillMaxSize()) },
                second = { slot(1, Modifier.fillMaxSize()) })
        }
        if (muteUnavailable) {
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = if (keyboardVisible) 220.dp else 18.dp)
                .clip(RoundedCornerShape(12.dp)).background(Color(0xDD202124)).padding(horizontal = 14.dp, vertical = 8.dp)) {
                Text("ระบบไม่สามารถสั่งปิดเสียงแอปนี้ได้บนอุปกรณ์ปัจจุบัน", color = Color.White)
            }
        }
        if (keyboardVisible) {
            val sink = remember(activeSlot) {
                object : KeyboardSink {
                    override fun type(text: String) = onTypeText(activeSlot, text)
                    override fun backspace() = onKey(activeSlot, KeyEvent.KEYCODE_DEL)
                    override fun submit() = onKey(activeSlot, KeyEvent.KEYCODE_ENTER)
                    override fun hide() {
                        manualKeyboardVisible = false
                        ignoreImeUntilHidden = true
                        keyboardVisible = false
                    }
                }
            }
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                CarKeyboard(
                    mode = KeyboardMode.Text,
                    sink = sink,
                    submitIcon = Icons.Rounded.Keyboard,
                    modifier = Modifier.fillMaxWidth(),
                    keyHeight = 30.dp,
                    extendedSymbols = true,
                )
            }
        }
    }
}


@Composable
private fun AdjustableRow(
    state: CarUiState,
    ratioIndex: Int,
    modifier: Modifier,
    first: @Composable () -> Unit,
    second: @Composable () -> Unit,
) {
    BoxWithConstraints(modifier) {
        val ratio = state.splitRatios.getOrElse(ratioIndex) { 0.5f }.coerceIn(0.2f, 0.8f)
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(ratio).fillMaxHeight()) { first() }
            SplitDivider(
                vertical = true,
                extentPx = with(LocalDensity.current) { this@BoxWithConstraints.maxWidth.toPx() },
                ratio = ratio,
                onRatioChange = { state.splitRatios[ratioIndex] = it },
            )
            Box(Modifier.weight(1f - ratio).fillMaxHeight()) { second() }
        }
    }
}

@Composable
private fun AdjustableColumn(
    state: CarUiState,
    ratioIndex: Int,
    modifier: Modifier,
    first: @Composable () -> Unit,
    second: @Composable () -> Unit,
) {
    BoxWithConstraints(modifier) {
        val ratio = state.splitRatios.getOrElse(ratioIndex) { 0.5f }.coerceIn(0.2f, 0.8f)
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(ratio).fillMaxWidth()) { first() }
            SplitDivider(
                vertical = false,
                extentPx = with(LocalDensity.current) { this@BoxWithConstraints.maxHeight.toPx() },
                ratio = ratio,
                onRatioChange = { state.splitRatios[ratioIndex] = it },
            )
            Box(Modifier.weight(1f - ratio).fillMaxWidth()) { second() }
        }
    }
}

@Composable
private fun SplitDivider(
    vertical: Boolean,
    extentPx: Float,
    ratio: Float,
    onRatioChange: (Float) -> Unit,
) {
    val latestRatio by rememberUpdatedState(ratio)
    val latestChange by rememberUpdatedState(onRatioChange)
    val handleModifier = if (vertical) Modifier.width(14.dp).fillMaxHeight()
        else Modifier.height(14.dp).fillMaxWidth()
    Box(
        handleModifier.pointerInput(vertical, extentPx) {
            detectDragGestures { change, amount ->
                change.consume()
                val delta = if (vertical) amount.x else amount.y
                if (extentPx > 0f) {
                    latestChange((latestRatio + delta / extentPx).coerceIn(0.2f, 0.8f))
                }
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            (if (vertical) Modifier.width(4.dp).fillMaxHeight(0.48f)
            else Modifier.height(4.dp).fillMaxWidth(0.48f))
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.outlineVariant),
        )
    }
}

@Composable
private fun SplitSlotControls(
    slot: Int,
    expanded: Boolean,
    activity: Int,
    muted: Boolean,
    listening: Boolean,
    hostedControls: Boolean,
    onActivity: () -> Unit,
    onKeyboard: () -> Unit,
    onMic: () -> Unit,
    onMute: (Boolean) -> Unit,
    onExpand: () -> Unit,
) {
    var visible by remember(slot) { mutableStateOf(true) }
    var dragOffset by remember(slot) { mutableStateOf(Offset.Zero) }
    LaunchedEffect(activity) {
        visible = true
        delay(2_500)
        visible = false
    }
    // Keep the control surface only as large as its buttons. A transparent full-pane
    // Compose Box layered over AndroidView can steal the first touch stream from hosted panes.
    Box(Modifier.wrapContentSize(Alignment.TopStart)) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.offset {
                IntOffset(dragOffset.x.roundToInt(), dragOffset.y.roundToInt())
            },
        ) {
            Row(
                Modifier.clip(RoundedCornerShape(24.dp)).background(Color(0xD9232830))
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.DragIndicator, "ย้ายปุ่ม", tint = Color.White,
                    modifier = Modifier.size(30.dp).pointerInput(slot) {
                        detectDragGestures { change, amount ->
                            change.consume()
                            dragOffset += amount
                            onActivity()
                        }
                    })
                if (hostedControls) {
                    Box(Modifier.size(38.dp).clip(RoundedCornerShape(20.dp)).clickable {
                        onKeyboard()
                        onActivity()
                    }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Keyboard, "แป้นพิมพ์", tint = Color.White)
                    }
                    Box(Modifier.size(38.dp).clip(RoundedCornerShape(20.dp)).clickable {
                        onMic()
                        onActivity()
                    }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Mic, if (listening) "กำลังฟัง" else "พูดเพื่อพิมพ์",
                            tint = if (listening) Color(0xFFFFB74D) else Color.White)
                    }
                    Box(Modifier.size(38.dp).clip(RoundedCornerShape(20.dp)).clickable {
                        onMute(!muted)
                        onActivity()
                    }, contentAlignment = Alignment.Center) {
                        Icon(if (muted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                            if (muted) "เปิดเสียง" else "ปิดเสียง", tint = Color.White)
                    }
                }
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(20.dp)).clickable {
                    onExpand()
                    onActivity()
                }, contentAlignment = Alignment.Center) {
                    Icon(if (expanded) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                        if (expanded) "ยุบกลับ" else "ขยายเต็มจอ", tint = Color.White)
                }
            }
        }
    }
}
