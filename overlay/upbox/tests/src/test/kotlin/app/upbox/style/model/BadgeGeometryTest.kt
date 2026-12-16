package app.upbox.style.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BadgeGeometryTest {

    @Test
    fun `badge content text caps at 99 plus`() {
        assertEquals("", BadgeGeometry.displayText(0))
        assertEquals("1", BadgeGeometry.displayText(1))
        assertEquals("12", BadgeGeometry.displayText(12))
        assertEquals("99", BadgeGeometry.displayText(99))
        assertEquals("99+", BadgeGeometry.displayText(100))
        assertEquals("99+", BadgeGeometry.displayText(1234))
    }

    @Test
    fun `number and dot heights match stock DotRenderer`() {
        assertEquals(0.348f, BadgeGeometry.heightFactor(true), 0.0001f)
        assertEquals(0.228f, BadgeGeometry.heightFactor(false), 0.0001f)
        assertEquals(34.8f, BadgeGeometry.height(100f, true), 0.0001f)
        assertEquals(22.8f, BadgeGeometry.height(100f, false), 0.0001f)
    }

    @Test
    fun `pill width for 1, 2, 3 digits and 99 plus`() {
        val height = 100f
        val textSize = BadgeGeometry.textSize(height)
        fun widthFor(text: String): Float =
            BadgeGeometry.width(
                BadgeShape.PILL,
                height,
                BadgeGeometry.estimatedTextWidth(text, textSize),
            )

        // One digit stays round; two digits, three digits and the 99+ overflow widen the pill.
        assertEquals(100f, widthFor("1"), 0.001f)
        assertEquals(116.8f, widthFor("12"), 0.001f)
        assertEquals(153.2f, widthFor("123"), 0.001f)
        assertEquals(157.1f, widthFor("99+"), 0.001f)
        assertTrue(widthFor("12") > widthFor("1"))
        assertTrue(widthFor("123") > widthFor("12"))
        assertTrue(widthFor("99+") > widthFor("123"))
        assertEquals(
            widthFor("99+"),
            BadgeGeometry.width(
                BadgeShape.PILL,
                height,
                BadgeGeometry.estimatedTextWidth(BadgeGeometry.displayText(120), textSize),
            ),
            0.001f,
        )
    }

    @Test
    fun `only pill widens while other shapes keep stock width`() {
        val height = 100f
        val wideText = 180f

        assertEquals(height, BadgeGeometry.width(BadgeShape.CIRCLE, height, wideText), 0.001f)
        assertEquals(height, BadgeGeometry.width(BadgeShape.ROUNDED_SQUARE, height, wideText), 0.001f)
        assertEquals(height, BadgeGeometry.width(BadgeShape.SQUARE, height, wideText), 0.001f)
        assertEquals(224f, BadgeGeometry.width(BadgeShape.PILL, height, wideText), 0.001f)
    }

    @Test
    fun `shape corner radii cover background and inset border`() {
        assertEquals(50f, BadgeGeometry.cornerRadius(BadgeShape.CIRCLE, 100f, 100f), 0.001f)
        assertEquals(50f, BadgeGeometry.cornerRadius(BadgeShape.PILL, 140f, 100f), 0.001f)
        assertEquals(28f, BadgeGeometry.cornerRadius(BadgeShape.ROUNDED_SQUARE, 100f, 100f), 0.001f)
        assertEquals(0f, BadgeGeometry.cornerRadius(BadgeShape.SQUARE, 100f, 100f), 0.001f)

        assertEquals(45f, BadgeGeometry.borderCornerRadius(BadgeShape.CIRCLE, 100f, 100f, 10f), 0.001f)
        assertEquals(45f, BadgeGeometry.borderCornerRadius(BadgeShape.PILL, 140f, 100f, 10f), 0.001f)
        assertEquals(
            23f,
            BadgeGeometry.borderCornerRadius(BadgeShape.ROUNDED_SQUARE, 100f, 100f, 10f),
            0.001f,
        )
        assertEquals(0f, BadgeGeometry.borderCornerRadius(BadgeShape.SQUARE, 100f, 100f, 10f), 0.001f)
    }

    @Test
    fun `text shrinks only when it exceeds the badge width`() {
        assertEquals(20f, BadgeGeometry.fitTextSize(20f, 40f, 50f), 0.001f)
        assertEquals(10f, BadgeGeometry.fitTextSize(20f, 100f, 50f), 0.001f)
        assertEquals(20f, BadgeGeometry.fitTextSize(20f, 40f, 0f), 0.001f)
    }
}
