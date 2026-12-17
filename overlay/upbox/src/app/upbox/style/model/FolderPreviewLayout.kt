package app.upbox.style.model

/** A computed preview item placement in folder-preview pixels. */
data class PreviewPlacement(
    val transX: Float,
    val transY: Float,
    val scale: Float,
    val hidden: Boolean = false,
)

/**
 * upbox: geometry for the custom folder preview styles. The stock grid is handled by
 * ClippedFolderIconLayoutRule; stack and first-app-only return placements here.
 *
 * Sizes are fractions of the folder preview box so the result is independent of density.
 */
object FolderPreviewLayout {
    /** Static scale factor of the first-app-only preview icon inside the folder preview box. */
    const val FIRST_APP_SCALE_FACTOR = 0.78f

    // Mirrors ClippedFolderIconLayoutRule.MIN_SCALE / MAX_SCALE so hidden items use the
    // same preview scale as the stock open/close animation content transform.
    private const val STOCK_PREVIEW_SCALE_MAX = 0.51f
    private const val STOCK_PREVIEW_SCALE_MIN = 0.44f

    /**
     * Folder open/close animation anchor for [index]: visible preview items keep their
     * preview slot, while items hidden beyond the active preview count collapse to and
     * expand from the folder icon center. Returns null for the stock grid.
     */
    fun animationAnchor(
        style: FolderPreviewStyle,
        index: Int,
        count: Int,
        availableSpace: Float,
        intrinsicIconSize: Float,
        rtl: Boolean,
    ): PreviewPlacement? = placement(
        style = style,
        index = index,
        count = count,
        availableSpace = availableSpace,
        intrinsicIconSize = intrinsicIconSize,
        rtl = rtl,
    )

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
     * Hidden preview items are not drawn in the closed folder icon. Their anchor is the
     * folder icon center at the stock preview scale so folder open/close animations
     * expand and collapse them from the center without moving to the top-left corner.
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
