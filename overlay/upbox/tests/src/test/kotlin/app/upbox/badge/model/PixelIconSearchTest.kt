package app.upbox.badge.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PixelIconSearchTest {

    @Test
    fun `the generated catalog contains the whole free set`() {
        assertEquals(1036, PIXELART_ICON_NAMES.size)
        assertTrue("briefcase" in PIXELART_ICON_NAMES)
        assertTrue("letter-w" in PIXELART_ICON_NAMES)
        assertEquals(PIXELART_ICON_NAMES.distinct(), PIXELART_ICON_NAMES)
    }

    @Test
    fun `search finds the briefcase icons for brief`() {
        val results = PixelIconSearch.search(PIXELART_ICON_NAMES, "brief")

        assertTrue("briefcase" in results)
        assertTrue("briefcase-sharp" in results)
        assertTrue(results.isNotEmpty())
    }

    @Test
    fun `search is case insensitive and understands spaces for hyphens`() {
        val withSpace = PixelIconSearch.search(PIXELART_ICON_NAMES, "Letter W")
        val withHyphen = PixelIconSearch.search(PIXELART_ICON_NAMES, "LETTER-W")

        assertEquals(withSpace, withHyphen)
        assertTrue("letter-w" in withSpace)
    }

    @Test
    fun `search requires every term to match`() {
        val results = PixelIconSearch.search(PIXELART_ICON_NAMES, "letter w")

        assertTrue(results.isNotEmpty())
        assertTrue(results.all { "letter" in it && "w" in it })
    }

    @Test
    fun `an empty query keeps the catalog order`() {
        assertEquals(PIXELART_ICON_NAMES, PixelIconSearch.search(PIXELART_ICON_NAMES, "  "))
    }

    @Test
    fun `a query without matches returns nothing`() {
        assertTrue(PixelIconSearch.search(PIXELART_ICON_NAMES, "no-such-icon-xyz").isEmpty())
    }

    @Test
    fun `an unknown icon name resolves to stock`() {
        assertNull(PixelIconSearch.resolve("removed-in-an-update", PIXELART_ICON_NAMES))
        assertNull(PixelIconSearch.resolve(null, PIXELART_ICON_NAMES))
        assertNull(PixelIconSearch.resolve("  ", PIXELART_ICON_NAMES))
        assertEquals("briefcase", PixelIconSearch.resolve("briefcase", PIXELART_ICON_NAMES))
    }

    @Test
    fun `display names read like words`() {
        assertEquals("A Arrow Down", PixelIconSearch.displayName("a-arrow-down"))
        assertEquals("Briefcase", PixelIconSearch.displayName("briefcase"))
    }
}
