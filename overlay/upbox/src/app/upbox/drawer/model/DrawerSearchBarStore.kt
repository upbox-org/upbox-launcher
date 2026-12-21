// upbox: preference policy for the app drawer search bar position. Plain Kotlin so the JVM
// tests can exercise the migration from the old upbox_drawer file without Android.
package app.upbox.drawer.model

/**
 * The small key/value surface the drawer preference needs.
 *
 * [legacyFileExists] and [deleteLegacyFile] describe the old `upbox_drawer` file. The migration
 * copies its value into the launcher's backed-up preferences once and then removes the file.
 */
interface DrawerSearchBarPrefs {
    fun contains(key: String): Boolean
    fun getBoolean(key: String, defaultValue: Boolean): Boolean
    fun putBoolean(key: String, value: Boolean)
    fun getString(key: String, defaultValue: String?): String?
    fun putString(key: String, value: String)
    fun legacyFileExists(): Boolean
    fun legacyContains(key: String): Boolean
    fun legacyGetBoolean(key: String, defaultValue: Boolean): Boolean
    fun deleteLegacyFile()
}

/**
 * Reads and writes the search bar position under `upbox_drawer_search_bar_at_bottom` in the
 * launcher's main shared preferences, so Lawnchair's backup contains it.
 *
 * Before the key lived in its own `upbox_drawer` file as `search_bar_at_bottom`. The first access
 * copies that value and deletes the old file; later accesses find no legacy file and do nothing.
 */
class DrawerSearchBarStore(private val prefs: DrawerSearchBarPrefs) {
    private var legacyMigrationChecked = false

    fun read(): Boolean {
        migrateLegacy()
        return prefs.getBoolean(KEY, false)
    }

    fun write(atBottom: Boolean) {
        migrateLegacy()
        prefs.putBoolean(KEY, atBottom)
    }

    /** Reads the backed-up key without probing the legacy file; safe for the UI thread. */
    fun readCurrent(): Boolean = prefs.getBoolean(KEY, false)

    fun writeCurrent(atBottom: Boolean) {
        prefs.putBoolean(KEY, atBottom)
    }

    fun readBackground(): DrawerSearchBarBackground {
        migrateLegacy()
        return prefs.getString(BACKGROUND_KEY, null)
            ?.let { DrawerSearchBarBackground.fromStorageKey(it) }
            ?: DrawerSearchBarBackground.TRANSPARENT
    }

    fun writeBackground(background: DrawerSearchBarBackground) {
        migrateLegacy()
        prefs.putString(BACKGROUND_KEY, background.storageKey)
    }

    /** Background mode without probing the legacy file; safe for the UI thread. */
    fun readBackgroundCurrent(): DrawerSearchBarBackground =
        DrawerSearchBarBackground.fromStorageKey(prefs.getString(BACKGROUND_KEY, null))

    fun writeBackgroundCurrent(background: DrawerSearchBarBackground) {
        prefs.putString(BACKGROUND_KEY, background.storageKey)
    }

    /** Copies the old value once, then removes the legacy preferences file. */
    fun migrateLegacy(): Boolean {
        if (legacyMigrationChecked) {
            return false
        }
        legacyMigrationChecked = true
        if (!prefs.legacyFileExists()) {
            return false
        }
        var migratedValue = false
        if (prefs.legacyContains(LEGACY_KEY) && !prefs.contains(KEY)) {
            prefs.putBoolean(KEY, prefs.legacyGetBoolean(LEGACY_KEY, false))
            migratedValue = true
        }
        prefs.deleteLegacyFile()
        return migratedValue
    }

    companion object {
        const val KEY = "upbox_drawer_search_bar_at_bottom"
        const val BACKGROUND_KEY = "upbox_drawer_search_bar_background"
        const val LEGACY_KEY = "search_bar_at_bottom"
    }
}
