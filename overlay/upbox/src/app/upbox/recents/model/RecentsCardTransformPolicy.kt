package app.upbox.recents.model

import kotlin.math.abs

/**
 * Visual transform for one Recents task card.
 *
 * [translationX] and [translationY] are normalized fractions of the card
 * width/height, so the same pure policy works for every density and size.
 */
data class RecentsCardTransform(
    val scale: Float = 1f,
    val alpha: Float = 1f,
    val rotation: Float = 0f,
    val rotationY: Float = 0f,
    val translationX: Float = 0f,
    val translationY: Float = 0f,
) {
    val isIdentity: Boolean
        get() = scale == 1f &&
            alpha == 1f &&
            rotation == 0f &&
            rotationY == 0f &&
            translationX == 0f &&
            translationY == 0f
}

/**
 * Pure horizontal card style transforms driven by the normalized page offset
 * in [-1, 1], where 0 is the centered card.
 */
object RecentsCardTransformPolicy {
    val IDENTITY = RecentsCardTransform()

    const val CAROUSEL_MAX_ROTATION_Y_DEG = 32f
    const val CAROUSEL_MIN_SCALE = 0.86f
    const val CAROUSEL_MIN_ALPHA = 0.72f
    const val CAROUSEL_TRANSLATION_X = -0.06f

    const val FAN_MAX_ROTATION_DEG = 9f
    const val FAN_MAX_ROTATION_Y_DEG = 18f
    const val FAN_MIN_SCALE = 0.90f
    const val FAN_MIN_ALPHA = 0.78f
    const val FAN_TRANSLATION_X = -0.05f
    const val FAN_TRANSLATION_Y = 0.06f

    const val COMPACT_STACK_MAX_OVERLAP = 0.22f
    const val COMPACT_STACK_MIN_SCALE = 0.90f
    const val COMPACT_STACK_MIN_ALPHA = 0.82f

    @JvmStatic
    fun clampOffset(normalizedOffset: Float): Float {
        if (!normalizedOffset.isFinite()) return 0f
        return normalizedOffset.coerceIn(-1f, 1f)
    }

    @JvmStatic
    fun transform(mode: RecentsViewMode, normalizedOffset: Float): RecentsCardTransform {
        val offset = clampOffset(normalizedOffset)
        val depth = abs(offset)
        return when (mode) {
            RecentsViewMode.STANDARD -> IDENTITY
            RecentsViewMode.CAROUSEL -> RecentsCardTransform(
                scale = 1f - (1f - CAROUSEL_MIN_SCALE) * depth,
                alpha = 1f - (1f - CAROUSEL_MIN_ALPHA) * depth,
                rotation = 0f,
                rotationY = offset * CAROUSEL_MAX_ROTATION_Y_DEG,
                translationX = offset * CAROUSEL_TRANSLATION_X,
                translationY = 0f,
            )
            RecentsViewMode.CARD_FAN -> RecentsCardTransform(
                scale = 1f - (1f - FAN_MIN_SCALE) * depth,
                alpha = 1f - (1f - FAN_MIN_ALPHA) * depth,
                rotation = offset * FAN_MAX_ROTATION_DEG,
                rotationY = offset * FAN_MAX_ROTATION_Y_DEG,
                translationX = offset * FAN_TRANSLATION_X,
                translationY = depth * FAN_TRANSLATION_Y,
            )
            RecentsViewMode.COMPACT_STACK -> RecentsCardTransform(
                scale = 1f - (1f - COMPACT_STACK_MIN_SCALE) * depth,
                alpha = 1f - (1f - COMPACT_STACK_MIN_ALPHA) * depth,
                rotation = 0f,
                rotationY = 0f,
                translationX = -offset * COMPACT_STACK_MAX_OVERLAP,
                translationY = 0f,
            )
            RecentsViewMode.VERTICAL_STACK,
            RecentsViewMode.MINI_GRID,
            -> IDENTITY
        }
    }

    @JvmStatic
    fun pixelTranslationX(transform: RecentsCardTransform, cardWidthPx: Float): Float {
        if (cardWidthPx <= 0f) return 0f
        return transform.translationX * cardWidthPx
    }

    @JvmStatic
    fun pixelTranslationY(transform: RecentsCardTransform, cardHeightPx: Float): Float {
        if (cardHeightPx <= 0f) return 0f
        return transform.translationY * cardHeightPx
    }
}
