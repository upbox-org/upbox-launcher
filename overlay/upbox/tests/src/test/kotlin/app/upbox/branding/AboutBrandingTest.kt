package app.upbox.branding

import app.upbox.branding.model.BrandingPolicy
import app.upbox.branding.model.UpboxAboutCredits
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AboutBrandingTest {

    private fun stringElements(file: File): List<String> {
        assertTrue(file.isFile, "missing ${file.path}")
        return Regex("""<string\b[^>]*>.*?</string>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(file.readText())
            .map { it.value }
            .toList()
    }

    private fun stringName(element: String): String =
        Regex("""name="([^"]+)"""").find(element)?.groupValues?.get(1)
            ?: error("string without name: $element")

    @Test
    fun `upstream contributor grouping keeps core team then support contributors`() {
        val grouped = UpboxAboutCredits.upstreamMembers(
            coreTeam = listOf("Amogh Lele", "pablohirafuji"),
            supportAndPr = listOf("Daniel Souza", "Rik Koedoot"),
        )

        assertEquals(
            listOf("Amogh Lele", "pablohirafuji", "Daniel Souza", "Rik Koedoot"),
            grouped,
        )
    }

    @Test
    fun `header links only point to the upbox-launcher repository`() {
        val urls = UpboxAboutCredits.headerUrls()

        assertTrue(urls.isNotEmpty())
        assertTrue(urls.all { it.startsWith("https://github.com/upbox-org/upbox-launcher") })
        assertTrue(urls.all { UpboxAboutCredits.isAllowedHeaderUrl(it) })
        assertFalse(urls.any { it.contains("lawnchair", ignoreCase = true) })
        assertFalse(urls.any { it.contains("opencollective") || it.contains("discord") || it.contains("t.me/") })
    }

    @Test
    fun `other used projects are credited`() {
        assertEquals(
            listOf("Fugueti Launcher", "Pixelarticons", "Fontsource"),
            UpboxAboutCredits.PROJECT_CREDITS.map { it.displayName },
        )
    }

    @Test
    fun `branding helper renames self references but preserves provenance and format references`() {
        assertEquals("Restart Wobblechair", BrandingPolicy.rebrandUserFacingText("Restart Lawnchair"))
        assertEquals(
            "Unofficial fork based on Lawnchair 16-dev",
            BrandingPolicy.rebrandUserFacingText("Unofficial fork based on Lawnchair 16-dev"),
        )
        assertEquals(
            "Inoffizieller Fork auf Basis von Lawnchair 16-dev",
            BrandingPolicy.rebrandUserFacingText("Inoffizieller Fork auf Basis von Lawnchair 16-dev"),
        )
        assertEquals(
            "Lawnchair_Backup 2026-12-18.lawnchairbackup",
            BrandingPolicy.rebrandUserFacingText("Lawnchair_Backup 2026-12-18.lawnchairbackup"),
        )
        assertTrue(BrandingPolicy.isProvenanceNote("Unofficial fork based on Lawnchair 16-dev"))
        assertTrue(BrandingPolicy.isPreservedReference("restore.lawnchairbackup"))
        assertFalse(BrandingPolicy.hasUnrebrandedSelfReference("Restart Wobblechair"))
        assertTrue(BrandingPolicy.hasUnrebrandedSelfReference("Restart Lawnchair"))
    }

    @Test
    fun `every localized self reference has a Wobblechair branding override`() {
        val resRoot = File("../../lawnchair/res")
        val overrideRoot = File("../res-branding")
        var checked = 0
        resRoot.listFiles().orEmpty()
            .filter { it.isDirectory && it.name.startsWith("values") }
            .forEach { localeDir ->
                val strings = File(localeDir, "strings.xml")
                if (!strings.isFile) return@forEach
                val upstreamElements = stringElements(strings)
                val hits = upstreamElements.filter { it.contains("Lawnchair") }
                if (hits.isEmpty()) return@forEach
                val overrideFile = File(overrideRoot, "${localeDir.name}/strings.xml")
                assertTrue(overrideFile.isFile, "missing branding overrides for ${localeDir.name}")
                val overrideElements = stringElements(overrideFile).associateBy(::stringName)
                hits.forEach { element ->
                    val key = stringName(element)
                    val renamed = overrideElements[key]
                        ?: error("${localeDir.name} override misses $key")
                    assertEquals(
                        BrandingPolicy.rebrandUserFacingText(element),
                        renamed,
                        "${localeDir.name}/$key",
                    )
                    assertFalse(
                        BrandingPolicy.hasUnrebrandedSelfReference(renamed),
                        "${localeDir.name}/$key still mentions Lawnchair as Wobblechair",
                    )
                    checked++
                }
            }
        assertTrue(checked > 800, "expected localized branding overrides, checked $checked")
    }

    @Test
    fun `about strings exist in English and German and keep provenance notes`() {
        fun aboutStrings(path: String): Map<String, String> {
            val file = File(path)
            assertTrue(file.isFile, "missing $path")
            return Regex("""<string name="(upbox_about_[^"]+)">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
                .findAll(file.readText())
                .associate { it.groupValues[1] to it.groupValues[2] }
        }
        val english = aboutStrings("../res/values/strings.xml")
        val german = aboutStrings("../res/values-de/strings.xml")

        assertTrue(english.size >= 12)
        assertEquals(english.keys, german.keys)
        assertTrue(english.getValue("upbox_about_fork_note").contains("Unofficial fork based on Lawnchair 16-dev"))
        assertTrue(german.getValue("upbox_about_fork_note").contains("Inoffizieller Fork auf Basis von Lawnchair 16-dev"))
        assertEquals("Upstream: Lawnchair Team and Contributors", english.getValue("upbox_about_upstream_heading"))
        assertTrue(german.getValue("upbox_about_upstream_heading").contains("Lawnchair"))
        assertTrue(english.values.any { it.contains("Fugueti Launcher") })
        assertTrue(english.values.any { it.contains("Pixelarticons") })
        assertTrue(english.values.any { it.contains("Fontsource") })
    }

    @Test
    fun `effective en-GB and German strings keep no stray Lawnchair self references`() {
        fun stringValue(element: String): String =
            Regex("""<string\b[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
                .find(element)?.groupValues?.get(1)
                ?: error("malformed string element: $element")

        listOf("values-en-rGB", "values-de", "values-de-rDE").forEach { locale ->
            val upstream = stringElements(File("../../lawnchair/res/$locale/strings.xml"))
                .associate { stringName(it) to stringValue(it) }
            val override = stringElements(File("../res-branding/$locale/strings.xml"))
                .associate { stringName(it) to stringValue(it) }
            val effective = upstream + override
            effective.forEach { (name, value) ->
                assertFalse(
                    BrandingPolicy.hasUnrebrandedSelfReference(value),
                    "$locale/$name still shows a Lawnchair self reference: $value",
                )
            }
        }
    }

    @Test
    fun `About screen has no upstream support or donation links`() {
        val about = File("../src/app/lawnchair/ui/preferences/about/UpboxAbout.kt")
        assertTrue(about.isFile, "missing About overlay source")
        val text = about.readText()
        listOf(
            "lawnchair.app",
            "opencollective.com",
            "t.me/",
            "discord.com",
            "x.com/lawnchairapp",
            "LawnchairLauncher/lawnchair",
            "privacy_policy",
        ).forEach { forbidden ->
            assertFalse(text.contains(forbidden), "About screen contains forbidden $forbidden")
        }
        assertTrue(text.contains("R.string.upbox_about_fork_note"))
        assertTrue(text.contains("R.string.upbox_about_upstream_heading"))
        assertTrue(text.contains("R.string.acknowledgements"))
        assertTrue(text.contains("AboutLicenses"))
    }
}
