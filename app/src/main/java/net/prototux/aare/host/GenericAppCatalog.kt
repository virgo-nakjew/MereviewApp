package net.prototux.aare.host

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.core.graphics.drawable.toBitmap

/** A normal installed app that exposes an activity the user can launch. */
data class GenericAppInfo(
    val packageName: String,
    val component: ComponentName,
    val label: String,
    val icon: Bitmap?,
)

/**
 * Discovers apps that make sense in the car launcher.
 *
 * Keep ordinary user-installed launchable apps, plus selected preinstalled browsers,
 * entertainment, navigation and mirroring apps. Some vendors mark these as system apps.
 */
object GenericAppCatalog {
    private val importantBrowserPackages = setOf(
        "com.android.chrome", "com.chrome.beta", "org.mozilla.firefox", "org.mozilla.firefox_beta",
        "com.microsoft.emmx", "com.brave.browser", "com.opera.browser",
        "com.sec.android.app.sbrowser", "com.vivaldi.browser", "com.duckduckgo.mobile.android",
    )

    private val importantMediaPackages = setOf(
        "com.google.android.youtube", "com.google.android.youtube.tv",
        "com.google.android.apps.youtube.music", "com.google.android.videos",
        "com.netflix.mediaclient", "com.amazon.avod.thirdpartyclient",
        "com.amazon.amazonvideo.livingroom", "com.disney.disneyplus", "com.hbo.hbonow",
        "com.max", "com.plexapp.android", "org.videolan.vlc",
        "com.mxtech.videoplayer.ad", "com.mxtech.videoplayer.pro", "com.kodi",
        "com.google.android.tv", "com.trueid", "com.viu", "com.iqiyi.i18n",
        "com.tencent.qqlivei18n", "com.wetv", "com.tubitv",
    )

    private val importantUtilityPackages = setOf("com.google.android.apps.maps")
    private val allowedSystemPackages =
        importantBrowserPackages + importantMediaPackages + importantUtilityPackages

    private fun normalized(value: String) = value.lowercase().replace(Regex("[^a-z0-9]"), "")

    private fun isExplicitlyAllowed(packageName: String, label: String): Boolean {
        val pkg = packageName.lowercase()
        val name = normalized(label)
        return pkg in allowedSystemPackages ||
            pkg.contains("fermata") || pkg.contains("rvx") || pkg.contains("revanced") ||
            name in setOf("map", "maps", "googlemaps", "mereviewtube") ||
            name.contains("pinedrama") || name == "tiktok" ||
            name.contains("youtube") || name.contains("rvxmusic") ||
            name.contains("fermataauto") || name.contains("fermatamirror") ||
            name.contains("fsfermata")
    }

    fun query(context: Context, iconSizePx: Int = 128, includeSystemApps: Boolean = false): List<GenericAppInfo> {
        val pm = context.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val leanback = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)

        fun resolve(intent: Intent): List<android.content.pm.ResolveInfo> =
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }

        val candidates = (resolve(launcher) + resolve(leanback))
            .mapNotNull { it.activityInfo }
            .filter { it.enabled && it.exported && it.packageName != context.packageName }
            .distinctBy { it.packageName }
            .mapNotNull { activity ->
                val appInfo = activity.applicationInfo ?: return@mapNotNull null
                if (!appInfo.enabled || appInfo.flags and ApplicationInfo.FLAG_PERSISTENT != 0) {
                    return@mapNotNull null
                }
                val label = runCatching { appInfo.loadLabel(pm).toString() }
                    .getOrDefault(appInfo.packageName)
                    .ifBlank { appInfo.packageName }
                val isSystem = appInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0
                val isAllowedSystemApp = isExplicitlyAllowed(appInfo.packageName, label)
                val isEntertainment = appInfo.category == ApplicationInfo.CATEGORY_VIDEO ||
                    appInfo.category == ApplicationInfo.CATEGORY_AUDIO ||
                    appInfo.category == ApplicationInfo.CATEGORY_GAME
                if (!includeSystemApps && isSystem && !isAllowedSystemApp && !isEntertainment) return@mapNotNull null

                GenericAppInfo(
                    packageName = appInfo.packageName,
                    component = ComponentName(activity.packageName, activity.name),
                    label = label,
                    icon = runCatching { appInfo.loadIcon(pm).toBitmap(iconSizePx, iconSizePx) }.getOrNull(),
                )
            }
        // Some mirror/helper apps are installed but do not resolve through the
        // standard launcher category. Include the known Fermata family only when
        // Android still provides a valid launch intent for that package.
        val fermataFallback = runCatching {
            @Suppress("DEPRECATION")
            pm.getInstalledApplications(0).mapNotNull { appInfo ->
                val label = runCatching { appInfo.loadLabel(pm).toString() }.getOrDefault("")
                val name = normalized(label + appInfo.packageName)
                if (!name.contains("fermatamirror") && !name.contains("fsfermata")) return@mapNotNull null
                val launchIntent = pm.getLaunchIntentForPackage(appInfo.packageName) ?: return@mapNotNull null
                val component = launchIntent.component ?: return@mapNotNull null
                val activity = runCatching {
                    if (android.os.Build.VERSION.SDK_INT >= 33) pm.getActivityInfo(component, PackageManager.ComponentInfoFlags.of(0))
                    else @Suppress("DEPRECATION") pm.getActivityInfo(component, 0)
                }.getOrNull() ?: return@mapNotNull null
                if (!activity.enabled || !activity.exported) return@mapNotNull null
                GenericAppInfo(
                    packageName = appInfo.packageName,
                    component = component,
                    label = label.ifBlank { appInfo.packageName },
                    icon = runCatching { appInfo.loadIcon(pm).toBitmap(iconSizePx, iconSizePx) }.getOrNull(),
                )
            }
        }.getOrDefault(emptyList())
        return (candidates + fermataFallback).distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
    }
}
