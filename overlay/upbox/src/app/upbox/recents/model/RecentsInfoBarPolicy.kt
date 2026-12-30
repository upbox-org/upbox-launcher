package app.upbox.recents.model

import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/** Selectable visual designs for the optional Recents memory and app-count bar. */
enum class RecentsInfoBarStyle(val storageKey: String) {
    MINIMAL("minimal"),
    ICONS_PILL("icons_pill"),
    BAR_METER("bar_meter"),
    DASHBOARD_MINI("dashboard_mini");

    companion object {
        @JvmStatic
        fun fromStorageKey(key: String?): RecentsInfoBarStyle =
            entries.firstOrNull { it.storageKey == key } ?: MINIMAL
    }
}

/** RAM pressure tiers used for subtle accent and threshold colors. */
enum class RamPressureTier { NORMAL, ELEVATED, HIGH }

/** Aggregate CPU jiffies parsed from the first line of /proc/stat. */
data class CpuStatSample(val totalTicks: Long, val idleTicks: Long)

/** What one GPU busy counter read says: idle, a value, or unreadable now. */
sealed interface KgslGpuBusyReading {
    data object Idle : KgslGpuBusyReading
    data class Busy(val percent: Int) : KgslGpuBusyReading
    data object Unreadable : KgslGpuBusyReading
}

/** Pure formatting, style, pressure and load-parser rules for the Recents info bar. */
object RecentsInfoBarPolicy {
    const val BYTES_PER_GIB = 1024L * 1024L * 1024L
    const val RAM_ELEVATED_THRESHOLD = 0.70f
    const val RAM_HIGH_THRESHOLD = 0.85f
    const val LOAD_STALE_AFTER_MS = 10_000L

    val LEGACY_PILL_BACKGROUND: Int = 0xB0181818.toInt()
    val LEGACY_PILL_TEXT: Int = 0xFFFFFFFF.toInt()

    @JvmStatic
    fun formatGigabytes(bytes: Long, locale: Locale = Locale.US): String =
        String.format(locale, "%.1f", bytes.coerceAtLeast(0L).toDouble() / BYTES_PER_GIB)

    /**
     * Formats free and total RAM with free clamped to the total when a total
     * is available. Returns the two numeric labels used by the localized text.
     */
    @JvmStatic
    fun formatFreeAndTotal(
        freeBytes: Long,
        totalBytes: Long,
        locale: Locale = Locale.US,
    ): Pair<String, String> {
        val total = totalBytes.coerceAtLeast(0L)
        val free = max(0L, freeBytes).let { if (total > 0L) it.coerceAtMost(total) else it }
        return formatGigabytes(free, locale) to formatGigabytes(total, locale)
    }

    @JvmStatic
    fun ramSummary(
        freeBytes: Long,
        totalBytes: Long,
        locale: Locale = Locale.US,
    ): String {
        val (free, total) = formatFreeAndTotal(freeBytes, totalBytes, locale)
        return "$free / $total GB free"
    }

    @JvmStatic
    fun appCountLabel(openCount: Int, lockedCount: Int): String {
        val open = openCount.coerceAtLeast(0)
        val locked = lockedCount.coerceIn(0, open)
        val apps = if (open == 1) "1 app" else "$open apps"
        return if (locked > 0) "$apps \u00b7 $locked locked" else apps
    }

    @JvmStatic
    fun summary(
        freeBytes: Long,
        totalBytes: Long,
        openCount: Int,
        lockedCount: Int,
        locale: Locale = Locale.US,
    ): String = ramSummary(freeBytes, totalBytes, locale) +
        " \u00b7 " + appCountLabel(openCount, lockedCount)

    @JvmStatic
    fun fadeAlpha(enabled: Boolean, overviewProgress: Float): Float =
        if (!enabled) 0f else overviewProgress.coerceIn(0f, 1f)

    @JvmStatic
    fun clampedCounts(openCount: Int, lockedCount: Int): Pair<Int, Int> {
        val open = openCount.coerceAtLeast(0)
        return open to lockedCount.coerceIn(0, open)
    }

    @JvmStatic
    fun preferredHeightDp(style: RecentsInfoBarStyle): Int = when (style) {
        RecentsInfoBarStyle.MINIMAL -> 24
        RecentsInfoBarStyle.ICONS_PILL -> 30
        RecentsInfoBarStyle.BAR_METER -> 34
        RecentsInfoBarStyle.DASHBOARD_MINI -> 42
    }

    @JvmStatic
    fun usesMinimalText(style: RecentsInfoBarStyle): Boolean =
        style == RecentsInfoBarStyle.MINIMAL

    @JvmStatic
    fun usesIcons(style: RecentsInfoBarStyle): Boolean =
        style == RecentsInfoBarStyle.ICONS_PILL

    @JvmStatic
    fun usesInlineRamBar(style: RecentsInfoBarStyle): Boolean =
        style == RecentsInfoBarStyle.BAR_METER

    @JvmStatic
    fun usesDashboardRings(style: RecentsInfoBarStyle): Boolean =
        style == RecentsInfoBarStyle.DASHBOARD_MINI

    @JvmStatic
    fun supportsLoadMetrics(style: RecentsInfoBarStyle): Boolean =
        style in RecentsInfoBarStyle.entries

    /** Fraction of RAM in use, clamped to 0..1; unknown totals report 0. */
    @JvmStatic
    fun ramUsedFraction(freeBytes: Long, totalBytes: Long): Float {
        val total = totalBytes.coerceAtLeast(0L)
        if (total <= 0L) return 0f
        val free = freeBytes.coerceIn(0L, total)
        return (total - free).toFloat() / total.toFloat()
    }

    @JvmStatic
    fun ramUsedPercent(freeBytes: Long, totalBytes: Long): Int =
        (ramUsedFraction(freeBytes, totalBytes) * 100f).roundToInt().coerceIn(0, 100)

    @JvmStatic
    fun pressureForFraction(usedFraction: Float): RamPressureTier {
        val fraction = usedFraction.coerceIn(0f, 1f)
        return when {
            fraction >= RAM_HIGH_THRESHOLD -> RamPressureTier.HIGH
            fraction >= RAM_ELEVATED_THRESHOLD -> RamPressureTier.ELEVATED
            else -> RamPressureTier.NORMAL
        }
    }

    @JvmStatic
    fun ramPressure(freeBytes: Long, totalBytes: Long): RamPressureTier =
        pressureForFraction(ramUsedFraction(freeBytes, totalBytes))

    @JvmStatic
    fun ramAccentColor(tier: RamPressureTier, darkTheme: Boolean = true): Int = when (tier) {
        RamPressureTier.NORMAL -> if (darkTheme) 0xFF66BB6A.toInt() else 0xFF2E7D32.toInt()
        RamPressureTier.ELEVATED -> if (darkTheme) 0xFFFFB74D.toInt() else 0xFFEF6C00.toInt()
        RamPressureTier.HIGH -> if (darkTheme) 0xFFEF5350.toInt() else 0xFFC62828.toInt()
    }

    @JvmStatic
    fun cpuAccentColor(darkTheme: Boolean = true): Int =
        if (darkTheme) 0xFF64B5F6.toInt() else 0xFF1565C0.toInt()

    @JvmStatic
    fun gpuAccentColor(darkTheme: Boolean = true): Int =
        if (darkTheme) 0xFFBA68C8.toInt() else 0xFF7B1FA2.toInt()

    @JvmStatic
    fun pillBackgroundColor(darkTheme: Boolean): Int =
        if (darkTheme) 0xCC1C1C20.toInt() else 0xEBFFFFFF.toInt()

    @JvmStatic
    fun pillStrokeColor(darkTheme: Boolean): Int =
        if (darkTheme) 0x2EFFFFFF else 0x1F000000

    @JvmStatic
    fun pillTextColor(darkTheme: Boolean): Int =
        if (darkTheme) 0xFFFFFFFF.toInt() else 0xFF1B1B1F.toInt()

    @JvmStatic
    fun pillMutedTextColor(darkTheme: Boolean): Int =
        if (darkTheme) 0xB3FFFFFF.toInt() else 0x99000000.toInt()

    @JvmStatic
    fun meterTrackColor(darkTheme: Boolean): Int =
        if (darkTheme) 0x33FFFFFF else 0x1F000000

    @JvmStatic
    fun badgeBackgroundColor(darkTheme: Boolean): Int =
        if (darkTheme) 0x26FFFFFF else 0x14000000

    @JvmStatic
    fun formatPercent(percent: Int): String = "${percent.coerceIn(0, 100)}%"

    /**
     * Parses the aggregate `cpu` line of `/proc/stat` into total and idle
     * jiffies. Guest time is excluded because it is already accounted for in
     * user/nice. Returns null for unreadable or malformed input.
     */
    @JvmStatic
    fun parseProcStat(text: String?): CpuStatSample? {
        val line = text?.lineSequence()
            ?.firstOrNull { it.isNotBlank() }
            ?.trim()
            ?: return null
        val parts = line.split(Regex("\\s+"))
        if (parts.firstOrNull() != "cpu") return null
        val fields = parts.drop(1)
        if (fields.size < 4) return null
        val values = ArrayList<Long>(fields.size)
        for (field in fields) {
            val value = field.toLongOrNull() ?: return null
            if (value < 0L) return null
            values.add(value)
        }
        val counted = values.take(8)
        val total = counted.sum()
        if (total <= 0L) return null
        val idle = counted[3] + counted.getOrElse(4) { 0L }
        return CpuStatSample(totalTicks = total, idleTicks = idle)
    }

    /**
     * Computes busy CPU percentage between two samples. Returns null when
     * either sample is missing, counters reset, or deltas are malformed.
     */
    @JvmStatic
    fun cpuLoadPercent(previous: CpuStatSample?, current: CpuStatSample?): Int? {
        if (previous == null || current == null) return null
        val totalDelta = current.totalTicks - previous.totalTicks
        val idleDelta = current.idleTicks - previous.idleTicks
        if (totalDelta <= 0L) return null
        if (idleDelta < 0L || idleDelta > totalDelta) return null
        val busyDelta = totalDelta - idleDelta
        return (busyDelta.toDouble() * 100.0 / totalDelta.toDouble())
            .roundToInt()
            .coerceIn(0, 100)
    }

    /**
     * Parses the two-integer Qualcomm kgsl `gpubusy` node (busy total) into
     * idle (0 0), a clamped percentage, or unreadable. Qualcomm sets both
     * counters to zero when the GPU is powered down. Busy a little above
     * total is clamped to 100%, while negative or non-numeric values stay
     * unreadable.
     */
    @JvmStatic
    fun parseKgslGpuBusyReading(text: String?): KgslGpuBusyReading {
        val trimmed = text?.trim().orEmpty()
        if (trimmed.isEmpty()) return KgslGpuBusyReading.Unreadable
        val tokens = trimmed.split(Regex("\\s+"))
        if (tokens.size != 2) return KgslGpuBusyReading.Unreadable
        val busy = tokens[0].toLongOrNull() ?: return KgslGpuBusyReading.Unreadable
        val total = tokens[1].toLongOrNull() ?: return KgslGpuBusyReading.Unreadable
        if (busy < 0L || total < 0L) return KgslGpuBusyReading.Unreadable
        if (total == 0L) {
            return if (busy == 0L) KgslGpuBusyReading.Idle else KgslGpuBusyReading.Unreadable
        }
        if (busy >= total) return KgslGpuBusyReading.Busy(100)
        val percent = (busy.toDouble() * 100.0 / total.toDouble()).roundToInt().coerceIn(0, 100)
        return KgslGpuBusyReading.Busy(percent)
    }

    @JvmStatic
    fun parseKgslGpuBusy(text: String?): Int? = when (val reading = parseKgslGpuBusyReading(text)) {
        KgslGpuBusyReading.Idle -> 0
        is KgslGpuBusyReading.Busy -> reading.percent
        KgslGpuBusyReading.Unreadable -> null
    }
}
