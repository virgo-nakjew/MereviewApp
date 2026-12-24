package net.prototux.aare.ui.car

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.SpaceDashboard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.prototux.aare.host.templates.LocalMapDock
import net.prototux.aare.host.templates.mapDockHeight
import net.prototux.aare.host.templates.mapDockReserve
import net.prototux.aare.ui.theme.LocalCarBarColor
import net.prototux.aare.ui.theme.LocalCarDimens

/** The rounded square of the CarPlay look. */
private val Squircle = RoundedCornerShape(22)

private val CarPlayColors = darkColorScheme(
    background = Color.Black,
    surface = Color(0xFF1C1C1E),
    surfaceContainer = Color(0xFF1C1C1E),
    surfaceContainerHigh = Color(0xFF2C2C2E),
    surfaceContainerHighest = Color(0xFF3A3A3C),
    surfaceContainerLowest = Color(0xFF0E0E0F),
    primary = Color(0xFF0A84FF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF0A84FF),
    onPrimaryContainer = Color.White,
    secondaryContainer = Color(0xFF2C2C2E),
    onSecondaryContainer = Color.White,
    onSurface = Color.White,
    onSurfaceVariant = Color(0xFF98989F),
)

/**
 * An easter egg: the car screen in the style of Apple's CarPlay (*Settings > Style*). A black dock
 * on the driver's side with the time, three apps, voice and the home button; a home screen of
 * rounded-square app icons in pages; the dashboard. Not affiliated with Apple.
 */
@Composable
internal fun CarPlayShell(
    state: CarUiState,
    actions: CarActions,
    appContent: @Composable (CarAppEntry, Modifier) -> Unit,
    navMap: @Composable (CarAppEntry, Modifier) -> Unit,
    phoneMapPreview: @Composable (Modifier) -> Unit,
    overlay: @Composable (Modifier) -> Unit,
    /** Insets the UI into the head unit's visible area (the codec frame minus its margins). */
    modifier: Modifier = Modifier,
) {
    MaterialTheme(colorScheme = CarPlayColors, typography = MaterialTheme.typography) {
        SmartNavigationLayer(state, actions, Modifier.fillMaxSize().background(Color.Black).then(modifier)) { rootModifier ->
            BoxWithConstraints(rootModifier) {
                val content: @Composable (Modifier) -> Unit = { contentModifier ->
                    Box(contentModifier) {
                        when (val screen = state.screen) {
                            CarScreen.Dashboard -> Dashboard(state, actions, navMap, phoneMapPreview, Modifier.fillMaxSize().padding(12.dp))
                            CarScreen.Launcher -> Home(state, actions)
                            is CarScreen.App -> {
                                val app = state.app(screen.appId)
                                val nowPlaying = state.nowPlaying
                                val mediaApp = state.app(nowPlaying?.appId ?: state.activeMediaAppId)
                                val showMiniPlayer = nowPlaying != null && screen.appId != mediaApp?.id
                                val dockOnMap = showMiniPlayer && app?.kind == CarAppKind.NAVIGATION
                                CompositionLocalProvider(
                                    LocalMapDock provides if (dockOnMap) mapDockReserve(LocalCarDimens.current.touchTarget) else 0.dp,
                                ) {
                                    Box(Modifier.fillMaxSize()) {
                                        if (app != null) appContent(app, Modifier.fillMaxSize()) else Home(state, actions)
                                        if (showMiniPlayer) {
                                            CarPlayMiniPlayer(
                                                state, actions,
                                                Modifier.align(Alignment.BottomCenter).padding(
                                                    start = 12.dp, end = 12.dp, bottom = 12.dp,
                                                ),
                                                docked = dockOnMap,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                // The dock is the CarPlay-style equivalent of the rail; hide it only inside an app.
                val showDock = state.screen !is CarScreen.App
                if (maxHeight > maxWidth) {
                    Column(Modifier.fillMaxSize()) {
                        content(Modifier.weight(1f).fillMaxWidth())
                        if (showDock) Dock(state, actions, horizontal = true)
                    }
                } else {
                    Row(Modifier.fillMaxSize()) {
                        if (showDock && !state.driverOnRight) Dock(state, actions)
                        content(Modifier.weight(1f).fillMaxHeight())
                        if (showDock && state.driverOnRight) Dock(state, actions)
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
private fun Dock(state: CarUiState, actions: CarActions, horizontal: Boolean = false) {
    val dockColor = LocalCarBarColor.current ?: Color(0xFF0E0E0F)
    val nav = state.app(state.activeNavAppId) ?: state.apps.firstOrNull { it.kind == CarAppKind.NAVIGATION }
    val media = state.app(state.activeMediaAppId) ?: state.apps.firstOrNull { it.kind == CarAppKind.MEDIA }
    val phone = state.apps.firstOrNull { it.kind == CarAppKind.PHONE }
    val notification = state.apps.firstOrNull { it.kind == CarAppKind.NOTIFICATIONS }
    val selectedDockApps = state.railAppIds?.mapNotNull(state::app) ?: listOfNotNull(nav, media, phone)
    val dockApps = if (state.screen != CarScreen.Dashboard && state.railShowNotifications &&
        notification != null && selectedDockApps.none { it.id == notification.id }
    ) selectedDockApps + notification else selectedDockApps
    val compact = state.compactRail
    val controlSize = if (compact) 44 else 52
    val appSize = if (compact) 48 else 60
    val dockSize = if (compact) 80 else 96
    val gap = if (compact) 6.dp else 12.dp
    val voice: @Composable () -> Unit = {
        Box(Modifier.size(controlSize.dp).clip(CircleShape).background(if (state.listening) Color(0xFF0A84FF) else Color(0xFF2C2C2E))
            .clickable { actions.assistant() }, contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Mic, "Voice", tint = Color.White)
        }
    }
    // The home button: the app grid, or the dashboard when already on it.
    val homeButton: @Composable () -> Unit = {
        val home = state.screen == CarScreen.Launcher
        Box(Modifier.size(controlSize.dp).clip(Squircle).background(Color(0xFF2C2C2E))
            .clickable { if (home) actions.goHome() else actions.openLauncher() }, contentAlignment = Alignment.Center) {
            Icon(if (home) Icons.Rounded.SpaceDashboard else Icons.Rounded.Apps, if (home) "Dashboard" else "Home", tint = Color.White)
        }
    }
    if (horizontal) {
        Row(
            Modifier.fillMaxWidth().height(dockSize.dp).background(dockColor).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (state.railShowClock) Clock()
                if (state.railShowPhoneStatus) PhoneStatusIcons()
                if (state.railShowWeather) WeatherChip(state.weather)
            }
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                dockApps.forEach { app -> SquircleIcon(app, appSize) { actions.openApp(app) } }
            }
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) { voice(); homeButton() }
        }
        return
    }
    Column(
        Modifier.fillMaxHeight().width(dockSize.dp).background(dockColor).padding(vertical = if (compact) 8.dp else 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (state.railShowClock) Clock()
        if (state.railShowPhoneStatus) PhoneStatusIcons()
        if (state.railShowWeather) WeatherChip(state.weather)
        // Only the apps are weighted: on a short screen they scroll, and voice and home keep their size.
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(gap),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                dockApps.forEach { app -> SquircleIcon(app, appSize) { actions.openApp(app) } }
            }
        }
        voice()
        Spacer(Modifier.height(gap))
        homeButton()
    }
}

/** The home screen: app icons in pages of two rows (more on portrait screens), with page dots. */
@Composable
private fun Home(state: CarUiState, actions: CarActions) {
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1B2A4A), Color(0xFF0B1020), Color.Black))),
    ) {
        val columns = maxOf(3, (maxWidth / 150.dp).toInt())
        // Two rows in landscape; a portrait screen has room for more.
        val rows = if (maxHeight > maxWidth) (maxHeight / 170.dp).toInt().coerceIn(2, 5) else 2
        val perPage = columns * rows
        val appFilter = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("all") }
        val apps = state.apps.filter { app ->
            val launcherVisible = when (app.kind) {
                CarAppKind.PHONE, CarAppKind.PHONE_SCREEN -> state.launcherShowPhone
                CarAppKind.NOTIFICATIONS -> state.launcherShowNotifications
                else -> true
            }
            val internal = app.kind in setOf(CarAppKind.PHONE_SCREEN, CarAppKind.PHONE, CarAppKind.SETTINGS, CarAppKind.NOTIFICATIONS, CarAppKind.BROWSER, CarAppKind.WEB_APP, CarAppKind.SPLIT_SCREEN)
            launcherVisible && when (appFilter.value) { "internal" -> internal; "external" -> !internal; else -> true }
        }
        val pages = maxOf(1, (apps.size + perPage - 1) / perPage)
        val pager = rememberPagerState { pages }
        Column(Modifier.fillMaxSize().padding(vertical = 24.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("all" to "ทั้งหมด", "internal" to "แอปภายใน", "external" to "แอปภายนอก").forEach { (key, label) ->
                    val selected = appFilter.value == key
                    Box(Modifier.clip(RoundedCornerShape(18.dp)).background(if (selected) CarPlayColors.primary else CarPlayColors.surfaceContainerHigh)
                        .clickable { appFilter.value = key }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(label, color = Color.White, fontSize = 13.sp)
                    }
                }
            }
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { page ->
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceEvenly) {
                    apps.drop(page * perPage).take(perPage).chunked(columns).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            row.forEach { app ->
                                Column(Modifier.width(130.dp).clickable { actions.openApp(app) }, horizontalAlignment = Alignment.CenterHorizontally) {
                                    SquircleIcon(app, 88, null)
                                    Spacer(Modifier.height(8.dp))
                                    Text(app.label, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                                }
                            }
                            repeat(columns - row.size) { Spacer(Modifier.width(130.dp)) }
                        }
                    }
                }
            }
            if (pages > 1) {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.Center) {
                    repeat(pages) { i ->
                        Box(Modifier.padding(4.dp).size(8.dp).clip(CircleShape)
                            .background(if (i == pager.currentPage) Color.White else Color.White.copy(alpha = 0.35f)))
                    }
                }
            }
        }
    }
}

@Composable
private fun SquircleIcon(app: CarAppEntry, sizeDp: Int, onClick: (() -> Unit)?) {
    val m = Modifier.size(sizeDp.dp).clip(Squircle).background(Color(0xFF2C2C2E))
    Box(if (onClick != null) m.clickable(onClick = onClick) else m, contentAlignment = Alignment.Center) {
        val icon = app.icon
        if (icon != null) Image(icon.asImageBitmap(), app.label, Modifier.size((sizeDp * 0.82f).dp).clip(Squircle))
        else Text(app.label.take(1), color = Color.White, fontSize = (sizeDp / 2.5f).sp, fontWeight = FontWeight.SemiBold)
    }
}

 
/** Floating media controls stay reachable while another app is full screen. */
@Composable
private fun CarPlayMiniPlayer(
    state: CarUiState,
    actions: CarActions,
    modifier: Modifier,
    docked: Boolean,
) {
    val nowPlaying = state.nowPlaying
    val mediaApp = state.app(nowPlaying?.appId ?: state.activeMediaAppId)
    Row(
        modifier.then(
            if (docked) Modifier.fillMaxWidth().height(mapDockHeight(LocalCarDimens.current.touchTarget))
            else Modifier.fillMaxWidth(0.86f).height(64.dp)
        ).clip(RoundedCornerShape(28.dp))
            .background(if (docked) Color(0xF2161A23) else Color(0xE6262C3B))
            .clickable { mediaApp?.let(actions::openApp) }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val art = nowPlaying?.art
        if (art != null) {
            Image(art.asImageBitmap(), null, Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        } else {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.MusicNote, null, tint = Color.White, modifier = Modifier.size(22.dp)) }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(nowPlaying?.title ?: mediaApp?.label ?: "ไม่มีเพลงที่กำลังเล่น", color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(nowPlaying?.subtitle.orEmpty(), color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        CarPlayMediaButton(Icons.Rounded.SkipPrevious, "ก่อนหน้า") { actions.mediaPrevious() }
        CarPlayMediaButton(if (nowPlaying?.playing == true) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "เล่น/หยุด", primary = true) { actions.mediaPlayPause() }
        CarPlayMediaButton(Icons.Rounded.SkipNext, "ถัดไป") { actions.mediaNext() }
    }
}

@Composable
private fun CarPlayMediaButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    primary: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        Modifier.size(if (primary) 48.dp else 42.dp).clip(CircleShape)
            .background(if (primary) Color.White else Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = if (primary) Color(0xFF1A1030) else Color.White)
    }
}
