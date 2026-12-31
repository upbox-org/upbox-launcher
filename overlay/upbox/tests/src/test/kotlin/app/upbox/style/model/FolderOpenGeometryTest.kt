package app.upbox.style.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FolderOpenGeometryTest {

    @Test
    fun `rounded square radius stays stable across shape switches`() {
        val density = 2.625f
        val fallback = FolderOpenGeometry.defaultCornerRadiusPx(0f, density)
        assertEquals(FolderOpenGeometry.DEFAULT_ROUNDED_CORNER_DP * density, fallback, 0.001f)
        assertTrue(fallback > 0f)

        val themeRadius = 28f
        val defaultRadius = FolderOpenGeometry.defaultCornerRadiusPx(themeRadius, density)
        assertEquals(themeRadius, defaultRadius, 0.001f)

        // Visiting sharp/elliptical shapes must never overwrite the rounded-square radius.
        assertEquals(0f, FolderOpenGeometry.cornerRadius(FolderOpenShape.SQUARE, defaultRadius))
        assertEquals(0f, FolderOpenGeometry.cornerRadius(FolderOpenShape.OVAL, defaultRadius))
        assertEquals(0f, FolderOpenGeometry.cornerRadius(FolderOpenShape.CIRCLE, defaultRadius))
        assertEquals(
            defaultRadius,
            FolderOpenGeometry.cornerRadius(FolderOpenShape.ROUNDED_SQUARE, defaultRadius),
        )
        assertEquals(
            defaultRadius,
            FolderOpenGeometry.cornerRadius(
                FolderOpenShape.ROUNDED_SQUARE,
                FolderOpenGeometry.defaultCornerRadiusPx(themeRadius, density),
            ),
        )
    }

    @Test
    fun `square and rounded square keep stock spacing and reveal target geometry`() {
        val inputs = listOf(
            FolderOpenShape.SQUARE,
            FolderOpenShape.ROUNDED_SQUARE,
        )
        for (shape in inputs) {
            val metrics = FolderOpenGeometry.metrics(
                gridWidth = 438f,
                gridHeight = 498f,
                titleWidth = 180f,
                footerHeight = 147f,
                baseContentPaddingLeft = 21f,
                baseContentPaddingTop = 63f,
                baseContentPaddingRight = 21f,
                baseFolderPaddingBottom = 0f,
                shape = shape,
            )
            assertEquals(21, metrics.contentPaddingLeft)
            assertEquals(63, metrics.contentPaddingTop)
            assertEquals(21, metrics.contentPaddingRight)
            assertEquals(0, metrics.folderPaddingBottom)
            assertEquals(480, metrics.outerWidth)
            assertEquals(708, metrics.outerHeight)
        }

        // Reveal path target uses the same shape geometry as the opened folder clip path.
        assertTrue(FolderOpenGeometry.contains(FolderOpenShape.OVAL, 400f, 300f, 0f, 200f, 150f))
        assertFalse(FolderOpenGeometry.contains(FolderOpenShape.OVAL, 400f, 300f, 0f, 0f, 0f))
        assertTrue(FolderOpenGeometry.contains(FolderOpenShape.CIRCLE, 400f, 400f, 0f, 200f, 200f))
        assertFalse(FolderOpenGeometry.contains(FolderOpenShape.CIRCLE, 400f, 400f, 0f, 0f, 0f))
        assertTrue(FolderOpenGeometry.contains(
            FolderOpenShape.ROUNDED_SQUARE, 400f, 400f, 40f, 20f, 20f))
        assertFalse(FolderOpenGeometry.contains(
            FolderOpenShape.ROUNDED_SQUARE, 400f, 400f, 40f, 0f, 0f))
    }

    @Test
    fun `empty grid safely returns the base padding`() {
        val metrics = FolderOpenGeometry.metrics(
            gridWidth = 0f,
            gridHeight = 0f,
            titleWidth = 0f,
            footerHeight = 100f,
            baseContentPaddingLeft = 10f,
            baseContentPaddingTop = 20f,
            baseContentPaddingRight = 30f,
            baseFolderPaddingBottom = 5f,
            shape = FolderOpenShape.OVAL,
        )
        assertEquals(10, metrics.contentPaddingLeft)
        assertEquals(20, metrics.contentPaddingTop)
        assertEquals(30, metrics.contentPaddingRight)
        assertEquals(5, metrics.folderPaddingBottom)
    }
}
