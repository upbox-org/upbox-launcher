package app.upbox.badge.model

import kotlin.math.max
import kotlin.math.roundToInt

/** upbox: a width/height pair that is independent of the Android Bitmap API. */
data class PixelSize(val width: Int, val height: Int)

/**
 * upbox: scales an image down so its longer side is at most [MAX_SIZE] pixels.
 * Small images are left alone and the aspect ratio is kept.
 */
object BadgeImageSizer {
    const val MAX_SIZE = 128

    fun fit(width: Int, height: Int, maxSize: Int = MAX_SIZE): PixelSize {
        if (width <= 0 || height <= 0 || maxSize <= 0) return PixelSize(0, 0)
        val longest = max(width, height)
        if (longest <= maxSize) return PixelSize(width, height)

        val scale = maxSize.toDouble() / longest
        return PixelSize(
            width = (width * scale).roundToInt().coerceIn(1, maxSize),
            height = (height * scale).roundToInt().coerceIn(1, maxSize),
        )
    }
}
