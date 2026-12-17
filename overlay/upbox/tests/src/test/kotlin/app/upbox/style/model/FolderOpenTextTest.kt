package app.upbox.style.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FolderOpenTextTest {

    @Test
    fun `auto contrast chooses dark text on light custom backgrounds`() {
        assertEquals(
            FolderOpenTextColor.COLOR_BLACK,
            FolderOpenTextColor.resolve(
                customOpenColor = 0xFFFFFFFF.toInt(),
                stockOpenColor = 0xFF1F2020.toInt(),
                stockOpenAlpha = 255,
                themeColor = 0xFF1F2020.toInt(),
            ),
        )
        assertEquals(
            FolderOpenTextColor.COLOR_BLACK,
            FolderOpenTextColor.resolve(
                customOpenColor = 0xFFFFFF80.toInt(),
                stockOpenColor = 0xFF1F2020.toInt(),
                stockOpenAlpha = 255,
                themeColor = 0xFF1F2020.toInt(),
            ),
        )
    }

    @Test
    fun `auto contrast chooses light text on dark backgrounds`() {
        assertEquals(
            FolderOpenTextColor.COLOR_WHITE,
            FolderOpenTextColor.resolve(
                customOpenColor = 0xFF000000.toInt(),
                stockOpenColor = 0xFFEFEDED.toInt(),
                stockOpenAlpha = 255,
                themeColor = 0xFFEFEDED.toInt(),
            ),
        )
        assertEquals(
            FolderOpenTextColor.COLOR_WHITE,
            FolderOpenTextColor.resolve(
                customOpenColor = 0xFF1F2020.toInt(),
                stockOpenColor = 0xFFEFEDED.toInt(),
                stockOpenAlpha = 255,
                themeColor = 0xFFEFEDED.toInt(),
            ),
        )
    }

    @Test
    fun `translucent backgrounds composite over the theme before luminance`() {
        // Dark theme folder background #1F2020, half-transparent white custom background.
        val composited = FolderOpenTextColor.compositeOver(
            0x80FFFFFF.toInt(),
            0xFF1F2020.toInt(),
        )
        assertTrue(FolderOpenTextColor.calculateLuminance(composited) < 0.5f)
        assertEquals(
            FolderOpenTextColor.COLOR_WHITE,
            FolderOpenTextColor.resolve(
                customOpenColor = 0x80FFFFFF.toInt(),
                stockOpenColor = 0xFF1F2020.toInt(),
                stockOpenAlpha = 255,
                themeColor = 0xFF1F2020.toInt(),
            ),
        )
        // A light theme behind a half-transparent black custom background stays light enough
        // for dark text only when the result is actually above the luminance threshold.
        val lightComposite = FolderOpenTextColor.compositeOver(
            0x201F2020.toInt(),
            0xFFEFEDED.toInt(),
        )
        assertTrue(FolderOpenTextColor.calculateLuminance(lightComposite) > 0.5f)
        assertEquals(
            FolderOpenTextColor.COLOR_BLACK,
            FolderOpenTextColor.resolve(
                customOpenColor = 0x201F2020.toInt(),
                stockOpenColor = 0xFFEFEDED.toInt(),
                stockOpenAlpha = 255,
                themeColor = 0xFFEFEDED.toInt(),
            ),
        )
    }

    @Test
    fun `stock color with opacity composites over the theme`() {
        assertEquals(
            FolderOpenTextColor.COLOR_BLACK,
            FolderOpenTextColor.resolve(
                customOpenColor = null,
                stockOpenColor = 0xFFEFEDED.toInt(),
                stockOpenAlpha = 255,
                themeColor = 0xFF1F2020.toInt(),
            ),
        )
        assertEquals(
            FolderOpenTextColor.COLOR_WHITE,
            FolderOpenTextColor.resolve(
                customOpenColor = null,
                stockOpenColor = 0xFFEFEDED.toInt(),
                stockOpenAlpha = 0,
                themeColor = 0xFF1F2020.toInt(),
            ),
        )
    }

    @Test
    fun `manual opened folder text color overrides auto contrast`() {
        val manual = 0xFF12AB34.toInt()
        assertEquals(
            manual,
            FolderOpenTextColor.resolve(
                customOpenColor = 0xFFFFFFFF.toInt(),
                stockOpenColor = 0xFFEFEDED.toInt(),
                stockOpenAlpha = 255,
                themeColor = 0xFFEFEDED.toInt(),
                manualColor = manual,
            ),
        )
        assertEquals(
            manual,
            FolderOpenTextColor.resolve(
                customOpenColor = 0xFF000000.toInt(),
                stockOpenColor = 0xFF1F2020.toInt(),
                stockOpenAlpha = 255,
                themeColor = 0xFF1F2020.toInt(),
                manualColor = manual,
            ),
        )
    }
}
