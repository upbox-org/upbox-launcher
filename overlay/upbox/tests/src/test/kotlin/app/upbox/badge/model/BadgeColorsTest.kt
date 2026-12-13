package app.upbox.badge.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BadgeColorsTest {

    @Test
    fun `six digit hex is opaque`() {
        assertEquals(0xFF123456.toInt(), BadgeColors.parseArgb("#123456"))
        assertEquals(0xFF123456.toInt(), BadgeColors.parseArgb("123456"))
    }

    @Test
    fun `eight digit hex keeps its alpha`() {
        assertEquals(0x00123456, BadgeColors.parseArgb("#00123456"))
        assertEquals(0x7F123456, BadgeColors.parseArgb("7F123456"))
    }

    @Test
    fun `invalid input is rejected`() {
        assertNull(BadgeColors.parseArgb("#12345"))
        assertNull(BadgeColors.parseArgb("#GGGGGG"))
        assertNull(BadgeColors.parseArgb(""))
    }

    @Test
    fun `formatting always produces eight digits`() {
        assertEquals("#00000000", BadgeColors.formatArgb(0))
        assertEquals("#7F123456", BadgeColors.formatArgb(0x7F123456))
        assertEquals("#FFFFFFFF", BadgeColors.formatArgb(0xFFFFFFFF.toInt()))
    }
}
