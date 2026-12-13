package app.upbox.badge.model

import java.util.Locale

/**
 * upbox: ARGB parsing and formatting for the colour fields. The launcher's
 * colour picker is RGB-only, so the badge screen needs its own alpha-aware
 * hex handling.
 */
object BadgeColors {
    fun formatArgb(color: Int): String = "#%08X".format(Locale.ROOT, color)

    /** Accepts #RRGGBB, RRGGBB, #AARRGGBB and AARRGGBB. */
    fun parseArgb(input: String): Int? {
        val text = input.trim().removePrefix("#")
        if (text.length != 6 && text.length != 8) return null
        if (!text.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }) return null
        val value = text.toLong(16)
        return if (text.length == 6) {
            (0xFF000000L or value).toInt()
        } else {
            value.toInt()
        }
    }
}
