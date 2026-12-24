package net.prototux.aare.ui.car

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.prototux.aare.launch.AppLauncher
import androidx.compose.material3.Switch
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import android.graphics.Color as AndroidColor
import net.prototux.aare.R
import net.prototux.aare.Settings
import net.prototux.aare.car.CarData
import net.prototux.aare.car.VehicleProfiles
import net.prototux.aare.car.VehicleOverride
import net.prototux.aare.car.VehicleOverrides
import net.prototux.aare.media.Pill
import net.prototux.aare.ui.OfflineMapsCard
import net.prototux.aare.ui.theme.LocalCarDimens

/**
 * The car's own settings app: what drivers change from the car, like Android Auto's. The rest
 * stays in AARE on the phone.
 */
@Composable
internal fun CarSettingsScreen(settings: Settings, modifier: Modifier) {
    var theme by remember { mutableStateOf(settings.carTheme) }
    var palette by remember { mutableStateOf(settings.carPalette) }
    var accentHex by remember { mutableStateOf(settings.carAccentHex) }
    var customAccentEnabled by remember { mutableStateOf(settings.carCustomAccentEnabled) }
    var barColorHex by remember { mutableStateOf(settings.carBarColorHex) }
    val initialHue = remember {
        runCatching {
            val parsed = AndroidColor.parseColor(settings.carAccentHex.ifBlank { "#54E5D5" })
            FloatArray(3).also { AndroidColor.colorToHSV(parsed, it) }[0]
        }.getOrDefault(175f)
    }
    var accentHue by remember { mutableFloatStateOf(initialHue) }
    val initialBarHue = remember {
        runCatching {
            val parsed = AndroidColor.parseColor(settings.carBarColorHex.ifBlank { "#17212B" })
            FloatArray(3).also { AndroidColor.colorToHSV(parsed, it) }[0]
        }.getOrDefault(210f)
    }
    var barHue by remember { mutableFloatStateOf(initialBarHue) }
    var rail by remember { mutableStateOf(settings.railPosition) }
    var railAutoHide by remember { mutableStateOf(settings.railAutoHide) }
    var homeMapMusicDefault by remember { mutableStateOf(settings.homeMapMusicDefault) }
    var musicWidgetSize by remember { mutableFloatStateOf(settings.musicWidgetSize) }
    var style by remember { mutableStateOf(settings.carStyle) }
    var layout by remember { mutableStateOf(settings.carLayout) }
    var banners by remember { mutableStateOf(settings.messageBanners) }
    var aloud by remember { mutableStateOf(settings.readMessagesAloud) }
    var audio by remember { mutableStateOf(settings.carAudio) }
    var autoSpeakerOnCall by remember { mutableStateOf(settings.autoSpeakerOnCall) }
    var compactRail by remember { mutableStateOf(settings.railCompact) }
    var railSpacing by remember { mutableStateOf(settings.railSpacingDp) }
    var showClock by remember { mutableStateOf(settings.railShowClock) }
    var showPhoneStatus by remember { mutableStateOf(settings.railShowPhoneStatus) }
    var showNotifications by remember { mutableStateOf(settings.railShowNotifications) }
    var showWeather by remember { mutableStateOf(settings.showWeather) }
    var showCalendar by remember { mutableStateOf(settings.showCalendar) }
    var agendaCount by remember { mutableStateOf(settings.dashboardAgendaCount) }
    var agendaShowLocation by remember { mutableStateOf(settings.dashboardAgendaShowLocation) }
    var extraOrder by remember { mutableStateOf(settings.dashboardExtraOrder) }
    var launcherShowPhone by remember { mutableStateOf(settings.launcherShowPhone) }
    var launcherShowNotifications by remember { mutableStateOf(settings.launcherShowNotifications) }
    var mediaFirst by remember { mutableStateOf(settings.dashboardMediaFirst) }
    var mapAlwaysBig by remember { mutableStateOf(settings.dashboardMapAlwaysBig) }
    var darkBar by remember { mutableStateOf(settings.darkBar) }
    var passenger by remember { mutableStateOf(settings.ignoreDriving) }
    val dashboardPreset = when {
        !mediaFirst && mapAlwaysBig && extraOrder == "calendar" -> "navigation"
        mediaFirst && extraOrder == "notifications" -> "media"
        else -> "balanced"
    }
    LazyColumn(
        modifier.background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 30.dp, vertical = 26.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                Text("MEREVIEW", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text("ตั้งค่าหน้าจอรถ", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
                Text("ปรับประสบการณ์การใช้งานให้เหมาะกับคุณ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item { PhoneScreenPowerSection(settings) }
        item {
            SwitchRow("ใช้ลำโพงและไมโครโฟนมือถืออัตโนมัติระหว่างโทร", autoSpeakerOnCall) {
                autoSpeakerOnCall = it
                settings.autoSpeakerOnCall = it
            }
        }
        item {
            Choice(stringResource(R.string.setup_choice_colors), listOf(Settings.THEME_AUTO to stringResource(R.string.setup_choice_colors_auto), Settings.THEME_DARK to stringResource(R.string.setup_choice_dark), Settings.THEME_LIGHT to stringResource(R.string.setup_choice_light)), theme) {
                theme = it; settings.carTheme = it
            }
        }
        item {
            Choice("ชุดสี (Theme)", listOf(
                Settings.PALETTE_MEREVIEW to "Mereview",
                Settings.PALETTE_BLUE to "Ocean Blue",
                Settings.PALETTE_VIOLET to "Violet",
                Settings.PALETTE_AMBER to "Amber",
                Settings.PALETTE_GREEN to "Forest",
                Settings.PALETTE_ANDROID_AUTO to "Android Auto",
                Settings.PALETTE_ANDROID_AUTO_2019 to "Android Auto 2019",
                Settings.PALETTE_CARPLAY to "CarPlay",
                Settings.PALETTE_MATERIAL_YOU to "Material You",
                Settings.PALETTE_HIGH_CONTRAST to "High Contrast",
                Settings.PALETTE_NIGHT to "Night",
                Settings.PALETTE_RETRO to "Retro",
            ), palette) {
                palette = it
                settings.carPalette = it
                customAccentEnabled = false
                settings.carCustomAccentEnabled = false
            }
        }
        item {
            SwitchRow("ใช้สีที่กำหนดเองแทนสี Theme", customAccentEnabled) {
                customAccentEnabled = it
                settings.carCustomAccentEnabled = it
                if (it && accentHex.isBlank()) {
                    val argb = AndroidColor.HSVToColor(floatArrayOf(accentHue, 0.82f, 0.95f))
                    val hex = String.format("#%06X", 0xFFFFFF and argb)
                    accentHex = hex
                    settings.carAccentHex = hex
                }
            }
        }
        item {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f), RoundedCornerShape(22.dp))
                    .padding(horizontal = 22.dp, vertical = 18.dp),
            ) {
                Text("เลือกสีหลัก", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text("ลากแถบเพื่อเปลี่ยนสี แล้วดูตัวอย่างได้ทันที", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val previewArgb = AndroidColor.HSVToColor(floatArrayOf(accentHue, 0.82f, 0.95f))
                val previewHex = String.format("#%06X", 0xFFFFFF and previewArgb)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(
                        Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                            .background(ComposeColor(previewArgb))
                            .border(2.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                    )
                    Column(Modifier.weight(1f)) {
                        Text(previewHex, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text("ตัวอย่างสีที่เลือก", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 34.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    ComposeColor.Red,
                                    ComposeColor.Yellow,
                                    ComposeColor.Green,
                                    ComposeColor.Cyan,
                                    ComposeColor.Blue,
                                    ComposeColor.Magenta,
                                    ComposeColor.Red,
                                )
                            )
                        ),
                ) {
                    Slider(
                        value = accentHue,
                        enabled = customAccentEnabled,
                        onValueChange = { value ->
                            accentHue = value
                            val argb = AndroidColor.HSVToColor(floatArrayOf(value, 0.82f, 0.95f))
                            val hex = String.format("#%06X", 0xFFFFFF and argb)
                            accentHex = hex
                            settings.carAccentHex = hex
                        },
                        valueRange = 0f..360f,
                        colors = SliderDefaults.colors(
                            thumbColor = ComposeColor.White,
                            activeTrackColor = ComposeColor.Transparent,
                            inactiveTrackColor = ComposeColor.Transparent,
                        ),
                    )
                }
                Text("เลื่อนไปทางซ้ายหรือขวาเพื่อเลือกเฉดสี", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f), RoundedCornerShape(22.dp))
                    .padding(horizontal = 22.dp, vertical = 18.dp),
            ) {
                Text("สีแถบนำทางและแถบด้านบน", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text("ปรับสีพื้นหลังของแถบเมนูและแถบหัวหน้าจอ แยกจาก Theme หลัก", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val barArgb = if (barColorHex.isNotBlank()) {
                    runCatching { AndroidColor.parseColor(barColorHex) }.getOrDefault(AndroidColor.rgb(23, 33, 43))
                } else AndroidColor.rgb(23, 33, 43)
                val barPreviewHex = if (barColorHex.isBlank()) "ค่าเริ่มต้น" else String.format("#%06X", 0xFFFFFF and barArgb)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(
                        Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                            .background(ComposeColor(barArgb))
                            .border(2.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                    )
                    Column(Modifier.weight(1f)) {
                        Text(barPreviewHex, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text("ตัวอย่างสีแถบนำทาง/แถบด้านบน", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = {
                        barColorHex = ""
                        barHue = 210f
                        settings.carBarColorHex = ""
                    }) { Text("ค่าเดิม") }
                }
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 34.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(ComposeColor.Red, ComposeColor.Yellow, ComposeColor.Green,
                                    ComposeColor.Cyan, ComposeColor.Blue, ComposeColor.Magenta, ComposeColor.Red)
                            )
                        ),
                ) {
                    Slider(
                        value = barHue,
                        onValueChange = { value ->
                            barHue = value
                            // A dark tint keeps white status icons and labels readable.
                            val argb = AndroidColor.HSVToColor(floatArrayOf(value, 0.72f, 0.28f))
                            val hex = String.format("#%06X", 0xFFFFFF and argb)
                            barColorHex = hex
                            settings.carBarColorHex = hex
                        },
                        valueRange = 0f..360f,
                        colors = SliderDefaults.colors(
                            thumbColor = ComposeColor.White,
                            activeTrackColor = ComposeColor.Transparent,
                            inactiveTrackColor = ComposeColor.Transparent,
                        ),
                    )
                }
                Text("เลื่อนเพื่อเลือกสีพื้นหลังของแถบทั้งสองส่วน", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Choice(stringResource(R.string.setup_choice_bar), listOf(Settings.RAIL_AUTO to stringResource(R.string.setup_choice_bar_auto), Settings.RAIL_LEFT to stringResource(R.string.setup_choice_left), Settings.RAIL_RIGHT to stringResource(R.string.setup_choice_right), Settings.RAIL_BOTTOM to stringResource(R.string.setup_choice_bottom)), rail) {
                rail = it; settings.railPosition = it
            }
        }
        item {
            Choice(stringResource(R.string.setup_choice_style), listOf(Settings.STYLE_AUTO to stringResource(R.string.setup_style_android_auto), Settings.STYLE_CARPLAY to stringResource(R.string.setup_style_carplay), Settings.STYLE_DUSK to stringResource(R.string.setup_style_dusk)), style) {
                style = it; settings.carStyle = it
            }
            SwitchRow("เริ่มต้นโดยซ่อนแถบ Rail (Dusk)", railAutoHide) {
                railAutoHide = it
                settings.railAutoHide = it
            }
            SwitchRow("เริ่มหน้าแรกด้วยมุมมองแผนที่ + เพลง (Dusk)", homeMapMusicDefault) {
                homeMapMusicDefault = it
                settings.homeMapMusicDefault = it
            }
            Text("ขนาดการ์ดเพลงในหน้าแรก (Dusk)", style = MaterialTheme.typography.titleSmall)
            Slider(value = musicWidgetSize, onValueChange = {
                musicWidgetSize = it
                settings.musicWidgetSize = it
            }, valueRange = 0f..1f)
            Choice("รูปแบบหน้าจอ", listOf(Settings.LAYOUT_CLASSIC to "Classic", Settings.LAYOUT_STRADA to "Strada", Settings.LAYOUT_COCKPIT to "Cockpit"), layout) {
                layout = it; settings.carLayout = it
            }
        }
        item {
            Column(Modifier.fillMaxWidth()) {
                Text("แผนที่ออฟไลน์", style = MaterialTheme.typography.titleMedium)
                OfflineMapsCard(settings)
            }
        }
        item {
            Column(Modifier.fillMaxWidth()) {
                Text("กำหนดวันบำรุงรักษารถ", style = MaterialTheme.typography.titleMedium)
                ServiceReminderSection(settings)
            }
        }
        item { VehicleProfileSection(settings) }
        item { VehicleOverrideSection(settings) }
        item { SwitchRow("โหมด Compact ของ Rail", compactRail) { compactRail = it; settings.railCompact = it } }
        item {
            Choice("ระยะห่างปุ่มบน Rail", listOf("8" to "8 dp", "12" to "12 dp", "16" to "16 dp"), railSpacing.toString()) {
                railSpacing = it.toInt(); settings.railSpacingDp = railSpacing
            }
        }
        item { SwitchRow("แสดงนาฬิกา", showClock) { showClock = it; settings.railShowClock = it } }
        item { SwitchRow("แสดงสถานะมือถือ", showPhoneStatus) { showPhoneStatus = it; settings.railShowPhoneStatus = it } }
        item { SwitchRow("แสดงการแจ้งเตือน", showNotifications) { showNotifications = it; settings.railShowNotifications = it } }
        item { SwitchRow("แสดงสภาพอากาศ", showWeather) { showWeather = it; settings.showWeather = it } }
        item { SwitchRow("แสดงนัดหมายปฏิทิน", showCalendar) { showCalendar = it; settings.showCalendar = it } }
        item {
            Choice("จำนวนรายการใน Calendar Agenda", listOf("1" to "1 รายการ", "2" to "2 รายการ", "3" to "3 รายการ"), agendaCount.toString()) {
                agendaCount = it.toInt(); settings.dashboardAgendaCount = agendaCount
            }
        }
        item { SwitchRow("แสดงสถานที่ใน Calendar Agenda", agendaShowLocation) { agendaShowLocation = it; settings.dashboardAgendaShowLocation = it } }
        item {
            Choice("รูปแบบ Dashboard สำเร็จรูป", listOf(
                "navigation" to "เน้นนำทาง",
                "balanced" to "สมดุล",
                "media" to "เน้นสื่อ",
            ), dashboardPreset) { preset ->
                when (preset) {
                    "navigation" -> {
                        mediaFirst = false
                        mapAlwaysBig = true
                        extraOrder = "calendar"
                    }
                    "media" -> {
                        mediaFirst = true
                        mapAlwaysBig = false
                        extraOrder = "notifications"
                    }
                    else -> {
                        mediaFirst = false
                        mapAlwaysBig = false
                        extraOrder = "calendar"
                    }
                }
                settings.dashboardMediaFirst = mediaFirst
                settings.dashboardMapAlwaysBig = mapAlwaysBig
                settings.dashboardExtraOrder = extraOrder
            }
        }
        item {
            Choice("ลำดับวิดเจ็ตเสริม", listOf("calendar" to "ปฏิทินก่อน", "notifications" to "การแจ้งเตือนก่อน"), extraOrder) {
                extraOrder = it; settings.dashboardExtraOrder = it
            }
        }
        item { SwitchRow("แสดง Phone ใน App Launcher", launcherShowPhone) { launcherShowPhone = it; settings.launcherShowPhone = it } }
        item { SwitchRow("แสดง Notifications ใน App Launcher", launcherShowNotifications) { launcherShowNotifications = it; settings.launcherShowNotifications = it } }
        item { SwitchRow("Map always big", mapAlwaysBig) { mapAlwaysBig = it; settings.dashboardMapAlwaysBig = it } }
        item {
            Choice("ลำดับการ์ด Dashboard", listOf("map" to "แผนที่ก่อน", "media" to "เพลงก่อน"), if (mediaFirst) "media" else "map") {
                mediaFirst = it == "media"; settings.dashboardMediaFirst = mediaFirst
            }
        }
        item { SwitchRow(stringResource(R.string.setup_switch_dark_bar), darkBar) { darkBar = it; settings.darkBar = it } }
        item { SwitchRow(stringResource(R.string.setup_switch_passenger), passenger) { passenger = it; settings.ignoreDriving = it } }
        item { SwitchRow(stringResource(R.string.setup_switch_message_notifications), banners) { banners = it; settings.messageBanners = it } }
        item { SwitchRow(stringResource(R.string.msg_toggle_read_aloud_title), aloud) { aloud = it; settings.readMessagesAloud = it } }
        item { SwitchRow(stringResource(R.string.setup_switch_audio_next_connection), audio) { audio = it; settings.carAudio = it } }
    }
}

@Composable
private fun VehicleProfileSection(settings: Settings) {
    val context = LocalContext.current
    val carState by CarData.state.collectAsState()
    val identity = carState.identity
    val profiles = remember(context) { VehicleProfiles(context) }
    var revision by remember { mutableIntStateOf(0) }
    val profile = remember(identity, revision) { profiles.get(identity) }
    var displayName by remember(identity, profile?.displayName) {
        mutableStateOf(profile?.displayName ?: identity?.let {
            listOf(it.make, it.model).filter(String::isNotBlank).joinToString(" ")
        }.orEmpty())
    }
    var rotary by remember(identity, profile?.rotaryMode) {
        mutableStateOf(profile?.rotaryMode ?: "default")
    }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f), RoundedCornerShape(22.dp))
            .padding(horizontal = 22.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("โปรไฟล์รถ", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        if (identity == null) {
            Text(
                "เชื่อมต่อกับจอรถก่อน เพื่อสร้างหรือแก้ไขโปรไฟล์ของรถคันนั้น",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            val vehicleLabel = listOf(identity.make, identity.model, identity.year?.toString())
                .filter { !it.isNullOrBlank() }.joinToString(" ")
            Text(vehicleLabel.ifBlank { "ไม่ทราบรุ่นรถ" }, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it.take(48) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("ชื่อเรียกโปรไฟล์") },
                singleLine = true,
            )
            Choice(
                "รูปแบบปุ่ม Rotary ของรถคันนี้",
                listOf(
                    "default" to "ใช้ค่าทั่วไป",
                    "tab" to "Tab",
                    "vertical" to "แนวตั้ง",
                    "horizontal" to "แนวนอน",
                ),
                rotary,
            ) { rotary = it }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.material3.Button(
                    onClick = {
                        if (profiles.save(identity, displayName, rotary.takeUnless { it == "default" })) revision++
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("บันทึกโปรไฟล์") }
                if (profile != null) {
                    TextButton(onClick = {
                        profiles.delete(identity)
                        revision++
                    }) { Text("ลบโปรไฟล์") }
                }
            }
            Text(
                if (profile == null) "ยังไม่มีโปรไฟล์เฉพาะสำหรับรถคันนี้" else "บันทึกโปรไฟล์แล้ว · ใช้ค่ากับรถคันนี้เท่านั้น",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun VehicleOverrideSection(settings: Settings) {
    val context = LocalContext.current
    val carState by CarData.state.collectAsState()
    val identity = carState.identity
    var revision by remember { mutableIntStateOf(0) }
    val current = remember(identity, revision) {
        identity?.let { VehicleOverrides.userOverrideFor(context, it.make, it.model) }
    }
    var dpi by remember(identity, current?.dpi) { mutableStateOf(current?.dpi?.toString().orEmpty()) }
    var widthMargin by remember(identity, current?.widthMargin) { mutableStateOf(current?.widthMargin?.toString().orEmpty()) }
    var heightMargin by remember(identity, current?.heightMargin) { mutableStateOf(current?.heightMargin?.toString().orEmpty()) }
    var maxHeight by remember(identity, current?.maxHeight) { mutableStateOf(current?.maxHeight?.toString() ?: "default") }
    var fps by remember(identity, current?.prefer60fps) {
        mutableStateOf(current?.prefer60fps?.let { if (it) "on" else "off" } ?: "default")
    }
    var codec by remember(identity, current?.forceH264) {
        mutableStateOf(current?.forceH264?.let { if (it) "on" else "off" } ?: "default")
    }
    var saved by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f), RoundedCornerShape(22.dp))
            .padding(horizontal = 22.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("ปรับแต่งการเชื่อมต่อแยกรายรถ", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(
            "กำหนดความละเอียดและรูปแบบวิดีโอเฉพาะ Head Unit ที่เชื่อมต่ออยู่ ช่องที่เว้นว่างจะใช้ค่าทั่วไป",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (identity == null) {
            Text("เชื่อมต่อกับจอรถก่อน จึงจะตั้งค่าเฉพาะรุ่นได้", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text(listOf(identity.make, identity.model).filter(String::isNotBlank).joinToString(" ").ifBlank { "Head Unit ที่เชื่อมต่อ" },
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = dpi, onValueChange = { dpi = it.filter(Char::isDigit).take(3); saved = false },
                    modifier = Modifier.weight(1f), label = { Text("DPI") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                OutlinedTextField(
                    value = widthMargin, onValueChange = { widthMargin = it.filter(Char::isDigit).take(4); saved = false },
                    modifier = Modifier.weight(1f), label = { Text("ขอบกว้างรวม (px)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
            OutlinedTextField(
                value = heightMargin, onValueChange = { heightMargin = it.filter(Char::isDigit).take(4); saved = false },
                modifier = Modifier.fillMaxWidth(), label = { Text("ขอบสูงรวม (px)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Choice("ความสูงวิดีโอสูงสุด", listOf(
                "default" to "ใช้ค่าทั่วไป", "480" to "480p", "720" to "720p",
                "1080" to "1080p", "1440" to "1440p", "2160" to "2160p",
            ), maxHeight) { maxHeight = it; saved = false }
            Choice("เลือกเฟรมเรต", listOf("default" to "ใช้ค่าทั่วไป", "on" to "เน้น 60 FPS", "off" to "ไม่เน้น 60 FPS"), fps) {
                fps = it; saved = false
            }
            Choice("ตัวถอดรหัสวิดีโอ", listOf("default" to "ใช้ค่าทั่วไป", "on" to "บังคับ H.264", "off" to "ไม่บังคับ H.264"), codec) {
                codec = it; saved = false
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.material3.Button(
                    onClick = {
                        val valid = listOf(dpi to (80..640), widthMargin to (0..2000), heightMargin to (0..2000))
                            .all { (raw, range) -> raw.isBlank() || raw.toIntOrNull()?.let { it in range } == true }
                        if (valid) {
                            val value = VehicleOverride(
                                dpi = dpi.toIntOrNull(), widthMargin = widthMargin.toIntOrNull(),
                                heightMargin = heightMargin.toIntOrNull(),
                                maxHeight = maxHeight.toIntOrNull(),
                                prefer60fps = when (fps) { "on" -> true; "off" -> false; else -> null },
                                forceH264 = when (codec) { "on" -> true; "off" -> false; else -> null },
                            )
                            saved = VehicleOverrides.saveForVehicle(context, identity.make, identity.model, value)
                            if (saved) revision++
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("บันทึกค่า") }
                TextButton(onClick = {
                    dpi = ""; widthMargin = ""; heightMargin = ""; maxHeight = "default"
                    fps = "default"; codec = "default"
                    saved = VehicleOverrides.saveForVehicle(context, identity.make, identity.model, VehicleOverride())
                    if (saved) revision++
                }) { Text("คืนค่าเดิม") }
            }
            Text(
                when {
                    saved -> "บันทึกแล้ว · ให้ตัดการเชื่อมต่อและเชื่อมต่อใหม่เพื่อใช้ค่าที่เปลี่ยน"
                    current != null -> "มีการตั้งค่าเฉพาะสำหรับรถคันนี้"
                    else -> "ยังไม่มีค่าเฉพาะ · ใช้ค่าทั่วไปของแอป"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PhoneScreenPowerSection(settings: Settings) {
    val context = LocalContext.current
    var available by remember { mutableStateOf<Boolean?>(null) }
    var selected by remember { mutableStateOf(settings.phoneScreenPowerMode) }
    LaunchedEffect(context) {
        available = withContext(Dispatchers.IO) {
            AppLauncher(context.applicationContext).hasPrivilegedDisplayAccess()
        }
    }
    val enabled = available == true
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f), shape)
            .padding(horizontal = 22.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("ปิดหน้าจอมือถือ", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(
            when (available) {
                true -> "ควบคุมหน้าจอมือถือจากจอรถ โดยใช้ Root หรือ Shizuku"
                false -> "ต้องมี Root หรือ Shizuku ที่อนุญาต Mereview แล้วจึงจะใช้ตัวเลือกนี้ได้"
                else -> "กำลังตรวจสอบสิทธิ์ Root / Shizuku…"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        listOf(
            Settings.PHONE_SCREEN_POWER_AUTO to "อัตโนมัติ",
            Settings.PHONE_SCREEN_POWER_ON to "เปิดจอมือถือ",
            Settings.PHONE_SCREEN_POWER_OFF to "ปิดจอมือถือ",
        ).forEach { (value, label) ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = LocalCarDimens.current.touchTarget)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = enabled) {
                        selected = value
                        settings.phoneScreenPowerMode = value
                    }
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = selected == value,
                    onClick = {
                        selected = value
                        settings.phoneScreenPowerMode = value
                    },
                    enabled = enabled,
                )
                Text(
                    label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun Choice(title: String, options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f), shape)
            .padding(horizontal = 22.dp, vertical = 18.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            options.forEach { (value, label) -> Pill(label, selected = value == selected, onClick = { onSelect(value) }) }
        }
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = LocalCarDimens.current.touchTarget)
            .clip(shape).background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f), shape)
            .clickable { onChange(!checked) }.padding(horizontal = 22.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
