// upbox: Android-free model for the configurable bitweather detail row
// (metric formatting, compass sectors, Beaufort scale, precipitation text and slot layout).
package app.upbox.weather.model

import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** Metrics that can be placed in one of the detail-row slots. */
enum class WeatherDetailMetric(val key: String) {
    FEELS_LIKE("feels"),
    HUMIDITY("humidity"),
    WIND("wind"),
    PRECIPITATION("precip"),
    PRESSURE("pressure"),
    UV("uv"),
    NONE("none"),
    ;

    companion object {
        fun fromKey(key: String?): WeatherDetailMetric? = entries.firstOrNull { it.key == key }
    }
}

/** Wind-speed display unit for the detail row. */
enum class WindUnit(val key: String) {
    KMH("kmh"),
    BEAUFORT("beaufort"),
    ;

    companion object {
        fun fromKey(key: String?): WindUnit? = entries.firstOrNull { it.key == key }
    }
}

/** The eight compass sectors used by the wind metric (meteorological direction, from). */
enum class CompassSector(val index: Int, val iconName: String, val labelKey: String) {
    N(0, "wind_n", "upbox_bitweather_dir_n"),
    NE(1, "wind_ne", "upbox_bitweather_dir_ne"),
    E(2, "wind_e", "upbox_bitweather_dir_e"),
    SE(3, "wind_se", "upbox_bitweather_dir_se"),
    S(4, "wind_s", "upbox_bitweather_dir_s"),
    SW(5, "wind_sw", "upbox_bitweather_dir_sw"),
    W(6, "wind_w", "upbox_bitweather_dir_w"),
    NW(7, "wind_nw", "upbox_bitweather_dir_nw"),
}

val WEATHER_DETAIL_DEFAULT_SLOTS: List<WeatherDetailMetric> = listOf(
    WeatherDetailMetric.FEELS_LIKE,
    WeatherDetailMetric.HUMIDITY,
    WeatherDetailMetric.WIND,
    WeatherDetailMetric.PRECIPITATION,
    WeatherDetailMetric.PRESSURE,
)

data class WeatherDetailSettings(
    val enabled: Boolean = true,
    val slots: List<WeatherDetailMetric> = WEATHER_DETAIL_DEFAULT_SLOTS,
    val windUnit: WindUnit = WindUnit.KMH,
) {
    fun slot(index: Int): WeatherDetailMetric =
        slots.getOrElse(index) { WEATHER_DETAIL_DEFAULT_SLOTS[index] }

    fun normalizedSlots(): List<WeatherDetailMetric> =
        List(WeatherDetailSettings.SLOT_COUNT) { slot(it) }

    companion object {
        const val FIXED_SLOT_COUNT = 4
        const val SLOT_COUNT = 5

        fun defaults(): WeatherDetailSettings = WeatherDetailSettings()

        /**
         * Builds settings from stored preference values. Missing or unknown values fall back to
         * the per-slot defaults, so older installs keep the documented defaults.
         */
        fun fromStored(
            enabled: Boolean,
            slotKeys: List<String?>,
            windUnitKey: String?,
        ): WeatherDetailSettings {
            val slots = List(SLOT_COUNT) { index ->
                slotKeys.getOrNull(index)?.let(WeatherDetailMetric::fromKey)
                    ?: WEATHER_DETAIL_DEFAULT_SLOTS[index]
            }
            return WeatherDetailSettings(
                enabled = enabled,
                slots = slots,
                windUnit = WindUnit.fromKey(windUnitKey) ?: WindUnit.KMH,
            )
        }
    }
}

/** Resolved content of one detail-row slot. */
data class WeatherDetailContent(
    val metric: WeatherDetailMetric,
    val iconName: String?,
    val text: String,
)

/** Layout decision for the detail row, always using whole multiples of the font's nativePx. */
data class WeatherDetailLayout(
    val visibleSlots: Int,
    val textSizePx: Int,
    val iconScale: Int,
)

object WeatherDetail {
    const val PLACEHOLDER = WeatherLabels.PLACEHOLDER

    /** Maps wind direction degrees to one of the eight sectors; borders belong to the next sector clockwise. */
    fun compassSector(degrees: Double): CompassSector {
        val normalized = ((degrees % 360.0) + 360.0) % 360.0
        val index = (((normalized + 22.5) / 45.0).toInt()) % 8
        return CompassSector.entries[index]
    }

    /** Standard Beaufort scale from wind speed in km/h (integer km/h thresholds). */
    fun beaufort(kmh: Double): Int {
        val speed = kmh.coerceAtLeast(0.0)
        return when {
            speed < 1.0 -> 0
            speed < 6.0 -> 1
            speed < 12.0 -> 2
            speed < 20.0 -> 3
            speed < 29.0 -> 4
            speed < 39.0 -> 5
            speed < 50.0 -> 6
            speed < 62.0 -> 7
            speed < 75.0 -> 8
            speed < 89.0 -> 9
            speed < 103.0 -> 10
            speed < 118.0 -> 11
            else -> 12
        }
    }

    fun windSpeedValue(kmh: Double, unit: WindUnit): Int = when (unit) {
        WindUnit.KMH -> kmh.coerceAtLeast(0.0).roundToInt()
        WindUnit.BEAUFORT -> beaufort(kmh)
    }

    /** Wind text: localized 1-2 letter direction followed by the speed in the selected unit. */
    fun windText(
        windDirDegrees: Double?,
        windSpeedKmh: Double?,
        unit: WindUnit,
        directionLabels: List<String>,
    ): String {
        if (windDirDegrees == null || windSpeedKmh == null) return PLACEHOLDER
        val sector = compassSector(windDirDegrees)
        val label = directionLabels.getOrNull(sector.index) ?: sector.iconName
        return "$label ${windSpeedValue(windSpeedKmh, unit)}"
    }

    /**
     * Precipitation text:
     * dry within the window -> only the probability; starts later -> "60% 15-17";
     * ongoing -> "60% -17"; unknown window end -> only the probability.
     */
    fun precipitationText(
        precip: WeatherPrecip?,
        is24Hour: Boolean,
        locale: Locale = Locale.US,
    ): String {
        if (precip == null) return PLACEHOLDER
        val probability = precip.probMax?.let { "$it%" } ?: PLACEHOLDER
        val start = parseOffsetDateTime(precip.startsAt)
        val end = parseOffsetDateTime(precip.endsAt)

        if (precip.ongoing) {
            return if (end != null) {
                "$probability -${formatTime(end, is24Hour, locale)}"
            } else {
                probability
            }
        }
        if (start == null && end == null) return probability
        return when {
            start != null && end != null ->
                "$probability ${formatRange(start, end, is24Hour, locale)}"
            start != null -> "$probability ${formatTime(start, is24Hour, locale)}-"
            end != null -> "$probability -${formatTime(end, is24Hour, locale)}"
            else -> probability
        }
    }

    fun contents(
        snapshot: WeatherSnapshotV1,
        settings: WeatherDetailSettings,
        directionLabels: List<String>,
        is24Hour: Boolean,
        locale: Locale = Locale.US,
    ): List<WeatherDetailContent> = settings.normalizedSlots().map { metric ->
        contentFor(metric, snapshot, settings.windUnit, directionLabels, is24Hour, locale)
    }

    private fun contentFor(
        metric: WeatherDetailMetric,
        snapshot: WeatherSnapshotV1,
        windUnit: WindUnit,
        directionLabels: List<String>,
        is24Hour: Boolean,
        locale: Locale,
    ): WeatherDetailContent {
        val current = snapshot.current
        return when (metric) {
            WeatherDetailMetric.NONE -> WeatherDetailContent(metric, null, "")
            WeatherDetailMetric.FEELS_LIKE -> WeatherDetailContent(
                metric,
                "feels",
                current.feelsLike?.toString() ?: PLACEHOLDER,
            )
            WeatherDetailMetric.HUMIDITY -> WeatherDetailContent(
                metric,
                "humidity",
                current.humidity?.let { "$it%" } ?: PLACEHOLDER,
            )
            WeatherDetailMetric.WIND -> {
                val direction = current.windDirDegrees
                val sector = direction?.let { compassSector(it.toDouble()) }
                WeatherDetailContent(
                    metric,
                    sector?.iconName,
                    windText(direction?.toDouble(), current.windSpeedKmh, windUnit, directionLabels),
                )
            }
            WeatherDetailMetric.PRECIPITATION -> WeatherDetailContent(
                metric,
                "precip",
                precipitationText(snapshot.precip, is24Hour, locale),
            )
            WeatherDetailMetric.PRESSURE -> WeatherDetailContent(
                metric,
                "pressure",
                current.pressureHpa?.let { it.roundToInt().toString() } ?: PLACEHOLDER,
            )
            WeatherDetailMetric.UV -> WeatherDetailContent(
                metric,
                "uv",
                current.uvIndex?.let { it.roundToInt().toString() } ?: PLACEHOLDER,
            )
        }
    }

    private fun parseOffsetDateTime(value: String?): OffsetDateTime? =
        value?.let { runCatching { OffsetDateTime.parse(it) }.getOrNull() }

    private fun formatTime(
        time: OffsetDateTime,
        is24Hour: Boolean,
        locale: Locale,
    ): String {
        if (is24Hour) {
            return if (time.minute == 0) {
                String.format(locale, "%02d", time.hour)
            } else {
                String.format(locale, "%02d:%02d", time.hour, time.minute)
            }
        }
        val (clock, suffix) = time12(time, locale)
        return "$clock $suffix"
    }

    private fun formatRange(
        start: OffsetDateTime,
        end: OffsetDateTime,
        is24Hour: Boolean,
        locale: Locale,
    ): String {
        if (is24Hour) {
            return "${formatTime(start, true, locale)}-${formatTime(end, true, locale)}"
        }
        val (startClock, startSuffix) = time12(start, locale)
        val (endClock, endSuffix) = time12(end, locale)
        return if (startSuffix == endSuffix) {
            "$startClock-$endClock $startSuffix"
        } else {
            "$startClock $startSuffix-$endClock $endSuffix"
        }
    }

    private fun time12(time: OffsetDateTime, locale: Locale): Pair<String, String> {
        val hour24 = time.hour
        val hour = if (hour24 % 12 == 0) 12 else hour24 % 12
        val clock = if (time.minute == 0) {
            hour.toString()
        } else {
            String.format(locale, "%d:%02d", hour, time.minute)
        }
        val suffix = DateTimeFormatter.ofPattern("a", locale).format(time)
        return clock to suffix
    }
}

/**
 * Chooses the largest whole font multiple and icon scale that fit the detail row.
 * The fifth slot is hidden when all five slots do not fit in the available width.
 */
object WeatherDetailLayoutPlanner {
    const val ICON_SOURCE_SIZE = 8

    fun plan(
        slotTexts: List<String>,
        slotHasIcon: List<Boolean>,
        fifthSlotActive: Boolean,
        nativePx: Int,
        availableWidthPx: Int,
        availableHeightPx: Int,
        gapPx: Int,
        maxTextMultiple: Int = 2,
        maxIconScale: Int = 4,
        measureText: (String, Int) -> TextMeasurement,
    ): WeatherDetailLayout {
        require(nativePx > 0) { "nativePx must be positive" }
        val available = slotTexts.size.coerceAtMost(WeatherDetailSettings.SLOT_COUNT)
        val canUseFifth = fifthSlotActive && available >= WeatherDetailSettings.SLOT_COUNT
        val fixedCount = available.coerceAtMost(WeatherDetailSettings.FIXED_SLOT_COUNT)
        val maxMultiple = maxTextMultiple.coerceAtLeast(1)
        val maxScale = maxIconScale.coerceAtLeast(1)
        val heightScale = ((availableHeightPx - gapPx * 2) / ICON_SOURCE_SIZE)
            .coerceIn(1, maxScale)

        fun fits(count: Int, textPx: Int, scale: Int): Boolean {
            val slotWidth = (availableWidthPx / count).coerceAtLeast(1)
            val maxTextHeight = (0 until count).maxOfOrNull { index ->
                val text = slotTexts.getOrElse(index) { "" }
                if (text.isEmpty()) 0f else measureText(text, textPx).heightPx
            } ?: 0f
            if (maxTextHeight > availableHeightPx) return false
            val iconWidth = ICON_SOURCE_SIZE * scale
            if (iconWidth > availableHeightPx) return false
            return (0 until count).all { index ->
                val text = slotTexts.getOrElse(index) { "" }
                val hasIcon = slotHasIcon.getOrElse(index) { false }
                val textWidth = if (text.isEmpty()) 0f else measureText(text, textPx).widthPx
                val iconWithGap = if (hasIcon) {
                    iconWidth + if (text.isNotEmpty()) gapPx else 0
                } else {
                    0
                }
                iconWithGap + textWidth <= slotWidth
            }
        }

        var fixedPlan: WeatherDetailLayout? = null
        for (multiple in maxMultiple downTo 1) {
            val textPx = nativePx * multiple
            for (scale in heightScale downTo 1) {
                if (fixedCount <= 0 || fits(fixedCount, textPx, scale)) {
                    fixedPlan = WeatherDetailLayout(fixedCount.coerceAtLeast(1), textPx, scale)
                    break
                }
            }
            if (fixedPlan != null) break
        }
        val basePlan = fixedPlan ?: WeatherDetailLayout(
            visibleSlots = fixedCount.coerceAtLeast(1),
            textSizePx = nativePx,
            iconScale = 1,
        )
        if (canUseFifth &&
            fits(WeatherDetailSettings.SLOT_COUNT, basePlan.textSizePx, basePlan.iconScale)
        ) {
            return basePlan.copy(visibleSlots = WeatherDetailSettings.SLOT_COUNT)
        }
        return basePlan
    }
}
