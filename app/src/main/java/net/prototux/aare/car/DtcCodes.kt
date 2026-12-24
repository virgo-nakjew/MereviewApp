package net.prototux.aare.car

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Decodes the standard two-byte OBD-II DTC representation used by AAP DiagnosticsData.
 * The wire format is not formally documented by AAP, so decoded values always retain their raw
 * bytes for diagnostics. Zero pairs are padding and a trailing odd byte is ignored.
 */
object DtcCodes {
    private const val TAG = "MereviewDtc"
    private val systems = charArrayOf('P', 'C', 'B', 'U')
    private val families = mapOf('P' to "powertrain", 'C' to "chassis", 'B' to "body", 'U' to "network")

    data class Dtc(
        val code: String,
        val raw: String,
        val generic: Boolean,
        val family: String,
        val description: String?,
    )

    private fun pairs(bytes: ByteArray): List<Pair<Int, Int>> =
        (0 until bytes.size / 2).map { (bytes[it * 2].toInt() and 0xff) to (bytes[it * 2 + 1].toInt() and 0xff) }
            .filterNot { (high, low) -> high == 0 && low == 0 }

    private fun code(high: Int, low: Int): String {
        val system = systems[(high shr 6) and 3]
        val firstDigit = (high shr 4) and 3
        return "$system$firstDigit${(high and 0xf).toString(16)}${(low shr 4).toString(16)}${(low and 0xf).toString(16)}".uppercase()
    }

    fun decode(bytes: ByteArray): List<String> = pairs(bytes).map { (high, low) -> code(high, low) }

    fun family(code: String): String = families[code.firstOrNull()?.uppercaseChar()] ?: "unknown"

    /** SAE J2012 generic ranges; all other valid ranges are manufacturer-specific. */
    fun isGeneric(code: String): Boolean {
        if (!Regex("[PCBU][0-3][0-9A-F]{3}", RegexOption.IGNORE_CASE).matches(code)) return false
        return when (code.first().uppercaseChar()) {
            'P' -> code[1] == '0' || code[1] == '2' || (code[1] == '3' && code[2] in '4'..'9')
            'C', 'B', 'U' -> code[1] == '0' || code[1] == '3'
            else -> false
        }
    }

    fun describe(code: String, raw: String, catalogue: Map<String, String>?): Dtc {
        val generic = isGeneric(code)
        val family = family(code)
        val description = when {
            !generic -> "Manufacturer-specific $family code"
            catalogue == null -> null
            else -> catalogue[code.uppercase()] ?: "Unknown generic code"
        }
        return Dtc(code.uppercase(), raw.uppercase(), generic, family, description)
    }

    fun describeAll(bytes: ByteArray, catalogue: Map<String, String>?): List<Dtc> =
        pairs(bytes).map { (high, low) ->
            describe(code(high, low), "%02X %02X".format(high, low), catalogue)
        }

    object Catalogue {
        const val ASSET_PATH = "dtc/generic.json"
        @Volatile private var cache: Map<String, String>? = null
        val loaded: Map<String, String>? get() = cache

        suspend fun load(context: Context): Map<String, String> =
            cache ?: withContext(Dispatchers.IO) { read(context) }

        private fun read(context: Context): Map<String, String> = cache ?: synchronized(this) {
            cache ?: runCatching {
                context.assets.open(ASSET_PATH).bufferedReader().use { parse(it.readText()) }
            }.onFailure { Log.w(TAG, "DTC catalogue unavailable: ${it.message}") }
                .getOrDefault(emptyMap()).also { cache = it }
        }

        internal fun parse(json: String): Map<String, String> {
            val obj = JSONObject(json)
            val result = LinkedHashMap<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next().uppercase()
                val value = obj.optString(key, "").trim()
                if (Regex("[PCBU][0-3][0-9A-F]{3}").matches(key) && value.isNotBlank()) result[key] = value
            }
            return result
        }
    }
}
