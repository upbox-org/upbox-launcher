// upbox: JVM tests for search switches, defaults and backup exclusion of credentials.
package app.upbox.search

import app.upbox.backup.model.BackupArchive
import app.upbox.search.model.SearchSettings
import app.upbox.search.model.SearchSettingsKeyValue
import app.upbox.search.model.SearchSettingsStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SearchSettingsTest {
    private class FakePrefs : SearchSettingsKeyValue {
        val values = mutableMapOf<String, Boolean>()
        override fun getBoolean(key: String, defaultValue: Boolean): Boolean = values[key] ?: defaultValue
        override fun putBoolean(key: String, value: Boolean) {
            values[key] = value
        }
    }

    @Test
    fun defaultsKeepEveryNewResultTypeOffLikeStockSearch() {
        val store = SearchSettingsStore(FakePrefs())
        val defaults = store.read()
        assertFalse(defaults.appTagsEnabled)
        assertFalse(defaults.conversionsEnabled)
        assertFalse(defaults.nextcloudEnabled)
        assertFalse(defaults.calendarEnabled)
        assertEquals(SearchSettings(), defaults)
    }

    @Test
    fun switchesRoundTripUnderUpboxKeys() {
        val prefs = FakePrefs()
        val store = SearchSettingsStore(prefs)
        store.setAppTagsEnabled(true)
        store.setConversionsEnabled(true)
        store.setNextcloudEnabled(true)
        store.setCalendarEnabled(true)
        val read = store.read()
        assertTrue(read.appTagsEnabled)
        assertTrue(read.conversionsEnabled)
        assertTrue(read.nextcloudEnabled)
        assertTrue(read.calendarEnabled)
        assertTrue(prefs.values.keys.all { it.startsWith("upbox_") })
    }

    @Test
    fun nextcloudCredentialsDirectoryIsNotPartOfBackupArchive() {
        assertNull(BackupArchive.extraRelativePath("files/upbox_search/nextcloud_credentials"))
        assertNull(BackupArchive.extraRelativePath("files/upbox_search/ecb_rates.json"))
        assertEquals(
            "customFonts/test.ttf",
            BackupArchive.extraRelativePath("files/customFonts/test.ttf"),
        )
    }
}
