package app.upbox.badge.model

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BadgeImageSizerTest {

    @Test
    fun `landscape images are limited on the long side`() {
        assertEquals(PixelSize(128, 64), BadgeImageSizer.fit(400, 200))
    }

    @Test
    fun `portrait images are limited on the long side`() {
        assertEquals(PixelSize(64, 128), BadgeImageSizer.fit(200, 400))
    }

    @Test
    fun `small images are not upscaled`() {
        assertEquals(PixelSize(100, 80), BadgeImageSizer.fit(100, 80))
    }

    @Test
    fun `a square at the limit stays untouched`() {
        assertEquals(PixelSize(128, 128), BadgeImageSizer.fit(128, 128))
    }

    @Test
    fun `the aspect ratio is kept within rounding`() {
        val scaled = BadgeImageSizer.fit(4032, 3024)
        assertEquals(128, scaled.width)
        assertTrue(abs(scaled.width.toDouble() / scaled.height - 4032.0 / 3024.0) < 0.02)
    }

    @Test
    fun `very wide images keep at least one pixel of height`() {
        assertEquals(PixelSize(128, 1), BadgeImageSizer.fit(1000, 10))
    }

    @Test
    fun `invalid dimensions stay empty`() {
        assertEquals(PixelSize(0, 0), BadgeImageSizer.fit(0, 100))
        assertEquals(PixelSize(0, 0), BadgeImageSizer.fit(100, -1))
    }
}
