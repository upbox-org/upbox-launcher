package app.upbox.recents.model

import java.util.Locale
import kotlin.math.max

/** Pure formatting and fade rules for the optional Recents memory and app-count pill. */
object RecentsInfoBarPolicy {
    const val BYTES_PER_GIB = 1024L * 1024L * 1024L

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
}
