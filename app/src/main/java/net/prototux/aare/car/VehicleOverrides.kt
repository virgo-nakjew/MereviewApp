package net.prototux.aare.car

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Optional per-head-unit projection settings. Unspecified values retain the app-wide setting. */
data class VehicleOverride(
    val dpi: Int? = null,
    val widthMargin: Int? = null,
    val heightMargin: Int? = null,
    val maxHeight: Int? = null,
    val prefer60fps: Boolean? = null,
    val forceH264: Boolean? = null,
)

data class VehicleRule(
    val make: String?,
    val model: String?,
    val name: String?,
    val override: VehicleOverride,
) {
    fun matches(make: String, model: String, name: String): Boolean {
        if (this.make.isNullOrBlank() && this.model.isNullOrBlank() && this.name.isNullOrBlank()) return false
        fun matchesPart(pattern: String?, value: String) =
            pattern.isNullOrBlank() || value.contains(pattern, ignoreCase = true)
        return matchesPart(this.make, make) && matchesPart(this.model, model) && matchesPart(this.name, name)
    }
}

/**
 * Reads optional rules from Android/data/<package>/files/vehicles.json.
 * User rules take precedence over conservative built-in compatibility rules.
 */
object VehicleOverrides {
    const val FILE = "vehicles.json"
    private const val TAG = "MereviewVehicles"

    fun file(context: Context): File = File(context.getExternalFilesDir(null), FILE)

    private val builtIn = listOf(
        VehicleRule(null, null, "SAIC MOTOR", VehicleOverride(forceH264 = true)),
        VehicleRule(null, null, "NV6064", VehicleOverride(forceH264 = true)),
    )

    fun forHeadUnit(context: Context, make: String, model: String, name: String): VehicleOverride? {
        val userRules = runCatching {
            file(context).takeIf(File::exists)?.readText()?.let(::parse).orEmpty()
        }.onFailure { Log.w(TAG, "could not read vehicles.json: ${it.message}") }.getOrDefault(emptyList())
        return (userRules.firstOrNull { it.matches(make, model, name) }
            ?: builtIn.firstOrNull { it.matches(make, model, name) })?.override
    }

    fun ruleCount(context: Context): Int = runCatching {
        file(context).takeIf(File::exists)?.readText()?.let { parse(it).size } ?: 0
    }.getOrDefault(0)

    /** Returns only a user rule keyed to this exact vehicle make/model, not a built-in fallback. */
    fun userOverrideFor(context: Context, make: String, model: String): VehicleOverride? =
        runCatching {
            file(context).takeIf(File::exists)?.readText()?.let(::parse)
                ?.firstOrNull { rule ->
                    rule.name.isNullOrBlank() &&
                        !rule.make.isNullOrBlank() && rule.make.equals(make, ignoreCase = true) &&
                        !rule.model.isNullOrBlank() && rule.model.equals(model, ignoreCase = true)
                }?.override
        }.getOrNull()

    /** Adds or replaces the exact make/model rule; null fields inherit the app-wide setting. */
    fun saveForVehicle(context: Context, make: String, model: String, override: VehicleOverride): Boolean {
        if (make.isBlank() && model.isBlank()) return false
        if (override.dpi != null && override.dpi !in 80..640) return false
        if (override.widthMargin != null && override.widthMargin !in 0..2000) return false
        if (override.heightMargin != null && override.heightMargin !in 0..2000) return false
        if (override.maxHeight != null && override.maxHeight !in setOf(480, 720, 1080, 1440, 2160)) return false
        return runCatching {
            val target = file(context)
            val root = target.takeIf(File::exists)?.readText()?.let(::JSONObject) ?: JSONObject()
            val old = root.optJSONArray("rules") ?: JSONArray()
            val next = JSONArray()
            for (i in 0 until old.length()) {
                val item = old.optJSONObject(i) ?: continue
                val match = item.optJSONObject("match")
                val sameVehicle = match?.optString("name").isNullOrBlank() &&
                    match?.optString("make").equals(make, ignoreCase = true) &&
                    match?.optString("model").equals(model, ignoreCase = true)
                if (!sameVehicle) next.put(item)
            }
            val empty = override.dpi == null && override.widthMargin == null &&
                override.heightMargin == null && override.maxHeight == null &&
                override.prefer60fps == null && override.forceH264 == null
            if (!empty) {
                val apply = JSONObject()
                override.dpi?.let { apply.put("dpi", it) }
                override.widthMargin?.let { apply.put("widthMargin", it) }
                override.heightMargin?.let { apply.put("heightMargin", it) }
                override.maxHeight?.let { apply.put("maxHeight", it) }
                override.prefer60fps?.let { apply.put("prefer60fps", it) }
                override.forceH264?.let { apply.put("forceH264", it) }
                // Put the exact vehicle rule first so it wins over older broad user rules.
                next.put(0, JSONObject().put("match", JSONObject().put("make", make.trim()).put("model", model.trim()))
                    .put("apply", apply))
            }
            target.parentFile?.mkdirs()
            target.writeText(JSONObject().put("rules", next).toString(2))
            true
        }.getOrDefault(false)
    }

    fun parse(json: String): List<VehicleRule> {
        val array = JSONObject(json).optJSONArray("rules") ?: return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val rule = array.optJSONObject(index) ?: continue
                val match = rule.optJSONObject("match")
                val apply = rule.optJSONObject("apply")
                fun string(key: String) = match?.optString(key)?.takeIf { it.isNotBlank() }
                fun int(key: String, range: IntRange? = null): Int? =
                    (apply?.opt(key) as? Number)?.toInt()?.takeIf { range == null || it in range }
                fun bool(key: String): Boolean? = apply?.opt(key) as? Boolean
                add(VehicleRule(
                    make = string("make"),
                    model = string("model"),
                    name = string("name"),
                    override = VehicleOverride(
                        dpi = int("dpi", 80..640),
                        widthMargin = int("widthMargin", 0..2000),
                        heightMargin = int("heightMargin", 0..2000),
                        maxHeight = int("maxHeight")?.takeIf { it in setOf(480, 720, 1080, 1440, 2160) },
                        prefer60fps = bool("prefer60fps"),
                        forceH264 = bool("forceH264"),
                    ),
                ))
            }
        }
    }

    fun template(): String = """
        {
          "rules": [
            {
              "match": { "make": "", "model": "", "name": "" },
              "apply": {
                "dpi": 160,
                "widthMargin": 0,
                "heightMargin": 0,
                "maxHeight": 1080,
                "prefer60fps": true,
                "forceH264": false
              }
            }
          ]
        }
    """.trimIndent()
}
