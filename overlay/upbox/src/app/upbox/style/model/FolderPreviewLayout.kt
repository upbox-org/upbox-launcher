package app.upbox.style.model

/** A computed preview item placement in folder-preview pixels. */
data class PreviewPlacement(
    val transX: Float,
    val transY: Float,
    val scale: Float,
    val hidden: Boolean = false,
)

/**
 * upbox: geometry of the closed folder icon for the custom preview styles. The stock grid is
 * handled by ClippedFolderIconLayoutRule; stack and first-app-only return placements here.
 *
 * Sizes are fractions of the folder preview box so the result is independent of density.
 */
object FolderPreviewLayout {
    /** Static scale factor of the first-app-only preview icon inside the folder preview box. */
    const val FIRST_APP_SCALE_FACTOR = 0.78f

    // Mirrors ClippedFolderIconLayoutRule.MIN_SCALE / MAX_SCALE so items that are dropped into or
    // move out of the hidden part of the preview keep the stock preview scale.
    private const val STOCK_PREVIEW_SCALE_MAX = 0.51f
    private const val STOCK_PREVIEW_SCALE_MIN = 0.44f

    /** Number of the first [count] preview items that [style] draws in the closed folder. */
    fun visibleCount(style: FolderPreviewStyle, count: Int): Int = when (style) {
        FolderPreviewStyle.GRID -> count.coerceAtLeast(0)
        FolderPreviewStyle.FIRST_APP -> count.coerceIn(0, 1)
        FolderPreviewStyle.STACK -> count.coerceIn(0, 3)
    }

    fun placement(
        style: FolderPreviewStyle,
        index: Int,
        count: Int,
        availableSpace: Float,
        intrinsicIconSize: Float,
        rtl: Boolean,
    ): PreviewPlacement? {
        if (index < 0) return null
        val baseline = availableSpace / intrinsicIconSize
        return when (style) {
            FolderPreviewStyle.GRID -> null
            FolderPreviewStyle.FIRST_APP -> {
                if (index != 0) {
                    centeredHiddenPlacement(count, availableSpace, intrinsicIconSize)
                } else {
                    val factor = FIRST_APP_SCALE_FACTOR
                    val center = availableSpace * 0.5f
                    val half = availableSpace * factor * 0.5f
                    PreviewPlacement(center - half, center - half, baseline * factor)
                }
            }
            FolderPreviewStyle.STACK -> {
                val visible = count.coerceIn(1, 3)
                if (index >= visible) {
                    centeredHiddenPlacement(count, availableSpace, intrinsicIconSize)
                } else {
                    // Index 0 is the front card (drawn last), fanned diagonally to the
                    // bottom-right with enough offset to recognize every icon.
                    val factors = when (visible) {
                        1 -> floatArrayOf(0.74f)
                        2 -> floatArrayOf(0.72f, 0.64f)
                        else -> floatArrayOf(0.68f, 0.62f, 0.56f)
                    }
                    val step = when (visible) {
                        1 -> 0f
                        2 -> 0.20f
                        else -> 0.19f
                    }
                    val centering = (factors.first() - factors.last()) / 4f
                    val center = 0.5f - ((visible - 1) * step) / 2f +
                        centering + index * step
                    val factor = factors[index.coerceIn(0, factors.lastIndex)]
                    val xFraction = if (rtl) 1f - center else center
                    val half = factor * 0.5f
                    PreviewPlacement(
                        transX = (xFraction - half) * availableSpace,
                        transY = (center - half) * availableSpace,
                        scale = baseline * factor,
                    )
                }
            }
        }
    }

    /**
     * Hidden preview items are not drawn in the closed folder icon. Drop and reorder transitions
     * of the icon use its center at the stock preview scale for them. Opening and closing the
     * folder does not use this anchor, see [FolderMotion].
     */
    private fun centeredHiddenPlacement(
        count: Int,
        availableSpace: Float,
        intrinsicIconSize: Float,
    ): PreviewPlacement {
        val factor = if (count <= 3) {
            STOCK_PREVIEW_SCALE_MAX
        } else {
            STOCK_PREVIEW_SCALE_MIN
        }
        val scale = availableSpace / intrinsicIconSize * factor
        val offset = (availableSpace - intrinsicIconSize * scale) / 2f
        return PreviewPlacement(
            transX = offset,
            transY = offset,
            scale = scale,
            hidden = true,
        )
    }
}
