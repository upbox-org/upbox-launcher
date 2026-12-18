package app.upbox.recents.model

import kotlin.math.max
import kotlin.math.roundToInt

/** Pixel bounds of a downsampled Recents background image. */
data class RecentsImageSize(val width: Int, val height: Int)

/** Persisted Recents background options (no Android dependencies). */
data class RecentsBackgroundConfig(
    val customBlurEnabled: Boolean = false,
    val blurStrength: Int = RecentsBackgroundPolicy.DEFAULT_BLUR_STRENGTH,
    val customBackgroundImageEnabled: Boolean = false,
    val imageVersion: Long = 0L,
    val imageFileName: String? = null,
)

/**
 * Pure mapping and fallback rules for the customizable Recents background.
 *
 * Blur strength is a percentage of the stock overview blur: 0% is sharp and
 * 100% is the full overview blur. Blur scaling only applies while an overview
 * state is active, so home, app drawer and folder blur stay untouched.
 */
object RecentsBackgroundPolicy {
    const val DEFAULT_BLUR_STRENGTH = 50
    const val MIN_BLUR_STRENGTH = 0
    const val MAX_BLUR_STRENGTH = 100
    const val BLUR_STEP = 5
    const val MAX_IMAGE_SIDE = 2400
    const val IMAGE_FILE_NAME = "upbox_recents_bg.webp"

    @JvmStatic
    fun clampBlurStrength(percent: Int): Int =
        percent.coerceIn(MIN_BLUR_STRENGTH, MAX_BLUR_STRENGTH)

    /** 1.0 keeps the stock overview blur when the custom blur switch is off. */
    @JvmStatic
    fun blurScale(customBlurEnabled: Boolean, blurStrengthPercent: Int): Float =
        if (!customBlurEnabled) {
            1f
        } else {
            clampBlurStrength(blurStrengthPercent).toFloat() / MAX_BLUR_STRENGTH
        }

    /**
     * Scales the base overview blur amount (0..1) by the custom strength.
     * Non-overview states always keep their untouched base amount.
     */
    @JvmStatic
    fun overviewBlurAmount(
        baseBlurAmount: Float,
        isOverview: Boolean,
        customBlurEnabled: Boolean,
        blurStrengthPercent: Int,
    ): Float {
        val base = baseBlurAmount.coerceIn(0f, 1f)
        if (!isOverview) return base
        return (base * blurScale(customBlurEnabled, blurStrengthPercent)).coerceIn(0f, 1f)
    }

    /**
     * Fades the custom background image with overview progress. Disabled or
     * unavailable images always resolve to zero alpha so the stock background
     * stays visible without any crash.
     */
    @JvmStatic
    fun imageLayerAlpha(
        customBackgroundImageEnabled: Boolean,
        imageAvailable: Boolean,
        overviewProgress: Float,
    ): Float {
        if (!customBackgroundImageEnabled || !imageAvailable) return 0f
        return overviewProgress.coerceIn(0f, 1f)
    }

    /** A missing, empty or undecodable image falls back to the stock background. */
    @JvmStatic
    fun shouldRenderImage(
        customBackgroundImageEnabled: Boolean,
        fileExists: Boolean,
        fileSizeBytes: Long,
        decodeOk: Boolean,
    ): Boolean = customBackgroundImageEnabled &&
        fileExists &&
        fileSizeBytes > 0L &&
        decodeOk

    /**
     * Blur radius in pixels for the custom image RenderEffect.
     *
     * In the launcher overview the stock background is blurred at full
     * strength, so [keepStockBlurWhenDisabled] keeps the image matching it
     * while the custom blur switch is off. In the standalone Recents activity
     * the fallback background is sharp, so it passes false.
     */
    @JvmStatic
    fun imageBlurRadiusPx(
        maxBlurRadiusPx: Float,
        overviewProgress: Float,
        customBlurEnabled: Boolean,
        blurStrengthPercent: Int,
        keepStockBlurWhenDisabled: Boolean = true,
    ): Float {
        val progress = overviewProgress.coerceIn(0f, 1f)
        if (progress <= 0f || maxBlurRadiusPx <= 0f) return 0f
        val scale = if (customBlurEnabled) {
            blurScale(true, blurStrengthPercent)
        } else if (keepStockBlurWhenDisabled) {
            1f
        } else {
            0f
        }
        return maxBlurRadiusPx * progress * scale
    }

    /** Scales an image down to at most [maxSide] on its longer side. */
    @JvmStatic
    fun fitWithinMaxSide(
        width: Int,
        height: Int,
        maxSide: Int = MAX_IMAGE_SIDE,
    ): RecentsImageSize {
        if (width <= 0 || height <= 0 || maxSide <= 0) return RecentsImageSize(0, 0)
        val longest = max(width, height)
        if (longest <= maxSide) return RecentsImageSize(width, height)
        val scale = maxSide.toDouble() / longest
        return RecentsImageSize(
            width = (width * scale).roundToInt().coerceIn(1, maxSide),
            height = (height * scale).roundToInt().coerceIn(1, maxSide),
        )
    }

    /**
     * Power-of-two [android.graphics.BitmapFactory.Options.inSampleSize] that
     * avoids decoding far above [maxSide] before the final exact downscale.
     */
    @JvmStatic
    fun inSampleSize(
        width: Int,
        height: Int,
        maxSide: Int = MAX_IMAGE_SIDE,
    ): Int {
        if (width <= 0 || height <= 0 || maxSide <= 0) return 1
        var sample = 1
        while (max(width, height) / (sample * 2) >= maxSide) {
            sample *= 2
        }
        return sample
    }
}
