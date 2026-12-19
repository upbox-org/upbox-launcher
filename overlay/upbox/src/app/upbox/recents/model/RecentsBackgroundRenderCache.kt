package app.upbox.recents.model

import kotlin.math.roundToInt

/**
 * Pure in-memory cache for the Recents background render hot path.
 *
 * Tracks the image preference key and availability so [RecentsBackgroundLayer]
 * only touches the file system on attach, on preference changes or when the
 * image version changes. It also deduplicates quantized blur RenderEffects,
 * scrim colors and Recents window blur assignments.
 */
class RecentsBackgroundRenderCache {
    private var imageKey: String? = null
    private var imageAvailable = false
    private var lastBlurRadiusPx = NO_BLUR_RADIUS_PX
    private var lastScrimColor: Int? = null
    private var lastWindowBlurPx: Int? = null

    val hasImage: Boolean
        get() = imageAvailable

    val currentImageKey: String?
        get() = imageKey

    fun keyFor(config: RecentsBackgroundConfig): String =
        "${config.imageVersion}:${config.imageFileName.orEmpty()}:" +
            config.customBackgroundImageEnabled

    fun needsImageRefresh(config: RecentsBackgroundConfig): Boolean =
        imageKey != keyFor(config)

    /** Records refreshed availability for [config]; true when key or availability changed. */
    fun updateImage(config: RecentsBackgroundConfig, available: Boolean): Boolean {
        val key = keyFor(config)
        val changed = imageKey != key || imageAvailable != available
        imageKey = key
        imageAvailable = available
        return changed
    }

    fun invalidateImage() {
        imageKey = null
        imageAvailable = false
    }

    /** Whole-pixel quantization below the sub-pixel blur threshold. */
    fun quantizeBlurRadiusPx(radiusPx: Float): Int =
        if (radiusPx <= MIN_BLUR_RADIUS_PX) {
            0
        } else {
            radiusPx.roundToInt().coerceAtLeast(1)
        }

    /**
     * Returns the RenderEffect radius to apply: null skips assignment, 0 clears the
     * effect once, and a positive value creates/assigns the quantized blur effect.
     */
    fun nextBlurRadiusPx(radiusPx: Float, imageAlpha: Float): Int? {
        val desired = if (imageAlpha <= 0f) 0 else quantizeBlurRadiusPx(radiusPx)
        if (desired == lastBlurRadiusPx) return null
        lastBlurRadiusPx = desired
        return desired
    }

    fun resetBlur() {
        lastBlurRadiusPx = NO_BLUR_RADIUS_PX
    }

    fun shouldUpdateScrimColor(color: Int): Boolean {
        if (lastScrimColor == color) return false
        lastScrimColor = color
        return true
    }

    fun shouldUpdateWindowBlur(radiusPx: Int): Boolean {
        if (lastWindowBlurPx == radiusPx) return false
        lastWindowBlurPx = radiusPx
        return true
    }

    fun resetScrimAndWindowBlur() {
        lastScrimColor = null
        lastWindowBlurPx = null
    }

    fun reset() {
        invalidateImage()
        resetBlur()
        resetScrimAndWindowBlur()
    }

    companion object {
        private const val NO_BLUR_RADIUS_PX = -1
        private const val MIN_BLUR_RADIUS_PX = 0.5f
    }
}
