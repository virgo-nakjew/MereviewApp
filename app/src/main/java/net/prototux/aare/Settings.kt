package net.prototux.aare

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.util.UUID

/** User settings, in one SharedPreferences file. */
class Settings(context: Context) {
    /** Not the Activity [Settings] may be made with, so an instance kept around does not leak it. */
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Serve the developer "head unit server" like Android Auto does, through adb (for DHU/openauto/headunit-revived). */
    var headUnitServer: Boolean
        get() = prefs.getBoolean("hu_server", false)
        set(v) = prefs.edit { putBoolean("hu_server", v) }

    /** Write the protocol frame trace to the in-app connection log too, to capture it without adb. */
    var verboseProtocolLog: Boolean
        get() = prefs.getBoolean("verbose_protocol_log", false)
        set(v) = prefs.edit { putBoolean("verbose_protocol_log", v) }

    /** Also accept head units from the network (TCP 5277, no authentication). Switched off again after one session if [headUnitServerLanOnce]. */
    var headUnitServerLan: Boolean
        get() = prefs.getBoolean("hu_server_lan", false)
        set(v) = prefs.edit { putBoolean("hu_server_lan", v) }

    /** Switch [headUnitServerLan] off once a network session starts. Off keeps it on, for openauto/Headunit Revived. */
    var headUnitServerLanOnce: Boolean
        get() = prefs.getBoolean("hu_server_lan_once", true)
        set(v) = prefs.edit { putBoolean("hu_server_lan_once", v) }

    /** Offer "Phone screen" on head unit server sessions too: the server's peer is unauthenticated, so off by default. */
    var headUnitServerMirror: Boolean
        get() = prefs.getBoolean("head_unit_server_mirror", false)
        set(v) = prefs.edit { putBoolean("head_unit_server_mirror", v) }

    /** Connect wirelessly to bonded head units that advertise wireless Android Auto. */
    var wireless: Boolean
        get() = prefs.getBoolean("wireless", true)
        set(v) = prefs.edit { putBoolean("wireless", v) }

    /** Auto-select the wireless Android Auto handshake per adapter, or force one variant. */
    var wirelessCompatMode: String
        get() = prefs.getString("wireless_compat_mode", WIRELESS_COMPAT_AUTO) ?: WIRELESS_COMPAT_AUTO
        set(v) = prefs.edit { putString("wireless_compat_mode", v) }

    /** The handshake that reached the AAP TCP server for each paired head unit. */
    fun wirelessProfileFor(address: String): Boolean? =
        prefs.getStringSet("wireless_profiles", emptySet()).orEmpty()
            .firstOrNull { it.startsWith("$address\t") }?.endsWith("\t1")

    fun rememberWirelessProfile(address: String, official: Boolean) {
        val others = prefs.getStringSet("wireless_profiles", emptySet()).orEmpty()
            .filterNot { it.startsWith("$address\t") }
        prefs.edit { putStringSet("wireless_profiles", (others + "$address\t${if (official) 1 else 0}").toSet()) }
    }

    fun forgetWirelessProfiles() = prefs.edit { remove("wireless_profiles") }

    /** Check GitHub for a newer release and warn on the home screen. Off never touches the network. */
    var checkUpdates: Boolean
        get() = prefs.getBoolean("check_updates", true)
        set(v) = prefs.edit { putBoolean("check_updates", v) }

    // Update-check cache (see UpdateChecker): the latest release seen and its page, when we last
    // asked, and the version the user dismissed. Versions are stored without a leading "v".
    var updateLatestVersion: String?
        get() = prefs.getString("update_latest_version", null)
        set(v) = prefs.edit { putString("update_latest_version", v) }
    var updateLatestUrl: String?
        get() = prefs.getString("update_latest_url", null)
        set(v) = prefs.edit { putString("update_latest_url", v) }
    var updateLastCheckMs: Long
        get() = prefs.getLong("update_last_check_ms", 0)
        set(v) = prefs.edit { putLong("update_last_check_ms", v) }
    var updateDismissedVersion: String?
        get() = prefs.getString("update_dismissed_version", null)
        set(v) = prefs.edit { putString("update_dismissed_version", v) }

    /** Largest video height we accept from the head unit's offers (480, 720, 1080, 1440, 2160). */
    var maxVideoHeight: Int
        get() = prefs.getInt("max_video_height", 1080)
        set(v) = prefs.edit { putInt("max_video_height", v) }

    /** Prefer 60 fps configurations when the head unit offers them. */
    var prefer60fps: Boolean
        get() = prefs.getBoolean("prefer_60fps", true)
        set(v) = prefs.edit { putBoolean("prefer_60fps", v) }

    /** Force H.264 for head units that advertise newer codecs but decode them poorly. */
    var forceH264: Boolean
        get() = prefs.getBoolean("force_h264", false)
        set(v) = prefs.edit { putBoolean("force_h264", v) }

    /** Where the car screen's bar goes: next to the driver ([RAIL_AUTO]), [RAIL_LEFT], [RAIL_RIGHT] or [RAIL_BOTTOM]. */
    var railPosition: String
        get() = prefs.getString("rail_position", null)
            ?: if (prefs.contains("rail_right")) (if (prefs.getBoolean("rail_right", false)) RAIL_RIGHT else RAIL_LEFT) else RAIL_AUTO
        set(v) = prefs.edit { putString("rail_position", v); remove("rail_right") }

    /** The car screen's layout: [STYLE_AUTO], [STYLE_CARPLAY], or the collapsible [STYLE_DUSK] rail. */
    var carStyle: String
        get() = prefs.getString("car_style", STYLE_AUTO) ?: STYLE_AUTO
        set(v) = prefs.edit { putString("car_style", v) }

    /** Start the Dusk floating rail collapsed, leaving more room for the map and hosted app. */
    var railAutoHide: Boolean
        get() = prefs.getBoolean("rail_auto_hide", false)
        set(v) = prefs.edit { putBoolean("rail_auto_hide", v) }

    /** Dusk Home opens with the map-and-music focus instead of the full header view. */
    var homeMapMusicDefault: Boolean
        get() = prefs.getBoolean("home_map_music_default", false)
        set(v) = prefs.edit { putBoolean("home_map_music_default", v) }

    /** Relative width of the Dusk Home media card (0..1); the map card takes the remaining width. */
    var musicWidgetSize: Float
        get() = prefs.getFloat("music_widget_size", 0.5f).coerceIn(0f, 1f)
        set(v) = prefs.edit { putFloat("music_widget_size", v.coerceIn(0f, 1f)) }

    /** Selects the dashboard shell independently from the existing Dusk/CarPlay visual styles. */
    var carLayout: String
        get() = prefs.getString("car_layout", LAYOUT_CLASSIC) ?: LAYOUT_CLASSIC
        set(v) = prefs.edit { putString("car_layout", v) }

    /** Next user-set service / oil-change due date, as epoch milliseconds. */
    var serviceDueDate: Long
        get() = prefs.getLong("service_due_date", 0L)
        set(v) = prefs.edit { putLong("service_due_date", v) }

    /** Offer the downloaded Mapsforge map as an in-car navigation app. */
    var offlineMapApp: Boolean
        get() = prefs.getBoolean("offline_map_app", false)
        set(v) = prefs.edit { putBoolean("offline_map_app", v) }

    /**
     * Passenger mode: ignore the car's "driving" signal, so a passenger can type a destination or
     * browse long lists while moving. The driver must not use the screen then.
     */
    var ignoreDriving: Boolean
        get() = prefs.getBoolean("ignore_driving", false)
        set(v) = prefs.edit { putBoolean("ignore_driving", v) }

    /** The weather next to the clock (from Open-Meteo, with an approximate position). */
    var showWeather: Boolean
        get() = prefs.getBoolean("show_weather", true)
        set(v) = prefs.edit { putBoolean("show_weather", v) }

    /** Show upcoming calendar events on the dashboard. */
    var showCalendar: Boolean
        get() = prefs.getBoolean("show_calendar", true)
        set(v) = prefs.edit { putBoolean("show_calendar", v) }

    /** Number of upcoming calendar entries shown in the dashboard agenda. */
    var dashboardAgendaCount: Int
        get() = prefs.getInt("dashboard_agenda_count", 3).coerceIn(1, 3)
        set(v) = prefs.edit { putInt("dashboard_agenda_count", v.coerceIn(1, 3)) }

    /** Show event locations in the dashboard agenda. */
    var dashboardAgendaShowLocation: Boolean
        get() = prefs.getBoolean("dashboard_agenda_show_location", true)
        set(v) = prefs.edit { putBoolean("dashboard_agenda_show_location", v) }

    /** Which supplemental dashboard widget gets priority when both have content. */
    var dashboardExtraOrder: String
        get() = prefs.getString("dashboard_extra_order", "calendar")?.takeIf { it == "notifications" } ?: "calendar"
        set(v) = prefs.edit { putString("dashboard_extra_order", if (v == "notifications") "notifications" else "calendar") }

    /** Show the built-in Phone entries in the car app launcher. */
    var launcherShowPhone: Boolean
        get() = prefs.getBoolean("launcher_show_phone", true)
        set(v) = prefs.edit { putBoolean("launcher_show_phone", v) }

    /** Show the built-in Notifications entry in the car app launcher. */
    var launcherShowNotifications: Boolean
        get() = prefs.getBoolean("launcher_show_notifications", true)
        set(v) = prefs.edit { putBoolean("launcher_show_notifications", v) }

    /** Put the media card before the map card on landscape dashboards. */
    var dashboardMediaFirst: Boolean
        get() = prefs.getBoolean("dashboard_media_first", false)
        set(v) = prefs.edit { putBoolean("dashboard_media_first", v) }

    /** Keep the navigation map larger than the other dashboard cards. */
    var dashboardMapAlwaysBig: Boolean
        get() = prefs.getBoolean("dashboard_map_always_big", true)
        set(v) = prefs.edit { putBoolean("dashboard_map_always_big", v) }

    /** Use smaller, denser touch targets on the car rail (never below 48 dp). */
    var railCompact: Boolean
        get() = prefs.getBoolean("rail_compact", false)
        set(v) = prefs.edit { putBoolean("rail_compact", v) }

    /** Space between app buttons on the rail, in dp. */
    var railSpacingDp: Int
        get() = prefs.getInt("rail_spacing_dp", 12).coerceIn(4, 24)
        set(v) = prefs.edit { putInt("rail_spacing_dp", v.coerceIn(4, 24)) }

    var railShowClock: Boolean
        get() = prefs.getBoolean("rail_show_clock", true)
        set(v) = prefs.edit { putBoolean("rail_show_clock", v) }

    var railShowPhoneStatus: Boolean
        get() = prefs.getBoolean("rail_show_phone_status", true)
        set(v) = prefs.edit { putBoolean("rail_show_phone_status", v) }

    var railShowNotifications: Boolean
        get() = prefs.getBoolean("rail_show_notifications", true)
        set(v) = prefs.edit { putBoolean("rail_show_notifications", v) }

    /** null means use the built-in navigation/media/phone/settings rail; an empty list means hide all app shortcuts. */
    val railAppsConfigured: Boolean
        get() = prefs.contains("rail_apps")

    /** Ordered package names or built-in app ids selected for the rail. */
    var railApps: List<String>
        get() = prefs.getString("rail_apps", null)?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()
        set(v) = prefs.edit { putString("rail_apps", v.distinct().joinToString("\n")) }

    fun resetRailApps() = prefs.edit { remove("rail_apps") }

    /** Behind the dashboard: none, one of the built-in gradients, or [WALLPAPER_CUSTOM] (filesDir/wallpaper.jpg). */
    var wallpaper: String
        get() = prefs.getString("wallpaper", "none") ?: "none"
        set(v) = prefs.edit { putString("wallpaper", v) }

    /** Keep the car screen's bar dark even with day colors. */
    var darkBar: Boolean
        get() = prefs.getBoolean("dark_bar", false)
        set(v) = prefs.edit { putBoolean("dark_bar", v) }

    /** Car screen colors: follow the car's day/night signal ([THEME_AUTO]), or always [THEME_DARK] / [THEME_LIGHT]. */
    var carTheme: String
        get() = prefs.getString("car_theme", THEME_AUTO) ?: THEME_AUTO
        set(v) = prefs.edit { putString("car_theme", v) }

    /** Accent palette used by the car UI. */
    var carPalette: String
        get() = prefs.getString("car_palette", PALETTE_MEREVIEW) ?: PALETTE_MEREVIEW
        set(v) = prefs.edit { putString("car_palette", v) }

    /** Optional custom accent color in #RRGGBB or #AARRGGBB format. */
    var carAccentHex: String
        get() = prefs.getString("car_accent_hex", "") ?: ""
        set(v) = prefs.edit { putString("car_accent_hex", v.trim()) }

    /** Whether the custom hue slider overrides the selected preset palette. */
    var carCustomAccentEnabled: Boolean
        get() = prefs.getBoolean("car_custom_accent_enabled", carAccentHex.isNotBlank())
        set(v) = prefs.edit { putBoolean("car_custom_accent_enabled", v) }

    /** Independent background color for the car navigation rail/dock and dashboard header. */
    var carBarColorHex: String
        get() = prefs.getString("car_bar_color_hex", "") ?: ""
        set(v) = prefs.edit { putString("car_bar_color_hex", v.trim()) }

    /** Stream phone audio to the car (needs the screen-capture consent for audio). */
    var carAudio: Boolean
        get() = prefs.getBoolean("car_audio", true)
        set(v) = prefs.edit { putBoolean("car_audio", v) }

    /**
     * When enabled, voice typing, voice recorders and voice messages on the phone use the car's
     * microphone while connected. Requires Shizuku on Android 10+; calls and Mereview's own mic
     * capture are excluded. Off by default.
     */
    var carMicForPhoneApps: Boolean
        get() = prefs.getBoolean("car_mic_for_phone_apps", false)
        set(v) = prefs.edit { putBoolean("car_mic_for_phone_apps", v) }

    /** User-supplied phone Bluetooth address for head units that hide it from applications. */
    var phoneBluetoothAddress: String
        get() = prefs.getString("phone_bt_address", "") ?: ""
        set(v) = prefs.edit { putString("phone_bt_address", v.trim()) }

    /** Last wireless head unit, for optional Android Companion Device association. */
    var lastWirelessAddress: String
        get() = prefs.getString("last_wireless_address", "") ?: ""
        set(v) = prefs.edit { putString("last_wireless_address", v.trim().uppercase()) }

    /** Opt-in Shizuku pairing with only the Bluetooth address announced by the connected car. */
    var autoPairCarBluetooth: Boolean
        get() = prefs.getBoolean("auto_pair_car_bluetooth", false)
        set(v) = prefs.edit { putBoolean("auto_pair_car_bluetooth", v) }

    /** Capture car audio through su (a rooted phone), once the user has allowed it in the audio settings. */
    var rootAudio: Boolean
        get() = prefs.getBoolean("root_audio", false)
        set(v) = prefs.edit { putBoolean("root_audio", v) }

    /** Allow Mereview to use su as the fallback privileged backend for hosted apps. */
    var rootAccess: Boolean
        get() = prefs.getBoolean("root_access", true)
        set(v) = prefs.edit { putBoolean("root_access", v) }

    /** How the rotary controller navigates: tab order (default), vertical focus, or horizontal focus. */
    var rotaryInputMode: String
        get() = prefs.getString("rotary_input_mode", "tab")?.takeIf { it in setOf("tab", "vertical", "horizontal") } ?: "tab"
        set(v) = prefs.edit { putString("rotary_input_mode", v.takeIf { it in setOf("tab", "vertical", "horizontal") } ?: "tab") }

    /**
     * Package of the assistant the steering-wheel voice button opens (a car app such as Lapin, or a
     * phone assistant); null = follow the phone's default digital assistant.
     */
    var assistantPackage: String?
        get() = prefs.getString("assistant_pkg", null)
        set(v) = prefs.edit { if (v == null) remove("assistant_pkg") else putString("assistant_pkg", v) }

    /** Offer "Phone screen" in the car: the phone's own screen, for apps AARE can't host (Google Maps, Waze). */
    var phoneScreen: Boolean
        get() = prefs.getBoolean("phone_screen", false)
        set(v) = prefs.edit { putBoolean("phone_screen", v) }

    /** Route calls to the phone speaker and microphone automatically; opt-in to preserve existing Bluetooth routing by default. */
    var autoSpeakerOnCall: Boolean
        get() = prefs.getBoolean("auto_speaker_on_call", false)
        set(v) = prefs.edit { putBoolean("auto_speaker_on_call", v) }

    /** Horizontal and vertical offsets of the in-call overlay, in pixels. */
    var callBarOffsetX: Float
        get() = prefs.getFloat("call_bar_x", 0f)
        set(v) = prefs.edit { putFloat("call_bar_x", v) }
    var callBarOffsetY: Float
        get() = prefs.getFloat("call_bar_y", 0f)
        set(v) = prefs.edit { putFloat("call_bar_y", v) }

    /** Physical phone panel policy while using the car screen: auto keeps the existing Extinguish behavior. */
    var phoneScreenPowerMode: String
        get() = prefs.getString("phone_screen_power_mode", PHONE_SCREEN_POWER_AUTO)
            ?.takeIf { it in setOf(PHONE_SCREEN_POWER_AUTO, PHONE_SCREEN_POWER_ON, PHONE_SCREEN_POWER_OFF) }
            ?: PHONE_SCREEN_POWER_AUTO
        set(v) = prefs.edit {
            putString("phone_screen_power_mode", v.takeIf {
                it in setOf(PHONE_SCREEN_POWER_AUTO, PHONE_SCREEN_POWER_ON, PHONE_SCREEN_POWER_OFF)
            } ?: PHONE_SCREEN_POWER_AUTO)
        }

    /** While connected, the car's GPS becomes the phone's location (needs AARE as mock location app). */
    var carGpsForPhone: Boolean
        get() = prefs.getBoolean("car_gps", true)
        set(v) = prefs.edit { putBoolean("car_gps", v) }

    /** Start the last media app playing when the car connects. */
    var resumeMedia: Boolean
        get() = prefs.getBoolean("resume_media", false)
        set(v) = prefs.edit { putBoolean("resume_media", v) }

    /** Show incoming messages as banners on the car screen. */
    var messageBanners: Boolean
        get() = prefs.getBoolean("message_banners", true)
        set(v) = prefs.edit { putBoolean("message_banners", v) }

    /** Also show messages from group conversations. */
    var groupMessages: Boolean
        get() = prefs.getBoolean("group_messages", true)
        set(v) = prefs.edit { putBoolean("group_messages", v) }

    /** Do Not Disturb (priority only) while connected to the car. */
    var dndWhileDriving: Boolean
        get() = prefs.getBoolean("dnd_driving", false)
        set(v) = prefs.edit { putBoolean("dnd_driving", v) }

    /** Answer people who write while connected, once per conversation per drive. */
    var autoReply: Boolean
        get() = prefs.getBoolean("auto_reply", false)
        set(v) = prefs.edit { putBoolean("auto_reply", v) }

    /** The default is resolved on read and never stored, so it follows the phone's language. */
    var autoReplyText: String
        get() = prefs.getString("auto_reply_text", null)?.takeIf { it.isNotBlank() } ?: appContext.getString(R.string.msg_autoreply_default)
        set(v) = prefs.edit { putString("auto_reply_text", v) }

    /** Read incoming messages aloud as they arrive. */
    var readMessagesAloud: Boolean
        get() = prefs.getBoolean("read_messages", false)
        set(v) = prefs.edit { putBoolean("read_messages", v) }

    /** Cars AARE connected to: name to the last connection time (ms). */
    val knownCars: Map<String, Long>
        get() = prefs.getStringSet("known_cars", emptySet()).orEmpty().mapNotNull { e ->
            val i = e.lastIndexOf('\t')
            if (i <= 0) null else e.substring(0, i) to (e.substring(i + 1).toLongOrNull() ?: 0L)
        }.toMap()

    fun rememberCar(name: String) {
        if (name.isBlank()) return
        val cars = knownCars + (name to System.currentTimeMillis())
        prefs.edit { putStringSet("known_cars", cars.map { (n, t) -> "$n\t$t" }.toSet()) }
    }

    fun forgetCar(name: String) {
        prefs.edit { putStringSet("known_cars", (knownCars - name).map { (n, t) -> "$n\t$t" }.toSet()) }
    }

    /** Last navigation and media apps used, restored on the next connection. */
    var lastNavApp: String?
        get() = prefs.getString("last_nav", null)
        set(v) = prefs.edit { putString("last_nav", v) }
    var lastMediaApp: String?
        get() = prefs.getString("last_media", null)
        set(v) = prefs.edit { putString("last_media", v) }

    /** The car launcher's order: app keys (package names, or the built-in apps' ids), first first. */
    var appOrder: List<String>
        get() = prefs.getString("app_order", null)?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()
        set(v) = prefs.edit { putString("app_order", v.joinToString("\n")) }

    /** Runtime permissions setup has asked for at least once, to tell a dismissed dialog from a refusal for good. */
    var requestedPermissions: Set<String>
        get() = prefs.getStringSet("requested_permissions", emptySet()) ?: emptySet()
        set(v) = prefs.edit { putStringSet("requested_permissions", v) }

    /** Apps hidden from the car launcher. */
    var hiddenApps: Set<String>
        get() = prefs.getStringSet("hidden_apps", emptySet()) ?: emptySet()
        set(v) = prefs.edit { putStringSet("hidden_apps", v) }

    /** Stable random id sent to head units so they recognise this phone. */
    val instanceId: String
        get() = prefs.getString("instance_id", null) ?: UUID.randomUUID().toString().also { prefs.edit { putString("instance_id", it) } }

    /** Index of the certificate to offer first (rotates after a head unit rejects one). */
    var certificateIndex: Int
        get() = prefs.getInt("cert_index", 0)
        set(v) = prefs.edit { putInt("cert_index", v) }

    companion object {
        const val RAIL_AUTO = "auto"
        const val RAIL_LEFT = "left"
        const val RAIL_RIGHT = "right"
        const val RAIL_BOTTOM = "bottom"
        const val THEME_AUTO = "auto"
        const val THEME_DARK = "dark"
        const val THEME_LIGHT = "light"
        const val PALETTE_MEREVIEW = "mereview"
        const val PALETTE_BLUE = "blue"
        const val PALETTE_VIOLET = "violet"
        const val PALETTE_AMBER = "amber"
        const val PALETTE_GREEN = "green"
        const val PALETTE_ANDROID_AUTO = "android_auto"
        const val PALETTE_ANDROID_AUTO_2019 = "android_auto_2019"
        const val PALETTE_CARPLAY = "carplay"
        const val PALETTE_MATERIAL_YOU = "material_you"
        const val PALETTE_HIGH_CONTRAST = "high_contrast"
        const val PALETTE_NIGHT = "night"
        const val PALETTE_RETRO = "retro"
        const val STYLE_AUTO = "auto"
        const val STYLE_CARPLAY = "carplay"
        /** Compact floating rail with an edge handle, inspired by F-Auto Dusk. */
        const val STYLE_DUSK = "dusk"
        const val LAYOUT_CLASSIC = "classic"
        const val LAYOUT_STRADA = "strada"
        const val LAYOUT_COCKPIT = "cockpit"
        const val PHONE_SCREEN_POWER_AUTO = "auto"
        const val PHONE_SCREEN_POWER_ON = "on"
        const val PHONE_SCREEN_POWER_OFF = "off"
        const val WALLPAPER_CUSTOM = "custom"
        /** The user's wallpaper photo, in the app's files. */
        const val WALLPAPER_FILE = "wallpaper.jpg"

        /** Guess from the adapter name and remember a successful handshake. */
        const val WIRELESS_COMPAT_AUTO = "auto"
        /** Always use the genuine-phone wireless handshake. */
        const val WIRELESS_COMPAT_ON = "on"
        /** Always use Mereview's normal wireless handshake. */
        const val WIRELESS_COMPAT_OFF = "off"
    }

    fun registerListener(l: SharedPreferences.OnSharedPreferenceChangeListener) = prefs.registerOnSharedPreferenceChangeListener(l)
    fun unregisterListener(l: SharedPreferences.OnSharedPreferenceChangeListener) = prefs.unregisterOnSharedPreferenceChangeListener(l)
}
