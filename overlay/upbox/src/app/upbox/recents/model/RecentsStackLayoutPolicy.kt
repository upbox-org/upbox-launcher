package app.upbox.recents.model

import kotlin.math.roundToInt

/** Card geometry for the vertical stack overlay layout. */
data class RecentsStackMetrics(
    val cardWidthPx: Int,
    val cardHeightPx: Int,
    val rowHeightPx: Int,
    val sideMarginPx: Int,
)

/**
 * Pure vertical stack layout sizing: keeps a portrait phone-like aspect
 * ratio, balanced side margins, overlapping rows and small elevation lift
 * toward the focused row without clipping cards horizontally.
 */
object RecentsStackLayoutPolicy {
    const val CARD_ASPECT_RATIO = 0.64f
    const val MAX_CARD_HEIGHT_FRACTION = 0.58f
    const val ROW_STEP_FRACTION = 0.62f
    const val SIDE_MARGIN_DP = 12f
    const val BASE_ELEVATION_DP = 2f
    const val FOCUS_ELEVATION_DP = 8f

    @JvmStatic
    fun layout(
        availableWidthPx: Int,
        availableHeightPx: Int,
        density: Float,
    ): RecentsStackMetrics {
        val width = availableWidthPx.coerceAtLeast(1)
        val height = availableHeightPx.coerceAtLeast(1)
        val safeDensity = density.coerceAtLeast(0f)
        val sideMargin = (SIDE_MARGIN_DP * safeDensity + 0.5f).toInt().coerceAtLeast(0)
        val maxCardWidth = (width - sideMargin * 2).coerceAtLeast(1)
        val minCardHeight = (96f * safeDensity + 0.5f).toInt().coerceAtLeast(1)
        val maxCardHeight = (height * MAX_CARD_HEIGHT_FRACTION)
            .roundToInt()
            .coerceAtLeast(minCardHeight)
            .coerceAtMost(height)
        var cardHeight = maxCardHeight
        var cardWidth = (cardHeight * CARD_ASPECT_RATIO)
            .roundToInt()
            .coerceAtLeast(1)
        if (cardWidth > maxCardWidth) {
            cardWidth = maxCardWidth
            cardHeight = (cardWidth / CARD_ASPECT_RATIO)
                .roundToInt()
                .coerceAtLeast(1)
        }
        val rowHeight = (cardHeight * ROW_STEP_FRACTION)
            .roundToInt()
            .coerceAtLeast(1)
            .coerceAtMost(cardHeight)
        return RecentsStackMetrics(
            cardWidthPx = cardWidth,
            cardHeightPx = cardHeight,
            rowHeightPx = rowHeight,
            sideMarginPx = sideMargin,
        )
    }

    @JvmStatic
    fun elevationForDistance(
        distanceFromCenter: Float,
        density: Float,
    ): Float {
        val distance = if (!distanceFromCenter.isFinite()) 1f else {
            distanceFromCenter.coerceIn(0f, 1f)
        }
        val liftDp = FOCUS_ELEVATION_DP * (1f - distance)
        return (BASE_ELEVATION_DP + liftDp) * density.coerceAtLeast(0f)
    }

    @JvmStatic
    fun translationZForDistance(
        distanceFromCenter: Float,
        density: Float,
    ): Float {
        val distance = if (!distanceFromCenter.isFinite()) 1f else {
            distanceFromCenter.coerceIn(0f, 1f)
        }
        return FOCUS_ELEVATION_DP * (1f - distance) * density.coerceAtLeast(0f)
    }
}
