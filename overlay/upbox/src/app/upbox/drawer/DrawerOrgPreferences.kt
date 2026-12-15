// upbox: Android SharedPreferences adapter for the drawer organization store.
package app.upbox.drawer

import android.content.Context
import app.upbox.drawer.model.DrawerOrgConfig
import app.upbox.drawer.model.DrawerOrgKeyValue
import app.upbox.drawer.model.DrawerOrgStore
import app.upbox.drawer.model.DrawerTagCatalog
import app.upbox.drawer.model.DrawerTabsConfig
import com.android.launcher3.LauncherFiles

private class SharedPreferencesDrawerOrgKeyValue(context: Context) : DrawerOrgKeyValue {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(
        LauncherFiles.SHARED_PREFERENCES_KEY,
        Context.MODE_PRIVATE,
    )

    override fun contains(key: String): Boolean = prefs.contains(key)

    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
        prefs.getBoolean(key, defaultValue)

    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).commit()
    }

    override fun putBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).commit()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).commit()
    }
}

/** Writes reach the main backed-up prefs and notify the open launcher without a restart. */
object UpboxDrawerOrgPrefs {
    @JvmStatic
    fun store(context: Context): DrawerOrgStore =
        DrawerOrgStore(SharedPreferencesDrawerOrgKeyValue(context))

    @JvmStatic
    fun readConfig(context: Context): DrawerOrgConfig = store(context).read()

    @JvmStatic
    fun readTags(context: Context): DrawerTagCatalog = store(context).readTags()

    @JvmStatic
    fun readTabs(context: Context): DrawerTabsConfig = store(context).readTabs()

    fun writeTags(context: Context, catalog: DrawerTagCatalog) {
        store(context).writeTags(catalog)
        notifyChanged(context)
    }

    fun writeTabs(context: Context, config: DrawerTabsConfig) {
        store(context).writeTabs(config)
        notifyChanged(context)
    }

    fun writeConfig(context: Context, config: DrawerOrgConfig) {
        store(context).write(config)
        notifyChanged(context)
    }

    @JvmStatic
    fun notifyChanged(context: Context) {
        com.android.launcher3.allapps.UpboxDrawerOrgHooks.onPreferencesChanged(context)
    }
}
