// upbox: JVM tests for the search bar preference migration from upbox_drawer.
package app.upbox.drawer

import app.upbox.drawer.model.DrawerSearchBarPrefs
import app.upbox.drawer.model.DrawerSearchBarStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DrawerSearchBarStoreTest {

    private class FakePrefs : DrawerSearchBarPrefs {
        val main = mutableMapOf<String, Boolean>()
        val strings = mutableMapOf<String, String>()
        var legacy: MutableMap<String, Boolean>? = null

        override fun contains(key: String): Boolean = main.containsKey(key)
        override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
            main[key] ?: defaultValue

        override fun putBoolean(key: String, value: Boolean) {
            main[key] = value
        }

        override fun getString(key: String, defaultValue: String?): String? =
            strings[key] ?: defaultValue

        override fun putString(key: String, value: String) {
            strings[key] = value
        }

        override fun legacyFileExists(): Boolean = legacy != null
        override fun legacyContains(key: String): Boolean = legacy?.containsKey(key) == true
        override fun legacyGetBoolean(key: String, defaultValue: Boolean): Boolean =
            legacy?.get(key) ?: defaultValue

        override fun deleteLegacyFile() {
            legacy = null
        }
    }

    private val key = DrawerSearchBarStore.KEY
    private val legacyKey = DrawerSearchBarStore.LEGACY_KEY

    @Test
    fun defaultsToTopWithoutAnyPreferences() {
        val prefs = FakePrefs()

        assertFalse(DrawerSearchBarStore(prefs).read())
        assertTrue(prefs.main.isEmpty())
    }

    @Test
    fun migratesAnExistingBottomValueIntoTheBackedUpPreferences() {
        val prefs = FakePrefs().apply { legacy = mutableMapOf(legacyKey to true) }

        assertTrue(DrawerSearchBarStore(prefs).read())
        assertEquals(true, prefs.main[key])
        assertEquals(null, prefs.legacy)
    }

    @Test
    fun migratesAnExistingTopValueToo() {
        val prefs = FakePrefs().apply { legacy = mutableMapOf(legacyKey to false) }

        assertFalse(DrawerSearchBarStore(prefs).read())
        assertEquals(false, prefs.main[key])
        assertEquals(null, prefs.legacy)
    }

    @Test
    fun keepsTheNewValueWhenBothFilesExist() {
        val prefs = FakePrefs().apply {
            main[key] = true
            legacy = mutableMapOf(legacyKey to false)
        }

        assertTrue(DrawerSearchBarStore(prefs).read())
        assertEquals(true, prefs.main[key])
        assertEquals(null, prefs.legacy)
    }

    @Test
    fun deletesALegacyFileWithoutTheKey() {
        val prefs = FakePrefs().apply { legacy = mutableMapOf() }

        assertFalse(DrawerSearchBarStore(prefs).read())
        assertFalse(prefs.main.containsKey(key))
        assertEquals(null, prefs.legacy)
    }

    @Test
    fun migrationRunsOnlyOnce() {
        val prefs = FakePrefs().apply { legacy = mutableMapOf(legacyKey to true) }
        val store = DrawerSearchBarStore(prefs)

        assertTrue(store.read())
        prefs.main[key] = false
        // The legacy file is gone, so the changed backed-up value wins and is not re-migrated.
        assertFalse(store.read())
        assertEquals(false, prefs.main[key])
    }

    @Test
    fun writesGoOnlyToTheBackedUpPreferences() {
        val prefs = FakePrefs()
        val store = DrawerSearchBarStore(prefs)

        store.write(true)

        assertEquals(true, prefs.main[key])
        assertEquals(null, prefs.legacy)
        assertTrue(store.read())
    }

    @Test
    fun mainThreadReadsAndWritesSkipTheLegacyProbe() {
        var legacyChecks = 0
        val prefs = object : DrawerSearchBarPrefs {
            private var value = false

            override fun contains(key: String): Boolean = false
            override fun getBoolean(key: String, defaultValue: Boolean): Boolean = value

            override fun putBoolean(key: String, value: Boolean) {
                this.value = value
            }

            override fun getString(key: String, defaultValue: String?): String? = defaultValue
            override fun putString(key: String, value: String) = Unit

            override fun legacyFileExists(): Boolean {
                legacyChecks++
                return true
            }

            override fun legacyContains(key: String): Boolean = true
            override fun legacyGetBoolean(key: String, defaultValue: Boolean): Boolean = true
            override fun deleteLegacyFile() = Unit
        }
        val store = DrawerSearchBarStore(prefs)

        assertFalse(store.readCurrent())
        store.writeCurrent(true)
        assertTrue(store.readCurrent())
        assertEquals(0, legacyChecks)
    }

    @Test
    fun repeatedReadsCheckTheLegacyFileOnlyOnce() {
        var legacyChecks = 0
        val prefs = object : DrawerSearchBarPrefs {
            private var value = false

            override fun contains(key: String): Boolean = false
            override fun getBoolean(key: String, defaultValue: Boolean): Boolean = value

            override fun putBoolean(key: String, value: Boolean) {
                this.value = value
            }

            override fun getString(key: String, defaultValue: String?): String? = defaultValue
            override fun putString(key: String, value: String) = Unit

            override fun legacyFileExists(): Boolean {
                legacyChecks++
                return false
            }

            override fun legacyContains(key: String): Boolean = false
            override fun legacyGetBoolean(key: String, defaultValue: Boolean): Boolean = defaultValue
            override fun deleteLegacyFile() = Unit
        }
        val store = DrawerSearchBarStore(prefs)

        repeat(5) { assertFalse(store.read()) }

        assertEquals(1, legacyChecks)
    }
}
