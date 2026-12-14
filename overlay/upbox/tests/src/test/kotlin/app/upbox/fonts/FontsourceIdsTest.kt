package app.upbox.fonts

import app.upbox.fonts.model.FontsourceIds
import kotlin.test.Test
import kotlin.test.assertEquals

class FontsourceIdsTest {

    @Test
    fun mapsPlainFamilies() {
        assertEquals("inter", FontsourceIds.fromFamily("Inter"))
        assertEquals("lora", FontsourceIds.fromFamily("Lora"))
        assertEquals("roboto", FontsourceIds.fromFamily("Roboto"))
    }

    @Test
    fun mapsFamiliesWithSpaces() {
        assertEquals("jetbrains-mono", FontsourceIds.fromFamily("JetBrains Mono"))
        assertEquals("open-sans", FontsourceIds.fromFamily("Open Sans"))
        assertEquals("dm-sans", FontsourceIds.fromFamily("DM Sans"))
        assertEquals("m-plus-1p", FontsourceIds.fromFamily("M PLUS 1p"))
    }

    @Test
    fun normalizesCaseAndWhitespace() {
        assertEquals("lora", FontsourceIds.fromFamily("  Lora  "))
        assertEquals("b612-mono", FontsourceIds.fromFamily("B612   Mono"))
    }
}
