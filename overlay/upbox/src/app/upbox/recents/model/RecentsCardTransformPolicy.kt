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
 * in [-1, 1] (0 is the centered card) and weighted by Overview progress in
 * [0, 1]. At progress 0 every transform is strictly identity so app-to-Recents
 * swipes start from the stock layout without snapping mid-gesture.
 */
object RecentsCardTransformPolicy {
    val IDENTITY = RecentsCardTransform()

    /** Camera distance multiplier per density unit before applying rotationY. */
    const val CAMERA_DISTANCE_BASE = 12000f

    const val CAROUSEL_MAX_ROTATION_Y_DEG = 18f
    const val CAROUSEL_MIN_SCALE = 0.88f
    const val CAROUSEL_MIN_ALPHA = 0.80f
    const val CAROUSEL_TRANSLATION_X = -0.04f

    const val FAN_MAX_ROTATION_DEG = 6f
    const val FAN_MAX_ROTATION_Y_DEG = 14f
    const val FAN_MIN_SCALE = 0.92f
    const val FAN_MIN_ALPHA = 0.84f
    const val FAN_TRANSLATION_X = -0.04f
    const val FAN_TRANSLATION_Y = 0.04f

    const val COMPACT_STACK_MAX_OVERLAP = 0.16f
    const val COMPACT_STACK_MIN_SCALE = 0.92f
    const val COMPACT_STACK_MIN_ALPHA = 0.86f

    @JvmStatic
    fun clampOffset(normalizedOffset: Float): Float {
        if (!normalizedOffset.isFinite()) return 0f
        return normalizedOffset.coerceIn(-1f, 1f)
    }

    @JvmStatic
    fun clampProgress(progress: Float): Float {
        if (!progress.isFinite()) return 0f
        return progress.coerceIn(0f, 1f)
    }

    @JvmStatic
    fun cameraDistancePx(density: Float): Float =
        CAMERA_DISTANCE_BASE * density.coerceAtLeast(0f)

    @JvmStatic
    fun transform(mode: RecentsViewMode, normalizedOffset: Float): RecentsCardTransform =
        transform(mode, normalizedOffset, 1f)

    @JvmStatic
    fun transform(
        mode: RecentsViewMode,
        normalizedOffset: Float,
        progress: Float,
    ): RecentsCardTransform {
        val weight = clampProgress(progress)
        if (weight <= 0f) return IDENTITY
        val base = rawTransform(mode, normalizedOffset)
        return weightTransform(base, weight)
    }

    /** Smoothly weights every transform component from identity at progress 0. */
    @JvmStatic
    fun weightTransform(
        transform: RecentsCardTransform,
        progress: Float,
    ): RecentsCardTransform {
        val weight = clampProgress(progress)
        if (weight <= 0f) return IDENTITY
        if (weight >= 1f) return transform
        return RecentsCardTransform(
            scale = 1f + (transform.scale - 1f) * weight,
            alpha = 1f + (transform.alpha - 1f) * weight,
            rotation = transform.rotation * weight,
            rotationY = transform.rotationY * weight,
            translationX = transform.translationX * weight,
            translationY = transform.translationY * weight,
        )
    }

    private fun rawTransform(
        mode: RecentsViewMode,
        normalizedOffset: Float,
    ): RecentsCardTransform {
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
