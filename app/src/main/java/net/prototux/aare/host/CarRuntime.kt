package net.prototux.aare.host

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.location.Location
import android.media.projection.MediaProjection
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.os.Bundle
import android.widget.Toast
import android.os.Handler
import android.os.Looper
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import android.text.InputType
import android.util.Log
import androidx.car.app.CarContext
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.navigation.model.Trip
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import net.prototux.aare.DiagLog
import net.prototux.aare.R
import net.prototux.aare.Settings
import net.prototux.aare.car.Calls
import net.prototux.aare.car.DashboardInfo
import net.prototux.aare.media.MediaHub
import net.prototux.aare.launch.AppLauncher
import net.prototux.aare.host.templates.CarKeyboard
import net.prototux.aare.host.templates.KeyboardMode
import net.prototux.aare.host.templates.KeyboardSink
import net.prototux.aare.mirror.MirrorScreen
import net.prototux.aare.mirror.MirrorTouchService
import net.prototux.aare.mirror.PhoneScreenDisplayProfile
import net.prototux.aare.notify.CarNotificationListener
import net.prototux.aare.notify.MessagingScreen
import net.prototux.aare.notify.PhoneGuidance
import net.prototux.aare.ui.car.CarActions
import net.prototux.aare.ui.car.CarAppEntry
import net.prototux.aare.ui.car.CarAppKind
import net.prototux.aare.ui.car.HostedAppScreen
import net.prototux.aare.ui.car.CarCall
import net.prototux.aare.ui.car.CarNotice
import net.prototux.aare.ui.car.CarScreen
import net.prototux.aare.ui.car.CarSettingsScreen
import net.prototux.aare.ui.car.CarDataScreen
import net.prototux.aare.ui.car.OfflineMapScreen
import net.prototux.aare.ui.car.BrowserScreen
import net.prototux.aare.ui.car.TvScreen
import net.prototux.aare.ui.car.CarShell
import net.prototux.aare.ui.car.SplitScreenContent
import net.prototux.aare.ui.car.CarUiState
import net.prototux.aare.ui.car.NotificationsScreen
import net.prototux.aare.ui.car.NavigationFallbackPreview
import net.prototux.aare.ui.car.NowPlaying
import net.prototux.aare.ui.car.PhoneScreen
import net.prototux.aare.ui.theme.CarTheme
import net.prototux.aare.ui.theme.LocalCarDimens
import net.prototux.aare.ui.theme.LocalCarBarColor
import net.prototux.aare.ui.theme.carDimensForScale

/**
 * Everything on the car screen that doesn't depend on how it reaches the car: the app list,
 * hosted car apps, media, notices and the root composable. A projection session (real head unit)
 * and the on-phone preview both drive one of these.
 *
 * Main thread only, except the properties documented as thread-safe for [HostEnvironment].
 */
class CarRuntime(
    val context: Context,
    private val scope: CoroutineScope,
    val settings: Settings,
    val media: MediaHub,
    /** Release [media] in [stop]: true when this runtime created it (the preview), false when shared. */
    private val ownsMedia: Boolean = true,
    /** The car session's runtime (false for the on-phone preview): it takes [active] over a preview. */
    private val primary: Boolean = true,
    /** Offer the "Phone screen" entry at all (off for sessions from the developer TCP server unless opted in). */
    private val phoneScreenAllowed: Boolean = true,
) : HostEnvironment {

    val ui = CarUiState()
    val icons = IconLoader(context, this)
    private val main = Handler(Looper.getMainLooper())

    /** One Maps Virtual Display for this car session; survives Dashboard/full-screen composition changes. */
    private val mapsHostedSession = HostedAppDisplayController(
        context.applicationContext,
        extinguishEnabled = primary,
        initialPhoneScreenPowerMode = settings.phoneScreenPowerMode,
    )
    /** One persistent hosted-display controller per Split Screen slot. */
    private val splitHostedSessions = ConcurrentHashMap<Int, HostedAppDisplayController>()
    /** Package-wide mute state mirrors Android's PLAY_AUDIO App Op across Split Screen sessions. */
    private val splitMutedPackages = mutableStateMapOf<String, Boolean>().apply {
        context.getSharedPreferences("mereview_split_audio", Context.MODE_PRIVATE).all.forEach { (pkg, value) ->
            if (value is Boolean && value) put(pkg, true)
        }
    }
    /** Native speech-to-text for the Split Screen microphone button. */
    private var splitVoiceRecognizer: SpeechRecognizer? = null

    private fun startSplitVoiceTyping(slot: Int, onListeningChanged: (Boolean) -> Unit) {
        if (context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(context, "กรุณาอนุญาตสิทธิ์ไมโครโฟนใน Mereview ก่อนใช้งาน", Toast.LENGTH_SHORT).show()
            onListeningChanged(false)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            Toast.makeText(context, "อุปกรณ์ไม่พบบริการแปลงเสียงเป็นข้อความ", Toast.LENGTH_SHORT).show()
            onListeningChanged(false)
            return
        }
        runCatching { splitVoiceRecognizer?.cancel(); splitVoiceRecognizer?.destroy() }
        var completed = false
        val recognizer = runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrElse {
            Log.w(TAG, "could not create speech recognizer", it)
            onListeningChanged(false)
            return
        }
        splitVoiceRecognizer = recognizer
        fun finish() {
            if (completed) return
            completed = true
            if (splitVoiceRecognizer === recognizer) splitVoiceRecognizer = null
            runCatching { recognizer.destroy() }
            onListeningChanged(false)
        }
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onError(error: Int) {
                Log.w(TAG, "Split Screen speech recognition failed: error=$error")
                finish()
            }
            override fun onResults(results: Bundle?) {
                val phrase = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()?.trim().orEmpty()
                if (phrase.isNotEmpty() && ui.screen == CarScreen.App(SPLIT_SCREEN_ID)) {
                    splitSession(slot).typeText(phrase)
                }
                finish()
            }
            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "th-TH")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "th-TH")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            recognizer.startListening(intent)
            onListeningChanged(true)
        } catch (t: Throwable) {
            Log.w(TAG, "could not start Split Screen speech recognition", t)
            finish()
        }
    }


    private fun splitSession(slot: Int): HostedAppDisplayController =
        splitHostedSessions.getOrPut(slot) {
            HostedAppDisplayController(
                context.applicationContext,
                extinguishEnabled = primary,
                initialPhoneScreenPowerMode = settings.phoneScreenPowerMode,
            )
        }

    private fun releaseSplitSessions() {
        splitHostedSessions.values.forEach { runCatching { it.release() } }
        splitHostedSessions.clear()
    }

    private fun exitSplitScreen() {
        runCatching { splitVoiceRecognizer?.cancel(); splitVoiceRecognizer?.destroy() }
        splitVoiceRecognizer = null
        releaseSplitSessions()
        ui.splitExpandedSlot = null
        ui.splitAppIds.clear()
        ui.screen = CarScreen.Dashboard
    }

    /** Hosted car app connections by entry id. */
    private val connections = mutableStateMapOf<String, CarAppConnection>()
    /** Apps that finished themselves: only an explicit open ([connection]) starts them again, not the composition. */
    private val finished = HashSet<String>()
    private val carApps = HashMap<String, CarAppInfo>()
    private val visibleCount = HashMap<CarAppConnection, Int>()

    /** Hooks the projection session sets: navigation status to the cluster, microphone, etc. */
    var onTrip: ((CarAppConnection, Trip?) -> Unit)? = null
    var microphone: ((sink: (ByteArray, Int, Int) -> Unit, onStopped: () -> Unit) -> MicHandle?)? = null
    var onAssistant: (() -> Unit)? = null
    /** The screen-capture consent (car audio), which also lets the phone screen be mirrored. */
    /** Prevents repeatedly bringing Maps to the phone foreground when returning to Dashboard. */
    var autoNavigationLaunchAttempted: Boolean = false
    /** Avoids repeatedly opening the phone's projection-consent screen after denial. */
    var mapCapturePromptAttempted: Boolean = false
    var projection: () -> MediaProjection? = { null }
    /** Guidance from a navigation app on the phone (Google Maps, Waze…) changed, or ended (null). */
    var onPhoneGuidance: ((PhoneGuidance?) -> Unit)? = null
    /** Hands the screen back to the car's own UI; null (no "Exit to car" entry) without a head unit. Set before [start]. */
    var exitToCar: (() -> Unit)? = null

    // ------------------------------------------------------------------ HostEnvironment

    override val driving: Boolean get() = ui.drivingRestricted
    override val night: Boolean get() = ui.night
    override var screenWidthDp by mutableIntStateOf(1280)
    override var screenHeightDp by mutableIntStateOf(720)
    override var densityDpi by mutableIntStateOf(160)
    @Volatile override var carLocation: Location? = null
    @Volatile override var carHeading: Float? = null

    override fun contentLimit(type: Int): Int = when (type) {
        // Android Auto's usual limits: generous when parked, shorter lists while driving.
        ConstraintManager.CONTENT_LIMIT_TYPE_LIST -> if (ui.drivingRestricted) 6 else 100
        ConstraintManager.CONTENT_LIMIT_TYPE_GRID -> if (ui.drivingRestricted) 6 else 100
        ConstraintManager.CONTENT_LIMIT_TYPE_PLACE_LIST -> 6
        ConstraintManager.CONTENT_LIMIT_TYPE_ROUTE_LIST -> 3
        ConstraintManager.CONTENT_LIMIT_TYPE_PANE -> 4
        else -> 6
    }

    override fun toast(app: CarAppConnection, text: CharSequence, long: Boolean) {
        notice(app.info.label, text.toString(), app.info.icon, if (long) 6_000 else 3_500)
    }

    override fun startCarApp(from: CarAppConnection, intent: Intent) {
        val action = intent.action
        // CarContext.startCarApp's documented phone call. Like Android Auto, the host places it for any car app
        // (they use ACTION_DIAL precisely because they don't hold CALL_PHONE). Vanity letters (1-800-FLOWERS) become
        // digits, then only ASCII digits and '+' are kept, so spacing doesn't count toward the length cap. A '*' or
        // '#' makes it a USSD/MMI code ("**21*...#" call forwarding), not a number: refused, as stripping them would
        // dial a different number.
        if ((action == Intent.ACTION_DIAL || action == Intent.ACTION_CALL) && intent.data?.scheme == "tel") {
            val raw = PhoneNumberUtils.convertKeypadLettersToDigits(
                intent.data?.schemeSpecificPart.orEmpty().substringBefore(',').substringBefore(';'),
            )
            // An unescaped '#' starts the URI's fragment, so it isn't in the scheme-specific part: check that too.
            val code = raw.any { it == '*' || it == '#' } || intent.data?.encodedFragment != null
            val number = if (code) "" else raw.filter { it in '0'..'9' || it == '+' }.take(20)
            val id = idOf(from)
            // Car apps stay connected in the background, and AARE hosts any car app (not only Play-approved
            // ones): only the app on screen, or in the assistant bar, calls straight away; any other is asked.
            val onScreen = id != null && ((ui.screen as? CarScreen.App)?.appId == id || ui.assistantAppId == id)
            when {
                code -> {
                    notice(context.getString(R.string.notif_not_calling_title), context.getString(R.string.notif_not_calling_text, from.info.label))
                    if (onScreen) ui.screen = CarScreen.App(PHONE_ID)
                }
                number.isBlank() -> if (onScreen) ui.screen = CarScreen.App(PHONE_ID)
                onScreen -> {
                    Calls.place(context, number)
                    notice(context.getString(R.string.notif_calling_title, number), context.getString(R.string.notif_asked_by, from.info.label))
                    ui.screen = CarScreen.App(PHONE_ID)
                }
                else -> notice(context.getString(R.string.notif_call_confirm_title, number), context.getString(R.string.notif_asked_by, from.info.label), durationMs = 10_000, actions = listOf(context.getString(R.string.common_call) to {
                    Calls.place(context, number)
                    ui.screen = CarScreen.App(PHONE_ID)
                }))
            }
            return
        }
        val isNavigate = action == CarContext.ACTION_NAVIGATE || intent.data?.scheme == "geo" || intent.data?.scheme == "google.navigation"
        // As in CarContext.startCarApp's contract, an explicit component may only start the calling app itself:
        // otherwise any app could hand another a crafted intent and take over the screen. A navigation intent
        // naming another app goes to the driver's navigation app instead.
        val own = intent.component?.takeIf { it.packageName == from.info.packageName }
        val target = when {
            own != null -> connections.values.firstOrNull { it.info.service == own }
                ?: carApps.entries.firstOrNull { it.value.service == own && it.value.packageName !in settings.hiddenApps }?.let { connection(it.key) }
            isNavigate -> navConnection()
            else -> null
        }
        if (target == null) {
            notice(from.info.label, if (isNavigate) context.getString(R.string.notif_no_nav_app) else context.getString(R.string.notif_cant_open))
            return
        }
        val navIntent = if (isNavigate && intent.action != CarContext.ACTION_NAVIGATE) Intent(CarContext.ACTION_NAVIGATE, intent.data) else intent
        target.connect(navIntent)
        show(target)
    }

    override fun finish(app: CarAppConnection) {
        val id = idOf(app) ?: return
        if ((ui.screen as? CarScreen.App)?.appId == id) ui.screen = CarScreen.Dashboard
        if (ui.assistantAppId == id) ui.assistantAppId = null
        // The dashboard's map card would start it again at once. Don't start another one in its
        // place either: two apps that both finish on start would take turns forever.
        if (ui.activeNavAppId == id) ui.activeNavAppId = null
        if (navigatingApp === app) navigationEnded(app)
        visibleCount.remove(app)
        app.release()
        // Before the removal: the screen fading out recomposes on it and would otherwise bind the app again.
        finished += id
        connections.remove(id)
    }

    /** The app whose trip the dashboard and the cluster show. */
    private var navigatingApp: CarAppConnection? = null

    override fun navigationStarted(app: CarAppConnection) {
        if (app.cluster) return
        // One navigation at a time, as in Android Auto: the other app is told to stop.
        connections.values.filter { it !== app && it.navigating }.forEach { it.stopNavigation() }
        navigatingApp = app
        idOf(app)?.let { ui.activeNavAppId = it; settings.lastNavApp = app.info.packageName }
    }

    override fun navigationEnded(app: CarAppConnection) {
        // An app we stopped may end after the new one started: keep the new one's trip.
        if (app.cluster || navigatingApp !== app) return
        navigatingApp = null
        ui.trip = null
        ui.tripPackage = null
        onTrip?.invoke(app, null)
    }

    override fun tripUpdated(app: CarAppConnection, trip: Trip) {
        if (app.cluster) return // the main session reports the same trip
        if (navigatingApp != null && navigatingApp !== app) return
        ui.trip = trip
        ui.tripPackage = app.info.packageName
        onTrip?.invoke(app, trip)
    }

    /** The instrument cluster's session of [nav], if the app has one (FEATURE_CLUSTER). */
    private val clusterConnections = HashMap<String, CarAppConnection>()

    fun clusterConnection(nav: CarAppEntry): CarAppConnection? {
        clusterConnections[nav.id]?.let { return it }
        val info = carApps[nav.id]?.takeIf { CarAppInfo.CATEGORY_CLUSTER in it.categories } ?: return null
        return CarAppConnection(context, info, this, cluster = true).also { clusterConnections[nav.id] = it }
    }

    override fun openMicrophone(app: CarAppConnection, sink: (ByteArray, Int, Int) -> Unit, onStopped: () -> Unit): MicHandle? {
        // Binder thread. Car apps stay bound in the background: only one the driver sees (on screen, on the
        // dashboard's map card, in the assistant bar) or the assistant just asked to listen may open the mic.
        if (!app.shown && ui.assistantAppId?.let { connections[it] } !== app) {
            Log.w(TAG, "${app.info.packageName}: microphone refused, not on screen")
            return null
        }
        // The rail's mic and the assistant bar show when an app listens.
        val handle = microphone?.invoke(sink) { main.post { ui.listening = false }; onStopped() } ?: return null
        main.post { ui.listening = true }
        return MicHandle { handle.close(); main.post { ui.listening = false } }
    }

    // ------------------------------------------------------------------ car screen settings

    /** The car's own day/night signal, if it sent one. */
    private var carNight: Boolean? = null
    /** The head unit's driver position. */
    var rightHandDrive = false
        set(v) { field = v; applyScreenSettings() }

    /** The car's driving signal (parked or not), before the passenger-mode setting. */
    private var carDriving = false

    /** The car says it's moving (true) or parked. */
    fun carDriving(driving: Boolean) {
        carDriving = driving
        applyScreenSettings()
    }

    /** The car's day/night signal changed. */
    fun carNightMode(night: Boolean) {
        carNight = night
        applyScreenSettings()
    }

    /** Applies the theme and bar position settings (also when they change during a drive). */
    private fun applyScreenSettings() {
        val night = when (settings.carTheme) {
            Settings.THEME_DARK -> true
            Settings.THEME_LIGHT -> false
            else -> carNight ?: true
        }
        if (ui.night != night) {
            ui.night = night
            configurationChanged()
        }
        val position = settings.railPosition
        // Passenger mode lifts the driving restrictions (keyboard, list lengths, phone screen).
        ui.drivingRestricted = carDriving && !settings.ignoreDriving
        ui.carPlayStyle = settings.carStyle == Settings.STYLE_CARPLAY
        ui.duskStyle = settings.carStyle == Settings.STYLE_DUSK
        ui.railAutoHide = settings.railAutoHide
        ui.homeMapMusicDefault = settings.homeMapMusicDefault
        ui.musicWidgetSize = settings.musicWidgetSize
        ui.shellLayout = settings.carLayout
        if (!ui.duskStyle) ui.railCollapsed = false
        ui.darkBar = settings.darkBar
        ui.compactRail = settings.railCompact
        ui.railSpacingDp = settings.railSpacingDp
        ui.railShowClock = settings.railShowClock
        ui.railShowWeather = settings.showWeather
        ui.railShowPhoneStatus = settings.railShowPhoneStatus
        ui.railShowNotifications = settings.railShowNotifications
        ui.dashboardMediaFirst = settings.dashboardMediaFirst
        ui.dashboardMapAlwaysBig = settings.dashboardMapAlwaysBig
        ui.dashboardAgendaCount = settings.dashboardAgendaCount
        ui.dashboardAgendaShowLocation = settings.dashboardAgendaShowLocation
        ui.dashboardExtraOrder = settings.dashboardExtraOrder
        ui.launcherShowPhone = settings.launcherShowPhone
        ui.launcherShowNotifications = settings.launcherShowNotifications
        val wallpaper = settings.wallpaper
        if (wallpaper != ui.wallpaper || (wallpaper == Settings.WALLPAPER_CUSTOM && ui.wallpaperImage == null)) {
            ui.wallpaper = wallpaper
            ui.wallpaperImage = null
            if (wallpaper == Settings.WALLPAPER_CUSTOM) scope.launch {
                ui.wallpaperImage = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { android.graphics.BitmapFactory.decodeFile(java.io.File(context.filesDir, Settings.WALLPAPER_FILE).path) }.getOrNull()
                }
            }
        }
        ui.railBottom = position == Settings.RAIL_BOTTOM
        ui.driverOnRight = rightHandDrive
        ui.railOnRight = when (position) {
            Settings.RAIL_LEFT -> false
            Settings.RAIL_RIGHT -> true
            else -> rightHandDrive
        }
    }

    private val settingsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            "car_theme", "rail_position", "rail_auto_hide", "car_style", "car_layout", "dark_bar", "ignore_driving", "service_due_date",
            "rail_compact", "rail_spacing_dp", "rail_show_clock", "rail_show_phone_status",
            "rail_show_notifications", "dashboard_media_first", "dashboard_map_always_big",
            "home_map_music_default", "music_widget_size",
            "dashboard_agenda_count", "dashboard_agenda_show_location", "dashboard_extra_order", "launcher_show_phone", "launcher_show_notifications",
            "show_weather", "show_calendar" ->
                main.post {
                    applyScreenSettings()
                    if (!settings.showCalendar) {
                        ui.nextEvent = null
                        ui.calendarEvents.clear()
                    } else if (key == "show_calendar" || key == "dashboard_agenda_count") {
                        refreshCalendarEvents()
                    }
                }
            "wallpaper" -> main.post { ui.wallpaper = ""; applyScreenSettings() }
            "phone_screen_power_mode" -> scope.launch {
                val mode = settings.phoneScreenPowerMode
                val mapApplied = mapsHostedSession.setPhoneScreenPowerMode(mode)
                if (!mapApplied) Log.w(TAG, "phone screen power mode could not be applied to main display: $mode")
                splitHostedSessions.values.forEach { session ->
                    if (!session.setPhoneScreenPowerMode(mode)) {
                        Log.w(TAG, "phone screen power mode could not be applied to split display: $mode")
                    }
                }
            }
            // Apps shown or hidden from the phone: update the car's app list now.
            "hidden_apps", "phone_screen", "assistant_pkg", "app_order", "rail_apps", "offline_map_app" -> main.post { refreshApps() }
        }
    }

    // ------------------------------------------------------------------ apps

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = refreshApps()
    }

    fun start() {
        running += this
        // Messages, directions and now playing all need the listener bound: make sure it is.
        CarNotificationListener.rebind(context)
        applyScreenSettings()
        settings.registerListener(settingsListener)
        scope.launch {
            val mode = settings.phoneScreenPowerMode
            if (mode != Settings.PHONE_SCREEN_POWER_AUTO) {
                val applied = mapsHostedSession.setPhoneScreenPowerMode(mode)
                if (!applied) Log.w(TAG, "saved phone screen power mode could not be applied: $mode")
            }
        }
        refreshApps()
        context.registerReceiver(packageReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED); addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        })
        scope.launch { media.apps.collectLatest { refreshApps() } }
        scope.launch { watchCalls() }
        scope.launch { watchDashboardInfo() }
        scope.launch {
            CarNotificationListener.guidance.collect { g ->
                // A navigation app hosted on the car screen shows its own guidance.
                val shown = g?.takeUnless { p -> ui.apps.any { it.kind == CarAppKind.NAVIGATION && it.packageName == p.packageName } }
                ui.phoneGuidance = shown
                onPhoneGuidance?.invoke(shown)
            }
        }
        scope.launch {
            media.playback.collectLatest { p ->
                ui.nowPlaying = p?.let {
                    NowPlaying(mediaId(it.packageName), it.title, listOf(it.artist, it.album).filter { s -> s.isNotBlank() }.joinToString(" · "),
                        it.art, it.playing, it.positionMs, it.durationMs, it.sampledAtMs)
                }
                if (p != null && ui.activeMediaAppId == null) ui.activeMediaAppId = mediaId(p.packageName)
            }
        }
    }

    fun stop() {
        runCatching { splitVoiceRecognizer?.cancel(); splitVoiceRecognizer?.destroy() }
        splitVoiceRecognizer = null
        mapsHostedSession.release()
        releaseSplitSessions()
        HostedAppDisplayController.releaseActive()
        running.remove(this)
        runCatching { context.unregisterReceiver(packageReceiver) }
        settings.unregisterListener(settingsListener)
        connections.values.forEach { it.release() }
        connections.clear()
        finished.clear()
        clusterConnections.values.forEach { it.release() }
        clusterConnections.clear()
        if (ownsMedia) media.release()
    }

    /** Rescans car apps (package manager work and icons on a background thread). */
    fun refreshApps() {
        scope.launch {
            val (carAppsAndMessaging, generic) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                Pair(
                    Pair(CarAppCatalog.query(context), AndroidAutoApps.messagingApps(context)),
                    if (AppLauncher(context.applicationContext).hasPrivilegedDisplayAccess()) {
                        GenericAppCatalog.query(context)
                    } else {
                        Log.i(TAG, "No usable Root/Shizuku backend; hiding external-app launcher entries")
                        emptyList()
                    },
                )
            }
            applyApps(carAppsAndMessaging.first, carAppsAndMessaging.second, generic)
        }
    }

    private fun isForcedGenericApp(label: String, packageName: String): Boolean {
        val identity = (label + " " + packageName).lowercase().replace(Regex("[^a-z0-9]"), "")
        return identity.contains("rvxmusic") || identity.contains("fermataauto") ||
            identity.contains("fermatamirror") || identity.contains("fsfermata")
    }

    private fun applyApps(found: List<CarAppInfo>, messaging: List<PhoneApp>, generic: List<GenericAppInfo>) {
        val hidden = settings.hiddenApps
        val assistantPkg = assistantPackage()
        carApps.clear()
        val entries = ArrayList<CarAppEntry>()
        for (app in found) {
            // RVX Music and Fermata are hosted as ordinary launcher activities, not car templates.
            if (isForcedGenericApp(app.label, app.packageName)) continue
            val id = carId(app)
            carApps[id] = app
            if (app.packageName in hidden) continue
            val kind = when {
                app.isNavigation -> CarAppKind.NAVIGATION
                app.packageName == assistantPkg -> CarAppKind.ASSISTANT
                else -> CarAppKind.TEMPLATED
            }
            entries += CarAppEntry(id, app.packageName, app.label, app.icon, kind)
        }
        for (m in media.apps.value) {
            // These apps belong to the generic launcher even if they also expose a media service.
            if (isForcedGenericApp(m.label, m.packageName)) continue
            // An app that has a car UI of its own is shown once, as that.
            if (m.packageName in hidden || entries.any { it.packageName == m.packageName }) continue
            entries += CarAppEntry(mediaId(m.packageName), m.packageName, m.label, m.icon, CarAppKind.MEDIA)
        }
        // Built in, like Android Auto's: calls and the car-side settings.
        entries += CarAppEntry(PHONE_ID, context.packageName, context.getString(R.string.setup_app_entry_phone), builtinIcon(R.drawable.ic_car_phone), CarAppKind.PHONE)
        entries += CarAppEntry(SETTINGS_ID, context.packageName, context.getString(R.string.setup_app_entry_settings), builtinIcon(R.drawable.ic_car_settings), CarAppKind.SETTINGS)
        entries += CarAppEntry(CAR_DATA_ID, context.packageName, "ข้อมูลรถ", builtinIcon(R.drawable.ic_car_data), CarAppKind.CAR_DATA)
        if (settings.offlineMapApp) entries += CarAppEntry(OFFLINE_MAP_ID, context.packageName, "Offline Maps", builtinIcon(R.drawable.ic_offline_map), CarAppKind.OFFLINE_MAP)
        entries += CarAppEntry(NOTIFICATIONS_ID, context.packageName, context.getString(R.string.setup_app_entry_notifications), builtinIcon(R.drawable.ic_car_notifications), CarAppKind.NOTIFICATIONS)
        // AARE-native browser: its UI is rendered inside AARE, not hosted as an external Activity.
        entries += CarAppEntry(BROWSER_ID, context.packageName, "Mereview Browser", builtinIcon(R.drawable.ic_car_browser), CarAppKind.BROWSER)
        entries += CarAppEntry(TV_ID, context.packageName, "TV", builtinIcon(R.drawable.ic_car_tv), CarAppKind.TV)
        // Dedicated website apps run in Mereview's own WebView and do not use Root/Shizuku.
        entries += CarAppEntry(SPLIT_SCREEN_ID, context.packageName, "แบ่งจอ", builtinIcon(R.drawable.ic_split_screen), CarAppKind.SPLIT_SCREEN)
        if (settings.phoneScreen && phoneScreenAllowed) {
            entries += CarAppEntry(PHONE_SCREEN_ID, context.packageName, context.getString(R.string.phone_section_title), builtinIcon(R.drawable.ic_phone_screen), CarAppKind.PHONE_SCREEN)
        }
        for (m in messaging) {
            if (m.packageName in hidden || entries.any { it.packageName == m.packageName }) continue
            entries += CarAppEntry(messagingId(m.packageName), m.packageName, m.label, m.icon, CarAppKind.MESSAGING)
        }
        // Ordinary Android launcher apps are available even when they do not implement the Car App Library.
        // They are hosted on a separate virtual display; Root is required on Android 10+ for unrestricted apps.
        for (app in generic) {
            if (app.packageName in hidden || entries.any { it.packageName == app.packageName }) continue
            entries += CarAppEntry(
                id = genericAppId(app.packageName),
                packageName = app.packageName,
                label = app.label,
                icon = app.icon,
                kind = CarAppKind.GENERIC_APP,
                launchComponent = app.component.flattenToString(),
            )
        }
        // The order chosen on the phone first, then alphabetical.
        val order = settings.appOrder.withIndex().associate { (i, k) -> k to i }
        entries.sortWith(compareBy<CarAppEntry>({ order[orderKey(it)] ?: Int.MAX_VALUE }, { it.label.lowercase() }))
        // Not an app, so outside the user's order: always last, like Android Auto's "Exit".
        if (exitToCar != null) {
            entries += CarAppEntry(EXIT_ID, context.packageName, context.getString(R.string.dash_menu_exit_to_car),
                builtinIcon(R.drawable.ic_car_exit), CarAppKind.EXIT)
        }
        ui.apps.clear()
        ui.apps.addAll(entries)
        ui.railAppIds = if (settings.railAppsConfigured) {
            val railKeys = settings.railApps
            val appOrder = settings.appOrder.withIndex().associate { (index, key) -> key to index }
            railKeys.withIndex()
                .sortedWith(compareBy({ appOrder[it.value] ?: Int.MAX_VALUE }, { it.index }))
                .mapNotNull { (_, key) -> entries.firstOrNull { orderKey(it) == key }?.id }
        } else null
        // Split Screen uses the same entries, order, visibility and hidden-app filtering as the launcher.
        // Internal navigation to Split Screen itself and the non-app "Exit to car" action cannot be nested.
        ui.splitApps.clear()
        ui.splitApps.addAll(entries.filter { it.kind != CarAppKind.EXIT })

        // Restore the selected navigation app. Google Maps is hosted as a GENERIC_APP rather
        // than a Car App navigation service, so include its launchable entry in the dashboard
        // selection. Without this, activeNavAppId stays null (or points at an unrelated template)
        // and the dashboard can show the last app/fallback instead of the persistent Maps surface.
        if (ui.activeNavAppId == null || entries.none { it.id == ui.activeNavAppId }) {
            val nav = entries.filter { it.kind == CarAppKind.NAVIGATION && it.id !in finished }
            val maps = entries.firstOrNull {
                it.packageName == GOOGLE_MAPS_PACKAGE &&
                    it.kind == CarAppKind.GENERIC_APP &&
                    !it.launchComponent.isNullOrBlank() &&
                    it.id !in finished
            }
            val lastNav = nav.firstOrNull { it.packageName == settings.lastNavApp }
            val offline = entries.firstOrNull { it.kind == CarAppKind.OFFLINE_MAP }
            ui.activeNavAppId = (maps ?: lastNav ?: nav.singleOrNull() ?: offline)?.id
        }
        if (ui.activeMediaAppId == null) {
            ui.activeMediaAppId = entries.firstOrNull { it.kind == CarAppKind.MEDIA && it.packageName == settings.lastMediaApp }?.id
        }
    }

    /** Refresh the calendar agenda immediately when its permission or display settings change. */
    private fun refreshCalendarEvents() {
        scope.launch {
            val events = if (settings.showCalendar) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    DashboardInfo.nextEvents(context, settings.dashboardAgendaCount)
                }
            } else emptyList()
            ui.calendarEvents.clear()
            ui.calendarEvents.addAll(events)
            ui.nextEvent = events.firstOrNull()
        }
    }

    /** The weather (every 30 minutes) and upcoming calendar events (every 5), for the rail and dashboard. */
    private suspend fun watchDashboardInfo() {
        var lastWeather = 0L
        while (true) {
            val now = System.currentTimeMillis()
            if (!settings.showWeather) ui.weather = null
            else if (now - lastWeather > 30 * 60_000) {
                val where = carLocation ?: DashboardInfo.phoneLocation(context)
                if (where != null) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { DashboardInfo.weather(where) }?.let { ui.weather = it; lastWeather = now }
                }
            }
            val events = if (settings.showCalendar) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    DashboardInfo.nextEvents(context, settings.dashboardAgendaCount)
                }
            } else emptyList()
            ui.calendarEvents.clear()
            ui.calendarEvents.addAll(events)
            ui.nextEvent = events.firstOrNull()
            kotlinx.coroutines.delay(5 * 60_000)
        }
    }

    /** Navigates to [place] in the car's navigation app (geo: query), or false without one. */
    fun navigateTo(place: String): Boolean {
        val nav = ui.app(ui.activeNavAppId) ?: ui.apps.firstOrNull { it.kind == CarAppKind.NAVIGATION } ?: return false
        val conn = connection(nav.id) ?: return false
        conn.connect(Intent(CarContext.ACTION_NAVIGATE).setData(android.net.Uri.parse("geo:0,0?q=" + android.net.Uri.encode(place))))
        ui.activeNavAppId = nav.id
        ui.screen = CarScreen.App(nav.id)
        return true
    }

    /** Phone calls for the car's call card: polled, as no telephony listener needs fewer permissions. */
    private suspend fun watchCalls() {
        var since = 0L
        var last = TelephonyManager.CALL_STATE_IDLE
        var lastAutoSpeaker = settings.autoSpeakerOnCall
        while (true) {
            val state = Calls.state(context)
            val autoSpeaker = settings.autoSpeakerOnCall
            val stateChanged = state != last
            if (stateChanged) {
                since = System.currentTimeMillis()
                last = state
            }
            if (stateChanged || autoSpeaker != lastAutoSpeaker) {
                if (state == TelephonyManager.CALL_STATE_OFFHOOK && autoSpeaker) {
                    Calls.useSpeaker(context)
                } else {
                    Calls.releaseSpeaker(context)
                }
                lastAutoSpeaker = autoSpeaker
            }
            val name = CarNotificationListener.caller.value
            val call = when (state) {
                TelephonyManager.CALL_STATE_RINGING -> CarCall(ringing = true, name = name ?: context.getString(R.string.phone_incoming_call), sinceMs = since)
                TelephonyManager.CALL_STATE_OFFHOOK -> CarCall(ringing = false, name = name ?: context.getString(R.string.phone_call_fallback_name), sinceMs = since)
                else -> null
            }
            if (call != ui.call) ui.call = call
            kotlinx.coroutines.delay(if (state == TelephonyManager.CALL_STATE_IDLE) 1_500 else 500)
        }
    }

    /** Starts the last media app playing again (the "resume music" setting). */
    fun resumeMedia() {
        scope.launch {
            // The app list and the media apps come in asynchronously: give them a moment.
            kotlinx.coroutines.delay(1_500)
            val app = media.apps.value.firstOrNull { it.packageName == settings.lastMediaApp } ?: return@launch
            media.select(app)
            // A play before the app is connected is dropped (playPause then only connects).
            val waitMs = 10_000L
            if (!media.awaitConnection(waitMs)) {
                val line = "resume music: ${app.label} wasn't ready, not playing (waited up to ${waitMs / 1_000} s)"
                Log.w(TAG, line)
                DiagLog.add(line)
                return@launch
            }
            if (media.playback.value?.playing != true) media.playPause()
        }
    }

    /** How [Settings.appOrder] names an entry: its package, or its id for AARE's own apps. */
    private fun orderKey(e: CarAppEntry) = if (e.packageName == context.packageName) e.id else e.packageName

    private fun builtinIcon(res: Int) = ContextCompat.getDrawable(context, res)?.toBitmap(128, 128)

    /** Packages of the navigation apps hosted on the car screen. */
    fun navigationPackages(): Set<String> = carApps.values.filter { it.isNavigation }.mapTo(HashSet()) { it.packageName }

    /** The connection for a car app entry, created on first use. */
    fun connection(id: String): CarAppConnection? {
        finished.remove(id)
        connections[id]?.let { return it }
        val info = carApps[id] ?: return null
        return CarAppConnection(context, info, this).also { connections[id] = it }
    }

    /** The connection the car screen draws: like [connection], but doesn't start an app that finished itself again. */
    private fun shownConnection(id: String): CarAppConnection? = if (id in finished) connections[id] else connection(id)

    private fun navConnection(): CarAppConnection? {
        val id = ui.activeNavAppId ?: ui.apps.firstOrNull { it.kind == CarAppKind.NAVIGATION }?.id ?: return null
        ui.activeNavAppId = id
        return connection(id)
    }

    private fun idOf(conn: CarAppConnection): String? = connections.entries.firstOrNull { it.value === conn }?.key

    private fun show(conn: CarAppConnection) {
        idOf(conn)?.let { ui.screen = CarScreen.App(it) }
    }

    fun acquireVisible(conn: CarAppConnection) {
        val n = (visibleCount[conn] ?: 0) + 1
        visibleCount[conn] = n
        if (n == 1) conn.setVisible(true)
    }

    fun releaseVisible(conn: CarAppConnection) {
        val n = (visibleCount[conn] ?: 1) - 1
        if (n <= 0) {
            visibleCount.remove(conn)
            // Let the other copy (dashboard card ↔ full screen) take over before stopping the app.
            main.postDelayed({ if ((visibleCount[conn] ?: 0) == 0) conn.setVisible(false) }, 500)
        } else visibleCount[conn] = n
    }

    /** Pushes car GPS/compass to subscribed apps. Any thread. */
    fun carSensorsChanged() = main.post { connections.values.forEach { it.carSensorsChanged() } }

    /** Night mode or screen size changed: tell running apps. */
    fun configurationChanged() {
        connections.values.forEach { it.configurationChanged() }
        clusterConnections.values.forEach { it.configurationChanged() }
    }

    // ------------------------------------------------------------------ notices

    /** Notice keys (LazyColumn keys): two notices in the same millisecond must not collide. */
    private var noticeSeq = 0L

    /** Keeps a notification (a message) for the notification centre. */
    fun remember(title: String, text: String, icon: Bitmap?, actions: List<Pair<String, () -> Unit>>) {
        ui.history.add(0, CarNotice("h${++noticeSeq}", title, text, icon, actions))
        while (ui.history.size > 30) ui.history.removeAt(ui.history.lastIndex)
        if ((ui.screen as? CarScreen.App)?.appId != NOTIFICATIONS_ID) ui.unseen++
    }

    fun notice(title: String, text: String, icon: Bitmap? = null, durationMs: Long = 4_000, actions: List<Pair<String, () -> Unit>> = emptyList(), message: Boolean = false) {
        val n = CarNotice("n${++noticeSeq}", title, text, icon, actions, message = message)
        ui.notices.add(n)
        main.postDelayed({ ui.notices.remove(n) }, durationMs)
    }

    // ------------------------------------------------------------------ actions from the car UI

    val actions = object : CarActions {
        override fun openApp(app: CarAppEntry) {
            // No screen of its own and not a recent app: the projection stays as it is until the car takes focus.
            if (app.kind == CarAppKind.EXIT) { exitToCar?.invoke(); return }
            if (app.kind == CarAppKind.SPLIT_SCREEN) {
                releaseSplitSessions()
                ui.splitLayoutId = "two-left-right"
                ui.splitSelectingSlot = 0
                ui.splitExpandedSlot = null
                ui.splitAppIds.clear()
                ui.screen = CarScreen.App(SPLIT_SCREEN_ID)
                return
            }
            if (app.kind == CarAppKind.BROWSER || app.kind == CarAppKind.TV) {
                ui.screen = CarScreen.App(app.id)
                ui.recentAppIds.remove(app.id)
                ui.recentAppIds.add(0, app.id)
                while (ui.recentAppIds.size > 6) ui.recentAppIds.removeAt(ui.recentAppIds.lastIndex)
                return
            }
            if (app.kind == CarAppKind.GENERIC_APP) {
                // Keep Google Maps as the dashboard's navigation source even after another
                // hosted app is opened and closed. Other generic apps must not replace it.
                if (app.packageName == GOOGLE_MAPS_PACKAGE) {
                    ui.activeNavAppId = app.id
                    settings.lastNavApp = app.packageName
                }
                ui.screen = CarScreen.App(app.id)
                ui.recentAppIds.remove(app.id)
                ui.recentAppIds.add(0, app.id)
                while (ui.recentAppIds.size > 6) ui.recentAppIds.removeAt(ui.recentAppIds.lastIndex)
                return
            }
            when (app.kind) {
                CarAppKind.MEDIA -> {
                    ui.activeMediaAppId = app.id
                    settings.lastMediaApp = app.packageName
                    media.apps.value.firstOrNull { it.packageName == app.packageName }?.let { media.select(it) }
                }
                CarAppKind.NAVIGATION -> {
                    ui.activeNavAppId = app.id
                    settings.lastNavApp = app.packageName
                    connection(app.id)?.connect()
                }
                CarAppKind.OFFLINE_MAP -> {
                    ui.activeNavAppId = app.id
                    settings.lastNavApp = app.packageName
                }
                else -> connection(app.id)?.connect()
            }
            ui.screen = CarScreen.App(app.id)
            ui.recentAppIds.remove(app.id)
            ui.recentAppIds.add(0, app.id)
            while (ui.recentAppIds.size > 6) ui.recentAppIds.removeAt(ui.recentAppIds.lastIndex)
        }

        override fun goHome() { ui.screen = CarScreen.Dashboard }
        override fun openLauncher() { ui.screen = CarScreen.Launcher }
        override fun back() = this@CarRuntime.back()
        override fun assistant() { this@CarRuntime.assistant() }
        override fun mediaPlayPause() = media.userPlayPause()
        override fun mediaNext() = media.userNext()
        override fun mediaPrevious() = media.userPrevious()
        override fun dismissNotice(notice: CarNotice) { ui.notices.remove(notice) }
        override fun answerCall() = Calls.answer(context)
        override fun endCall() = Calls.end(context)
        override fun navigateTo(place: String) {
            if (!this@CarRuntime.navigateTo(place)) notice(context.getString(R.string.notif_navigation_title), context.getString(R.string.notif_navigation_no_app_text))
        }
        override fun restorePhoneDisplay() {
            scope.launch {
                val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { PhoneScreenDisplayProfile.restore(context) }
                notice("Mereview", if (result.getOrDefault(false)) "คืนค่าความละเอียด DPI และการหมุนหน้าจอมือถือแล้ว" else result.exceptionOrNull()?.message ?: "ไม่มีค่าหน้าจอที่ต้องคืน")
            }
        }
    }

    /** The chosen assistant's package, or the phone's default assistant. */
    private fun assistantPackage(): String? = settings.assistantPackage ?: Assistants.phoneDefault(context)

    /**
     * Steering-wheel voice button or the rail's mic. An assistant with a car app (Lapin, for example)
     * opens on the car screen and is asked to listen with ACTION_VOICE_COMMAND; any other assistant
     * opens on the phone.
     */
    fun assistant() {
        onAssistant?.invoke()
        val pkg = assistantPackage()
        if (pkg == null) {
            notice(context.getString(R.string.notif_assistant_title), context.getString(R.string.notif_assistant_choose_text))
            return
        }
        val entry = ui.apps.firstOrNull { it.packageName == pkg && it.kind != CarAppKind.MEDIA && it.kind != CarAppKind.NAVIGATION }
        val conn = entry?.let { connection(it.id) }
        if (entry != null && conn != null) {
            // Like Android Auto's assistant: a bar over whatever is on screen, not the app full screen. Set before
            // the intent goes out: the app may open the microphone before the bar is drawn (see openMicrophone).
            if ((ui.screen as? CarScreen.App)?.appId != entry.id) ui.assistantAppId = entry.id
            conn.connect(Intent(Intent.ACTION_VOICE_COMMAND).setComponent(conn.info.service))
            return
        }
        val label = Assistants.label(context, pkg) ?: pkg
        if (Assistants.startOnPhone(context, pkg)) {
            notice(context.getString(R.string.notif_assistant_title), context.getString(R.string.notif_assistant_no_car_screen, label))
        } else {
            notice(context.getString(R.string.notif_assistant_title), context.getString(R.string.notif_assistant_cant_open, label))
        }
    }

    /** Set by a screen with its own back stack (a conversation in a messaging app): true if it handled back. */
    var screenBack: (() -> Boolean)? = null

    /** Back key from the car. */
    fun back() {
        if (ui.assistantAppId != null) { ui.assistantAppId = null; return }
        if (screenBack?.invoke() == true) return
        when (val s = ui.screen) {
            is CarScreen.App -> {
                val entry = ui.app(s.appId)
                if (entry?.kind == CarAppKind.SPLIT_SCREEN) {
                    exitSplitScreen()
                } else if (entry?.kind == CarAppKind.BROWSER) {
                    ui.screen = CarScreen.Launcher
                } else if (entry?.kind == CarAppKind.GENERIC_APP) {
                    if (!HostedAppDisplayController.sendBackToActiveApp()) ui.screen = CarScreen.Launcher
                } else {
                    val conn = connections[s.appId]
                    // An app still connecting or that failed has no screen to go back in: leave it.
                    if (conn != null && conn.status == CarAppConnection.Status.READY) conn.back() else ui.screen = CarScreen.Dashboard
                }
            }
            CarScreen.Launcher -> ui.screen = CarScreen.Dashboard
            CarScreen.Dashboard -> Unit
        }
    }

    // ------------------------------------------------------------------ UI

    /** The whole car screen. */
    @Composable
    fun Root(modifier: Modifier = Modifier) {
        val mediaApps by media.apps.collectAsState()
        val themeRevision = remember { mutableIntStateOf(0) }
        DisposableEffect(settings) {
            val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == "car_palette" || key == "car_accent_hex" ||
                    key == "car_custom_accent_enabled" || key == "car_bar_color_hex"
                ) themeRevision.intValue++
            }
            settings.registerListener(listener)
            onDispose { settings.unregisterListener(listener) }
        }
        themeRevision.intValue
        val currentHostedApp = (ui.screen as? CarScreen.App)?.let { ui.app(it.appId) }
        var hostedKeyboardVisible by remember { mutableStateOf(false) }
        var suppressHostedKeyboard by remember(currentHostedApp?.id) { mutableStateOf(false) }
        LaunchedEffect(currentHostedApp?.id) {
            while (currentHostedApp?.kind == CarAppKind.GENERIC_APP) {
                val displayId = mapsHostedSession.displayId
                val imeDisplayId = if (displayId != android.view.Display.INVALID_DISPLAY) {
                    mapsHostedSession.imeTargetDisplayId()
                } else {
                    -1
                }
                val imeVisible = displayId != android.view.Display.INVALID_DISPLAY && imeDisplayId == displayId
                if (!imeVisible) suppressHostedKeyboard = false
                hostedKeyboardVisible = imeVisible && !suppressHostedKeyboard
                kotlinx.coroutines.delay(350)
            }
            hostedKeyboardVisible = false
        }
        val hostedKeyboardSink = remember(currentHostedApp?.id) {
            object : KeyboardSink {
                override fun type(text: String) = mapsHostedSession.typeText(text)
                override fun backspace() = mapsHostedSession.sendKey(android.view.KeyEvent.KEYCODE_DEL)
                override fun submit() = mapsHostedSession.sendKey(android.view.KeyEvent.KEYCODE_ENTER)
                override fun hide() {
                    suppressHostedKeyboard = true
                    hostedKeyboardVisible = false
                    mapsHostedSession.sendKey(android.view.KeyEvent.KEYCODE_BACK)
                }
            }
        }
        // Scale only Mereview's car UI to the actual head-unit content area; hosted Virtual Displays
        // retain their own resolution and density.
        val carUiScale = minOf(screenWidthDp / 1280f, screenHeightDp / 720f).coerceIn(0.68f, 1f)
        val accentColor = if (settings.carCustomAccentEnabled) runCatching {
            settings.carAccentHex.takeIf { it.isNotBlank() }?.let { android.graphics.Color.parseColor(it) }
                ?.let { androidx.compose.ui.graphics.Color(it) }
        }.getOrNull() else null
        val barColor = runCatching {
            settings.carBarColorHex.takeIf { it.isNotBlank() }?.let { android.graphics.Color.parseColor(it) }
                ?.let { androidx.compose.ui.graphics.Color(it) }
        }.getOrNull()
        CarTheme(night = ui.night, palette = settings.carPalette, accentColor = accentColor, scale = carUiScale) {
            CompositionLocalProvider(
                LocalCarDimens provides carDimensForScale(carUiScale),
                LocalCarBarColor provides barColor,
            ) {
                CarShell(
                    state = ui,
                    actions = actions,
                    appContent = { app, mod ->
                        when (app.kind) {
                            CarAppKind.MEDIA -> {
                                val m = mediaApps.firstOrNull { it.packageName == app.packageName }
                                if (m != null) media.Screen(m, ui.drivingRestricted, mod)
                            }
                            CarAppKind.MESSAGING -> MessagingScreen(app, ui.drivingRestricted, this, mod)
                            CarAppKind.PHONE_SCREEN -> MirrorScreen(this, ui.drivingRestricted, mod)
                            CarAppKind.CAR_DATA -> CarDataScreen(mod)
                            // All hosted launcher apps share one Virtual Display session.
                            // Switching to another app reuses the display; returning to Dashboard
                            // reattaches Maps to that same display and brings its task forward.
                            CarAppKind.GENERIC_APP -> HostedAppScreen(
                                app,
                                modifier = mod,
                                sharedController = mapsHostedSession,
                            )
                            CarAppKind.BROWSER -> BrowserScreen(this, mod)
                            CarAppKind.TV -> TvScreen(context, mod)
                            CarAppKind.WEB_APP -> BrowserScreen(
                                this, mod, initialUrl = app.webUrl ?: "https://www.google.com/",
                                screenTitle = app.label, dedicatedToolbar = true,
                            )
            CarAppKind.SPLIT_SCREEN -> SplitScreenContent(
                state = ui,
                mutedPackages = splitMutedPackages,
                onRenderApp = { app, slot, slotModifier, onTouchActivity ->
                    when (app.kind) {
                        CarAppKind.SPLIT_SCREEN -> Column(slotModifier.padding(16.dp)) {
                            androidx.compose.material3.Text("ไม่รองรับการเปิดหน้าจอแบ่งจอซ้อนภายในช่อง Split Screen")
                        }
                        CarAppKind.MEDIA -> {
                            val mediaApp = mediaApps.firstOrNull { it.packageName == app.packageName }
                            if (mediaApp != null) media.Screen(mediaApp, ui.drivingRestricted, slotModifier)
                        }
                        CarAppKind.MESSAGING -> MessagingScreen(app, ui.drivingRestricted, this, slotModifier)
                        CarAppKind.PHONE_SCREEN -> MirrorScreen(this, ui.drivingRestricted, slotModifier)
                        CarAppKind.PHONE -> PhoneScreen(this, slotModifier)
                        CarAppKind.SETTINGS -> CarSettingsScreen(settings, slotModifier)
                        CarAppKind.CAR_DATA -> CarDataScreen(slotModifier)
                        CarAppKind.OFFLINE_MAP -> OfflineMapScreen(slotModifier)
                        CarAppKind.NOTIFICATIONS -> NotificationsScreen(ui, slotModifier)
                        CarAppKind.NAVIGATION, CarAppKind.ASSISTANT, CarAppKind.TEMPLATED ->
                            shownConnection(app.id)?.let { CarAppScreen(it, this, slotModifier) }
                        CarAppKind.GENERIC_APP -> HostedAppScreen(app, modifier = slotModifier, sharedController = splitSession(slot), onTouchActivity = onTouchActivity)
                        CarAppKind.BROWSER -> BrowserScreen(this, slotModifier, onTouchActivity = onTouchActivity)
                        CarAppKind.TV -> TvScreen(context, slotModifier)
                        CarAppKind.WEB_APP -> BrowserScreen(
                            this, slotModifier, initialUrl = app.webUrl ?: "https://www.google.com/",
                            screenTitle = app.label, dedicatedToolbar = true,
                            onTouchActivity = onTouchActivity,
                        )
                        else -> HostedAppScreen(app, modifier = slotModifier, sharedController = splitSession(slot), onTouchActivity = onTouchActivity)
                    }
                },
                onExit = ::exitSplitScreen,
                onTypeText = { slot, text -> splitSession(slot).typeText(text) },
                onKey = { slot, keyCode -> splitSession(slot).sendKey(keyCode) },
                onSetMute = { slot, packageName, muted, onResult ->
                    val controller = splitSession(slot)
                    scope.launch(Dispatchers.IO) {
                        val success = controller.setAudioMuted(packageName, muted)
                        main.post {
                            if (success) {
                                splitMutedPackages[packageName] = muted
                                context.getSharedPreferences("mereview_split_audio", Context.MODE_PRIVATE)
                                    .edit().putBoolean(packageName, muted).apply()
                            }
                            onResult(success)
                        }
                    }
                },
                onVoiceInput = { slot, onListeningChanged ->
                    startSplitVoiceTyping(slot, onListeningChanged)
                },
                onImeTargetSlot = {
                    val sessions = splitHostedSessions.toMap()
                    val imeProbe = sessions.values.firstOrNull { it.displayId != android.view.Display.INVALID_DISPLAY }
                    val targetDisplay = imeProbe?.imeTargetDisplayId() ?: -1
                    sessions.entries.firstOrNull { it.value.displayId == targetDisplay }?.key ?: -1
                },
            )
                            CarAppKind.PHONE -> PhoneScreen(this, mod)
                            CarAppKind.SETTINGS -> CarSettingsScreen(settings, mod)
                            CarAppKind.CAR_DATA -> CarDataScreen(mod)
                            CarAppKind.OFFLINE_MAP -> OfflineMapScreen(mod)
                            CarAppKind.NOTIFICATIONS -> NotificationsScreen(ui, mod)
                            else -> shownConnection(app.id)?.let { CarAppScreen(it, this, mod) }
                        }
                    },
                    navMap = { app, mod ->
                        if (app.kind == CarAppKind.OFFLINE_MAP) OfflineMapScreen(mod)
                        else shownConnection(app.id)?.let { CarAppScreen(it, this, mod, compact = true) }
                    },
                    phoneMapPreview = { mod ->
                        val maps = ui.apps.firstOrNull {
                            it.packageName == GOOGLE_MAPS_PACKAGE && !it.launchComponent.isNullOrBlank()
                        }
                        if (maps != null) {
                            HostedAppScreen(
                                maps,
                                modifier = mod,
                                sharedController = mapsHostedSession,
                                previewMode = true,
                                onPreviewTap = { ui.screen = CarScreen.App(maps.id) },
                            )
                        } else NavigationFallbackPreview(ui, mod)
                    },
                    overlay = { mod ->
                        Column(mod.fillMaxWidth()) {
                            val entry = ui.app(ui.assistantAppId)
                            val conn = entry?.let { shownConnection(it.id) }
                            if (entry != null && conn != null) {
                                AssistantBar(entry, conn, this@CarRuntime, Modifier.fillMaxWidth(),
                                    onClose = { ui.assistantAppId = null },
                                    onExpand = { ui.assistantAppId = null; ui.screen = CarScreen.App(entry.id) })
                            }
                            if (hostedKeyboardVisible) {
                                CarKeyboard(
                                    mode = KeyboardMode.Text,
                                    sink = hostedKeyboardSink,
                                    submitIcon = Icons.AutoMirrored.Rounded.KeyboardReturn,
                                    modifier = Modifier.fillMaxWidth(),
                                    keyHeight = 30.dp,
                                    extendedSymbols = true,
                                )
                            }
                        }
                    },
                    modifier = modifier,
                )
            }
        }
    }

    companion object {
        private const val TAG = "AareRuntime"
        private const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"
        fun carId(app: CarAppInfo) = "car:${app.service.flattenToShortString()}"
        fun mediaId(pkg: String) = "media:$pkg"
        fun messagingId(pkg: String) = "messages:$pkg"
        fun genericAppId(pkg: String) = "app:$pkg"
        const val PHONE_SCREEN_ID = "phone-screen"
        const val PHONE_ID = "phone"
        const val SETTINGS_ID = "car-settings"
        const val CAR_DATA_ID = "car-data"
        const val OFFLINE_MAP_ID = "offline-map"
        const val NOTIFICATIONS_ID = "notifications"
        const val BROWSER_ID = "aare-browser"
        const val TV_ID = "mereview-tv"
        const val SPLIT_SCREEN_ID = "split-screen"
        const val EXIT_ID = "exit-to-car"

        /** Started runtimes, oldest first. Main thread. */
        private val running = ArrayList<CarRuntime>()

        /**
         * The car screen being driven now, for the voice assistant's car tools: the car session's
         * runtime, or the preview's when no car is connected (opening or closing the preview
         * during a drive doesn't take the car away). Main thread.
         */
        val active: CarRuntime? get() = running.lastOrNull { it.primary } ?: running.lastOrNull()
    }
}
