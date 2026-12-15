// upbox: Android-free text sizing for the bitweather view; sizes are whole multiples of nativePx.
package app.upbox.weather.model

data class TextMeasurement(
    val widthPx: Float,
    val heightPx: Float = 0f,
)

object WeatherTextSizing {
    /**
     * Chooses the largest text size from [preferredMultiple] down to [minMultiple]
     * whose measured width/height fit [maxWidthPx]/[maxHeightPx]. The returned size
     * is always [nativePx] multiplied by a positive integer, never a fractional size.
     */
    fun chooseTextSizePx(
        nativePx: Int,
        preferredMultiple: Int,
        minMultiple: Int,
        maxWidthPx: Int,
        maxHeightPx: Int,
        measure: (Int) -> TextMeasurement,
    ): Int {
        require(nativePx > 0) { "nativePx must be positive" }
        val preferred = preferredMultiple.coerceAtLeast(1)
        val minimum = minMultiple.coerceIn(1, preferred)
        for (multiple in preferred downTo minimum) {
            val px = nativePx * multiple
            val measured = measure(px)
            val widthFits = maxWidthPx <= 0 || measured.widthPx <= maxWidthPx.toFloat()
            val heightFits = maxHeightPx <= 0 || measured.heightPx <= maxHeightPx.toFloat()
            if (widthFits && heightFits) return px
        }
        return nativePx * minimum
    }

    /** Largest integer scale (minimum 1, optionally capped) for a source icon. */
    fun iconScale(
        sourceWidth: Int,
        sourceHeight: Int,
        targetWidth: Int,
        targetHeight: Int,
        maxScale: Int = Int.MAX_VALUE,
    ): Int {
        if (sourceWidth <= 0 || sourceHeight <= 0) return 1
        if (targetWidth <= 0 || targetHeight <= 0) return 1
        val fit = minOf(targetWidth / sourceWidth, targetHeight / sourceHeight)
        return fit.coerceIn(1, maxScale.coerceAtLeast(1))
    }
}
