package app.upbox.style.model

import kotlin.math.max
import kotlin.math.min

/**
 * upbox: shared badge drawing geometry for notification badges and their settings preview.
 *
 * Sizes are fractions of the app icon size so the math is density independent and testable on the
 * plain JVM. The stock number/dot factors match Lawnchair's DotRenderer; the pill shape only grows
 * wider than its height when the text needs more room (two or more characters/digits).
 */
object BadgeGeometry {
    const val NUMBER_HEIGHT_FACTOR = 0.348f
    const val DOT_HEIGHT_FACTOR = 0.228f
    const val TEXT_SIZE_FACTOR = 0.65f
    const val PILL_HORIZONTAL_PADDING_FACTOR = 0.22f
    const val ROUNDED_SQUARE_CORNER_FACTOR = 0.28f
    const val TEXT_MAX_WIDTH_FACTOR = 0.86f

    private const val DIGIT_WIDTH_EM = 0.56f
    private const val PLUS_WIDTH_EM = 0.62f

    /** Over 99 notifications are shown as "99+", like common launcher badges. */
    fun displayText(count: Int): String = when {
        count <= 0 -> ""
        count > 99 -> "99+"
        else -> count.toString()
    }

    fun heightFactor(showNumber: Boolean): Float =
        if (showNumber) NUMBER_HEIGHT_FACTOR else DOT_HEIGHT_FACTOR

    fun height(iconSize: Float, showNumber: Boolean): Float =
        iconSize * heightFactor(showNumber)

    fun textSize(height: Float): Float = height * TEXT_SIZE_FACTOR

    /** Deterministic text width estimate used by the pure-JVM pill tests. */
    fun estimatedTextWidth(text: String, textSize: Float): Float {
        var widthEm = 0f
        for (char in text) {
            widthEm += when (char) {
                '+' -> PLUS_WIDTH_EM
                else -> DIGIT_WIDTH_EM
            }
        }
        return widthEm * textSize
    }

    /** Circle, rounded square and square keep the stock width; only pills widen for longer text. */
    fun width(shape: BadgeShape, height: Float, textWidth: Float): Float = when (shape) {
        BadgeShape.PILL -> max(
            height,
            textWidth + height * PILL_HORIZONTAL_PADDING_FACTOR * 2f,
        )
        BadgeShape.CIRCLE,
        BadgeShape.ROUNDED_SQUARE,
        BadgeShape.SQUARE,
        -> height
    }

    fun cornerRadius(shape: BadgeShape, width: Float, height: Float): Float {
        val shortSide = min(width, height)
        return when (shape) {
            BadgeShape.CIRCLE,
            BadgeShape.PILL,
            -> shortSide / 2f
            BadgeShape.ROUNDED_SQUARE -> shortSide * ROUNDED_SQUARE_CORNER_FACTOR
            BadgeShape.SQUARE -> 0f
        }
    }

    fun borderCornerRadius(
        shape: BadgeShape,
        width: Float,
        height: Float,
        borderWidth: Float,
    ): Float = (cornerRadius(shape, width, height) - borderWidth / 2f).coerceAtLeast(0f)

    /** Shrinks the label when it would not fit into the fixed width of a circle or square. */
    fun fitTextSize(baseTextSize: Float, measuredWidth: Float, maxWidth: Float): Float =
        if (measuredWidth <= 0f || maxWidth <= 0f || measuredWidth <= maxWidth) {
            baseTextSize
        } else {
            baseTextSize * (maxWidth / measuredWidth)
        }
}
