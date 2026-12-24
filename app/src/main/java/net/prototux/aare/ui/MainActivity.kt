package net.prototux.aare.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings as AndroidSettings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.prototux.aare.DiagLog
import net.prototux.aare.R
import net.prototux.aare.SessionAapLog
import net.prototux.aare.Settings
import net.prototux.aare.SettingsBackup
import net.prototux.aare.service.ServiceReminderScheduler
import net.prototux.aare.UpdateChecker
import net.prototux.aare.audio.CaptureMethod
import net.prototux.aare.audio.CaptureMethods
import net.prototux.aare.transport.wireless.CarCompanion
import net.prototux.aare.audio.CarMicForApps
import net.prototux.aare.car.CarData
import net.prototux.aare.car.DtcCodes
import net.prototux.aare.car.VehicleProfiles
import net.prototux.aare.car.DrivingMode
import net.prototux.aare.car.PhoneLocationFeed
import net.prototux.aare.cert.CertificateDownload
import net.prototux.aare.cert.CertificateStore
import net.prototux.aare.host.AndroidAutoApps
import net.prototux.aare.host.AssistantApp
import net.prototux.aare.host.Assistants
import net.prototux.aare.host.CarAppCatalog
import net.prototux.aare.host.CarAppInfo
import net.prototux.aare.host.GenericAppCatalog
import net.prototux.aare.launch.AppLauncher
import net.prototux.aare.host.GenericAppInfo
import net.prototux.aare.host.CarRuntime
import net.prototux.aare.host.PhoneApp
import net.prototux.aare.host.UnsupportedCarApp
import net.prototux.aare.mirror.MirrorTouchService
import net.prototux.aare.mirror.PhoneScreenDisplayProfile
import net.prototux.aare.service.ProjectionService
import net.prototux.aare.setup.SetupPermissions
import net.prototux.aare.setup.ShizukuSetup
import net.prototux.aare.setup.ShizukuSetupClient
import net.prototux.aare.ui.car.WALLPAPER_NAMES
import net.prototux.aare.ui.theme.PhoneTheme
import rikka.shizuku.Shizuku
import java.text.DateFormat
import kotlin.math.roundToInt
import org.json.JSONObject

/** The phone side: what's connected, what's set up, and the settings. */
private const val EXTRA_REQUEST_MAP_CAPTURE = "request_map_capture"
private const val EXTRA_OPEN_ACCESS = "mereview_open_access"
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        applyDebugExtras(intent)
        setContent { PhoneTheme(dark = isSystemInDarkTheme()) { Surface(Modifier.fillMaxSize()) { Home() } } }
    }

    // singleTask: when AARE is already open, ./headunit.sh's intent arrives here.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_REQUEST_MAP_CAPTURE, false) ||
            intent.getBooleanExtra(EXTRA_OPEN_ACCESS, false)
        ) {
            recreate()
            return
        }
        if (applyDebugExtras(intent)) {
            ProjectionService.startIdleIfEnabled(this)
            recreate() // the settings screen shows the new state
        }
    }

    /** Debug builds only: lets ./headunit.sh switch the head unit server on over adb. Returns true if applied. */
    private fun applyDebugExtras(intent: Intent?): Boolean {
        if (!net.prototux.aare.BuildConfig.DEBUG || intent?.hasExtra("hu_server") != true) return false
        Settings(this).headUnitServer = intent.getBooleanExtra("hu_server", false)
        return true
    }
}

/** Mereview's phone settings destinations. */
private enum class Page(val titleRes: Int, val subtitleRes: Int, val icon: ImageVector) {
    CAR_SCREEN(R.string.setup_page_car_screen_title, R.string.setup_page_car_screen_subtitle, Icons.Rounded.Dashboard),
    APPS(R.string.setup_page_apps_title, R.string.setup_page_apps_subtitle, Icons.Rounded.Apps),
    ASSISTANT(R.string.assistant_settings_title, R.string.assistant_page_subtitle, Icons.Rounded.Mic),
    MESSAGES(R.string.msg_settings_title, R.string.msg_page_subtitle, Icons.Rounded.Forum),
    AUDIO(R.string.audio_settings_title, R.string.audio_page_subtitle, Icons.AutoMirrored.Rounded.VolumeUp),
    PERMISSIONS(R.string.permissions_page_title, R.string.permissions_page_subtitle, Icons.Rounded.Tune),
    CONNECTION(R.string.setup_page_connection_title, R.string.setup_page_connection_subtitle, Icons.Rounded.Bluetooth),
    ADVANCED(R.string.setup_page_advanced_title, R.string.setup_page_advanced_subtitle, Icons.Rounded.Tune),
}

@Composable
private fun Home() {
    val ctx = LocalContext.current
    val settings = remember { Settings(ctx) }
    val certs = remember { CertificateStore(ctx) }
    val state by ProjectionService.state.collectAsState()
    var refresh by remember { mutableIntStateOf(0) }
    var page by remember {
        mutableStateOf(
            when {
                (ctx as? MainActivity)?.intent?.getBooleanExtra(EXTRA_REQUEST_MAP_CAPTURE, false) == true -> Page.AUDIO
                (ctx as? MainActivity)?.intent?.getBooleanExtra(EXTRA_OPEN_ACCESS, false) == true -> Page.AUDIO
                else -> null
            }
        )
    }
    LaunchedEffect(Unit) {
        ProjectionService.startIdleIfEnabled(ctx)
        ProjectionService.probeUsb(ctx)
        ProjectionService.probeWireless(ctx)
        UpdateChecker.refresh(ctx)
    }
    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) refresh++
        }
        lifecycle.lifecycle.addObserver(observer)
        onDispose { lifecycle.lifecycle.removeObserver(observer) }
    }
    BackHandler(enabled = page != null) { page = null }

    AnimatedContent(
        targetState = page,
        label = "mereview-navigation",
        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
    ) { selectedPage ->
        if (selectedPage == null) {
            LazyColumn(
                Modifier.fillMaxSize().systemBarsPadding(),
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                item { Header() }
                item { DashboardHero(state) }
                item {
                    Pill("เปิด TV บนมือถือ", Icons.Rounded.Tv) {
                        ctx.startActivity(Intent(ctx, TvActivity::class.java))
                    }
                }
                item { UpdateBanner() }
                item { Setup(state, refresh, { refresh++ }) { page = it } }
                item {
                    DashboardSectionTitle(
                        title = ctx.getString(R.string.setup_section_connecting),
                        subtitle = ctx.getString(R.string.setup_tagline),
                    )
                }
                Page.entries.chunked(2).forEach { pair ->
                    item {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            pair.forEach { entry ->
                                PageTile(entry, Modifier.weight(1f)) { page = entry }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                item { About() }
            }
        } else {
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                Column(
                    Modifier.fillMaxWidth()
                        .padding(start = 22.dp, end = 22.dp, top = 18.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { page = null },
                            modifier = Modifier.clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.common_back))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.app_name).uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                letterSpacing = 2.sp,
                            )
                            Text(stringResource(selectedPage.titleRes), style = MaterialTheme.typography.headlineSmall)
                        }
                        Box(
                            Modifier.size(42.dp).clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(selectedPage.icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                    Text(
                        stringResource(selectedPage.subtitleRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when (selectedPage) {
                        Page.CAR_SCREEN -> item { CarScreenSettings(settings, refresh) }
                        Page.APPS -> item { AppsCard(settings, refresh) }
                        Page.ASSISTANT -> item { AssistantCard(settings) }
                        Page.MESSAGES -> item { MessageSettings(settings, refresh) }
                        Page.AUDIO -> item { AudioSettings(settings, state, refresh, autoRequestCapture = (ctx as? MainActivity)?.intent?.getBooleanExtra(EXTRA_REQUEST_MAP_CAPTURE, false) == true) { refresh++ } }
                        Page.PERMISSIONS -> item { PermissionSettings(settings, state, refresh, onOpenAudio = { page = Page.AUDIO }) { refresh++ } }
                        Page.CONNECTION -> item { ConnectionSettings(settings, refresh) }
                        Page.ADVANCED -> {
                            item { HeadUnitServerSettings(settings) }
                            item { SettingsBackupCard() }
                            item { CarDataDiagnosticsCard() }
                            item { InputControlsCard(settings) }
                            item { VehicleProfilesCard() }
                            item { CertificatesCard(certs, state) }
                            item { LogCard() }
                        }
                    }
                }
            }
        }
    }
}


/**
 * Live vehicle data and OBD-II diagnostics. This is read-only: it never sends commands to the car.
 * The data source is the existing AAP CarData flow, so it remains empty until a head unit reports it.
 */
@Composable
private fun CarDataDiagnosticsCard() {
    val context = LocalContext.current
    val car by CarData.state.collectAsState()
    var catalogue by remember { mutableStateOf<Map<String, String>?>(null) }
    LaunchedEffect(context) {
        catalogue = runCatching { DtcCodes.Catalogue.load(context) }.getOrNull()
    }
    val dtcs = remember(car.diagnostics?.value, catalogue) {
        car.diagnostics?.value?.let { DtcCodes.describeAll(it, catalogue) }.orEmpty()
    }
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("ข้อมูลรถและรหัสขัดข้อง (Car Data)", style = MaterialTheme.typography.titleLarge)
        Text(
            if (car.connected) {
                listOfNotNull(car.identity?.make, car.identity?.model, car.identity?.year?.toString()).joinToString(" ").ifBlank { "เชื่อมต่อรถแล้ว" }
            } else "รอการเชื่อมต่อกับจอรถ",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        val speedKmh = car.speed?.value?.metersPerSecond?.times(3.6f)
        val lights = car.lights?.value?.let { value ->
            listOfNotNull(
                value.headLights?.let { when (it) { CarData.HeadLights.OFF -> "ปิดไฟ"; CarData.HeadLights.ON -> "ไฟต่ำ"; CarData.HeadLights.HIGH -> "ไฟสูง" } },
                value.turn?.let { when (it) { CarData.Turn.NONE -> null; CarData.Turn.LEFT -> "เลี้ยวซ้าย"; CarData.Turn.RIGHT -> "เลี้ยวขวา" } },
                value.hazard?.takeIf { it }?.let { "ไฟฉุกเฉิน" },
            ).joinToString(" · ").takeIf { it.isNotBlank() }
        }
        val doors = car.doors?.value?.let { if (it.anyOpen) "มีประตู/ฝากระโปรงเปิด" else "ปิดทั้งหมด" }
        val metrics = listOf(
            "ความเร็ว" to speedKmh?.let { "%.1f km/h".format(it) },
            "รอบเครื่องยนต์" to car.rpm?.value?.let { "%.0f RPM".format(it) },
            "เกียร์" to car.gearName,
            "ระยะทางรวม" to car.odometer?.value?.km?.let { "%.1f km".format(it) },
            "ระยะทางทริป" to car.odometer?.value?.tripKm?.let { "%.1f km".format(it) },
            "ระดับน้ำมัน" to car.fuel?.value?.levelPercent?.let { "$it%" },
            "ระยะทางน้ำมันคงเหลือ" to car.fuel?.value?.rangeKm?.let { "$it km" },
            "อุณหภูมิห้องโดยสาร" to car.hvac?.value?.currentC?.let { "%.1f °C".format(it) },
            "อุณหภูมิภายนอก" to car.environment?.value?.temperatureC?.let { "%.1f °C".format(it) },
            "ความกดอากาศ" to car.environment?.value?.pressureKpa?.let { "%.1f kPa".format(it) },
            "องศาเข็มทิศ" to car.compass?.value?.bearingDeg?.let { "%.1f°".format(it) },
            "ค่าตั้ง Cruise Control (ดิบ)" to car.speed?.value?.cruiseSetSpeed?.let { "$it" },
            "แรงดันลมยาง" to car.tirePressuresKpa?.value?.takeIf { it.isNotEmpty() }?.mapIndexed { index, pressure ->
                "ยาง${index + 1} %.0f kPa".format(pressure)
            }?.joinToString(" · "),
            "จำนวนดาวเทียม GPS" to car.satellites?.value?.let { satellite ->
                if (satellite.inView != null) "${satellite.inUse}/${satellite.inView}" else "${satellite.inUse}"
            },
            "ประตู/ฝากระโปรง" to doors,
            "ไฟรถ" to lights,
            "ผู้โดยสาร" to car.passengerPresent?.value?.let { if (it) "ตรวจพบ" else "ไม่พบ" },
            "เบรกมือ" to car.parkingBrake?.value?.let { if (it) "ทำงาน" else "ปลด" },
        )
        val availableMetrics = metrics.filter { it.second != null }
        if (availableMetrics.isEmpty()) {
            Text("รถยังไม่ได้ส่งข้อมูลเซนเซอร์", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            availableMetrics.forEach { (label, value) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text("OBD-II Trouble Codes", style = MaterialTheme.typography.titleMedium)
        when {
            !car.connected -> Text("ข้อมูลจะปรากฏเมื่อเชื่อมต่อรถและได้รับข้อมูลจากระบบ AAP", color = MaterialTheme.colorScheme.onSurfaceVariant)
            car.diagnostics == null -> Text("รถยังไม่ได้ส่งข้อมูลรหัสขัดข้อง", color = MaterialTheme.colorScheme.onSurfaceVariant)
            dtcs.isEmpty() -> Text("ไม่พบรหัสขัดข้องในข้อมูลที่ได้รับ", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> dtcs.forEach { dtc ->
                Column(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(dtc.code, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Text(if (dtc.generic) "Generic" else "Manufacturer", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(dtc.description ?: "กำลังโหลดคำอธิบายรหัส", style = MaterialTheme.typography.bodyMedium)
                    Text("กลุ่ม: ${dtc.family} · Raw: ${dtc.raw}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Text(
            "ข้อมูลเป็นค่าที่รถส่งผ่าน AAP เท่านั้น ความพร้อมใช้งานขึ้นอยู่กับรถและอะแดปเตอร์",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Header() {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(30.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = androidx.compose.ui.res.painterResource(R.drawable.mereview_logo),
            contentDescription = stringResource(R.string.app_name),
            modifier = Modifier.size(62.dp).clip(RoundedCornerShape(21.dp)),
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                stringResource(R.string.app_name).uppercase(),
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
                    letterSpacing = 1.8.sp,
                ),
            )
            Text(
                stringResource(R.string.setup_tagline),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.Rounded.DirectionsCar,
            null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(30.dp),
        )
    }
}

@Composable
private fun DashboardHero(state: ProjectionService.State) {
    val ctx = LocalContext.current
    val connected = state.connected
    val bg = if (connected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(bg).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(54.dp).clip(RoundedCornerShape(18.dp))
                    .background(if (connected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.DirectionsCar,
                    null,
                    tint = if (connected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(29.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    stringResource(R.string.setup_section_connecting).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 1.5.sp,
                )
                Text(
                    if (connected) state.status else stringResource(R.string.notif_status_not_connected),
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            Box(
                Modifier.clip(CircleShape)
                    .background(if (connected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                    .padding(horizontal = 11.dp, vertical = 7.dp),
            ) {
                Text(
                    if (connected) "●" else "○",
                    color = if (connected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.surface,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        val detail = if (connected) {
            listOf(state.transport, state.video, stringResource(R.string.setup_status_certificate, state.certificate))
                .filter { it.isNotBlank() }.joinToString("  •  ")
        } else stringResource(R.string.setup_status_disconnected_hint)
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        state.lastError?.let {
            Text(
                stringResource(R.string.setup_status_last_error, it),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        state.pendingTrust?.let { pending ->
            Text(
                stringResource(R.string.notif_trust_reconnect_suffix, stringResource(R.string.notif_trust_warning)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val trustLabel = stringResource(if (pending.changed) R.string.setup_trust_new_cert else R.string.setup_trust_head_unit)
            Pill(
                stringResource(R.string.setup_trust_fingerprint_suffix, trustLabel, pending.fingerprint.take(16)),
                null,
            ) { ProjectionService.trust(ctx, pending.peerKey, pending.fingerprint) }
        }
        // Keep the dashboard actions stacked so both controls remain visible.
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill(stringResource(R.string.setup_preview_car_screen), Icons.Rounded.Tv) {
                ctx.startActivity(Intent(ctx, CarPreviewActivity::class.java))
            }
            if (connected) {
                Pill("กลับเข้าโหมด Android Auto", Icons.Rounded.DirectionsCar) {
                    ProjectionService.returnToAndroidAuto(ctx)
                    Toast.makeText(ctx, "ส่งคำขอกลับเข้า Android Auto แล้ว", Toast.LENGTH_SHORT).show()
                }
                Pill(stringResource(R.string.setup_disconnect), null) {
                    ProjectionService.stop(ctx)
                }
            }
        }
    }
}

@Composable
private fun DashboardSectionTitle(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PageTile(page: Page, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(16.dp)
            .height(116.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(page.icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(page.titleRes), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(page.subtitleRes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                null,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(20.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

/** A quiet warning when a newer release is on GitHub: tap to view it, or dismiss it. No popup. */
@Composable
private fun UpdateBanner() {
    val ctx = LocalContext.current
    val update by UpdateChecker.available.collectAsState()
    update?.let { u ->
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.tertiaryContainer)
                .clickable { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.url))) }
                .padding(start = 18.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.SystemUpdate, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.update_available_title, u.version), style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onTertiaryContainer)
                Text(stringResource(R.string.update_available_subtitle, net.prototux.aare.BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
            }
            IconButton(onClick = { UpdateChecker.dismiss(ctx) }) {
                Icon(Icons.Rounded.Close, stringResource(R.string.common_dismiss), tint = MaterialTheme.colorScheme.onTertiaryContainer)
            }
        }
    }
}

@Composable
private fun StatusCard(state: ProjectionService.State) {
    val ctx = LocalContext.current
    val bg = if (state.connected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(bg).padding(24.dp)) {
        Text(if (state.connected) state.status else stringResource(R.string.notif_status_not_connected), style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        val certLabel = stringResource(R.string.setup_status_certificate, state.certificate)
        val disconnectedHint = stringResource(R.string.setup_status_disconnected_hint)
        val detail = when {
            state.connected -> listOf(state.transport, state.video, certLabel).filter { it.isNotBlank() }.joinToString("\n")
            else -> disconnectedHint
        }
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        state.lastError?.let {
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.setup_status_last_error, it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        // The same Trust as the notification's, for when notifications are off.
        state.pendingTrust?.let { p ->
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.notif_trust_reconnect_suffix, stringResource(R.string.notif_trust_warning)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            val trustLabel = stringResource(if (p.changed) R.string.setup_trust_new_cert else R.string.setup_trust_head_unit)
            Pill(stringResource(R.string.setup_trust_fingerprint_suffix, trustLabel, p.fingerprint.take(16)), null) { ProjectionService.trust(ctx, p.peerKey, p.fingerprint) }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(stringResource(R.string.setup_preview_car_screen), Icons.Rounded.Tv) { ctx.startActivity(Intent(ctx, CarPreviewActivity::class.java)) }
            if (state.connected) Pill(stringResource(R.string.setup_disconnect), null) { ProjectionService.stop(ctx) }
        }
    }
}

@Composable
private fun Pill(label: String, icon: ImageVector?, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.primary).clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
        Text(label, color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelLarge)
    }
}

// ---------------------------------------------------------------- setup checklist

@Composable
private fun Setup(state: ProjectionService.State, refresh: Int, recheck: () -> Unit, open: (Page) -> Unit) {
    val ctx = LocalContext.current
    fun granted(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
    val activity = ctx as? android.app.Activity
    val settings = remember { Settings(ctx) }
    fun rationale(p: String) = activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, p)
    // The rationale of each permission just before the request, and the ones asked for in an earlier one.
    var rationaleBefore by remember { mutableStateOf(emptySet<String>()) }
    var askedBefore by remember { mutableStateOf(emptySet<String>()) }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        recheck()
        // Denied twice, a permission is no longer asked for: the request answers at once and the row
        // would seem dead, so open AARE's system settings to grant it there.
        val blocked = activity != null && result.filterValues { !it }.keys.any {
            permissionBlocked(it in rationaleBefore, rationale(it), it in askedBefore)
        }
        if (blocked) ctx.startSafely(appDetails(ctx))
    }
    val runtimePerms = SetupPermissions.forSdk(Build.VERSION.SDK_INT)
    @Suppress("UNUSED_EXPRESSION") refresh
    val perms = runtimePerms.all(::granted)
    val notificationAccess = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
    val audio = CaptureMethods.audioPolicyAvailable(ctx) || CaptureMethods.shizukuAvailable() || CaptureMethods.rootAvailable(ctx) || state.audioCapture
    var grantResult by remember { mutableStateOf<List<ShizukuSetupClient.Item>?>(null) }
    grantResult?.let { ShizukuGrantResult(it) { grantResult = null } }
    if (perms && notificationAccess && audio) return

    val scope = rememberCoroutineScope()
    var granting by remember { mutableStateOf(false) }
    Section(stringResource(R.string.setup_finish_title)) {
        if ((!perms || !notificationAccess) && ShizukuSetupClient.available()) {
            Check(stringResource(R.string.shizuku_setup_title),
                stringResource(if (granting) R.string.shizuku_setup_working else R.string.shizuku_setup_subtitle), false) {
                if (granting) return@Check
                granting = true
                scope.launch {
                    val result = withContext(Dispatchers.IO) { ShizukuSetupClient(ctx).grantAll() }
                    granting = false
                    if (result == null) Toast.makeText(ctx, R.string.shizuku_setup_helper_failed, Toast.LENGTH_LONG).show()
                    else grantResult = result
                    recheck()
                }
            }
        }
        Check(stringResource(R.string.setup_check_permissions_title), stringResource(R.string.setup_check_permissions_subtitle), perms) {
            open(Page.PERMISSIONS)
        }
        Check(stringResource(R.string.setup_check_notification_access_title), stringResource(R.string.setup_check_notification_access_subtitle), notificationAccess) {
            ctx.startSafely(Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS), appDetails(ctx))
        }
        Check(stringResource(R.string.audio_settings_title), stringResource(R.string.setup_check_audio_subtitle), audio) { open(Page.AUDIO) }
    }
}

/** รายงานผลการให้สิทธิ์แต่ละรายการผ่าน Shizuku */
@Composable
private fun ShizukuGrantResult(items: List<ShizukuSetupClient.Item>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.shizuku_setup_result_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (items.isEmpty()) Text(stringResource(R.string.shizuku_setup_nothing_to_grant))
                items.forEach { item ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (item.ok) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null, Modifier.size(20.dp),
                            tint = if (item.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(item.label, style = MaterialTheme.typography.bodyMedium)
                            if (!item.ok) Text(stringResource(R.string.shizuku_setup_not_granted, item.detail),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_ok)) } },
    )
}

@Composable
private fun Check(title: String, subtitle: String, done: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(enabled = !done, onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null,
            tint = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!done) Text(stringResource(R.string.setup_action_set_up), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
    }
}

/**
 * Whether a permission the request just denied can no longer be asked for (main setup row). Since Android 11,
 * backing out of the dialog also denies with no rationale, as before any request: so it counts as refused for
 * good only if the rationale went from shown to gone (refused a second time), or it was asked for in an earlier
 * request and still has none (blocked back then).
 */
internal fun permissionBlocked(rationaleBefore: Boolean, rationaleAfter: Boolean, askedBefore: Boolean): Boolean =
    !rationaleAfter && (rationaleBefore || askedBefore)

/** AARE's page in the system settings, where every permission and access can be granted by hand. */
private fun appDetails(ctx: Context) =
    Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))

/**
 * Opens a settings screen or a link. Some phones lack the screen (Go builds and OEM ROMs drop some)
 * or have no browser: then [fallback] opens instead, or a short message, rather than a crash. No
 * resolveActivity() check first: package visibility hides browsers from it without a <queries> entry.
 */
private fun Context.startSafely(intent: Intent, fallback: Intent? = null) {
    val opened = listOfNotNull(intent, fallback).any { runCatching { startActivity(it) }.isSuccess }
    if (!opened) Toast.makeText(this, R.string.setup_nothing_to_open, Toast.LENGTH_SHORT).show()
}

// ---------------------------------------------------------------- settings

@Composable
private fun ConnectionSettings(settings: Settings, refresh: Int) {
    val ctx = LocalContext.current
    var wireless by remember { mutableStateOf(settings.wireless) }
    var wirelessCompat by remember { mutableStateOf(settings.wirelessCompatMode) }
    var checkUpdates by remember { mutableStateOf(settings.checkUpdates) }
    var fps60 by remember { mutableStateOf(settings.prefer60fps) }
    var maxH by remember { mutableIntStateOf(settings.maxVideoHeight) }
    var resume by remember { mutableStateOf(settings.resumeMedia) }
    var autoPair by remember { mutableStateOf(settings.autoPairCarBluetooth) }
    var btAddress by remember { mutableStateOf(settings.phoneBluetoothAddress) }
    var companionCars by remember { mutableStateOf(CarCompanion.cars(ctx)) }
    var companionMessage by remember { mutableStateOf<String?>(null) }
    val companionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        companionCars = CarCompanion.cars(ctx)
    }
    var cars by remember { mutableStateOf(settings.knownCars) }
    var carGps by remember { mutableStateOf(settings.carGpsForPhone) }
    val pinned = remember { net.prototux.aare.PinnedHeadUnits(ctx) }
    var pins by remember { mutableStateOf(pinned.all) }
    // A head unit trusted from the notification while this screen is open shows up right away.
    DisposableEffect(pinned) { onDispose(pinned.listen { pins = pinned.all }) }
    // Read here, not in the Section's lambda, so coming back from Developer options re-checks it.
    @Suppress("UNUSED_EXPRESSION") refresh
    val mockAllowed = PhoneLocationFeed.allowed(ctx)
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        AndroidAutoCard(refresh)
        Section(stringResource(R.string.setup_section_connecting)) {
            Toggle(stringResource(R.string.setup_toggle_wireless_title), stringResource(R.string.setup_toggle_wireless_subtitle), wireless) { wireless = it; settings.wireless = it; if (it) ProjectionService.probeWireless(ctx) }
            Toggle(stringResource(R.string.setup_toggle_resume_music_title), stringResource(R.string.setup_toggle_resume_music_subtitle), resume) { resume = it; settings.resumeMedia = it }
            Spacer(Modifier.height(8.dp))
            Choices(stringResource(R.string.setup_choice_wireless_compat), listOf(
                Settings.WIRELESS_COMPAT_AUTO to stringResource(R.string.setup_choice_wireless_compat_auto),
                Settings.WIRELESS_COMPAT_ON to stringResource(R.string.setup_choice_wireless_compat_on),
                Settings.WIRELESS_COMPAT_OFF to stringResource(R.string.setup_choice_wireless_compat_off),
            ), wirelessCompat) { wirelessCompat = it; settings.wirelessCompatMode = it }
            Text(stringResource(R.string.setup_choice_wireless_compat_subtitle), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = {
                settings.forgetWirelessProfiles()
                Toast.makeText(ctx, R.string.setup_wireless_compat_forgotten, Toast.LENGTH_SHORT).show()
            }) { Text(stringResource(R.string.setup_wireless_compat_forget)) }
            Toggle(stringResource(R.string.setup_toggle_auto_pair_title), stringResource(R.string.setup_toggle_auto_pair_subtitle), autoPair) {
                autoPair = it
                settings.autoPairCarBluetooth = it
            }
            OutlinedTextField(
                value = btAddress,
                onValueChange = { btAddress = it; settings.phoneBluetoothAddress = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.setup_bt_address_label)) },
                supportingText = { Text(stringResource(R.string.setup_bt_address_hint)) },
                singleLine = true,
            )
        }
        if (CarCompanion.supported(ctx)) {
            Section(stringResource(R.string.setup_section_companion_cars)) {
                Text(stringResource(R.string.setup_companion_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val lastAddress = settings.lastWirelessAddress
                if (lastAddress.isNotBlank() && companionCars.none { it.address.equals(lastAddress, true) }) {
                    TextButton(onClick = {
                        companionMessage = null
                        CarCompanion.associate(ctx, lastAddress, onPending = { sender ->
                            companionLauncher.launch(IntentSenderRequest.Builder(sender).build())
                        }, onDone = { ok, error ->
                            companionCars = CarCompanion.cars(ctx)
                            companionMessage = if (ok) ctx.getString(R.string.setup_companion_added)
                                else ctx.getString(R.string.setup_companion_failed, error.orEmpty())
                        })
                    }) { Text(stringResource(R.string.setup_companion_add_last, lastAddress)) }
                }
                companionCars.forEach { car ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(car.name, style = MaterialTheme.typography.bodyMedium)
                            Text(car.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = {
                            CarCompanion.remove(ctx, car)
                            companionCars = CarCompanion.cars(ctx)
                        }) { Text(stringResource(R.string.setup_action_forget)) }
                    }
                }
                companionMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
        Section(stringResource(R.string.setup_section_updates)) {
            Toggle(stringResource(R.string.setup_toggle_updates_title), stringResource(R.string.setup_toggle_updates_subtitle), checkUpdates) {
                checkUpdates = it; settings.checkUpdates = it; UpdateChecker.refresh(ctx)
            }
        }
        Section(stringResource(R.string.setup_section_location)) {
            Toggle(stringResource(R.string.setup_toggle_car_gps_title), stringResource(R.string.setup_toggle_car_gps_subtitle), carGps) {
                carGps = it; settings.carGpsForPhone = it
            }
            if (carGps) Check(stringResource(R.string.setup_check_mock_location_title), stringResource(R.string.setup_check_mock_location_subtitle), mockAllowed) {
                ctx.startSafely(Intent(AndroidSettings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS), appDetails(ctx))
            }
        }
        Section(stringResource(R.string.setup_section_video)) {
            Toggle(stringResource(R.string.setup_toggle_60fps_title), stringResource(R.string.setup_toggle_60fps_subtitle), fps60) { fps60 = it; settings.prefer60fps = it }
            Choices(stringResource(R.string.setup_choice_max_resolution), listOf(480, 720, 1080, 1440).map { "$it" to "${it}p" }, "$maxH") {
                maxH = it.toInt(); settings.maxVideoHeight = maxH
            }
            Text(stringResource(R.string.setup_hint_lower_resolution), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Section(stringResource(R.string.setup_section_your_cars)) {
            if (cars.isEmpty()) Text(stringResource(R.string.setup_cars_empty), style = MaterialTheme.typography.bodyMedium)
            cars.entries.sortedByDescending { it.value }.forEach { (name, time) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.DirectionsCar, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.bodyLarge)
                        Text(stringResource(R.string.setup_car_last_connected, DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(time)),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { settings.forgetCar(name); cars = settings.knownCars }) { Text(stringResource(R.string.setup_action_forget)) }
                }
            }
        }
        Section(stringResource(R.string.setup_section_trusted_head_units)) {
            Text(stringResource(R.string.setup_trusted_head_units_hint),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (pins.isEmpty()) Text(stringResource(R.string.setup_trusted_head_units_empty), style = MaterialTheme.typography.bodyMedium)
            pins.entries.sortedBy { it.key }.forEach { (key, shas) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(headUnitLabel(ctx, key), style = MaterialTheme.typography.bodyLarge)
                        // stringResource can't run inside joinToString's lambda: get the template once, format each.
                        val fpTemplate = stringResource(R.string.setup_sha256_fingerprint)
                        Text(shas.joinToString { fpTemplate.format(it.take(16)) }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { pinned.forget(key); pins = pinned.all }) { Text(stringResource(R.string.setup_action_forget)) }
                }
            }
        }
    }
}

/** Android Auto can answer the same head unit: disable/enable it with Shizuku, never uninstall or clear its data. */
@Composable
private fun AndroidAutoCard(refresh: Int) {
    val ctx = LocalContext.current
    val client = remember { ShizukuSetupClient(ctx) }
    var changed by remember { mutableIntStateOf(0) }
    val state = remember(refresh, changed) { client.androidAutoState() }
    if (state == ShizukuSetup.AndroidAutoState.NOT_INSTALLED) return
    val shizuku = ShizukuSetupClient.available()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf(false) }
    fun setEnabled(enabled: Boolean) {
        busy = true
        failure = null
        scope.launch {
            failure = withContext(Dispatchers.IO) { client.setAndroidAutoEnabled(enabled) }
            busy = false
            changed++
        }
    }
    Section(stringResource(R.string.aa_section_title)) {
        val enabled = state == ShizukuSetup.AndroidAutoState.ENABLED
        Text(stringResource(if (enabled) R.string.aa_state_enabled else R.string.aa_state_disabled), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(12.dp))
        when {
            busy -> Text(stringResource(R.string.aa_working), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            !shizuku -> {
                Text(stringResource(R.string.aa_needs_shizuku), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = {
                    ctx.startSafely(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ShizukuSetup.ANDROID_AUTO, null)))
                }) { Text(stringResource(R.string.aa_app_info)) }
            }
            enabled -> Pill(stringResource(R.string.aa_action_disable), null) { confirm = true }
            else -> Pill(stringResource(R.string.aa_action_enable), null) { setEnabled(true) }
        }
        failure?.let {
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.aa_failed, it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.aa_confirm_title)) },
        text = { Text(stringResource(R.string.aa_confirm_text)) },
        confirmButton = { TextButton(onClick = { confirm = false; setEnabled(false) }) { Text(stringResource(R.string.aa_confirm_action)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.common_cancel)) } },
    )
}

/** A trusted head unit's key as the user knows it: the paired car's name, the USB accessory, or the developer server. */
@android.annotation.SuppressLint("MissingPermission") // wrapped: without BLUETOOTH_CONNECT the address is shown
private fun headUnitLabel(ctx: android.content.Context, key: String): String = when {
    key == "tcp" -> ctx.getString(R.string.huserver_label)
    key.startsWith("usb:") -> key.removePrefix("usb:").replace('|', ' ').trim().ifBlank { key }
    else -> runCatching { ctx.getSystemService(android.bluetooth.BluetoothManager::class.java)?.adapter?.getRemoteDevice(key)?.name }.getOrNull() ?: key
}

/** Android Auto's developer "head unit server": for the desktop head unit and other test tools. */
@Composable
private fun HeadUnitServerSettings(settings: Settings) {
    val ctx = LocalContext.current
    var huServer by remember { mutableStateOf(settings.headUnitServer) }
    var lan by remember { mutableStateOf(settings.headUnitServerLan) }
    // The service switches the LAN option off when a session ends: pick that up.
    val connected = ProjectionService.state.collectAsState().value.connected
    LaunchedEffect(connected) { lan = settings.headUnitServerLan }
    var lanOnce by remember { mutableStateOf(settings.headUnitServerLanOnce) }
    var mirror by remember { mutableStateOf(settings.headUnitServerMirror) }
    Section(stringResource(R.string.huserver_label)) {
        Toggle(stringResource(R.string.huserver_label), stringResource(R.string.huserver_toggle_subtitle), huServer) {
            huServer = it; settings.headUnitServer = it
            // Off only closes the listener: the service stays for a session, a wireless attempt or the
            // audio consent, and goes away by itself when it has nothing left.
            ProjectionService.startIdleIfEnabled(ctx)
        }
        if (huServer) Toggle(stringResource(R.string.huserver_toggle_network_title), stringResource(R.string.huserver_toggle_network_subtitle), lan) {
            lan = it; settings.headUnitServerLan = it
            ProjectionService.startIdleIfEnabled(ctx)
        }
        if (huServer) Toggle(stringResource(R.string.huserver_toggle_lanonce_title), stringResource(R.string.huserver_toggle_lanonce_subtitle), lanOnce) {
            lanOnce = it; settings.headUnitServerLanOnce = it
        }
        if (huServer) Toggle(stringResource(R.string.huserver_toggle_mirror_title), stringResource(R.string.huserver_toggle_mirror_subtitle), mirror) {
            mirror = it; settings.headUnitServerMirror = it
        }
    }
}

@Composable
private fun MessageSettings(settings: Settings, refresh: Int) {
    val ctx = LocalContext.current
    var banners by remember { mutableStateOf(settings.messageBanners) }
    var groups by remember { mutableStateOf(settings.groupMessages) }
    var aloud by remember { mutableStateOf(settings.readMessagesAloud) }
    var dnd by remember { mutableStateOf(settings.dndWhileDriving) }
    var autoReply by remember { mutableStateOf(settings.autoReply) }
    var replyText by remember { mutableStateOf(settings.autoReplyText) }
    @Suppress("UNUSED_EXPRESSION") refresh
    val access = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
    Section(stringResource(R.string.msg_settings_title)) {
        if (!access) Check(stringResource(R.string.setup_check_notification_access_title), stringResource(R.string.msg_check_notification_access_subtitle), false) {
            ctx.startSafely(Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS), appDetails(ctx))
        }
        Toggle(stringResource(R.string.msg_toggle_banners_title), stringResource(R.string.msg_toggle_banners_subtitle), banners) { banners = it; settings.messageBanners = it }
        Toggle(stringResource(R.string.msg_toggle_group_title), stringResource(R.string.msg_toggle_group_subtitle), groups) { groups = it; settings.groupMessages = it }
        Toggle(stringResource(R.string.msg_toggle_read_aloud_title), stringResource(R.string.msg_toggle_read_aloud_subtitle), aloud) { aloud = it; settings.readMessagesAloud = it }
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.msg_hint_apps),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Section(stringResource(R.string.msg_section_while_driving)) {
        Toggle(stringResource(R.string.msg_toggle_dnd_title), stringResource(R.string.msg_toggle_dnd_subtitle), dnd) {
            dnd = it; settings.dndWhileDriving = it
        }
        if (dnd) Check(stringResource(R.string.msg_check_dnd_access_title), stringResource(R.string.msg_check_dnd_access_subtitle), DrivingMode.accessGranted(ctx)) {
            ctx.startSafely(Intent(AndroidSettings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS), appDetails(ctx))
        }
        Toggle(stringResource(R.string.msg_toggle_autoreply_title), stringResource(R.string.msg_toggle_autoreply_subtitle), autoReply) {
            autoReply = it; settings.autoReply = it
        }
        if (autoReply) OutlinedTextField(replyText, { replyText = it; settings.autoReplyText = it }, Modifier.fillMaxWidth().padding(top = 8.dp),
            label = { Text(stringResource(R.string.msg_autoreply_field_label)) }, singleLine = true)
    }
    }
}

@Composable
private fun Toggle(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun CarScreenSettings(settings: Settings, refresh: Int) {
    val ctx = LocalContext.current
    var theme by remember { mutableStateOf(settings.carTheme) }
    var rail by remember { mutableStateOf(settings.railPosition) }
    var phoneScreen by remember { mutableStateOf(settings.phoneScreen) }
    var darkBar by remember { mutableStateOf(settings.darkBar) }
    var passenger by remember { mutableStateOf(settings.ignoreDriving) }
    var weather by remember { mutableStateOf(settings.showWeather) }
    var wallpaper by remember { mutableStateOf(settings.wallpaper) }
    val scope = rememberCoroutineScope()
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { saveWallpaper(ctx, uri) }
            if (ok) {
                // Through "none", so the car reloads the photo even if one was already set.
                settings.wallpaper = "none"; settings.wallpaper = Settings.WALLPAPER_CUSTOM
                wallpaper = Settings.WALLPAPER_CUSTOM
            } else {
                Toast.makeText(ctx, R.string.setup_wallpaper_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }
    var calendar by remember { mutableStateOf(settings.showCalendar) }
    var compactRail by remember { mutableStateOf(settings.railCompact) }
    var railSpacing by remember { mutableStateOf(settings.railSpacingDp) }
    var showClock by remember { mutableStateOf(settings.railShowClock) }
    var showPhoneStatus by remember { mutableStateOf(settings.railShowPhoneStatus) }
    var showRailNotifications by remember { mutableStateOf(settings.railShowNotifications) }
    var mediaFirst by remember { mutableStateOf(settings.dashboardMediaFirst) }
    var mapAlwaysBig by remember { mutableStateOf(settings.dashboardMapAlwaysBig) }
    @Suppress("UNUSED_EXPRESSION") refresh
    val touch = AndroidSettings.Secure.getString(ctx.contentResolver, AndroidSettings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        .split(':').any { ComponentName.unflattenFromString(it) == ComponentName(ctx, MirrorTouchService::class.java) }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Section(stringResource(R.string.setup_section_look)) {
            Choices(stringResource(R.string.setup_choice_colors), listOf(Settings.THEME_AUTO to stringResource(R.string.setup_choice_colors_auto), Settings.THEME_DARK to stringResource(R.string.setup_choice_dark), Settings.THEME_LIGHT to stringResource(R.string.setup_choice_light)), theme) {
                theme = it; settings.carTheme = it
            }
            Spacer(Modifier.height(12.dp))
            Choices(stringResource(R.string.setup_choice_bar), listOf(Settings.RAIL_AUTO to stringResource(R.string.setup_choice_bar_auto), Settings.RAIL_LEFT to stringResource(R.string.setup_choice_left), Settings.RAIL_RIGHT to stringResource(R.string.setup_choice_right), Settings.RAIL_BOTTOM to stringResource(R.string.setup_choice_bottom)), rail) {
                rail = it; settings.railPosition = it
            }
            Toggle(stringResource(R.string.setup_toggle_dark_bar_title), stringResource(R.string.setup_toggle_dark_bar_subtitle), darkBar) { darkBar = it; settings.darkBar = it }
        }
        Section("Rail และ Widgets") {
            Toggle("โหมด Compact", "ลดขนาดปุ่มและระยะห่างบน Rail โดยคงพื้นที่สัมผัสขั้นต่ำ", compactRail) {
                compactRail = it; settings.railCompact = it
            }
            Choices("ระยะห่างแอปบน Rail", listOf("8" to "8 dp", "12" to "12 dp", "16" to "16 dp"), railSpacing.toString()) {
                railSpacing = it.toInt(); settings.railSpacingDp = railSpacing
            }
            Toggle("แสดงนาฬิกา", "แสดงเวลาในแถบสถานะของหน้าจอรถ", showClock) {
                showClock = it; settings.railShowClock = it
            }
            Toggle("แสดงสถานะมือถือ", "แสดงไอคอนสถานะเครือข่ายและแบตเตอรี่", showPhoneStatus) {
                showPhoneStatus = it; settings.railShowPhoneStatus = it
            }
            Toggle("แสดงการแจ้งเตือน", "แสดงปุ่มศูนย์การแจ้งเตือนบน Rail และ Dashboard", showRailNotifications) {
                showRailNotifications = it; settings.railShowNotifications = it
            }
        }
        Section(stringResource(R.string.setup_section_dashboard)) {
            Toggle("Map always big", "ให้การ์ดแผนที่มีพื้นที่มากกว่าการ์ดอื่น", mapAlwaysBig) {
                mapAlwaysBig = it; settings.dashboardMapAlwaysBig = it
            }
            Choices("ลำดับการ์ด Dashboard", listOf("map" to "แผนที่ก่อน", "media" to "เพลงก่อน"), if (mediaFirst) "media" else "map") {
                mediaFirst = it == "media"; settings.dashboardMediaFirst = mediaFirst
            }
            Choices(stringResource(R.string.setup_choice_wallpaper), listOf("none" to stringResource(R.string.setup_wallpaper_none)) + WALLPAPER_NAMES.map { it to it.replaceFirstChar(Char::uppercase) } +
                listOf(Settings.WALLPAPER_CUSTOM to stringResource(R.string.setup_wallpaper_photo)), wallpaper) { choice ->
                if (choice == Settings.WALLPAPER_CUSTOM) photoPicker.launch("image/*")
                else { wallpaper = choice; settings.wallpaper = choice }
            }
            Spacer(Modifier.height(8.dp))
            Toggle(stringResource(R.string.setup_toggle_weather_title), stringResource(R.string.setup_toggle_weather_subtitle), weather) {
                weather = it; settings.showWeather = it
            }
            Toggle(stringResource(R.string.setup_toggle_calendar_title), stringResource(R.string.setup_toggle_calendar_subtitle), calendar) {
                calendar = it; settings.showCalendar = it
            }
        }
        Section(stringResource(R.string.setup_section_driving)) {
            Toggle(stringResource(R.string.setup_toggle_passenger_title), stringResource(R.string.setup_toggle_passenger_subtitle), passenger) {
                passenger = it; settings.ignoreDriving = it
            }
        }
        Section(stringResource(R.string.phone_section_title)) {
            Toggle(stringResource(R.string.phone_toggle_enable_title), stringResource(R.string.phone_toggle_enable_subtitle), phoneScreen) {
                phoneScreen = it; settings.phoneScreen = it
            }
            if (phoneScreen) {
                Check(stringResource(R.string.phone_check_touch_title), stringResource(R.string.phone_check_touch_subtitle), touch) {
                    ctx.startSafely(Intent(AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS), appDetails(ctx))
                }
                Text(stringResource(R.string.phone_hint_touch_capture),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Copies the chosen photo into AARE's files, at most 1920 pixels on its longest side, as the car's wallpaper. */
private fun saveWallpaper(context: android.content.Context, uri: Uri): Boolean {
    // Written to a temporary file and renamed over the current one only once complete, so a photo
    // that can't be read or written (a full disk) leaves the current wallpaper alone.
    val tmp = java.io.File(context.filesDir, Settings.WALLPAPER_FILE + ".tmp")
    val ok = runCatching {
        val bmp = decodeWallpaper(context, uri, 1920)
        tmp.outputStream().use { check(bmp.compress(Bitmap.CompressFormat.JPEG, 90, it)) }
        check(tmp.renameTo(java.io.File(context.filesDir, Settings.WALLPAPER_FILE)))
    }.isSuccess
    if (!ok) tmp.delete()
    return ok
}

/**
 * Decodes [uri] upright (cameras store portrait photos sideways with an EXIF orientation tag) and
 * already scaled down towards [maxPx], so a 200 MP photo is never decoded at full size.
 */
private fun decodeWallpaper(context: android.content.Context, uri: Uri, maxPx: Int): Bitmap {
    val resolver = context.contentResolver
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        // ImageDecoder applies the EXIF orientation itself.
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE // compress() needs a software bitmap
            val (w, h) = info.size.width to info.size.height
            val scale = maxPx.toFloat() / maxOf(w, h)
            if (scale < 1f) decoder.setTargetSize((w * scale).roundToInt().coerceAtLeast(1), (h * scale).roundToInt().coerceAtLeast(1))
        }
    }
    // Android 8: a power-of-two sample size, then the exact scale and the EXIF rotation in one matrix.
    // Each pass opens its own stream: a content stream can be read only once.
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxPx) sample *= 2
    val src = resolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
        ?: error("can't decode the photo")
    val orientation = runCatching {
        resolver.openInputStream(uri)!!.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    val scale = minOf(1f, maxPx.toFloat() / maxOf(src.width, src.height))
    val m = Matrix().apply {
        postScale(scale, scale)
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { postRotate(90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { postRotate(-90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(-90f)
        }
    }
    val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    if (out !== src) src.recycle()
    return out
}

/** Car audio: the capture methods, best first, and what each needs. */
@Composable
private fun AudioSettings(settings: Settings, state: ProjectionService.State, refresh: Int, autoRequestCapture: Boolean = false, recheck: () -> Unit) {
    val ctx = LocalContext.current
    var enabled by remember { mutableStateOf(settings.carAudio) }
    var carMic by remember { mutableStateOf(settings.carMicForPhoneApps) }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == android.app.Activity.RESULT_OK && r.data != null) ProjectionService.giveAudioConsent(ctx, r.resultCode, r.data!!)
        (ctx as? MainActivity)?.intent?.removeExtra(EXTRA_REQUEST_MAP_CAPTURE)
        recheck()
    }
    fun requestCaptureConsent() {
        val mpm = ctx.getSystemService(MediaProjectionManager::class.java)
        consent.launch(if (Build.VERSION.SDK_INT >= 34) mpm.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
            else mpm.createScreenCaptureIntent())
    }
    LaunchedEffect(autoRequestCapture) { if (autoRequestCapture) requestCaptureConsent() }
    
    DisposableEffect(Unit) {
        val l = Shizuku.OnRequestPermissionResultListener { _, _ -> recheck() }
        runCatching { Shizuku.addRequestPermissionResultListener(l) }
        onDispose { runCatching { Shizuku.removeRequestPermissionResultListener(l) } }
    }
    @Suppress("UNUSED_EXPRESSION") refresh
    val policy = CaptureMethods.audioPolicyAvailable(ctx)
    val shizuku = CaptureMethods.shizukuAvailable()
    val shizukuAsk = CaptureMethods.shizukuNeedsPermission()
    val root = CaptureMethods.rootAvailable(ctx)
    val best = when {
        root -> CaptureMethod.ROOT_POLICY
        policy -> CaptureMethod.AUDIO_POLICY
        shizuku -> CaptureMethod.SHIZUKU_POLICY
        state.audioCapture -> CaptureMethod.PLAYBACK_CAPTURE
        else -> null
    }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Section(stringResource(R.string.audio_settings_title)) {
            Toggle(stringResource(R.string.audio_toggle_enable_title), stringResource(R.string.audio_toggle_enable_subtitle), enabled) {
                enabled = it; settings.carAudio = it
            }
            Spacer(Modifier.height(4.dp))
            Text(best?.let { stringResource(R.string.audio_using_method, it.label) } ?: stringResource(R.string.audio_no_method),
                style = MaterialTheme.typography.bodyMedium, color = if (best == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        }
        Section(stringResource(R.string.audio_section_methods)) {
            Check(CaptureMethod.AUDIO_POLICY.label,
                if (policy) stringResource(R.string.audio_policy_ready)
                else stringResource(R.string.audio_policy_not_ready),
                policy) {
                ctx.startSafely(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/prototux/AARE#car-audio")))
            }
            Check(CaptureMethod.SHIZUKU.label,
                when {
                    shizuku -> stringResource(R.string.audio_shizuku_ready)
                    root -> stringResource(R.string.audio_root_ready)
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.S -> stringResource(R.string.audio_shizuku_needs_android12)
                    shizukuAsk -> stringResource(R.string.audio_shizuku_tap_allow)
                    else -> stringResource(R.string.audio_shizuku_or_root_hint)
                },
                shizuku || root) {
                when {
                    shizukuAsk -> runCatching { Shizuku.requestPermission(SHIZUKU_REQUEST) }
                    shizuku || root -> Unit
                    // Check for root (prompts su on a rooted phone); otherwise point to Shizuku.
                    else -> CaptureMethods.checkRoot { granted ->
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            if (granted) { settings.rootAudio = true; recheck() }
                            else ctx.startSafely(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")))
                        }
                    }
                }
            }
            Check(CaptureMethod.PLAYBACK_CAPTURE.label,
                if (state.audioCapture) stringResource(R.string.audio_playback_ready)
                else stringResource(R.string.audio_playback_not_ready),
                state.audioCapture) {
                requestCaptureConsent()
            }
        }
        Section(stringResource(R.string.audio_section_car_mic)) {
            Toggle(
                stringResource(R.string.audio_toggle_car_mic_title),
                stringResource(R.string.audio_toggle_car_mic_subtitle),
                carMic,
            ) {
                carMic = it
                settings.carMicForPhoneApps = it
            }
            if (carMic) {
                val ready = CarMicForApps.available()
                Text(
                    stringResource(when {
                        ready -> R.string.audio_car_mic_ready
                        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q -> R.string.audio_car_mic_needs_android10
                        else -> R.string.audio_car_mic_needs_shizuku
                    }),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}


/**
 * One place to inspect and manage every user-grantable access Mereview uses.
 *
 * Android does not let an app silently revoke its own runtime or special permissions.
 * Enabling requests the permission; disabling opens the relevant system/Shizuku manager
 * so the user can actually revoke it there. The switch always reflects the OS state.
 */
@Composable
private fun PermissionSettings(
    settings: Settings,
    state: ProjectionService.State,
    refresh: Int,
    onOpenAudio: () -> Unit,
    recheck: () -> Unit,
) {
    val ctx = LocalContext.current
    val runtimePermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { recheck() }
    @Suppress("UNUSED_EXPRESSION") refresh

    data class RuntimeAccess(val permission: String, val title: String, val detail: String)
    val runtime = buildList {
        add(RuntimeAccess(Manifest.permission.RECORD_AUDIO, "ไมโครโฟน", "ใช้รับเสียงพูดและฟังก์ชันเสียง"))
        add(RuntimeAccess(Manifest.permission.ACCESS_COARSE_LOCATION, "ตำแหน่งโดยประมาณ", "ใช้ค้นหาอุปกรณ์และการเชื่อมต่อไร้สาย"))
        add(RuntimeAccess(Manifest.permission.ACCESS_FINE_LOCATION, "ตำแหน่งที่แม่นยำ", "ใช้กับการเชื่อมต่อไร้สายและข้อมูลตำแหน่ง"))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(RuntimeAccess(Manifest.permission.BLUETOOTH_CONNECT, "Bluetooth: เชื่อมต่อ", "ค้นหาและเชื่อมต่อจอรถที่จับคู่ไว้"))
            add(RuntimeAccess(Manifest.permission.BLUETOOTH_SCAN, "Bluetooth: สแกน", "ค้นหาอุปกรณ์ Bluetooth ใกล้เคียง"))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(RuntimeAccess(Manifest.permission.NEARBY_WIFI_DEVICES, "อุปกรณ์ Wi-Fi ใกล้เคียง", "ใช้เชื่อมต่อเครือข่าย Wi-Fi ของจอรถ"))
            add(RuntimeAccess(Manifest.permission.POST_NOTIFICATIONS, "การแจ้งเตือน", "แสดงสถานะการเชื่อมต่อและการทำงานเบื้องหลัง"))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
            add(RuntimeAccess(Manifest.permission.ACCESS_LOCAL_NETWORK, "การเข้าถึงเครือข่ายภายใน", "เชื่อมต่อจอรถและอุปกรณ์ในเครือข่าย LAN"))
        }
        add(RuntimeAccess(Manifest.permission.CALL_PHONE, "โทรออก", "ให้แอปโทรออกจากหน้าจอรถ"))
        add(RuntimeAccess(Manifest.permission.ANSWER_PHONE_CALLS, "รับสาย", "ควบคุมการรับสายจากหน้าจอรถ"))
        add(RuntimeAccess(Manifest.permission.READ_CALL_LOG, "ประวัติการโทร", "แสดงรายการสายล่าสุด"))
        add(RuntimeAccess(Manifest.permission.READ_PHONE_STATE, "สถานะโทรศัพท์", "ตรวจสอบสถานะการโทร"))
        add(RuntimeAccess(Manifest.permission.READ_CONTACTS, "รายชื่อผู้ติดต่อ", "แสดงรายชื่อและค้นหาผู้ติดต่อ"))
        add(RuntimeAccess(Manifest.permission.READ_CALENDAR, "ปฏิทิน", "แสดงนัดหมายถัดไปบนแดชบอร์ด"))
    }

    val notificationAccess = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
    val dndAccess = DrivingMode.accessGranted(ctx)
    val accessibilityEnabled = AndroidSettings.Secure.getString(ctx.contentResolver, AndroidSettings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        .orEmpty().split(':').any { ComponentName.unflattenFromString(it) == ComponentName(ctx, MirrorTouchService::class.java) }
    val mockLocation = PhoneLocationFeed.allowed(ctx)

    var accessRefresh by remember { mutableIntStateOf(0) }
    val shizukuRunning = runCatching { Shizuku.pingBinder() && !Shizuku.isPreV11() }.getOrDefault(false)
    val shizukuGranted = shizukuRunning && runCatching {
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)
    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val listener = Shizuku.OnRequestPermissionResultListener { _, _ -> accessRefresh++; recheck() }
        runCatching { Shizuku.addRequestPermissionResultListener(listener) }
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) { accessRefresh++; recheck() }
        }
        lifecycle.addObserver(observer)
        onDispose {
            runCatching { Shizuku.removeRequestPermissionResultListener(listener) }
            lifecycle.removeObserver(observer)
        }
    }
    @Suppress("UNUSED_EXPRESSION") accessRefresh

    var rootGranted by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(refresh, accessRefresh) {
        rootGranted = null
        CaptureMethods.checkRoot { granted ->
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                rootGranted = granted
                settings.rootAudio = granted
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Section("สิทธิ์พื้นฐานของแอป") {
            Text("สถานะสวิตช์อ้างอิงจาก Android โดยตรง หากปิดสิทธิ์ ระบบจะเปิดหน้าตั้งค่าแอปเพื่อให้ปิดจริง ไม่ใช่แค่ปิดสถานะใน Mereview",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            runtime.forEach { item ->
                val granted = ContextCompat.checkSelfPermission(ctx, item.permission) == PackageManager.PERMISSION_GRANTED
                PermissionSwitch(item.title, item.detail, granted) { enable ->
                    if (enable) {
                        val requested = if (item.permission == Manifest.permission.ACCESS_FINE_LOCATION) {
                            arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
                        } else arrayOf(item.permission)
                        runtimePermissions.launch(requested)
                    } else ctx.startSafely(appDetails(ctx))
                }
            }
        }

        Section("สิทธิ์การเข้าถึงพิเศษ") {
            PermissionSwitch("อ่านการแจ้งเตือน", "อ่านข้อความและแสดงข้อความบนหน้าจอรถ", notificationAccess) {
                ctx.startSafely(Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS), appDetails(ctx))
            }
            PermissionSwitch("ห้ามรบกวน (Do Not Disturb)", "เปิดโหมดห้ามรบกวนระหว่างเชื่อมต่อรถ", dndAccess) {
                ctx.startSafely(Intent(AndroidSettings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS), appDetails(ctx))
            }
            PermissionSwitch("Accessibility: ควบคุมการสัมผัส", "ใช้ควบคุมหน้าจอโทรศัพท์จากจอรถใน Phone Screen", accessibilityEnabled) {
                ctx.startSafely(Intent(AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS), appDetails(ctx))
            }
            PermissionSwitch("Mock Location", "ใช้ GPS จากจอรถเป็นตำแหน่งของโทรศัพท์", mockLocation) {
                ctx.startSafely(Intent(AndroidSettings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS), appDetails(ctx))
            }
        }

        Section("ระดับสิทธิ์ Root / Shizuku / Standard") {
            Text(
                when {
                    rootGranted == true -> "ระดับ 1 — Root พร้อมใช้งาน: Mereview จะใช้ Root ก่อนเสมอ"
                    shizukuGranted -> "ระดับ 2 — Shizuku พร้อมใช้งาน: ไม่พบ Root ที่ใช้งานได้ จึงใช้ Shizuku"
                    shizukuRunning -> "ระดับ 3 — Standard: Shizuku ทำงานอยู่ แต่ยังไม่ได้อนุญาต Mereview"
                    else -> "ระดับ 3 — Standard: ไม่พบ Root และ Shizuku ที่พร้อมใช้งาน"
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            Text("Root: เปิดแอปภายนอกบน Virtual Display, Split Screen, ควบคุมสัมผัส/คีย์บอร์ด และจัดการเซสชันด้วยสิทธิ์สูงสุด", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Shizuku: รองรับงาน Virtual Display, Split Screen, สัมผัส/คีย์บอร์ด เช่นกันเมื่อ Shizuku API v11+ ทำงานบน Android 12+ แต่ถูกจำกัดด้วยสิทธิ์ Shell", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Standard: ฟังก์ชัน Car App และ Mereview Browser ที่ไม่ต้องใช้สิทธิ์พิเศษยังทำงานได้ แต่การเปิดแอป Android ภายนอกผ่าน Virtual Display จะใช้งานไม่ได้", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (rootGranted != true) {
                androidx.compose.material3.OutlinedButton(onClick = {
                    if (!shizukuRunning) {
                        val launch = ctx.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
                        if (launch != null) ctx.startSafely(launch)
                        else ctx.startSafely(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")))
                    } else if (!shizukuGranted) {
                        runCatching { Shizuku.requestPermission(SHIZUKU_REQUEST) }
                    } else {
                        accessRefresh++
                    }
                }) {
                    Text(if (!shizukuRunning) "เปิด / ติดตั้ง Shizuku" else if (!shizukuGranted) "อนุญาต Mereview ใน Shizuku" else "Shizuku พร้อมใช้งาน")
                }
            }
            androidx.compose.material3.OutlinedButton(onClick = {
                rootGranted = null
                CaptureMethods.checkRoot { granted ->
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        rootGranted = granted
                        settings.rootAudio = granted
                        accessRefresh++
                        recheck()
                    }
                }
            }) { Text("ตรวจสอบ Root อีกครั้ง") }
        }

        Section("สิทธิ์เสียงและการจับภาพหน้าจอ") {
            PermissionSwitch(
                "จับเสียงจากโทรศัพท์ (MediaProjection)",
                if (state.audioCapture) "ได้รับอนุญาตในเซสชันปัจจุบัน" else "ยังไม่ได้อนุญาต หรือสิทธิ์หมดอายุหลังปิดแอป/รีสตาร์ต",
                state.audioCapture,
            ) {
                if (it) onOpenAudio() else ProjectionService.stopAudioCapture(ctx)
            }
            PermissionSwitch(
                "เปิดใช้เสียงรถ",
                "อนุญาตให้ Mereview ส่งเสียงจากโทรศัพท์ไปยังจอรถ",
                settings.carAudio,
            ) { settings.carAudio = it; recheck() }
            Text("การอนุญาต USB จะแสดงโดย Android เมื่อเสียบจอรถหรืออุปกรณ์ USB และไม่สามารถเปิดค้างเป็นสิทธิ์ถาวรจากหน้านี้ได้",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Section("สิทธิ์ที่ Android จัดการให้อัตโนมัติ") {
            Text("อินเทอร์เน็ต, สถานะเครือข่าย, Wi-Fi, Wake Lock, Foreground Service และการเริ่มทำงานหลังเปิดเครื่อง เป็นสิทธิ์ระดับปกติหรือสิทธิ์ระบบที่ไม่ต้องเปิดสวิตช์เองในหน้านี้",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("สิทธิ์พิเศษอย่าง MODIFY_AUDIO_ROUTING และ CAPTURE_AUDIO_OUTPUT ต้องติดตั้งเป็นแอประบบ/Privileged App จึงไม่สามารถเปิดได้ด้วยสวิตช์ทั่วไป",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PermissionSwitch(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

private const val SHIZUKU_REQUEST = 42

/** A labelled row of mutually exclusive options. */
@Composable
private fun Choices(title: String, options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Text(title, style = MaterialTheme.typography.bodyLarge)
    Spacer(Modifier.height(6.dp))
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, (value, label) ->
            SegmentedButton(selected = value == selected, onClick = { onSelect(value) }, shape = SegmentedButtonDefaults.itemShape(i, options.size)) {
                Text(label, maxLines = 1, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

// ---------------------------------------------------------------- apps

/** Everything the car's launcher lists, as it groups it. */
private class LauncherLists(
    val carApps: List<CarAppInfo>,
    val media: List<PhoneApp>,
    val messaging: List<PhoneApp>,
    val generic: List<GenericAppInfo>,
)

@Composable
private fun AppsCard(settings: Settings, refreshKey: Int) {
    val ctx = LocalContext.current
    var hidden by remember { mutableStateOf(settings.hiddenApps) }
    var phoneScreen by remember { mutableStateOf(settings.phoneScreen) }
    val displayRestoreScope = rememberCoroutineScope()
    var appQuery by rememberSaveable { mutableStateOf("") }
    var accessRefresh by remember { mutableIntStateOf(0) }
    // Same rules as the car's launcher (CarRuntime.applyApps): an app with a car app shows once, as that.
    val lists by produceState<LauncherLists?>(null, refreshKey, accessRefresh) {
        value = withContext(Dispatchers.IO) {
            val car = CarAppCatalog.query(ctx)
            val carPkgs = car.mapTo(HashSet()) { it.packageName }
            val media = AndroidAutoApps.mediaApps(ctx).filter { it.packageName !in carPkgs }
            val messaging = AndroidAutoApps.messagingApps(ctx).filter { it.packageName !in (carPkgs + media.map { app -> app.packageName }) }
            val shown = carPkgs + media.map { it.packageName } + messaging.map { it.packageName }
            val generic = if (AppLauncher(ctx.applicationContext).hasPrivilegedDisplayAccess()) {
                GenericAppCatalog.query(ctx).filter { it.packageName !in shown }
            } else {
                emptyList()
            }
            LauncherLists(car, media, messaging, generic)
        }
    }
    fun toggle(pkg: String, visible: Boolean) {
        hidden = if (visible) hidden - pkg else hidden + pkg
        settings.hiddenApps = hidden
    }
    val l = lists
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Section(stringResource(R.string.setup_section_app_list)) {
            Text(stringResource(R.string.setup_app_list_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = appQuery,
                onValueChange = { appQuery = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.mereview_app_search)) },
            )
            if (l == null) {
                Text(stringResource(R.string.setup_app_list_loading), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 12.dp))
                return@Section
            }
            val navigationKind = stringResource(R.string.setup_app_kind_navigation)
            val mediaKind = stringResource(R.string.setup_app_kind_media)
            val genericKind = stringResource(R.string.mereview_app_kind_generic)
            fun isMapsApp(packageName: String, label: String): Boolean {
                val normalized = (label + packageName).lowercase().replace(Regex("[^a-z0-9]"), "")
                return packageName == "com.google.android.apps.maps" ||
                    normalized.contains("waze") || normalized.contains("sygic") ||
                    normalized.contains("herewego") || normalized.contains("osmand") ||
                    normalized.contains("tomtom") || normalized == "maps" ||
                    normalized.endsWith("googlemaps")
            }
            fun isForceGeneric(label: String, packageName: String): Boolean {
                val identity = (label + " " + packageName).lowercase().replace(Regex("[^a-z0-9]"), "")
                return identity.contains("rvxmusic") || identity.contains("fermataauto") ||
                    identity.contains("fermatamirror") || identity.contains("fsfermata")
            }
            val navCarApps = l.carApps.filter { it.isNavigation }
            val genericCarApps = l.carApps.filter { isForceGeneric(it.label, it.packageName) }
            val otherCarApps = l.carApps.filter { it !in navCarApps && it !in genericCarApps }
            val mapApps = l.generic.filter { isMapsApp(it.packageName, it.label) }
            AppGroup(stringResource(R.string.setup_app_group_nav))
            if (navCarApps.isEmpty() && mapApps.isEmpty()) Text(stringResource(R.string.setup_app_list_no_nav), style = MaterialTheme.typography.bodyMedium)
            navCarApps.filter { appQuery.isBlank() || it.label.contains(appQuery, ignoreCase = true) || it.packageName.contains(appQuery, ignoreCase = true) }.forEach { carApp ->
                AppRow(carApp.icon, carApp.label, navigationKind, carApp.packageName !in hidden) { toggle(carApp.packageName, it) }
            }
            mapApps.filter { appQuery.isBlank() || it.label.contains(appQuery, ignoreCase = true) || it.packageName.contains(appQuery, ignoreCase = true) }.forEach { mapApp ->
                AppRow(mapApp.icon, mapApp.label, navigationKind, mapApp.packageName !in hidden) { toggle(mapApp.packageName, it) }
            }
            val visibleMediaApps = l.media.filterNot { isForceGeneric(it.label, it.packageName) }
            if (visibleMediaApps.isNotEmpty()) {
                AppGroup(stringResource(R.string.setup_app_group_media))
                visibleMediaApps.filter { appQuery.isBlank() || it.label.contains(appQuery, ignoreCase = true) || it.packageName.contains(appQuery, ignoreCase = true) }.forEach { mediaApp ->
                    AppRow(mediaApp.icon, mediaApp.label, mediaKind, mediaApp.packageName !in hidden) { toggle(mediaApp.packageName, it) }
                }
            }
            if (l.messaging.isNotEmpty()) {
                AppGroup(stringResource(R.string.setup_app_group_messaging))
                val messagingKind = stringResource(R.string.setup_app_kind_messaging)
                l.messaging.filter { appQuery.isBlank() || it.label.contains(appQuery, ignoreCase = true) || it.packageName.contains(appQuery, ignoreCase = true) }.forEach { messageApp ->
                    AppRow(messageApp.icon, messageApp.label, messagingKind, messageApp.packageName !in hidden) { toggle(messageApp.packageName, it) }
                }
            }
            val genericApps = l.generic.filterNot { it in mapApps }
            if (genericApps.isNotEmpty() || otherCarApps.isNotEmpty() || genericCarApps.isNotEmpty()) {
                AppGroup(stringResource(R.string.mereview_app_group_generic))
                (otherCarApps + genericCarApps.filterNot { carApp -> l.generic.any { it.packageName == carApp.packageName } }).distinctBy { it.packageName }
                    .filter { appQuery.isBlank() || it.label.contains(appQuery, ignoreCase = true) || it.packageName.contains(appQuery, ignoreCase = true) }
                    .forEach { carApp ->
                        AppRow(carApp.icon, carApp.label, genericKind, carApp.packageName !in hidden) { toggle(carApp.packageName, it) }
                    }
                genericApps.filter { appQuery.isBlank() || it.label.contains(appQuery, ignoreCase = true) || it.packageName.contains(appQuery, ignoreCase = true) }.forEach { genericApp ->
                    AppRow(genericApp.icon, genericApp.label, genericKind, genericApp.packageName !in hidden) { toggle(genericApp.packageName, it) }
                }
            }
            AppGroup(stringResource(R.string.setup_app_group_aare))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                AppRow(
                    null, stringResource(R.string.phone_section_title),
                    stringResource(R.string.phone_app_row_subtitle), phoneScreen,
                    modifier = Modifier.weight(1f),
                ) { phoneScreen = it; settings.phoneScreen = it }
                TextButton(onClick = {
                    displayRestoreScope.launch {
                        val result = withContext(Dispatchers.IO) { PhoneScreenDisplayProfile.restore(ctx) }
                        Toast.makeText(ctx,
                            if (result.getOrDefault(false)) "คืนค่าหน้าจอมือถือแล้ว"
                            else result.exceptionOrNull()?.message ?: "ไม่มีค่าหน้าจอที่ต้องคืน",
                            Toast.LENGTH_LONG).show()
                    }
                }) { Text("คืนค่าหน้าจอ") }
            }
        }
        if (l != null) {
            AppOrder(settings, l, hidden, phoneScreen)
            RailAppSelection(settings, l, hidden, phoneScreen)
        }
        val unsupported by produceState(emptyList<UnsupportedCarApp>(), l) {
            if (l != null) value = withContext(Dispatchers.IO) { AndroidAutoApps.unsupported(ctx, l.carApps.map { it.packageName }) }
        }
        if (unsupported.isNotEmpty()) {
            Section(stringResource(R.string.setup_section_unsupported_apps)) {
                unsupported.forEach { UnsupportedRow(it) }
            }
        }
        AccessLevelCard { accessRefresh++ }
        Text(stringResource(R.string.setup_hint_allowlist),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Shows the strongest access tier that has actually been verified on this device. */
@Composable
private fun AccessLevelCard(onAccessChanged: () -> Unit) {
    val ctx = LocalContext.current
    var rootGranted by remember { mutableStateOf<Boolean?>(null) }
    var checkingRoot by remember { mutableStateOf(false) }
    var accessRefresh by remember { mutableIntStateOf(0) }

    // Shizuku must be running, API-compatible, and explicitly authorized.
    val shizukuRunning = runCatching { Shizuku.pingBinder() && !Shizuku.isPreV11() }.getOrDefault(false)
    val shizukuReady = shizukuRunning && runCatching {
        Shizuku.checkSelfPermission() == android.content.pm.PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)
    val shizukuNeedsPermission = shizukuRunning && !shizukuReady

    fun checkRootNow() {
        rootGranted = null
        checkingRoot = true
        CaptureMethods.checkRoot { granted ->
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                rootGranted = granted
                Settings(ctx).rootAudio = granted
                checkingRoot = false
                accessRefresh++
                onAccessChanged()
            }
        }
    }

    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val listener = Shizuku.OnRequestPermissionResultListener { _, _ -> accessRefresh++; onAccessChanged() }
        runCatching { Shizuku.addRequestPermissionResultListener(listener) }
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                accessRefresh++
                checkRootNow()
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            runCatching { Shizuku.removeRequestPermissionResultListener(listener) }
            lifecycle.removeObserver(observer)
        }
    }
    @Suppress("UNUSED_EXPRESSION") accessRefresh

    val level = when {
        rootGranted == true -> "1 · ROOT"
        shizukuReady -> "2 · SHIZUKU"
        else -> "3 · STANDARD — ไม่มี Root + Shizuku"
    }
    Section("ระดับสิทธิ์ของ Mereview") {
        Text(level, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Text(
            when {
                rootGranted == null -> "กำลังตรวจสอบ Root และ Shizuku ใหม่…"
                rootGranted == true -> "ตรวจพบ Root ที่อนุญาตให้ Mereview ใช้งานแล้ว — ใช้ Root เป็นช่องทางหลัก"
                shizukuReady -> "ไม่พบ Root ที่ใช้งานได้ แต่ Shizuku กำลังทำงานและอนุญาต Mereview แล้ว"
                shizukuNeedsPermission -> "ไม่พบ Root — พบ Shizuku แต่ยังไม่ได้อนุญาต Mereview"
                shizukuRunning -> "ไม่พบ Root — Shizuku รุ่นนี้ไม่รองรับ UserService ที่ Mereview ต้องใช้"
                else -> "ไม่พบ Root และไม่พบ Shizuku ที่กำลังทำงาน"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text("1. Root: สิทธิ์สูงสุด ใช้เปิดแอป Android ภายนอกบน Virtual Display, แบ่งหลายจอ, ส่งคำสั่งสัมผัส/แป้นพิมพ์ และจัดการเซสชันของจอเสมือน", style = MaterialTheme.typography.bodySmall)
        Text("2. Shizuku: ใช้เปิดแอปภายนอกบน Virtual Display, แบ่งจอ, ส่งคำสั่งสัมผัส/แป้นพิมพ์ และจัดการเซสชันได้เช่นกัน แต่ทำงานภายใต้สิทธิ์ Shell จึงมีข้อจำกัดมากกว่า Root และต้องใช้ Shizuku API v11 ขึ้นไปบน Android 12+", style = MaterialTheme.typography.bodySmall)
        Text("3. Standard: ใช้งานหน้าหลัก, Mereview Browser, Mereview Maps และ Split Screen สำหรับแอปภายใน Mereview ได้ แต่ไม่สามารถเปิดแอป Android ภายนอกผ่าน Virtual Display ได้", style = MaterialTheme.typography.bodySmall)

        if (rootGranted != true) {
            androidx.compose.material3.OutlinedButton(onClick = {
                if (!shizukuRunning) {
                    val launch = ctx.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
                    if (launch != null) ctx.startSafely(launch)
                    else ctx.startSafely(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")))
                } else if (!shizukuReady) {
                    runCatching { Shizuku.requestPermission(SHIZUKU_REQUEST) }
                        .onFailure { android.util.Log.w("MereviewAccess", "Shizuku permission request failed", it) }
                } else {
                    accessRefresh++
                    onAccessChanged()
                }
            }) {
                Text(when {
                    !shizukuRunning -> "เปิด / ติดตั้ง Shizuku"
                    !shizukuReady -> "อนุญาต Mereview ใน Shizuku"
                    else -> "ตรวจสอบ Shizuku อีกครั้ง"
                })
            }
        }
        androidx.compose.material3.OutlinedButton(onClick = { checkRootNow() }, enabled = !checkingRoot) {
            Text(if (checkingRoot) "กำลังตรวจสอบ Root…" else "ตรวจสอบ Root อีกครั้ง")
        }
    }
}

/** The order of the car's app list: the visible apps, with up and down buttons. */
@Composable
private fun AppOrder(settings: Settings, l: LauncherLists, hidden: Set<String>, phoneScreen: Boolean) {
    // Keys as CarRuntime.orderKey: packages, or the built-in apps' ids.
    val all = buildList {
        l.carApps.forEach { add(Triple(it.packageName, it.label, it.icon)) }
        l.media.forEach { add(Triple(it.packageName, it.label, it.icon)) }
        l.messaging.forEach { add(Triple(it.packageName, it.label, it.icon)) }
        l.generic.forEach { add(Triple(it.packageName, it.label, it.icon)) }
    }.filter { it.first !in hidden } + listOfNotNull(
        Triple(CarRuntime.PHONE_ID, stringResource(R.string.setup_app_entry_phone), null),
        Triple(CarRuntime.SETTINGS_ID, stringResource(R.string.setup_app_entry_settings), null),
        Triple(CarRuntime.NOTIFICATIONS_ID, stringResource(R.string.setup_app_entry_notifications), null),
        Triple(CarRuntime.BROWSER_ID, "Mereview Browser", null),
        Triple(CarRuntime.TV_ID, "TV", null),
        Triple(CarRuntime.SPLIT_SCREEN_ID, "แบ่งจอ", null),
        if (phoneScreen) Triple(CarRuntime.PHONE_SCREEN_ID, stringResource(R.string.phone_section_title), null) else null,
    )
    var order by remember { mutableStateOf(settings.appOrder) }
    val index = order.withIndex().associate { (i, k) -> k to i }
    val sorted = all.sortedWith(compareBy({ index[it.first] ?: Int.MAX_VALUE }, { it.second.lowercase() }))
    fun move(i: Int, by: Int) {
        val keys = sorted.map { it.first }.toMutableList()
        val j = (i + by).coerceIn(0, keys.lastIndex)
        keys.add(j, keys.removeAt(i))
        // Hidden apps keep their saved slots, so showing one again puts it back where it was:
        // the shown keys fill their old slots in the new order, new ones go at the end.
        val queue = ArrayDeque(keys)
        val shown = keys.toSet()
        val merged = order.mapNotNull { if (it in shown) queue.removeFirstOrNull() else it } + queue
        order = merged; settings.appOrder = merged
    }
    Section(stringResource(R.string.setup_section_app_order)) {
        sorted.forEachIndexed { i, (_, label, icon) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) Image(icon.asImageBitmap(), null, Modifier.size(32.dp).clip(CircleShape))
                else Box(Modifier.size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer))
                Spacer(Modifier.width(12.dp))
                Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = { move(i, -1) }, enabled = i > 0) { Icon(Icons.Rounded.KeyboardArrowUp, stringResource(R.string.common_up)) }
                IconButton(onClick = { move(i, 1) }, enabled = i < sorted.lastIndex) { Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.common_down)) }
            }
        }
    }
}

/** Choose the shortcuts shown on the car's rail. The default follows the active navigation/media apps. */
@Composable
private fun RailAppSelection(settings: Settings, l: LauncherLists, hidden: Set<String>, phoneScreen: Boolean) {
    // Resolve package names separately: the catalog groups use different model classes.
    val defaultNavPackage: String? =
        l.generic.firstOrNull { it.packageName == "com.google.android.apps.maps" && it.packageName !in hidden }?.packageName
            ?: l.carApps.firstOrNull { it.packageName == settings.lastNavApp && it.isNavigation }?.packageName
            ?: l.carApps.firstOrNull { it.isNavigation }?.packageName
    val defaultMediaPackage: String? =
        l.media.firstOrNull { it.packageName == settings.lastMediaApp }?.packageName
            ?: l.media.firstOrNull()?.packageName
    val defaults = listOfNotNull(defaultNavPackage, defaultMediaPackage, CarRuntime.PHONE_ID, CarRuntime.SETTINGS_ID).distinct()
    var selected by remember(settings.railAppsConfigured, defaults) {
        mutableStateOf(if (settings.railAppsConfigured) settings.railApps else defaults)
    }
    val choices = buildList {
        l.carApps.forEach { add(Triple(it.packageName, it.label, it.icon)) }
        l.media.forEach { add(Triple(it.packageName, it.label, it.icon)) }
        l.messaging.forEach { add(Triple(it.packageName, it.label, it.icon)) }
        l.generic.forEach { add(Triple(it.packageName, it.label, it.icon)) }
    }.filter { it.first !in hidden }.distinctBy { it.first } + listOfNotNull(
        Triple(CarRuntime.PHONE_ID, stringResource(R.string.setup_app_entry_phone), null),
        Triple(CarRuntime.SETTINGS_ID, stringResource(R.string.setup_app_entry_settings), null),
        Triple(CarRuntime.NOTIFICATIONS_ID, stringResource(R.string.setup_app_entry_notifications), null),
        Triple(CarRuntime.BROWSER_ID, "Mereview Browser", null),
        Triple(CarRuntime.TV_ID, "TV", null),
        Triple(CarRuntime.SPLIT_SCREEN_ID, "แบ่งจอ", null),
        if (phoneScreen) Triple(CarRuntime.PHONE_SCREEN_ID, stringResource(R.string.phone_section_title), null) else null,
    )
    Section("เลือกแอปที่แสดงบน Rail") {
        Text("เลือกเฉพาะแอปที่ต้องการให้มีปุ่มลัดบนแถบด้านข้างหรือแถบด้านล่าง ลำดับปุ่มอ้างอิงจากเมนูจัดเรียงแอป แอปที่ซ่อนไว้จะไม่แสดงในรายการนี้",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = {
                settings.resetRailApps()
                selected = defaults
            }) { Text("คืนค่าอัตโนมัติ") }
        }
        choices.forEach { (key, label, icon) ->
            AppRow(icon, label, "Rail", key in selected) { checked ->
                selected = if (checked) selected + key else selected - key
                settings.railApps = selected
            }
        }
    }
}

@Composable
private fun AppGroup(title: String) {
    Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
}

@Composable
private fun AppRow(icon: android.graphics.Bitmap?, label: String, kind: String, visible: Boolean, modifier: Modifier = Modifier, onVisible: (Boolean) -> Unit) {
    Row(modifier.fillMaxWidth().clickable { onVisible(!visible) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Image(icon.asImageBitmap(), null, Modifier.size(40.dp).clip(CircleShape))
        else Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Text(label.take(1), color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(kind, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Checkbox(checked = visible, onCheckedChange = onVisible)
    }
}

@Composable
private fun UnsupportedRow(app: UnsupportedCarApp) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        app.icon?.let { Image(it.asImageBitmap(), null, Modifier.size(40.dp).clip(CircleShape)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(app.label, style = MaterialTheme.typography.bodyLarge)
            Text(app.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------------------------------------------------------------- assistant

/** Which assistant the steering-wheel voice button opens: the phone's default, or one picked here. */
@Composable
private fun AssistantCard(settings: Settings) {
    val ctx = LocalContext.current
    val choices = remember { Assistants.query(ctx, CarAppCatalog.query(ctx)) }
    val phoneDefault = remember { Assistants.phoneDefault(ctx) }
    var chosen by remember { mutableStateOf(settings.assistantPackage) }
    fun choose(pkg: String?) { chosen = pkg; settings.assistantPackage = pkg }
    Section(stringResource(R.string.assistant_settings_title)) {
        val defaultLabel = phoneDefault?.let { pkg -> choices.firstOrNull { it.packageName == pkg }?.label ?: Assistants.label(ctx, pkg) ?: pkg }
        AssistantRow(
            title = stringResource(R.string.assistant_same_as_phone),
            subtitle = defaultLabel ?: stringResource(R.string.assistant_no_default),
            app = null, selected = chosen == null, onSelect = { choose(null) },
        )
        val hasCarAppSubtitle = stringResource(R.string.assistant_has_car_app_subtitle)
        val opensOnPhoneSubtitle = stringResource(R.string.assistant_opens_on_phone)
        choices.forEach { app ->
            AssistantRow(
                title = app.label,
                subtitle = if (app.hasCarApp) hasCarAppSubtitle else opensOnPhoneSubtitle,
                app = app, selected = chosen == app.packageName, onSelect = { choose(app.packageName) },
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.assistant_hint),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AssistantRow(title: String, subtitle: String, app: AssistantApp?, selected: Boolean, onSelect: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onSelect).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onSelect)
        Spacer(Modifier.width(8.dp))
        app?.icon?.let {
            Image(it.asImageBitmap(), null, Modifier.size(40.dp).clip(CircleShape))
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------------------------------------------------------------- certificates

@Composable
private fun CertificatesCard(certs: CertificateStore, state: ProjectionService.State) {
    val ctx = LocalContext.current
    var entries by remember { mutableStateOf(certs.entries()) }
    // Saveable: the system picker can outlive the activity, and the key picker's result needs the certificate.
    var pickCert by rememberSaveable { mutableStateOf<Uri?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var p12 by rememberSaveable { mutableStateOf<Uri?>(null) }
    var downloading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val keyPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { keyUri ->
        val certUri = pickCert ?: return@rememberLauncherForActivityResult
        if (keyUri == null) return@rememberLauncherForActivityResult
        error = runCatching {
            val cert = ctx.contentResolver.openInputStream(certUri)!!.use { it.readBytes().decodeToString() }
            val key = ctx.contentResolver.openInputStream(keyUri)!!.use { it.readBytes().decodeToString() }
            certs.importPem(displayName(ctx, certUri), cert, key)
            entries = certs.entries()
        }.exceptionOrNull()?.message
    }
    val certPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        // Document URIs (msf:1234) carry no extension: ask the provider for the file name and type.
        val name = displayName(ctx, uri)
        val type = ctx.contentResolver.getType(uri)
        if (name.endsWith(".p12", true) || name.endsWith(".pfx", true) || type == "application/x-pkcs12") p12 = uri
        else { pickCert = uri; keyPicker.launch(arrayOf("*/*")) }
    }
    Section(stringResource(R.string.cert_section_title)) {
        Text(stringResource(R.string.cert_hint),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        entries.forEach { e ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(e.name, style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.cert_entry_subtitle, e.subject.take(60), DateFormat.getDateInstance().format(e.notAfter)), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (e.removable) TextButton(onClick = { certs.remove(e); entries = certs.entries() }) { Text(stringResource(R.string.cert_action_remove)) }
            }
        }
        Row {
            TextButton(onClick = { certPicker.launch(arrayOf("*/*")) }) { Text(stringResource(R.string.cert_action_import)) }
            TextButton(enabled = !downloading, onClick = {
                downloading = true
                error = null
                scope.launch {
                    error = runCatching {
                        val d = withContext(Dispatchers.IO) { CertificateDownload.fetch() }
                        certs.importDownloaded(d)
                        entries = certs.entries()
                    }.exceptionOrNull()?.let { downloadError(ctx, it) }
                    downloading = false
                }
            }) { Text(stringResource(if (downloading) R.string.cert_action_downloading else R.string.cert_action_download)) }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }
    p12?.let { uri ->
        var password by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { p12 = null },
            title = { Text(stringResource(R.string.cert_p12_dialog_title)) },
            text = { OutlinedTextField(password, { password = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    error = runCatching { certs.importPkcs12(displayName(ctx, uri), uri, password.toCharArray()); entries = certs.entries() }
                        .exceptionOrNull()?.message
                    p12 = null
                }) { Text(stringResource(R.string.cert_action_import_confirm)) }
            },
            dismissButton = { TextButton(onClick = { p12 = null }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
}

/** What to tell the user when Download certificate fails. */
private fun downloadError(ctx: Context, e: Throwable): String = when (e) {
    is CertificateDownload.Unavailable -> ctx.getString(R.string.cert_download_unavailable, CertificateDownload.SOURCE)
    is CertificateDownload.Invalid -> ctx.getString(R.string.cert_download_invalid, e.message)
    is java.io.IOException -> ctx.getString(R.string.cert_download_network, e.message ?: e.toString())
    else -> e.message ?: e.toString()
}

/** The picked file's name as the provider shows it, for naming an imported certificate. */
private fun displayName(ctx: Context, uri: Uri): String =
    runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: ctx.getString(R.string.cert_imported_fallback)

@Composable
private fun SettingsBackupCard() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("settings", Context.MODE_PRIVATE) }
    var pending by remember { mutableStateOf<SettingsBackup.Imported?>(null) }

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val json = SettingsBackup.export(prefs.all).toString(2)
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                ?: error("เปิดไฟล์ปลายทางไม่ได้")
        }.onFailure { Toast.makeText(ctx, "ส่งออกไม่สำเร็จ: ${it.message}", Toast.LENGTH_LONG).show() }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { SettingsBackup.readLimited(it) }
                ?: error("อ่านไฟล์ไม่ได้")
            pending = SettingsBackup.import(JSONObject(bytes.toString(Charsets.UTF_8)))
        }.onFailure { Toast.makeText(ctx, "ไฟล์ตั้งค่าไม่ถูกต้อง: ${it.message}", Toast.LENGTH_LONG).show() }
    }

    Section("สำรองและกู้คืนการตั้งค่า") {
        Text("ส่งออกการตั้งค่าที่รองรับเป็นไฟล์ JSON หรือเลือกไฟล์เดิมเพื่อนำกลับมาใช้กับ Mereview เครื่องอื่นได้",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { export.launch("mereview-settings.json") }) { Text("ส่งออกการตั้งค่า") }
            TextButton(onClick = { import.launch(arrayOf("application/json", "text/json", "text/plain")) }) { Text("นำเข้าการตั้งค่า") }
        }
        Text("ข้อมูลสิทธิ์ ความปลอดภัย และการเชื่อมต่อที่มีความเสี่ยงจะไม่ถูกรวมในไฟล์สำรอง",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    pending?.let { imported ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("ยืนยันการนำเข้าการตั้งค่า") },
            text = {
                Text("จะเขียนทับการตั้งค่าที่อยู่ในไฟล์จำนวน ${imported.values.size} รายการ" +
                    (if (imported.skipped.isNotEmpty()) "\nข้ามรายการที่ไม่รองรับ/ข้อมูลไม่ตรงชนิด ${imported.skipped.size} รายการ" else "") +
                    (if (imported.blocked.isNotEmpty()) "\nไม่อนุญาตให้นำเข้าการตั้งค่าที่มีความเสี่ยง ${imported.blocked.size} รายการ" else "") +
                    "\n\nการตั้งค่าอื่นที่ไม่ได้อยู่ในไฟล์จะคงเดิม")
            },
            confirmButton = {
                TextButton(onClick = {
                    runCatching {
                        val editor = prefs.edit()
                        for ((key, value) in imported.values) {
                            when (value) {
                                is String -> editor.putString(key, value)
                                is Boolean -> editor.putBoolean(key, value)
                                is Int -> editor.putInt(key, value)
                                is Long -> editor.putLong(key, value)
                                is Float -> editor.putFloat(key, value)
                                is Set<*> -> if (value.all { it is String }) editor.putStringSet(key, value.map { it as String }.toSet())
                            }
                        }
                        editor.apply()
                        (imported.values["service_due_date"] as? Long)?.let {
                            ServiceReminderScheduler.schedule(ctx.applicationContext, it)
                        }
                    }.onSuccess {
                        Toast.makeText(ctx, "นำเข้าการตั้งค่าแล้ว กรุณาปิดและเปิด Mereview ใหม่", Toast.LENGTH_LONG).show()
                    }.onFailure {
                        Toast.makeText(ctx, "นำเข้าไม่สำเร็จ: ${it.message}", Toast.LENGTH_LONG).show()
                    }
                    pending = null
                }) { Text("ยืนยันนำเข้า") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("ยกเลิก") } },
        )
    }
}

@Composable
private fun LogCard() {
    val ctx = LocalContext.current
    val settings = remember { Settings(ctx) }
    val log by DiagLog.lines.collectAsState()
    val title = stringResource(R.string.setup_section_connection_log)
    // Writes every retained line to a file the user picks, to attach to a bug report.
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(DiagLog.lines.value.joinToString("\n").toByteArray()) }
        }.onFailure { Toast.makeText(ctx, it.message, Toast.LENGTH_SHORT).show() }
    }
    Section(title) {
        // Always shown, so the trace can be turned on before connecting.
        var verbose by remember { mutableStateOf(settings.verboseProtocolLog) }
        Toggle(stringResource(R.string.setup_toggle_verbose_log_title), stringResource(R.string.setup_toggle_verbose_log_subtitle), verbose) {
            verbose = it; settings.verboseProtocolLog = it; SessionAapLog.verbose = it
        }
        if (log.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            log.takeLast(40).forEach {
                Text(it, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row {
                // Copies every retained line, not only the ones shown above.
                TextButton(onClick = {
                    ctx.getSystemService(ClipboardManager::class.java)
                        ?.setPrimaryClip(ClipData.newPlainText(title, log.joinToString("\n")))
                }) { Text(stringResource(android.R.string.copy)) }
                TextButton(onClick = { save.launch("aare-log.txt") }) { Text(stringResource(R.string.setup_log_save)) }
                TextButton(onClick = { DiagLog.clear() }) { Text(stringResource(R.string.common_clear)) }
            }
        }
    }
}

@Composable
private fun About() {
    Column(Modifier.fillMaxWidth().padding(8.dp)) {
        HorizontalDivider()
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.setup_about_text, net.prototux.aare.BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}


// ---------------------------------------------------------------- input controls

/** Configures the existing rotary-controller input path without changing touch or D-pad reports. */
@Composable
private fun InputControlsCard(settings: Settings) {
    var mode by remember { mutableStateOf(settings.rotaryInputMode) }
    Section("การควบคุมด้วยปุ่มหมุน") {
        Text(
            "กำหนดวิธีเลื่อนหน้าจอเมื่อรถส่งสัญญาณจาก Rotary Controller โดยไม่เปลี่ยนการทำงานของหน้าจอสัมผัสหรือ D-pad",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Choices(
            "รูปแบบการเลื่อน",
            listOf(
                "tab" to "Tab",
                "vertical" to "ขึ้น/ลง",
                "horizontal" to "ซ้าย/ขวา",
            ),
            mode,
        ) {
            mode = it
            settings.rotaryInputMode = it
        }
        Spacer(Modifier.height(6.dp))
        Text(
            when (mode) {
                "vertical" -> "หมุนไปแต่ละทิศจะส่งปุ่มลูกศรขึ้นหรือลง เหมาะกับรายการแนวตั้ง"
                "horizontal" -> "หมุนไปแต่ละทิศจะส่งปุ่มลูกศรซ้ายหรือขวา เหมาะกับแถบแนวนอน"
                else -> "ใช้ Tab เพื่อไปยังรายการถัดไป และ Shift+Tab เพื่อย้อนกลับ (ค่าเริ่มต้นเดิม)"
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

 
// ---------------------------------------------------------------- vehicle profiles

@Composable
private fun VehicleProfilesCard() {
    val context = LocalContext.current
    val car by CarData.state.collectAsState()
    val profiles = remember { VehicleProfiles(context) }
    var revision by remember { mutableIntStateOf(0) }
    val profile = remember(car.identity, revision) { profiles.get(car.identity) }
    val detectedName = listOfNotNull(car.identity?.make, car.identity?.model, car.identity?.year?.toString())
        .joinToString(" ").ifBlank { "" }
    var displayName by remember(car.identity, revision) {
        mutableStateOf(profile?.displayName ?: detectedName)
    }
    var rotaryMode by remember(car.identity, revision) {
        mutableStateOf(profile?.rotaryMode ?: "inherit")
    }
    Section("โปรไฟล์รถ (Vehicle Profiles)") {
        Text(
            if (car.connected && detectedName.isNotBlank()) "ตรวจพบ: $detectedName"
            else "โปรไฟล์จะสร้างได้เมื่อจอรถส่งข้อมูลยี่ห้อหรือรุ่นผ่านระบบ AAP",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (car.connected && car.identity != null && detectedName.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it.take(48) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("ชื่อเรียกรถ") },
                singleLine = true,
            )
            Spacer(Modifier.height(10.dp))
            Choices(
                "การควบคุม Rotary สำหรับรถคันนี้",
                listOf(
                    "inherit" to "ใช้ค่ากลาง",
                    "tab" to "Tab",
                    "vertical" to "ขึ้น/ลง",
                    "horizontal" to "ซ้าย/ขวา",
                ),
                rotaryMode,
            ) { rotaryMode = it }
            Spacer(Modifier.height(8.dp))
            Text(
                "ค่าที่เลือกจะใช้กับรถคันนี้เท่านั้น ส่วนรถคันอื่นและค่าตั้งส่วนกลางจะไม่เปลี่ยน",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.OutlinedButton(
                    onClick = {
                        val saved = profiles.save(
                            car.identity,
                            displayName.ifBlank { detectedName },
                            rotaryMode.takeIf { it != "inherit" },
                        )
                        if (saved) revision++
                    },
                ) { Text("บันทึกโปรไฟล์") }
                if (profile != null) {
                    TextButton(onClick = {
                        profiles.delete(car.identity)
                        revision++
                    }) { Text("ลบโปรไฟล์") }
                }
            }
            if (profile != null) {
                Text("บันทึกโปรไฟล์แล้ว", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
            }
        } else {
            Text(
                "เมื่อเชื่อมต่อรถที่ส่งข้อมูลรุ่นรถ ระบบจะแสดงตัวเลือกสร้างโปรไฟล์ที่นี่",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
