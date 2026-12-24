package net.prototux.aare.car

import android.content.Context
import org.json.JSONObject
import java.util.Locale

/**
 * Per-vehicle preferences keyed by the identity advertised by the head unit.
 * A profile only overrides settings explicitly stored for that vehicle.
 */
class VehicleProfiles(context: Context) {
    data class Profile(
        val key: String,
        val make: String,
        val model: String,
        val year: Int?,
        val displayName: String,
        val rotaryMode: String?,
    )

    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val lock = Any()

    private fun key(identity: CarData.Identity): String? {
        val make = identity.make.trim().lowercase(Locale.ROOT)
        val model = identity.model.trim().lowercase(Locale.ROOT)
        if (make.isBlank() && model.isBlank()) return null
        return listOf(make, model, identity.year?.toString().orEmpty()).joinToString("|")
    }

    private fun readRoot(): JSONObject = runCatching {
        JSONObject(prefs.getString("vehicle_profiles", "{}") ?: "{}")
    }.getOrDefault(JSONObject())

    /** If the head unit reports its model year inconsistently, reuse a unique make/model profile. */
    private fun resolveKey(root: JSONObject, identity: CarData.Identity, exact: String): String? {
        if (root.has(exact)) return exact
        val make = identity.make.trim().lowercase(Locale.ROOT)
        val model = identity.model.trim().lowercase(Locale.ROOT)
        val candidates = root.keys().asSequence().filter { storedKey ->
            val item = root.optJSONObject(storedKey) ?: return@filter false
            item.optString("make").trim().lowercase(Locale.ROOT) == make &&
                item.optString("model").trim().lowercase(Locale.ROOT) == model
        }.toList()
        return candidates.singleOrNull()
    }

    fun get(identity: CarData.Identity?): Profile? {
        identity ?: return null
        val exact = key(identity) ?: return null
        synchronized(lock) {
            val root = readRoot()
            val key = resolveKey(root, identity, exact) ?: return null
            val item = root.optJSONObject(key) ?: return null
            return Profile(
                key = key,
                make = identity.make,
                model = identity.model,
                year = identity.year,
                displayName = item.optString("display_name").ifBlank { listOf(identity.make, identity.model).filter { it.isNotBlank() }.joinToString(" ") },
                rotaryMode = item.optString("rotary_mode").takeIf { it in ROTARY_MODES },
            )
        }
    }

    fun save(identity: CarData.Identity?, displayName: String, rotaryMode: String?): Boolean {
        identity ?: return false
        val key = key(identity) ?: return false
        if (rotaryMode != null && rotaryMode !in ROTARY_MODES) return false
        synchronized(lock) {
            val root = readRoot()
            val profileKey = resolveKey(root, identity, key) ?: key
            val item = JSONObject()
                .put("make", identity.make)
                .put("model", identity.model)
                .put("year", identity.year ?: JSONObject.NULL)
                .put("display_name", displayName.trim().take(48))
            if (rotaryMode == null) item.put("rotary_mode", JSONObject.NULL)
            else item.put("rotary_mode", rotaryMode)
            root.put(profileKey, item)
            prefs.edit().putString("vehicle_profiles", root.toString()).apply()
        }
        return true
    }

    fun delete(identity: CarData.Identity?): Boolean {
        identity ?: return false
        val key = key(identity) ?: return false
        synchronized(lock) {
            val root = readRoot()
            val profileKey = resolveKey(root, identity, key) ?: return false
            root.remove(profileKey)
            prefs.edit().putString("vehicle_profiles", root.toString()).apply()
        }
        return true
    }

    fun rotaryModeFor(identity: CarData.Identity?, fallback: String): String =
        get(identity)?.rotaryMode ?: fallback

    companion object {
        val ROTARY_MODES = setOf("tab", "vertical", "horizontal")
    }
}
