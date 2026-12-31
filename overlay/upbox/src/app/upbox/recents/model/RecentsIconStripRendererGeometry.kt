package app.upbox.recents.model

/**
 * Ping and pill geometry of the strip itself, used to prove that marks inside the item circle
 * also stay inside the rounded strip pill at the first and last position.
 */
object RecentsStripPillGeometry {
    data class Pill(val left: Float, val top: Float, val right: Float, val bottom: Float, val radius: Float) {
        fun containsCircle(cx: Float, cy: Float, radius: Float): Boolean {
            val leftCenter = left + radius
            val rightCenter = right - radius
            val centerY = (top + bottom) / 2f
            val capCenterX = when {
                cx < leftCenter -> leftCenter
                cx > rightCenter -> rightCenter
                else -> cx
            }
            val dx = cx - capCenterX
            val dy = cy - centerY
            val maxDistance = kotlin.math.sqrt(dx * dx + dy * dy) + radius
            return maxDistance <= this.radius + 0.0001f
        }
    }

    fun pillFor(itemCount: Int, density: Float): Pill {
        val height = RecentsIconStripPolicy.heightPx(density).toFloat()
        val contentWidth = RecentsIconStripPolicy.stripContentWidthPx(itemCount, density)
        return Pill(
            left = 0f,
            top = 0f,
            right = maxOf(contentWidth.toFloat(), height),
            bottom = height,
            radius = height / 2f,
        )
    }

    fun itemCenterX(index: Int, density: Float): Float =
        RecentsIconStripPolicy.horizontalPaddingPx(density) +
            index * (RecentsIconStripPolicy.itemSizePx(density) +
                RecentsIconStripPolicy.itemGapPx(density)) +
            RecentsIconStripPolicy.itemSizePx(density) / 2f

    fun itemCenterY(density: Float): Float = RecentsIconStripPolicy.heightPx(density) / 2f
}
