// upbox: Android adapter for the app drawer search bar preference. The value lives in the
// launcher's main backed-up preferences; the old upbox_drawer file is migrated and deleted.
package app.upbox.drawer

import android.content.Context
import app.upbox.drawer.model.DrawerSearchBarPrefs
import app.upbox.drawer.model.DrawerSearchBarStore
import com.android.launcher3.LauncherFiles
import java.io.File

private const val LEGACY_PREFERENCES_NAME = "upbox_drawer"

private class SharedPreferencesDrawerSearchBarPrefs(context: Context) : DrawerSearchBarPrefs {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(
        LauncherFiles.SHARED_PREFERENCES_KEY,
        Context.MODE_PRIVATE,
    )
    private val legacyFile = File(
        appContext.applicationInfo.dataDir,
        "shared_prefs/$LEGACY_PREFERENCES_NAME.xml",
    )

    override fun contains(key: String): Boolean = prefs.contains(key)

    override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
        prefs.getBoolean(key, defaultValue)

    override fun putBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).commit()
    }

    override fun legacyFileExists(): Boolean = legacyFile.exists()

    override fun legacyContains(key: String): Boolean = legacyPrefs().contains(key)

    override fun legacyGetBoolean(key: String, defaultValue: Boolean): Boolean =
        legacyPrefs().getBoolean(key, defaultValue)

    override fun deleteLegacyFile() {
        appContext.deleteSharedPreferences(LEGACY_PREFERENCES_NAME)
    }

    private fun legacyPrefs() =
        appContext.getSharedPreferences(LEGACY_PREFERENCES_NAME, Context.MODE_PRIVATE)
}

object DrawerSearchBarPreferences {
    /** The value from the launcher's backed-up preferences, migrated from upbox_drawer once. */
    @JvmStatic
    fun drawerSearchBarAtBottom(context: Context): Boolean = store(context).read()

    @JvmStatic
    fun setSearchBarAtBottom(context: Context, atBottom: Boolean) {
        store(context).write(atBottom)
    }

    private fun store(context: Context) =
        DrawerSearchBarStore(SharedPreferencesDrawerSearchBarPrefs(context))
}
