package app.upbox.style.model

import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * upbox: pure text-contrast rules for opened folders.
 *
 * Closed-folder home-screen labels keep the launcher theme. Only the opened folder title and
 * its child app labels use this color: an explicit override if configured, otherwise automatic
 * black or white based on the luminance of the opened-folder background.
 */
object FolderOpenTextColor {
    const val COLOR_BLACK: Int = 0xFF000000.toInt()
    const val COLOR_WHITE: Int = 0xFFFFFFFF.toInt()
    const val DARK_TEXT_LUMINANCE_THRESHOLD: Float = 0.5f

    /** Default luminance implementation matching Android ColorUtils.calculateLuminance. */
    fun calculateLuminance(color: Int): Float {
        val r = linearize((color ushr 16) and 0xFF)
        val g = linearize((color ushr 8) and 0xFF)
        val b = linearize(color and 0xFF)
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }

    private fun linearize(channel: Int): Float {
        val c = channel.coerceIn(0, 255) / 255f
        return if (c <= 0.04045f) {
            c / 12.92f
        } else {
            ((c + 0.055f) / 1.055f).pow(2.4f)
        }
    }

    /** Alpha-composites [foreground] over an opaque [background] (source-over). */
    fun compositeOver(foreground: Int, background: Int): Int {
        val fgAlpha = ((foreground ushr 24) and 0xFF) / 255f
        if (fgAlpha >= 1f) return foreground
        val bgAlpha = ((background ushr 24) and 0xFF) / 255f
        val outAlpha = fgAlpha + bgAlpha * (1f - fgAlpha)
        if (outAlpha <= 0f) return 0
        fun channel(shift: Int): Int {
            val fg = ((foreground ushr shift) and 0xFF) / 255f
            val bg = ((background ushr shift) and 0xFF) / 255f
            val out = (fg * fgAlpha + bg * bgAlpha * (1f - fgAlpha)) / outAlpha
            return (out * 255f).roundToInt().coerceIn(0, 255)
        }
        val a = (outAlpha * 255f).roundToInt().coerceIn(0, 255)
        return (a shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or ((alpha.coerceIn(0, 255)) shl 24)

    /**
     * Resolves the opened-folder text color.
     *
     * [customOpenColor] is the upbox custom ARGB value including alpha, or null when the
     * Lawnchair stock opened-folder color/opacity applies. [stockOpenColor] is that stock color
     * and [stockOpenAlpha] the configured stock opacity (0..255). Translucent backgrounds are
     * composited over [themeColor] before evaluating luminance. A non-null [manualColor] wins
     * over automatic contrast.
     */
    fun resolve(
        customOpenColor: Int?,
        stockOpenColor: Int,
        stockOpenAlpha: Int,
        themeColor: Int,
        manualColor: Int? = null,
        luminance: (Int) -> Float = ::calculateLuminance,
    ): Int {
        if (manualColor != null) return manualColor
        val effective = if (customOpenColor != null) {
            customOpenColor
        } else {
            val baseAlpha = (stockOpenColor ushr 24) and 0xFF
            val combinedAlpha = (baseAlpha * stockOpenAlpha.coerceIn(0, 255) + 127) / 255
            withAlpha(stockOpenColor, combinedAlpha)
        }
        val background = if (((effective ushr 24) and 0xFF) >= 255) {
            effective
        } else {
            compositeOver(effective, themeColor)
        }
        return if (luminance(background) > DARK_TEXT_LUMINANCE_THRESHOLD) {
            COLOR_BLACK
        } else {
            COLOR_WHITE
        }
    }
}
