package app.upbox.style.model

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * upbox: pure geometry for opened folder shapes.
 *
 * Everything here is Android-free so the JVM tests can verify the rounded-square radius
 * resolution, the inscribed padding of oval and circle folders, and the shape used by the
 * open/close reveal clip path. Shapes are evaluated in folder-local coordinates.
 */
data class FolderOpenGeometryMetrics(
    /** Target padding of the paged content grid inside the folder view (left). */
    val contentPaddingLeft: Int,
    /** Target padding of the paged content grid inside the folder view (top). */
    val contentPaddingTop: Int,
    /** Target padding of the paged content grid inside the folder view (right). */
    val contentPaddingRight: Int,
    /** Extra bottom padding of the folder view below the footer. */
    val folderPaddingBottom: Int,
    val outerWidth: Int,
    val outerHeight: Int,
)

object FolderOpenGeometry {
    /** Fallback rounded-square radius when the theme does not expose a positive corner radius. */
    const val DEFAULT_ROUNDED_CORNER_DP = 26f

    /**
     * Fraction of the ellipse/circle semi-axes used by the content block. Keeping the block
     * corners inside this fraction leaves a small antialiasing and stroke safety margin.
     */
    const val SHAPE_FIT_FACTOR = 0.94f

    /** Resolves the rounded-square corner radius independently of any mutated background. */
    fun defaultCornerRadiusPx(themeCornerRadiusPx: Float, density: Float): Float =
        if (themeCornerRadiusPx > 0f) {
            themeCornerRadiusPx
        } else {
            DEFAULT_ROUNDED_CORNER_DP * density.coerceAtLeast(0f)
        }

    /** Target corner radius of an opened folder shape; only rounded square has a radius. */
    fun cornerRadius(shape: FolderOpenShape, defaultRadiusPx: Float): Float = when (shape) {
        FolderOpenShape.ROUNDED_SQUARE -> defaultRadiusPx.coerceAtLeast(0f)
        FolderOpenShape.SQUARE,
        FolderOpenShape.OVAL,
        FolderOpenShape.CIRCLE,
        -> 0f
    }

    fun isElliptical(shape: FolderOpenShape): Boolean =
        shape == FolderOpenShape.OVAL || shape == FolderOpenShape.CIRCLE

    /**
     * Computes the opened-folder padding for the content grid and footer.
     *
     * [gridWidth] and [gridHeight] describe the icon/label cell grid without the paged view
     * padding; [footerHeight] is the folder title footer height. Square and rounded-square keep
     * the stock spacing. Oval scales the enclosing block so its corners stay inside 94% of the
     * ellipse; circle grows the folder into a square whose inscribed circle contains the block.
     */
    fun metrics(
        gridWidth: Float,
        gridHeight: Float,
        titleWidth: Float,
        footerHeight: Float,
        baseContentPaddingLeft: Float,
        baseContentPaddingTop: Float,
        baseContentPaddingRight: Float,
        baseFolderPaddingBottom: Float,
        shape: FolderOpenShape,
    ): FolderOpenGeometryMetrics {
        val safeGridWidth = gridWidth.coerceAtLeast(0f)
        val safeGridHeight = gridHeight.coerceAtLeast(0f)
        val safeFooterHeight = footerHeight.coerceAtLeast(0f)
        val safeTitleWidth = titleWidth.coerceAtLeast(0f)
        val baseLeft = baseContentPaddingLeft.coerceAtLeast(0f)
        val baseTop = baseContentPaddingTop.coerceAtLeast(0f)
        val baseRight = baseContentPaddingRight.coerceAtLeast(0f)
        val baseBottom = baseFolderPaddingBottom.coerceAtLeast(0f)
        if (safeGridWidth <= 0f || safeGridHeight <= 0f) {
            return FolderOpenGeometryMetrics(
                contentPaddingLeft = baseLeft.roundToInt(),
                contentPaddingTop = baseTop.roundToInt(),
                contentPaddingRight = baseRight.roundToInt(),
                folderPaddingBottom = baseBottom.roundToInt(),
                outerWidth = (baseLeft + safeGridWidth + baseRight).roundToInt(),
                outerHeight = (baseTop + safeGridHeight + safeFooterHeight + baseBottom)
                    .roundToInt(),
            )
        }
        val blockWidth = max(safeGridWidth, safeTitleWidth)
        val blockHeight = safeGridHeight + safeFooterHeight
        val minPaddingX = max(baseLeft, baseRight)
        val minPaddingY = max(baseTop, baseBottom)

        if (!isElliptical(shape)) {
            return FolderOpenGeometryMetrics(
                contentPaddingLeft = baseLeft.roundToInt(),
                contentPaddingTop = baseTop.roundToInt(),
                contentPaddingRight = baseRight.roundToInt(),
                folderPaddingBottom = baseBottom.roundToInt(),
                outerWidth = (baseLeft + safeGridWidth + baseRight).roundToInt(),
                outerHeight = (baseTop + blockHeight + baseBottom).roundToInt(),
            )
        }

        val padX: Float
        val padY: Float
        when (shape) {
            FolderOpenShape.OVAL -> {
                val scale = sqrt(2f) / SHAPE_FIT_FACTOR
                padX = max(blockWidth * (scale - 1f) / 2f, minPaddingX)
                padY = max(blockHeight * (scale - 1f) / 2f, minPaddingY)
            }
            FolderOpenShape.CIRCLE -> {
                val requiredDiameter = max(
                    hypot(blockWidth, blockHeight) / SHAPE_FIT_FACTOR,
                    max(
                        blockWidth + 2f * minPaddingX,
                        blockHeight + 2f * minPaddingY,
                    ),
                )
                // Both axes use the same diameter so the folder bounds are a square.
                val diameter = requiredDiameter
                padX = (diameter - blockWidth) / 2f
                padY = (diameter - blockHeight) / 2f
            }
            else -> error("not elliptical")
        }
        val outerWidth = blockWidth + 2f * padX
        val outerHeight = blockHeight + 2f * padY
        val gridLeft = padX + (blockWidth - safeGridWidth) / 2f
        return FolderOpenGeometryMetrics(
            contentPaddingLeft = gridLeft.roundToInt(),
            contentPaddingTop = padY.roundToInt(),
            contentPaddingRight = (outerWidth - safeGridWidth - gridLeft).roundToInt(),
            folderPaddingBottom = padY.roundToInt(),
            outerWidth = outerWidth.roundToInt(),
            outerHeight = outerHeight.roundToInt(),
        )
    }

    /** True when [x], [y] in folder-local coordinates lie inside the opened shape. */
    fun contains(
        shape: FolderOpenShape,
        width: Float,
        height: Float,
        cornerRadius: Float,
        x: Float,
        y: Float,
    ): Boolean {
        if (width <= 0f || height <= 0f) return false
        if (x < 0f || x > width || y < 0f || y > height) return false
        return when (shape) {
            FolderOpenShape.SQUARE -> true
            FolderOpenShape.ROUNDED_SQUARE -> {
                val radius = cornerRadius.coerceIn(0f, minOf(width, height) / 2f)
                if (radius <= 0f) return true
                val dx = max(max(radius - x, x - (width - radius)), 0f)
                val dy = max(max(radius - y, y - (height - radius)), 0f)
                dx * dx + dy * dy <= radius * radius
            }
            FolderOpenShape.OVAL -> {
                val nx = (x - width / 2f) / (width / 2f)
                val ny = (y - height / 2f) / (height / 2f)
                nx * nx + ny * ny <= 1.0001f
            }
            FolderOpenShape.CIRCLE -> {
                val radius = minOf(width, height) / 2f
                val nx = (x - width / 2f) / radius
                val ny = (y - height / 2f) / radius
                nx * nx + ny * ny <= 1.0001f
            }
        }
    }
}
