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

    fun placement(
        style: FolderPreviewStyle,
        index: Int,
        count: Int,
        availableSpace: Float,
        intrinsicIconSize: Float,
        rtl: Boolean,
    ): PreviewPlacement? {
        val baseline = availableSpace / intrinsicIconSize
        return when (style) {
            FolderPreviewStyle.GRID -> null
            FolderPreviewStyle.FIRST_APP -> {
                if (index != 0) {
                    PreviewPlacement(
                        transX = -availableSpace * 4f,
                        transY = -availableSpace * 4f,
                        scale = baseline,
                        hidden = true,
                    )
                } else {
                    val factor = 0.78f
                    val center = availableSpace * 0.5f
                    val half = availableSpace * factor * 0.5f
                    PreviewPlacement(center - half, center - half, baseline * factor)
                }
            }
            FolderPreviewStyle.STACK -> {
                val visible = count.coerceIn(1, 3)
                if (index >= visible) {
                    PreviewPlacement(
                        transX = -availableSpace * 4f,
                        transY = -availableSpace * 4f,
                        scale = baseline,
                        hidden = true,
                    )
                } else {
                    // Index 0 is drawn last (on top). Back items peek out to the bottom-right.
                    val factors = floatArrayOf(0.62f, 0.59f, 0.56f)
                    val centerX = floatArrayOf(0.42f, 0.52f, 0.60f)[index.coerceIn(0, 2)]
                    val centerY = floatArrayOf(0.42f, 0.52f, 0.60f)[index.coerceIn(0, 2)]
                    val factor = factors[index.coerceIn(0, 2)]
                    val xFraction = if (rtl) 1f - centerX else centerX
                    val half = factor * 0.5f
                    PreviewPlacement(
                        transX = (xFraction - half) * availableSpace,
                        transY = (centerY - half) * availableSpace,
                        scale = baseline * factor,
                    )
                }
            }
        }
    }
}
