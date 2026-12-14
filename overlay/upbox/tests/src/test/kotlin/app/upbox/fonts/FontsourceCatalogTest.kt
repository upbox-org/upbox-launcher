package app.upbox.fonts

import app.upbox.fonts.model.FontsourceCatalog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FontsourceCatalogTest {

    private fun fixture(name: String): String {
        val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream(name)) {
            "fixture $name not found"
        }
        return stream.bufferedReader().use { it.readText() }
    }

    @Test
    fun parsesApiResponse() {
        val font = assertNotNull(FontsourceCatalog.parse(fixture("fontsource/inter.json")))
        assertEquals("inter", font.id)
        assertEquals("Inter", font.family)
        assertEquals("5.3.2", font.version)
        assertEquals("latin", font.defaultSubset)
        assertEquals(setOf(400, 700), font.variants.keys)
    }

    @Test
    fun selectsTtfForRegularLatinAndLatinExt() {
        val font = assertNotNull(FontsourceCatalog.parse(fixture("fontsource/inter.json")))
        val selection = assertNotNull(FontsourceCatalog.select(font, "regular"))

        assertEquals("inter", selection.fontId)
        assertEquals("5.3.2", selection.version)
        assertEquals(400, selection.weight)
        assertFalse(selection.italic)
        assertEquals(listOf("latin", "latin-ext"), selection.files.map { it.subset })
        assertEquals(
            "https://cdn.jsdelivr.net/fontsource/fonts/inter@5.3.2/latin-400-normal.ttf",
            selection.files[0].url,
        )
        assertEquals(
            "https://cdn.jsdelivr.net/fontsource/fonts/inter@5.3.2/latin-ext-400-normal.ttf",
            selection.files[1].url,
        )
        assertTrue(selection.files.all { it.url.endsWith(".ttf") })
        assertTrue(selection.files.none { it.url.contains("woff") })
    }

    @Test
    fun selectsItalicWeight() {
        val font = assertNotNull(FontsourceCatalog.parse(fixture("fontsource/inter.json")))
        val selection = assertNotNull(FontsourceCatalog.select(font, "700italic"))

        assertEquals(700, selection.weight)
        assertTrue(selection.italic)
        assertEquals(
            "https://cdn.jsdelivr.net/fontsource/fonts/inter@5.3.2/latin-700-italic.ttf",
            selection.files[0].url,
        )
    }

    @Test
    fun fallsBackToNearestAvailableWeight() {
        val font = assertNotNull(FontsourceCatalog.parse(fixture("fontsource/inter.json")))
        val selection = assertNotNull(FontsourceCatalog.select(font, "500"))

        assertEquals(400, selection.weight)
        assertFalse(selection.italic)
    }

    @Test
    fun invalidJsonIsRejected() {
        assertNull(FontsourceCatalog.parse("not json"))
        assertNull(FontsourceCatalog.parse("""{"id":"inter"}"""))
        assertNull(FontsourceCatalog.parse("""{"id":"inter","variants":{}}"""))
    }

    @Test
    fun derivesVersionFromCdnUrlWhenApiDoesNotReportIt() {
        val json = fixture("fontsource/inter.json").replace("\"npmVersion\": \"5.3.2\",", "")
        val font = assertNotNull(FontsourceCatalog.parse(json))
        assertEquals("5.3.2", font.version)
    }

    @Test
    fun onlyHttpsJsdelivrTtfUrlsAreAccepted() {
        assertTrue(
            FontsourceCatalog.isAllowedDownloadUrl(
                "https://cdn.jsdelivr.net/fontsource/fonts/inter@5.3.2/latin-400-normal.ttf",
            ),
        )
        assertFalse(
            FontsourceCatalog.isAllowedDownloadUrl(
                "http://cdn.jsdelivr.net/fontsource/fonts/inter@5.3.2/latin-400-normal.ttf",
            ),
        )
        assertFalse(
            FontsourceCatalog.isAllowedDownloadUrl(
                "https://evil.example/fontsource/fonts/inter@5.3.2/latin-400-normal.ttf",
            ),
        )
        assertFalse(
            FontsourceCatalog.isAllowedDownloadUrl(
                "https://cdn.jsdelivr.net/other/inter@5.3.2/latin-400-normal.ttf",
            ),
        )
    }

    @Test
    fun usesDefaultSubsetWhenLatinIsMissing() {
        val json = """
            {
              "id": "noto-sans-jp",
              "family": "Noto Sans JP",
              "defSubset": "japanese",
              "npmVersion": "5.2.0",
              "variants": {
                "400": {
                  "normal": {
                    "japanese": {
                      "url": {
                        "ttf": "https://cdn.jsdelivr.net/fontsource/fonts/noto-sans-jp@5.2.0/japanese-400-normal.ttf"
                      }
                    }
                  }
                }
              }
            }
        """.trimIndent()
        val font = assertNotNull(FontsourceCatalog.parse(json))
        val selection = assertNotNull(FontsourceCatalog.select(font, "regular"))
        assertEquals(listOf("japanese"), selection.files.map { it.subset })
    }
}
