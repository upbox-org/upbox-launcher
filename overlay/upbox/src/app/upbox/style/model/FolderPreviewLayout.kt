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
                    // Index 0 is the front card (drawn last), fanned diagonally to the
                    // bottom-right with enough offset to recognize every icon.
                    val factors = when (visible) {
                        1 -> floatArrayOf(0.64f)
                        2 -> floatArrayOf(0.60f, 0.54f)
                        else -> floatArrayOf(0.54f, 0.50f, 0.48f)
                    }
                    val step = when (visible) {
                        1 -> 0f
                        2 -> 0.19f
                        else -> 0.17f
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
}
