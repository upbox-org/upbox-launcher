// upbox: Android-free model and parser for bitweather's provider contract v1 snapshot.
package app.upbox.weather.model

import org.json.JSONArray
import org.json.JSONObject

data class WeatherCurrent(
    val temp: Int,
    val condition: String,
    val isDay: Boolean,
    // upbox: additive 0.5.0 provider values; null when the source did not supply them.
    val feelsLike: Int? = null,
    val humidity: Int? = null,
    val windSpeedKmh: Double? = null,
    val windDirDegrees: Int? = null,
    val pressureHpa: Double? = null,
    val uvIndex: Double? = null,
)

data class WeatherPrecip(
    val probMax: Int? = null,
    val startsAt: String? = null,
    val endsAt: String? = null,
    val ongoing: Boolean = false,
)

data class WeatherDaily(
    val date: String,
    val max: Int,
    val min: Int,
    val condition: String,
)

data class WeatherFontInfo(
    val nativePx: Int,
)

data class WeatherSnapshotV1(
    val version: Int,
    val place: String,
    val updatedAt: String,
    val stale: Boolean,
    val source: String,
    val unit: String,
    val current: WeatherCurrent,
    val daily: List<WeatherDaily>,
    val font: WeatherFontInfo,
    // upbox: additive optional precipitation window (contract 0.5.0).
    val precip: WeatherPrecip? = null,
)

object WeatherSnapshotParser {
    val CONDITION_NAMES: Set<String> = setOf(
        "CLEAR",
        "PARTLY_CLOUDY",
        "CLOUDY",
        "FOG",
        "DRIZZLE",
        "RAIN",
        "HEAVY_RAIN",
        "SNOW",
        "SLEET",
        "HAIL",
        "THUNDER",
        "WIND",
        "UNKNOWN",
    )

    private val SOURCES = setOf("breezy", "open-meteo")
    private val UNITS = setOf("C", "F")

    /** Parses a contract v1 snapshot JSON string; returns null for empty or invalid input. */
    fun parse(json: String?): WeatherSnapshotV1? {
        if (json.isNullOrBlank()) return null
        return runCatching {
            val root = JSONObject(json)
            val version = root.requiredInt("version")
            if (version != 1) return null
            val place = root.requiredString("place").trim()
            if (place.isEmpty()) return null
            val updatedAt = root.requiredString("updatedAt")
            if (updatedAt.isBlank()) return null
            val stale = root.requiredBoolean("stale")
            val source = root.requiredString("source")
            if (source !in SOURCES) return null
            val unit = root.requiredString("unit")
            if (unit !in UNITS) return null

            val currentJson = root.requiredObject("current")
            val current = WeatherCurrent(
                temp = currentJson.requiredInt("temp"),
                condition = currentJson.requiredCondition("condition"),
                isDay = currentJson.requiredBoolean("isDay"),
                feelsLike = currentJson.optNumberOrNull("feelsLike")?.let { kotlin.math.round(it).toInt() },
                humidity = currentJson.optNumberOrNull("humidity")?.let { kotlin.math.round(it).toInt() },
                windSpeedKmh = currentJson.optNumberOrNull("windSpeed"),
                windDirDegrees = currentJson.optNumberOrNull("windDir")?.let { kotlin.math.round(it).toInt() },
                pressureHpa = currentJson.optNumberOrNull("pressure"),
                uvIndex = currentJson.optNumberOrNull("uv"),
            )

            val precip = root.optJSONObject("precip")?.let { precipJson ->
                WeatherPrecip(
                    probMax = precipJson.optNumberOrNull("probMax")?.let { kotlin.math.round(it).toInt() },
                    startsAt = precipJson.optStringOrNull("startsAt"),
                    endsAt = precipJson.optStringOrNull("endsAt"),
                    ongoing = precipJson.optBooleanOrNull("ongoing") ?: false,
                )
            }

            val dailyJson = root.requiredArray("daily")
            if (dailyJson.length() < 5) return null
            val daily = ArrayList<WeatherDaily>(dailyJson.length())
            for (index in 0 until dailyJson.length()) {
                val entry = dailyJson.optJSONObject(index) ?: return null
                val date = entry.requiredString("date").trim()
                if (date.isEmpty()) return null
                daily.add(
                    WeatherDaily(
                        date = date,
                        max = entry.requiredInt("max"),
                        min = entry.requiredInt("min"),
                        condition = entry.requiredCondition("condition"),
                    ),
                )
            }

            val fontJson = root.requiredObject("font")
            val nativePx = fontJson.requiredInt("nativePx")
            if (nativePx <= 0) return null

            WeatherSnapshotV1(
                version = version,
                place = place,
                updatedAt = updatedAt,
                stale = stale,
                source = source,
                unit = unit,
                current = current,
                daily = daily,
                font = WeatherFontInfo(nativePx),
                precip = precip,
            )
        }.getOrNull()
    }

    private fun JSONObject.requiredString(key: String): String {
        if (!has(key) || isNull(key)) throw IllegalArgumentException("missing $key")
        val value = opt(key)
        if (value !is String) throw IllegalArgumentException("$key is not a string")
        return value
    }

    private fun JSONObject.requiredInt(key: String): Int {
        if (!has(key) || isNull(key)) throw IllegalArgumentException("missing $key")
        val value = opt(key)
        if (value !is Number) throw IllegalArgumentException("$key is not a number")
        val number = value.toDouble()
        if (number.isNaN() || number != number.toLong().toDouble()) {
            throw IllegalArgumentException("$key is not an integer")
        }
        return number.toInt()
    }

    private fun JSONObject.requiredBoolean(key: String): Boolean {
        if (!has(key) || isNull(key)) throw IllegalArgumentException("missing $key")
        val value = opt(key)
        if (value !is Boolean) throw IllegalArgumentException("$key is not a boolean")
        return value
    }

    private fun JSONObject.requiredObject(key: String): JSONObject {
        if (!has(key) || isNull(key)) throw IllegalArgumentException("missing $key")
        return optJSONObject(key) ?: throw IllegalArgumentException("$key is not an object")
    }

    private fun JSONObject.requiredArray(key: String): JSONArray {
        if (!has(key) || isNull(key)) throw IllegalArgumentException("missing $key")
        return optJSONArray(key) ?: throw IllegalArgumentException("$key is not an array")
    }

    private fun JSONObject.requiredCondition(key: String): String {
        val condition = requiredString(key)
        if (condition !in CONDITION_NAMES) throw IllegalArgumentException("unknown condition $condition")
        return condition
    }

    // upbox: optional 0.5.0 keys stay permissive; missing/invalid values become null, never crash.
    private fun JSONObject.optNumberOrNull(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        val value = opt(key)
        if (value !is Number) return null
        val number = value.toDouble()
        if (number.isNaN() || number.isInfinite()) return null
        return number
    }

    private fun JSONObject.optStringOrNull(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val value = opt(key)
        return value as? String
    }

    private fun JSONObject.optBooleanOrNull(key: String): Boolean? {
        if (!has(key) || isNull(key)) return null
        val value = opt(key)
        return value as? Boolean
    }
}
