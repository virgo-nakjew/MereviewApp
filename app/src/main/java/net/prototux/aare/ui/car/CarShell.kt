package net.prototux.aare.ui.car

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import net.prototux.aare.R
import net.prototux.aare.Settings
import net.prototux.aare.host.templates.CarKeyboard
import net.prototux.aare.host.templates.CarTextField
import net.prototux.aare.host.templates.KeyboardMode
import net.prototux.aare.host.templates.KeyboardSink
import net.prototux.aare.notify.PhoneGuidance
import net.prototux.aare.ui.theme.CarTheme
import net.prototux.aare.ui.theme.LocalCarDimens
import net.prototux.aare.ui.theme.LocalCarBarColor

/**
 * Root of the car screen: a rail on the driver's side and the content area.
 *
 * [appContent] renders an app full screen (templates or the media browser); [navMap] renders a
 * navigation app's map surface, both on the dashboard card and behind its templates.
 */
@Composable
fun CarShell(
    state: CarUiState,
    actions: CarActions,
    appContent: @Composable (CarAppEntry, Modifier) -> Unit,
    navMap: @Composable (CarAppEntry, Modifier) -> Unit,
    phoneMapPreview: @Composable (Modifier) -> Unit = {},
    /** Drawn over everything but notices: the voice assistant's bar. */
    overlay: @Composable (Modifier) -> Unit = {},
    /** Insets the UI into the head unit's visible area (the codec frame minus its margins). */
    modifier: Modifier = Modifier,
) {
    if (state.shellLayout == Settings.LAYOUT_STRADA) {
        StradaShell(state, actions, appContent, navMap, phoneMapPreview, overlay, modifier)
        return
    }
    if (state.shellLayout == Settings.LAYOUT_COCKPIT) {
        CockpitShell(state, actions, appContent, navMap, phoneMapPreview, overlay, modifier)
        return
    }
    if (state.carPlayStyle) {
        CarPlayShell(state, actions, appContent, navMap, phoneMapPreview, overlay, modifier)
        return
    }
    if (state.duskStyle) {
        DuskCarShell(state, actions, appContent, navMap, phoneMapPreview, overlay, modifier)
        return
    }
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        SmartNavigationLayer(state, actions, Modifier.fillMaxSize().then(modifier)) { rootModifier ->
            BoxWithConstraints(rootModifier) {
                val portrait = maxHeight > maxWidth
                // The visible area, not LocalConfiguration: that is the whole codec frame, margins included.
                val area = DpSize(maxWidth, maxHeight)
                // Keep the rail/dock on the launcher and dashboard, but give an open app the whole display.
                val showRail = state.screen !is CarScreen.App
                if (portrait || state.railBottom) {
                    Column(Modifier.fillMaxSize()) {
                        ContentArea(state, actions, appContent, navMap, phoneMapPreview, Modifier.weight(1f))
                        if (showRail) Rail(state, actions, horizontal = true, area)
                    }
                } else {
                    Row(Modifier.fillMaxSize()) {
                        if (showRail && !state.railOnRight) Rail(state, actions, horizontal = false, area)
                        ContentArea(state, actions, appContent, navMap, phoneMapPreview, Modifier.weight(1f))
                        if (showRail && state.railOnRight) Rail(state, actions, horizontal = false, area)
                    }
                }
                overlay(Modifier.align(Alignment.BottomCenter))
                NoticeOverlay(state, actions, Modifier.align(Alignment.TopCenter))
                CallOverlay(state, actions, Modifier.align(Alignment.TopCenter))
            }
        }
    }
}

@Composable
private fun DuskHome(
    state: CarUiState,
    actions: CarActions,
    navMap: @Composable (CarAppEntry, Modifier) -> Unit,
    phoneMapPreview: @Composable (Modifier) -> Unit,
    modifier: Modifier,
) {
    var page by remember { mutableIntStateOf(0) }
    Box(
        modifier.fillMaxSize().pointerInput(Unit) {
            var drag = 0f
            detectHorizontalDragGestures(
                onHorizontalDrag = { change, amount -> change.consume(); drag += amount },
                onDragEnd = {
                    if (drag < -64f) page = (page + 1).coerceAtMost(3)
                    else if (drag > 64f) page = (page - 1).coerceAtLeast(0)
                    drag = 0f
                },
                onDragCancel = { drag = 0f },
            )
        },
    ) {
        when (page) {
            0 -> DashboardOverview(state, actions, navMap, phoneMapPreview, Modifier.fillMaxSize().padding(bottom = 20.dp))
            1 -> CarDataScreen(Modifier.fillMaxSize().padding(bottom = 20.dp))
            2 -> DashboardInfoPage(2, Modifier.fillMaxSize().padding(bottom = 20.dp))
            else -> DashboardInfoPage(3, Modifier.fillMaxSize().padding(bottom = 20.dp))
        }
        Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(4) { index ->
                Box(
                    Modifier.size(if (page == index) 9.dp else 6.dp)
                        .clip(CircleShape)
                        .background(if (page == index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                        .clickable { page = index },
                )
            }
        }
    }
}

@Composable
private fun DuskHomeOverview(
    state: CarUiState,
    actions: CarActions,
    navMap: @Composable (CarAppEntry, Modifier) -> Unit,
    phoneMapPreview: @Composable (Modifier) -> Unit,
    modifier: Modifier,
) {
    var mapMusic by remember(state.homeMapMusicDefault) { mutableStateOf(state.homeMapMusicDefault) }
    val mediaWeight = 0.6f + state.musicWidgetSize.coerceIn(0f, 1f) * 1.2f
    val navWeight = 3.3f - mediaWeight
    Column(modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (mapMusic) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                DuskHomeChoices(mapMusic) { mapMusic = it }
            }
        } else {
            Row(
                Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("MEREVIEW", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text("หน้าแรก", style = MaterialTheme.typography.titleLarge)
                }
                Spacer(Modifier.weight(1f))
                DuskHomeChoices(mapMusic) { mapMusic = it }
            }
        }
        Row(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            NavCard(state, actions, navMap, phoneMapPreview, Modifier.weight(navWeight).fillMaxHeight())
            MediaCard(state, actions, compact = false, modifier = Modifier.weight(mediaWeight).fillMaxHeight())
        }
    }
}

@Composable
private fun DuskHomeChoices(mapMusic: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp))
            .padding(4.dp),
    ) {
        DuskHomeChoice("ภาพรวม", !mapMusic, Modifier) { onChange(false) }
        DuskHomeChoice("แผนที่ + เพลง", mapMusic, Modifier) { onChange(true) }
    }
}

@Composable
private fun DuskHomeChoice(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier.clip(shape)
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Dusk-style shell: the normal Mereview rail floats above the dashboard and can collapse to a
 * narrow edge handle. Open apps remain full-screen, and portrait/bottom-rail screens keep the
 * familiar non-collapsible arrangement.
 */
@Composable
private fun DuskCarShell(
    state: CarUiState,
    actions: CarActions,
    appContent: @Composable (CarAppEntry, Modifier) -> Unit,
    navMap: @Composable (CarAppEntry, Modifier) -> Unit,
    phoneMapPreview: @Composable (Modifier) -> Unit,
    overlay: @Composable (Modifier) -> Unit,
    modifier: Modifier,
) {
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        SmartNavigationLayer(state, actions, Modifier.fillMaxSize().then(modifier)) { rootModifier ->
            BoxWithConstraints(rootModifier) {
                val portrait = maxHeight > maxWidth
                val area = DpSize(maxWidth, maxHeight)
                val showRail = state.screen !is CarScreen.App
                val sideLayout = !portrait && !state.railBottom
                var railExpanded by remember(state.screen, state.railAutoHide) { mutableStateOf(!state.railAutoHide) }
                LaunchedEffect(showRail, sideLayout, railExpanded) {
                    state.railCollapsed = showRail && sideLayout && !railExpanded
                }

                if (sideLayout) {
                    Box(Modifier.fillMaxSize()) {
                        if (state.screen == CarScreen.Dashboard) {
                            DuskHome(state, actions, navMap, phoneMapPreview, Modifier.fillMaxSize())
                        } else {
                            ContentArea(state, actions, appContent, navMap, phoneMapPreview, Modifier.fillMaxSize())
                        }
                        if (showRail) {
                            if (railExpanded) {
                                Box(Modifier.align(if (state.railOnRight) Alignment.CenterEnd else Alignment.CenterStart)) {
                                    Rail(state, actions, horizontal = false, area)
                                    Box(
                                        Modifier.align(if (state.railOnRight) Alignment.TopStart else Alignment.TopEnd)
                                            .padding(8.dp).size(34.dp).clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f))
                                            .clickable { railExpanded = false },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(if (state.railOnRight) "›" else "‹", style = MaterialTheme.typography.titleLarge)
                                    }
                                }
                            } else {
                                Box(
                                    Modifier.align(if (state.railOnRight) Alignment.CenterEnd else Alignment.CenterStart)
                                        .padding(vertical = 48.dp).width(30.dp).fillMaxHeight()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f))
                                        .clickable { railExpanded = true },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(if (state.railOnRight) "‹" else "›", style = MaterialTheme.typography.titleLarge)
                                }
                            }
                        }
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        ContentArea(state, actions, appContent, navMap, phoneMapPreview, Modifier.weight(1f))
                        if (showRail) Rail(state, actions, horizontal = true, area)
                    }
                }

                overlay(Modifier.align(Alignment.BottomCenter))
                NoticeOverlay(state, actions, Modifier.align(Alignment.TopCenter))
                CallOverlay(state, actions, Modifier.align(Alignment.TopCenter))
            }
        }
    }
}

@Composable
private fun ContentArea(
    state: CarUiState,
    actions: CarActions,
    appContent: @Composable (CarAppEntry, Modifier) -> Unit,
    navMap: @Composable (CarAppEntry, Modifier) -> Unit,
    phoneMapPreview: @Composable (Modifier) -> Unit,
    modifier: Modifier,
) {
    val gutter = LocalCarDimens.current.gutter
    // Give rotary / D-pad head units a starting point: focus lands on the first focusable of each
    // screen when it opens, so the highlight is visible without a touch. Harmless on touch units.
    // Asked again on an input mode change: in touch mode the request fails, so the first knob
    // detent (which leaves touch mode) asks again. Not when the content still holds focus (a tap
    // between two knob turns), or focus would jump back to the first item.
    val focusEntry = remember { FocusRequester() }
    var contentFocused by remember { mutableStateOf(false) }
    val inputMode = LocalInputModeManager.current.inputMode
    LaunchedEffect(state.screen) { runCatching { focusEntry.requestFocus() } }
    LaunchedEffect(inputMode) { if (!contentFocused) runCatching { focusEntry.requestFocus() } }
    AnimatedContent(
        targetState = state.screen,
        transitionSpec = {
            // Leaving a hosted app must remove its AndroidView/Surface immediately. A fading
            // outgoing SurfaceView can remain in a separate surface layer and cover the launcher.
            if (initialState is CarScreen.App && targetState !is CarScreen.App) {
                androidx.compose.animation.EnterTransition.None togetherWith
                    androidx.compose.animation.ExitTransition.None
            } else {
                fadeIn(tween(160)) togetherWith fadeOut(tween(120))
            }
        },
        modifier = modifier.fillMaxHeight().onFocusChanged { contentFocused = it.hasFocus }
            .focusRequester(focusEntry).focusGroup(),
        label = "screen",
    ) { screen ->
        when (screen) {
            CarScreen.Dashboard -> Box(Modifier.fillMaxSize()) {
                Wallpaper(state, Modifier.fillMaxSize())
                Dashboard(state, actions, navMap, phoneMapPreview, Modifier.fillMaxSize().padding(gutter))
            }
            CarScreen.Launcher -> Launcher(state, actions, Modifier.fillMaxSize())
            is CarScreen.App -> {
                val app = state.app(screen.appId)
                when {
                    app != null && app.kind == CarAppKind.CAR_DATA -> VehicleDataScreen(Modifier.fillMaxSize())
                    app != null -> appContent(app, Modifier.fillMaxSize())
                    else -> Dashboard(state, actions, navMap, phoneMapPreview, Modifier.fillMaxSize().padding(gutter))
                }
            }
        }
    }
}

// ---------------------------------------------------------------- rail

/**
 * The rail, laid out like Android Auto's taskbar: the voice button at the driver's end with the
 * menu button (the app grid on the home screen, home anywhere else) next to it, the apps in the
 * middle (navigation, media, phone, settings), the clock and the phone's status at the far end.
 */
@Composable
private fun Rail(state: CarUiState, actions: CarActions, horizontal: Boolean, area: DpSize) {
    // The "dark bar" setting: night colors for the rail even when the rest is in day colors.
    if (state.darkBar && !state.night) {
        CarTheme(night = true, scale = LocalCarDimens.current.scale) { RailContent(state, actions, horizontal, area) }
    } else {
        RailContent(state, actions, horizontal, area)
    }
}

/** What a side rail has room for besides the clock, bell, menu and mic, from [sideRailFit]. */
internal data class SideRailFit(val recentSlots: Int, val status: Boolean, val settings: Boolean)

/**
 * Fits the side rail to its [height] inside the padding. Everything takes about 614 dp (clock and
 * bell 72, phone status and weather 54, the four apps 328, menu and mic 160), so on shorter screens
 * the phone status and weather go first, then Settings (the launcher has it); below that the apps
 * scroll. Dropping items rather than shrinking them keeps every button a full touch target.
 */
internal fun sideRailFit(height: Dp) = SideRailFit(
    // A recent app only on tall screens: what an 800 dp screen leaves inside the padding.
    recentSlots = if (height >= 768.dp) 1 else 0,
    status = height >= 614.dp,
    settings = height >= 560.dp,
)

@Composable
private fun RailContent(state: CarUiState, actions: CarActions, horizontal: Boolean, area: DpSize) {
    val d = LocalCarDimens.current
    val nav = state.app(state.activeNavAppId)
    val media = state.app(state.activeMediaAppId)
    val phone = state.apps.firstOrNull { it.kind == CarAppKind.PHONE }
    val settings = state.apps.firstOrNull { it.kind == CarAppKind.SETTINGS }
    val customRail = state.railAppIds != null
    val selectedApps = state.railAppIds.orEmpty().mapNotNull(state::app)
    val spacing = if (state.compactRail) 6.dp else state.railSpacingDp.dp
    fun on(app: CarAppEntry?) = app != null && state.screen == CarScreen.App(app.id)
    // The default remains automatic. A configured rail uses only the user's selected apps, in order.
    val fixed = setOfNotNull(nav?.id, media?.id, phone?.id, settings?.id)
    val recent = state.recentAppIds.filter { it !in fixed }.mapNotNull(state::app)
    val tightBar = horizontal && area.height > area.width && area.width < 800.dp
    val tighterBar = tightBar && area.width < 640.dp
    val apps: @Composable (Int, Boolean) -> Unit = { recentSlots, withSettings ->
        if (customRail) {
            selectedApps.forEach { app ->
                RailApp(app, Icons.Rounded.Apps, on(app), compact = state.compactRail) { actions.openApp(app) }
            }
        } else {
            RailApp(nav, Icons.Rounded.Map, on(nav), compact = state.compactRail) { nav?.let(actions::openApp) ?: actions.openLauncher() }
            RailApp(media, Icons.Rounded.MusicNote, on(media), compact = state.compactRail) { media?.let(actions::openApp) ?: actions.openLauncher() }
            recent.take(recentSlots).forEach { app ->
                RailApp(app, Icons.Rounded.Apps, on(app), compact = state.compactRail) { actions.openApp(app) }
            }
            phone?.let { RailApp(it, Icons.Rounded.Call, on(it), compact = state.compactRail) { actions.openApp(it) } }
            settings?.takeIf { withSettings }?.let {
                RailApp(it, Icons.Rounded.Settings, on(it), compact = state.compactRail) { actions.openApp(it) }
            }
        }
    }
    val menu: @Composable () -> Unit = {
        if (state.screen == CarScreen.Dashboard) {
            RailButton(Icons.Rounded.Apps, stringResource(R.string.dash_menu_apps), selected = false, compact = state.compactRail) { actions.openLauncher() }
        } else {
            RailButton(Icons.Rounded.Home, stringResource(R.string.dash_menu_home), selected = false, compact = state.compactRail) { actions.goHome() }
        }
    }
    val mic: @Composable () -> Unit = { MicButton(state.listening, compact = state.compactRail) { actions.assistant() } }
    val bell = { state.apps.firstOrNull { it.kind == CarAppKind.NOTIFICATIONS }?.let(actions::openApp) }
    val container = MaterialTheme.colorScheme.surfaceContainerLowest
    val customBarColor = LocalCarBarColor.current
    val horizontalRailBrush = customBarColor?.let { Brush.horizontalGradient(listOf(it, it)) }
        ?: Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.surfaceContainerLowest, container, MaterialTheme.colorScheme.surfaceContainerLow))
    val verticalRailBrush = customBarColor?.let { Brush.verticalGradient(listOf(it, it)) }
        ?: Brush.verticalGradient(listOf(MaterialTheme.colorScheme.surfaceContainerLowest, container, MaterialTheme.colorScheme.surfaceContainerLow))
    if (horizontal) {
        Row(
            Modifier.fillMaxWidth().height(d.railWidth).background(horizontalRailBrush).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BrandMark(state.compactRail)
            Spacer(Modifier.width(if (state.compactRail) 8.dp else 14.dp))
            val driverEnd: @Composable () -> Unit = {
                Row(horizontalArrangement = Arrangement.spacedBy(spacing), verticalAlignment = Alignment.CenterVertically) {
                    if (state.driverOnRight) { mic(); menu() } else { menu(); mic() }
                }
            }
            val status: @Composable () -> Unit = {
                Row(horizontalArrangement = Arrangement.spacedBy(spacing), verticalAlignment = Alignment.CenterVertically) {
                    if (state.railShowClock) Clock()
                    if (state.railShowWeather) WeatherChip(state.weather)
                    if (state.railShowPhoneStatus) PhoneStatusIcons()
                    if (state.railShowNotifications) NotificationBell(state) { bell() }
                }
            }
            if (state.driverOnRight) status() else driverEnd()
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(spacing), verticalAlignment = Alignment.CenterVertically) {
                    apps(if (tightBar) 0 else 2, !tighterBar)
                }
            }
            if (state.driverOnRight) driverEnd() else status()
        }
    } else {
        val fit = sideRailFit(area.height - 32.dp)
        Column(
            Modifier.fillMaxHeight().width(d.railWidth).background(verticalRailBrush).padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BrandMark(state.compactRail)
            Spacer(Modifier.height(if (state.compactRail) 6.dp else 12.dp))
            if (state.screen != CarScreen.Dashboard) {
                RailButton(Icons.Rounded.Restore, "คืนค่าหน้าจอมือถือ", selected = false, compact = state.compactRail) { actions.restorePhoneDisplay() }
                if (state.railShowNotifications) NotificationBell(state) { bell() }
            }
            // A long custom list scrolls inside the rail; the menu and mic remain fixed and reachable.
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.fillMaxHeight().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(spacing),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) { apps(fit.recentSlots, fit.settings) }
            }
            mic()
            Spacer(Modifier.height(spacing))
            menu()
        }
    }
}

@Composable
private fun BrandMark(compact: Boolean = false) {
    val scale = LocalCarDimens.current.scale
    val size = if (compact) 40.dp else 50.dp
    Image(
        painter = painterResource(R.drawable.mereview_logo),
        contentDescription = "Mereview",
        modifier = Modifier.size(size * scale).clip(RoundedCornerShape(18.dp * scale)),
        contentScale = ContentScale.Fit,
    )
}

@Composable
internal fun Clock() {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000 - now % 1_000 + 5)
        }
    }
    // Hours and minutes only: "AM/PM" doesn't fit the rail, and the car shows the period anyway.
    val text = android.text.format.DateFormat.format(
        if (android.text.format.DateFormat.is24HourFormat(androidx.compose.ui.platform.LocalContext.current)) "H:mm" else "h:mm", now,
    ).toString()
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
}

@Composable
private fun RailButton(icon: ImageVector, label: String, selected: Boolean, compact: Boolean = false, onClick: () -> Unit) {
    val d = LocalCarDimens.current
    val target = if (compact) (d.touchTarget * 0.82f).coerceAtLeast(48.dp) else d.touchTarget
    val iconSize = if (compact) d.iconSize * 0.85f else d.iconSize
    val shape = RoundedCornerShape(24.dp)
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val fg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        Modifier.size(target).clip(shape).background(bg)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f) else Color.Transparent, shape)
            .carFocusHighlight(shape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(iconSize))
    }
}

@Composable
private fun RailApp(app: CarAppEntry?, fallback: ImageVector, selected: Boolean, compact: Boolean = false, onClick: () -> Unit) {
    val d = LocalCarDimens.current
    if (app?.icon == null) {
        RailButton(fallback, app?.label ?: "", selected, compact = compact, onClick = onClick)
        return
    }
    val target = if (compact) (d.touchTarget * 0.82f).coerceAtLeast(48.dp) else d.touchTarget
    val imageSize = if (compact) 38.dp else 48.dp
    val shape = RoundedCornerShape(24.dp)
    val ring = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    Box(
        Modifier.size(target).clip(shape).background(ring)
            .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else Color.Transparent, shape)
            .carFocusHighlight(shape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(app.icon.asImageBitmap(), app.label, Modifier.size(imageSize).clip(CircleShape))
    }
}

@Composable
private fun MicButton(listening: Boolean, compact: Boolean = false, onClick: () -> Unit) {
    val d = LocalCarDimens.current
    val target = if (compact) (d.touchTarget * 0.82f).coerceAtLeast(48.dp) else d.touchTarget
    val iconSize = if (compact) d.iconSize * 0.85f else d.iconSize
    val bg = if (listening) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh
    val fg = if (listening) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
    Box(
        Modifier.size(target).clip(CircleShape).background(bg).carFocusHighlight(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Mic, contentDescription = stringResource(R.string.assistant_mic_label), tint = fg, modifier = Modifier.size(iconSize))
    }
}

// ---------------------------------------------------------------- dashboard

@Composable
internal fun Dashboard(
    state: CarUiState,
    actions: CarActions,
    navMap: @Composable (CarAppEntry, Modifier) -> Unit,
    phoneMapPreview: @Composable (Modifier) -> Unit,
    modifier: Modifier,
) {
    var page by remember { mutableIntStateOf(0) }
    Box(
        modifier.fillMaxSize().pointerInput(Unit) {
            var drag = 0f
            detectHorizontalDragGestures(
                onHorizontalDrag = { change, amount -> change.consume(); drag += amount },
                onDragEnd = {
                    if (drag < -64f) page = (page + 1).coerceAtMost(3)
                    else if (drag > 64f) page = (page - 1).coerceAtLeast(0)
                    drag = 0f
                },
                onDragCancel = { drag = 0f },
            )
        },
    ) {
        when (page) {
            0 -> DashboardOverview(state, actions, navMap, phoneMapPreview, Modifier.fillMaxSize().padding(bottom = 20.dp))
            1 -> CarDataScreen(Modifier.fillMaxSize().padding(bottom = 20.dp))
            2 -> DashboardInfoPage(2, Modifier.fillMaxSize().padding(bottom = 20.dp))
            else -> DashboardInfoPage(3, Modifier.fillMaxSize().padding(bottom = 20.dp))
        }
        Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(4) { index ->
                Box(
                    Modifier.size(if (page == index) 9.dp else 6.dp)
                        .clip(CircleShape)
                        .background(if (page == index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                        .clickable { page = index },
                )
            }
        }
    }
}

@Composable
private fun DashboardOverview(
    state: CarUiState,
    actions: CarActions,
    navMap: @Composable (CarAppEntry, Modifier) -> Unit,
    phoneMapPreview: @Composable (Modifier) -> Unit,
    modifier: Modifier,
) {
    val gutter = LocalCarDimens.current.gutter
    Column(modifier.fillMaxSize()) {
        DashboardBrandHeader(state, actions)
        BoxWithConstraints(
            Modifier.weight(1f).fillMaxWidth().padding(start = gutter, end = gutter, bottom = gutter),
        ) {
            val events = state.calendarEvents.take(state.dashboardAgendaCount)
            val latest = state.history.firstOrNull()
            val calendarFirst = state.dashboardExtraOrder != "notifications"
            val showCalendar = events.isNotEmpty()
            val showNotifications = latest != null
            val extra: @Composable (Modifier) -> Unit = { extraModifier ->
                when {
                    calendarFirst && showCalendar -> Card(extraModifier) {
                        CalendarCard(events, state.dashboardAgendaShowLocation, actions::navigateTo, Modifier.fillMaxSize())
                    }
                    !calendarFirst && showNotifications -> Card(extraModifier, onClick = {
                        state.apps.firstOrNull { it.kind == CarAppKind.NOTIFICATIONS }?.let(actions::openApp)
                    }) { LatestNotification(latest!!, state.drivingRestricted) }
                    showCalendar -> Card(extraModifier) {
                        CalendarCard(events, state.dashboardAgendaShowLocation, actions::navigateTo, Modifier.fillMaxSize())
                    }
                    showNotifications -> Card(extraModifier, onClick = {
                        state.apps.firstOrNull { it.kind == CarAppKind.NOTIFICATIONS }?.let(actions::openApp)
                    }) { LatestNotification(latest!!, state.drivingRestricted) }
                    else -> DriveStatusCard(state, actions, extraModifier)
                }
            }
            if (maxHeight > maxWidth && maxHeight >= 680.dp) {
                val mapHeight = if (state.dashboardMapAlwaysBig) 1.35f else 1f
                val mediaHeight = if (state.dashboardMapAlwaysBig) 0.8f else 1f
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(gutter)) {
                    if (state.dashboardMediaFirst) {
                        MediaCard(state, actions, compact = true, modifier = Modifier.weight(mediaHeight).fillMaxWidth())
                        Row(Modifier.weight(mapHeight).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gutter)) {
                            NavCard(state, actions, navMap, phoneMapPreview, Modifier.weight(if (state.dashboardMapAlwaysBig) 1.45f else 1f).fillMaxHeight())
                            extra(Modifier.weight(1f).fillMaxHeight())
                        }
                    } else {
                        NavCard(state, actions, navMap, phoneMapPreview, Modifier.weight(mapHeight).fillMaxWidth())
                        Row(Modifier.weight(mediaHeight).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gutter)) {
                            MediaCard(state, actions, compact = true, modifier = Modifier.weight(1f).fillMaxHeight())
                            extra(Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }
            } else if (maxWidth > maxHeight * 2.15f) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gutter)) {
                    val mapWeight = if (state.dashboardMapAlwaysBig) 1.55f else 1f
                    if (state.dashboardMediaFirst) {
                        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(gutter)) {
                            MediaCard(state, actions, compact = false, modifier = Modifier.weight(1f).fillMaxWidth())
                            extra(Modifier.weight(1f).fillMaxWidth())
                        }
                        NavCard(state, actions, navMap, phoneMapPreview, Modifier.weight(mapWeight).fillMaxHeight())
                    } else {
                        NavCard(state, actions, navMap, phoneMapPreview, Modifier.weight(mapWeight).fillMaxHeight())
                        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(gutter)) {
                            MediaCard(state, actions, compact = false, modifier = Modifier.weight(1f).fillMaxWidth())
                            extra(Modifier.weight(1f).fillMaxWidth())
                        }
                    }
                }
            } else {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gutter)) {
                    val mapWeight = if (state.dashboardMapAlwaysBig) 1.45f else 1f
                    if (state.dashboardMediaFirst) {
                        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(gutter)) {
                            MediaCard(state, actions, compact = false, modifier = Modifier.weight(1f).fillMaxWidth())
                            extra(Modifier.weight(1f).fillMaxWidth())
                        }
                        NavCard(state, actions, navMap, phoneMapPreview, Modifier.weight(mapWeight).fillMaxHeight())
                    } else {
                        NavCard(state, actions, navMap, phoneMapPreview, Modifier.weight(mapWeight).fillMaxHeight())
                        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(gutter)) {
                            MediaCard(state, actions, compact = false, modifier = Modifier.weight(1f).fillMaxWidth())
                            extra(Modifier.weight(1f).fillMaxWidth())
                        }
                    }
                }
            }
        }
    }
}

/** A complete cockpit header, not an Android Auto-style page title. */
@Composable
private fun DashboardBrandHeader(
    state: CarUiState,
    actions: CarActions,
    subtitle: String = "แดชบอร์ดการเดินทาง",
) {
    val scale = LocalCarDimens.current.scale
    val barColor = LocalCarBarColor.current
    Row(
        Modifier.fillMaxWidth().height(76.dp * scale)
            .then(if (barColor != null) Modifier.background(barColor) else Modifier)
            .padding(horizontal = 22.dp * scale, vertical = 8.dp * scale),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.mereview_logo),
            contentDescription = "Mereview",
            modifier = Modifier.size(52.dp * scale).clip(RoundedCornerShape(18.dp * scale)),
            contentScale = ContentScale.Fit,
        )
        Spacer(Modifier.width(14.dp * scale))
        Column(verticalArrangement = Arrangement.Center) {
            Text("MEREVIEW", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(20.dp * scale))
        Box(
            Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(16.dp * scale))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(horizontal = 22.dp * scale),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(18.dp * scale),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.railShowClock) Clock()
                if (state.railShowWeather) WeatherChip(state.weather)
                if (state.railShowPhoneStatus) PhoneStatusIcons()
                if (state.railShowNotifications) NotificationBell(state) {
                    state.apps.firstOrNull { it.kind == CarAppKind.NOTIFICATIONS }?.let(actions::openApp)
                }
            }
        }
    }
}

/** Useful information occupies the dashboard's third panel when no event or notification exists. */
@Composable
private fun DriveStatusCard(state: CarUiState, actions: CarActions, modifier: Modifier) {
    val shape = RoundedCornerShape(LocalCarDimens.current.cardRadius)
    val quickApps = (state.recentAppIds.mapNotNull(state::app) + state.apps)
        .distinctBy { it.id }.take(6)
    Column(
        modifier.clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), shape)
            .padding(22.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text("MEREVIEW", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(10.dp))
        Text("ทุกอย่างพร้อม", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(6.dp))
        Text(
            "มีแอป " + state.apps.size.toString() + " รายการพร้อมใช้งาน",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))) {
            Box(Modifier.fillMaxWidth(0.72f).height(4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        }
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.Start),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            quickApps.forEach { app ->
                Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .carFocusHighlight(RoundedCornerShape(14.dp))
                        .clickable { actions.openApp(app) },
                    contentAlignment = Alignment.Center,
                ) { AppIcon(app, 40) }
            }
        }
    }
}

@Composable
private fun Card(modifier: Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val r = LocalCarDimens.current.cardRadius
    val shape = RoundedCornerShape(r)
    Box(
        modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.surfaceContainerHigh,
                        MaterialTheme.colorScheme.surfaceContainer,
                        MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                ),
            )
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f), shape)
            .let { if (onClick != null) it.carFocusHighlight(shape).clickable(onClick = onClick) else it },
    ) { content() }
}

@Composable
internal fun NavCard(state: CarUiState, actions: CarActions, navMap: @Composable (CarAppEntry, Modifier) -> Unit, phoneMapPreview: @Composable (Modifier) -> Unit, modifier: Modifier) {
    val nav = state.app(state.activeNavAppId)
    val guidance = state.phoneGuidance
    // Google Maps is hosted as a real app on Mereview's Virtual Display. Prefer that persistent
    // live surface over its separate Car App template connection; otherwise a background
    // navigationStarted/finished callback can replace the Dashboard preview with a stale template.
    val useHostedMaps = nav?.packageName == GOOGLE_MAPS_PACKAGE
    Card(modifier) {
        if (useHostedMaps) {
            phoneMapPreview(Modifier.fillMaxSize())
        } else if (nav != null) {
            navMap(nav, Modifier.fillMaxSize())
        } else if (guidance != null) {
            // Phone guidance is rendered as native dashboard UI; never mirror the phone display here.
            GuidanceCard(guidance)
        } else {
            phoneMapPreview(Modifier.fillMaxSize())
        }
    }
}

private const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"

@Composable
internal fun NavigationFallbackPreview(state: CarUiState, modifier: Modifier) {
    val nav = state.apps.firstOrNull { it.kind == CarAppKind.NAVIGATION }
    Column(modifier.padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Rounded.Map, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(54.dp))
        Spacer(Modifier.height(12.dp))
        Text("ยังไม่มีแผนที่นำทางแบบ Native", style = MaterialTheme.typography.titleMedium)
        Text(
            if (nav == null) "เพิ่มแอปนำทางที่รองรับ Car App เพื่อแสดงแผนที่บน Dashboard"
            else "เปิด ${nav.label} เพื่อเริ่มนำทางบนหน้าจอรถ",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Directions from a navigation app running on the phone (Google Maps, Waze…), from its notification. */
@Composable
private fun GuidanceCard(g: PhoneGuidance) {
    Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            g.arrow?.let { arrow ->
                Image(arrow.asImageBitmap(), null, Modifier.size(112.dp),
                    colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurface, BlendMode.SrcIn))
                Spacer(Modifier.width(24.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(g.primary, style = MaterialTheme.typography.displaySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (g.secondary.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(g.secondary, style = MaterialTheme.typography.headlineSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (g.detail.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Text(g.detail, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.nav_guidance_on_phone, g.appLabel), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AppChip(app: CarAppEntry, onClick: () -> Unit) {
    Row(
        Modifier.height(64.dp).clip(RoundedCornerShape(32.dp)).background(MaterialTheme.colorScheme.secondaryContainer)
            .carFocusHighlight(RoundedCornerShape(32.dp)).clickable(onClick = onClick).padding(start = 10.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(app, 44)
        Spacer(Modifier.width(12.dp))
        Text(app.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

@Composable
fun AppIcon(app: CarAppEntry, sizeDp: Int) {
    val shape = RoundedCornerShape((sizeDp / 4).coerceAtLeast(12).dp)
    if (app.icon != null) {
        Image(app.icon.asImageBitmap(), app.label, Modifier.size(sizeDp.dp).clip(shape))
    } else {
        Box(Modifier.size(sizeDp.dp).clip(shape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Text(app.label.take(1), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

@Composable
private fun MediaCard(state: CarUiState, actions: CarActions, compact: Boolean, modifier: Modifier) {
    val np = state.nowPlaying
    val media = state.app(np?.appId ?: state.activeMediaAppId)
    Card(modifier, onClick = { media?.let(actions::openApp) ?: actions.openLauncher() }) {
        if (np?.art != null && !compact) {
            Image(np.art.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = 0.35f)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.surfaceContainer))))
        }
        val content: @Composable () -> Unit = {
            if (np != null) {
                Text(np.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(np.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else {
                Text(media?.label ?: stringResource(R.string.media_fallback_label), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.media_nothing_playing), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (compact) {
            Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Art(np, 80)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) { content() }
                MediaButtons(np, actions)
            }
        } else {
            Column(Modifier.fillMaxSize().padding(24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Art(np, 72)
                    Spacer(Modifier.width(16.dp))
                    if (media != null) AppIcon(media, 28)
                }
                Spacer(Modifier.weight(1f))
                content()
                Spacer(Modifier.height(12.dp))
                if (np != null && np.durationMs > 0) {
                    LinearProgressIndicator(
                        progress = { (np.positionMs.toFloat() / np.durationMs).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    )
                    Spacer(Modifier.height(12.dp))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { MediaButtons(np, actions) }
            }
        }
    }
}

@Composable
private fun Art(np: NowPlaying?, sizeDp: Int) {
    val shape = RoundedCornerShape(16.dp)
    if (np?.art != null) {
        Image(np.art.asImageBitmap(), null, Modifier.size(sizeDp.dp).clip(shape), contentScale = ContentScale.Crop)
    } else {
        Box(Modifier.size(sizeDp.dp).clip(shape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size((sizeDp / 2).dp))
        }
    }
}

@Composable
private fun MediaButtons(np: NowPlaying?, actions: CarActions) {
    RoundIcon(Icons.Rounded.SkipPrevious, stringResource(R.string.media_action_previous), filled = false) { actions.mediaPrevious() }
    RoundIcon(if (np?.playing == true) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, stringResource(R.string.media_action_play_pause), filled = true) { actions.mediaPlayPause() }
    RoundIcon(Icons.Rounded.SkipNext, stringResource(R.string.media_action_next), filled = false) { actions.mediaNext() }
}

@Composable
fun RoundIcon(icon: ImageVector, label: String, filled: Boolean, onClick: () -> Unit) {
    val d = LocalCarDimens.current
    val bg = if (filled) MaterialTheme.colorScheme.primary else Color.Transparent
    val fg = if (filled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Box(Modifier.size(d.touchTarget).clip(CircleShape).background(bg).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = fg, modifier = Modifier.size(d.iconSize))
    }
}

// ---------------------------------------------------------------- launcher

@Composable
internal fun Launcher(state: CarUiState, actions: CarActions, modifier: Modifier) {
    val scale = LocalCarDimens.current.scale
    var appFilter by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("all") }
    var appQuery by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    var searchEditing by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val filteredApps = state.apps.filter { app ->
        val launcherVisible = when (app.kind) {
            CarAppKind.PHONE, CarAppKind.PHONE_SCREEN -> state.launcherShowPhone
            CarAppKind.NOTIFICATIONS -> state.launcherShowNotifications
            else -> true
        }
        val internal = app.kind in setOf(CarAppKind.PHONE_SCREEN, CarAppKind.PHONE, CarAppKind.SETTINGS, CarAppKind.NOTIFICATIONS, CarAppKind.CAR_DATA, CarAppKind.OFFLINE_MAP, CarAppKind.BROWSER, CarAppKind.TV, CarAppKind.WEB_APP, CarAppKind.SPLIT_SCREEN)
        val matchesFilter = when (appFilter) { "internal" -> internal; "external" -> !internal; else -> true }
        val query = appQuery.trim()
        launcherVisible && matchesFilter && (query.isEmpty() || app.label.contains(query, ignoreCase = true) || app.packageName.contains(query, ignoreCase = true))
    }
    Column(
        modifier.fillMaxSize()
            .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.surfaceContainerLow))),
    ) {
        DashboardBrandHeader(state, actions, subtitle = "คลังแอป · เลือกแอปสำหรับการเดินทาง")
        Row(Modifier.fillMaxWidth().padding(horizontal = 30.dp * scale, vertical = 8.dp * scale), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("all" to "ทั้งหมด", "internal" to "แอปภายใน", "external" to "แอปภายนอก").forEach { (key, label) ->
                val selected = appFilter == key
                Box(Modifier.clip(RoundedCornerShape(18.dp)).background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable { appFilter = key }.padding(horizontal = 16.dp * scale, vertical = 9.dp * scale)) {
                    Text(label, color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 30.dp * scale, vertical = 4.dp * scale)) {
            CarTextField(
                value = appQuery,
                hint = "ค้นหาแอป / Search apps",
                editing = searchEditing,
                onFocus = { searchEditing = true },
                onClear = { appQuery = "" },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(172.dp * scale),
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 30.dp * scale, end = 30.dp * scale, top = 8.dp * scale, bottom = 30.dp * scale),
            verticalArrangement = Arrangement.spacedBy(18.dp * scale),
            horizontalArrangement = Arrangement.spacedBy(18.dp * scale),
        ) {
            // Keep the user's configured app order from CarRuntime.applyApps.
            items(filteredApps, key = { it.id }) { app ->
                val shape = RoundedCornerShape(27.dp)
                Column(
                    Modifier.fillMaxWidth().clip(shape)
                        .background(Brush.verticalGradient(listOf(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.surfaceContainer)))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f), shape)
                        .carFocusHighlight(shape)
                        .clickable { actions.openApp(app) }
                        .padding(horizontal = 14.dp * scale, vertical = 18.dp * scale),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(100.dp * scale).clip(RoundedCornerShape(30.dp * scale))
                            .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.surfaceContainerHighest))),
                        contentAlignment = Alignment.Center,
                    ) { AppIcon(app, (78 * scale).toInt().coerceAtLeast(48)) }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        app.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (searchEditing) {
            val sink = object : KeyboardSink {
                override fun type(text: String) { appQuery += text }
                override fun backspace() { appQuery = appQuery.dropLast(1) }
                override fun submit() { searchEditing = false }
                override fun hide() { searchEditing = false }
            }
            CarKeyboard(KeyboardMode.Text, sink, submitIcon = Icons.AutoMirrored.Rounded.KeyboardReturn)
        }
    }
}

// ---------------------------------------------------------------- notices

@Composable
internal fun NoticeOverlay(state: CarUiState, actions: CarActions, modifier: Modifier) {
    val notice = state.notices.firstOrNull() ?: return
    LaunchedEffect(notice.key) {
        delay(8_000)
        actions.dismissNotice(notice)
    }
    Row(
        modifier.padding(16.dp).fillMaxWidth(0.6f).clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (notice.icon != null) {
            Image(notice.icon.asImageBitmap(), null, Modifier.size(56.dp).aspectRatio(1f).clip(CircleShape))
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(notice.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // While driving a message shows who wrote, not what: it can be read aloud instead.
            Text(if (state.drivingRestricted && notice.message) stringResource(R.string.notif_new_message_placeholder) else notice.text,
                style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        notice.actions.forEach { (label, run) ->
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clip(RoundedCornerShape(20.dp)).clickable { run(); actions.dismissNotice(notice) }.padding(16.dp))
        }
        RoundIcon(Icons.Rounded.Close, stringResource(R.string.common_dismiss), filled = false) { actions.dismissNotice(notice) }
    }
}
