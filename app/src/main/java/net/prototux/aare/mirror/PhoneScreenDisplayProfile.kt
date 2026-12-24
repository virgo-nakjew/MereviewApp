package net.prototux.aare.mirror

import android.content.Context
import android.util.Log
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * Temporarily matches the phone's logical display to the head-unit content area while
 * Phone Screen is visible. The original wm overrides are persisted before either change.
 */
object PhoneScreenDisplayProfile {
    private const val TAG = "MereviewDisplayProfile"
    private const val PREFS = "phone_screen_display_profile"
    private const val KEY_ACTIVE = "active"
    private const val KEY_SIZE = "original_size"
    private const val KEY_DENSITY = "original_density"
    private const val KEY_ACCELEROMETER = "original_accelerometer_rotation"
    private const val KEY_USER_ROTATION = "original_user_rotation"
    private const val KEY_IGNORE_ORIENTATION = "original_ignore_orientation_request"

    private val lock = Any()

    fun isActive(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ACTIVE, false)

    fun apply(context: Context, widthPx: Int, heightPx: Int, densityDpi: Int): Result<Unit> = synchronized(lock) {
        runCatching {
            require(widthPx in 320..8192 && heightPx in 320..8192) { "ขนาดจอรถไม่ถูกต้อง" }
            require(densityDpi in 80..1000) { "ค่า DPI ของจอรถไม่ถูกต้อง" }
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (!prefs.getBoolean(KEY_ACTIVE, false)) {
                val sizeOutput = runRoot("wm size")
                val densityOutput = runRoot("wm density")
                val overrideSize = Regex("Override size: (\\d+x\\d+)").find(sizeOutput)?.groupValues?.get(1)
                val overrideDensity = Regex("Override density: (\\d+)").find(densityOutput)?.groupValues?.get(1)
                val accelerometer = runRoot("settings get system accelerometer_rotation").trim().takeIf { it.matches(Regex("\\d+")) }
                val userRotation = runRoot("settings get system user_rotation").trim().takeIf { it.matches(Regex("\\d+")) }
                val originalIgnoreOrientation = runCatching {
                    runRoot("wm get-ignore-orientation-request").trim().lowercase()
                        .takeIf { it == "true" || it == "false" }
                }.getOrNull() ?: "unsupported"
                check(prefs.edit()
                    .putString(KEY_SIZE, overrideSize ?: "reset")
                    .putString(KEY_DENSITY, overrideDensity ?: "reset")
                    .putString(KEY_ACCELEROMETER, accelerometer ?: "reset")
                    .putString(KEY_USER_ROTATION, userRotation ?: "reset")
                    .putString(KEY_IGNORE_ORIENTATION, originalIgnoreOrientation)
                    .putBoolean(KEY_ACTIVE, true)
                    .commit()) { "ไม่สามารถบันทึกค่าหน้าจอเดิมได้" }
            }
            val ignoreOrientation = prefs.getString(KEY_IGNORE_ORIENTATION, "unsupported") ?: "unsupported"

            // wm size uses the panel's unrotated coordinate space. Rotate only when the
            // head-unit content area is landscape; portrait uses the phone's natural orientation.
            val geometry = phoneScreenDisplayGeometry(widthPx, heightPx)
            val landscape = geometry.landscape
            val targetSize = geometry.wmSize
            val targetRotation = geometry.rotation
            val targetDpi = scaledPhoneScreenDpi(widthPx)
            try {
                // Apply size and density first, then lock rotation. This order also lets
                // SystemUI update the navigation-bar edge on Samsung One UI.
                runRoot("wm size $targetSize")
                runRoot("wm density $targetDpi")
                runRoot("settings put system accelerometer_rotation 0")
                runRoot("settings put system user_rotation $targetRotation")
                runRoot("wm user-rotation lock $targetRotation")
                if (ignoreOrientation != "unsupported") {
                    runRoot("wm set-ignore-orientation-request true")
                    val ignoreState = runRoot("wm get-ignore-orientation-request").trim()
                    check(ignoreState.equals("true", ignoreCase = true)) {
                        "WindowManager did not confirm ignore-orientation-request=true: $ignoreState"
                    }
                } else {
                    Log.w(TAG, "WindowManager ignore-orientation-request is unavailable; app orientation requests may still override the Phone Screen rotation lock")
                }
                val rotationState = runRoot("wm user-rotation")
                Log.i(TAG, "applied ${if (landscape) "landscape" else "portrait"} profile size=$targetSize dpi=$targetDpi rotation=$rotationState")
            } catch (t: Throwable) {
                restoreLocked(prefs)
                throw t
            }
            Log.i(TAG, "Phone Screen display matched to ${targetSize} @${targetDpi}dpi (${if (landscape) "landscape" else "portrait"})")
            Unit
        }
    }

    /**
     * Reassert only the rotation policy after a phone window transition (for example HOME).
     * Avoids re-running wm size/density, which is slower and unnecessary when the panel geometry
     * has not changed.
     */
    fun reassertOrientation(context: Context, widthPx: Int, heightPx: Int): Result<Unit> = synchronized(lock) {
        runCatching {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            check(prefs.getBoolean(KEY_ACTIVE, false)) { "Phone Screen display profile is not active" }
            val geometry = phoneScreenDisplayGeometry(widthPx, heightPx)
            val rotationCommands = buildList {
                add("settings put system accelerometer_rotation 0")
                add("settings put system user_rotation ${geometry.rotation}")
                add("wm user-rotation lock ${geometry.rotation}")
                val ignore = prefs.getString(KEY_IGNORE_ORIENTATION, "unsupported")
                if (ignore != "unsupported") add("wm set-ignore-orientation-request true")
            }.joinToString(" && ")
            runRoot(rotationCommands)
            Log.i(TAG, "reasserted Phone Screen ${if (geometry.landscape) "landscape" else "portrait"} rotation after phone window change")
            Unit
        }
    }

    fun restore(context: Context): Result<Boolean> = synchronized(lock) {
        runCatching {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (!prefs.getBoolean(KEY_ACTIVE, false)) return@runCatching false
            restoreLocked(prefs)
            true
        }
    }

    /** Best-effort recovery when the app process or projection service is restarted. */
    fun recover(context: Context) {
        restore(context).onFailure { Log.e(TAG, "could not recover the original phone display", it) }
    }

    fun restoreAsync(context: Context) {
        Thread({ recover(context.applicationContext) }, "Mereview-display-restore").apply {
            isDaemon = true
            start()
        }
    }

    private fun restoreLocked(prefs: android.content.SharedPreferences) {
        val size = prefs.getString(KEY_SIZE, "reset") ?: "reset"
        val density = prefs.getString(KEY_DENSITY, "reset") ?: "reset"
        runRoot(if (size == "reset") "wm size reset" else "wm size $size")
        runRoot(if (density == "reset") "wm density reset" else "wm density $density")
        val rotation = prefs.getString(KEY_USER_ROTATION, "reset") ?: "reset"
        val accelerometer = prefs.getString(KEY_ACCELEROMETER, "reset") ?: "reset"
        val ignoreOrientation = prefs.getString(KEY_IGNORE_ORIENTATION, "unsupported") ?: "unsupported"
        // Restore the WindowManager rotation policy as well as the backing settings. A settings
        // write alone can leave SystemUI's navigation bar in the previous orientation on some OEMs.
        if (accelerometer == "1" || accelerometer == "reset") {
            runRoot("wm user-rotation free")
        } else {
            runRoot("wm user-rotation lock ${rotation.toIntOrNull()?.coerceIn(0, 3) ?: 0}")
        }
        if (rotation == "reset") runRoot("settings delete system user_rotation") else runRoot("settings put system user_rotation $rotation")
        if (accelerometer == "reset") runRoot("settings delete system accelerometer_rotation") else runRoot("settings put system accelerometer_rotation $accelerometer")
        if (ignoreOrientation == "true" || ignoreOrientation == "false") {
            runRoot("wm set-ignore-orientation-request $ignoreOrientation")
        }
        prefs.edit().clear().commit()
        Log.i(TAG, "restored original phone display size=$size density=$density")
    }

    private fun runRoot(command: String): String {
        val process = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
        if (!process.waitFor(12, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            error("คำสั่งปรับหน้าจอหมดเวลา: $command")
        }
        val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
        check(process.exitValue() == 0) { output.ifBlank { "Root command failed: $command" } }
        return output
    }
}

/**
 * Keeps the projected phone display's logical width near 800dp, the empirically validated
 * reference (800px at 160dpi). The requested width is the short edge in portrait and
 * the long edge in landscape, so both orientations retain comparable UI sizing.
 */
internal fun scaledPhoneScreenDpi(widthPx: Int): Int {
    require(widthPx in 320..8192)
    return (((160.0 * widthPx / 800.0) / 10.0).roundToInt() * 10).coerceIn(120, 480)
}


/** WindowManager geometry for a Phone Screen target area, preserving its actual orientation. */
internal data class PhoneScreenDisplayGeometry(
    val wmSize: String,
    val rotation: Int,
    val landscape: Boolean,
)

internal fun phoneScreenDisplayGeometry(widthPx: Int, heightPx: Int): PhoneScreenDisplayGeometry {
    require(widthPx in 320..8192 && heightPx in 320..8192)
    val landscape = widthPx >= heightPx
    val wmSize = if (landscape) "${heightPx}x${widthPx}" else "${widthPx}x${heightPx}"
    return PhoneScreenDisplayGeometry(wmSize, if (landscape) 1 else 0, landscape)
}
