// upbox: backup round trip of tags, tabs and the mixed list switch through the
// launcher preferences XML (the same SafeXml parser used by BackupStore).
package app.upbox.drawer

import app.upbox.backup.model.KeyProfileRemap
import app.upbox.backup.model.ProfileMapping
import app.upbox.backup.model.SafeXml
import app.upbox.drawer.model.CustomTab
import app.upbox.drawer.model.DrawerOrgKeyValue
import app.upbox.drawer.model.DrawerOrgStore
import app.upbox.drawer.model.DrawerTagCatalog
import app.upbox.drawer.model.DrawerTabsConfig
import app.upbox.drawer.model.TabMatchMode
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.w3c.dom.Element

class DrawerBackupRoundTripTest {
    private class FakePrefs : DrawerOrgKeyValue {
        val strings = mutableMapOf<String, String>()
        val booleans = mutableMapOf<String, Boolean>()

        override fun contains(key: String): Boolean =
            key in strings || key in booleans

        override fun getString(key: String): String? = strings[key]

        override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
            booleans[key] ?: defaultValue

        override fun putString(key: String, value: String) {
            strings[key] = value
        }

        override fun putBoolean(key: String, value: Boolean) {
            booleans[key] = value
        }

        override fun remove(key: String) {
            strings.remove(key)
            booleans.remove(key)
        }
    }

    private fun xmlEscape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    /** Writes the same XML structure Android's SharedPreferences writes. */
    private fun writePrefsXml(file: File, prefs: FakePrefs) {
        val body = buildString {
            append("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n")
            prefs.strings.forEach { (key, value) ->
                append("    <string name=\"").append(xmlEscape(key)).append("\">")
                    .append(xmlEscape(value)).append("</string>\n")
            }
            prefs.booleans.forEach { (key, value) ->
                append("    <boolean name=\"").append(xmlEscape(key)).append("\" value=\"")
                    .append(value).append("\" />\n")
            }
            append("</map>\n")
        }
        file.writeText(body)
    }

    /** Mirrors BackupStore.putPref for the preference types used by the drawer organization. */
    private fun readPrefsXml(file: File): FakePrefs {
        val prefs = FakePrefs()
        val root = SafeXml.parse(file).documentElement
        val children = root.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i) as? Element ?: continue
            val name = node.getAttribute("name")
            when (node.tagName) {
                "string" -> prefs.putString(name, node.textContent ?: "")
                "boolean" -> prefs.putBoolean(name, node.getAttribute("value").toBoolean())
            }
        }
        return prefs
    }

    @Test
    fun backupRoundTripKeepsTagsTabsAndMixedSwitch() {
        val source = FakePrefs()
        val store = DrawerOrgStore(source)
        val personal = "com.example.bank/.Main#0"
        val work = "com.example.bank/.Main#10"
        val tags = DrawerTagCatalog()
            .addTagToApp(personal, "bank")
            .addTagToApp(work, "work-bank")
            .addTagToApp(personal, "finance")
        val tabs = DrawerTabsConfig(
            customTabs = listOf(
                CustomTab(
                    id = "tools",
                    title = "Tools",
                    mode = TabMatchMode.TAGS_ANY,
                    tags = listOf("bank"),
                    enabled = true,
                ),
                CustomTab(
                    id = "picked",
                    title = "Picked",
                    mode = TabMatchMode.MANUAL,
                    appKeys = listOf(personal, work),
                    enabled = false,
                ),
            ),
            mixedList = true,
        )
        store.write(
            app.upbox.drawer.model.DrawerOrgConfig(
                tags = tags,
                tabs = tabs,
                pauseWorkAppsButton = true,
            ),
        )
        assertTrue(DrawerOrgStore.KEY_TAGS in source.strings)
        assertTrue(DrawerOrgStore.KEY_TABS in source.strings)
        assertTrue(DrawerOrgStore.KEY_MIXED_LIST in source.booleans)
        assertTrue(DrawerOrgStore.KEY_PAUSE_WORK_APPS_BUTTON in source.booleans)

        val dir = Files.createTempDirectory("upbox-drawer-prefs").toFile()
        try {
            val xml = File(dir, "com.android.launcher3.prefs.xml")
            writePrefsXml(xml, source)

            val restored = readPrefsXml(xml)
            val restoredConfig = DrawerOrgStore(restored).read()
            assertEquals(tags, restoredConfig.tags)
            assertEquals(tabs, restoredConfig.tabs)
            assertTrue(restoredConfig.pauseWorkAppsButton)
            assertEquals(setOf("bank", "finance"), restoredConfig.tags.tagsFor(personal))
            assertEquals(setOf("work-bank"), restoredConfig.tags.tagsFor(work))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun backupRestoreRemapsWorkProfileKeysInTagsAndManualTabs() {
        val mapping = ProfileMapping(
            oldMainProfileId = 0,
            newMainProfileId = 0,
            oldToNew = mapOf(0L to 0L, 10L to 20L),
            droppedProfiles = setOf(9L),
        )
        val personal = "com.example.bank/.Main#0"
        val oldWork = "com.example.bank/.Main#10"
        val dropped = "com.example.old/.Main#9"
        val catalog = DrawerTagCatalog()
            .addTagToApp(personal, "bank")
            .addTagToApp(oldWork, "work-bank")
            .addTagToApp(dropped, "old")
            .remapAppKeys { KeyProfileRemap.remapComponentKey(it, mapping) }

        assertEquals(setOf("bank"), catalog.tagsFor(personal))
        assertEquals(setOf("work-bank"), catalog.tagsFor("com.example.bank/.Main#20"))
        assertTrue(catalog.tagsFor(dropped).isEmpty())

        val tabs = DrawerTabsConfig(
            customTabs = listOf(
                CustomTab("picked", "Picked", TabMatchMode.MANUAL, appKeys = listOf(oldWork, dropped)),
            ),
        ).remapAppKeys { KeyProfileRemap.remapComponentKey(it, mapping) }
        assertEquals(
            listOf("com.example.bank/.Main#20"),
            tabs.customTabs.single().appKeys,
        )
    }
}
