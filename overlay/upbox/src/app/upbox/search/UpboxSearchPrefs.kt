// upbox: Android SharedPreferences adapter for the search provider switches.
package app.upbox.search

import android.content.Context
import app.upbox.search.model.SearchSettings
import app.upbox.search.model.SearchSettingsKeyValue
import app.upbox.search.model.SearchSettingsStore
import com.android.launcher3.LauncherFiles

private class SharedPreferencesSearchSettings(context: Context) : SearchSettingsKeyValue {
    private val prefs = context.applicationContext.getSharedPreferences(
        LauncherFiles.SHARED_PREFERENCES_KEY,
        Context.MODE_PRIVATE,
    )

    override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
        prefs.getBoolean(key, defaultValue)

    override fun putBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }
}

object UpboxSearchPrefs {
    private fun store(context: Context) =
        SearchSettingsStore(SharedPreferencesSearchSettings(context))

    @JvmStatic
    fun settings(context: Context): SearchSettings = store(context).read()

    @JvmStatic
    fun appTagsEnabled(context: Context): Boolean = settings(context).appTagsEnabled

    @JvmStatic
    fun nextcloudEnabled(context: Context): Boolean = settings(context).nextcloudEnabled

    @JvmStatic
    fun conversionsEnabled(context: Context): Boolean = settings(context).conversionsEnabled

    @JvmStatic
    fun calendarEnabled(context: Context): Boolean = settings(context).calendarEnabled

    fun setAppTagsEnabled(context: Context, enabled: Boolean) =
        store(context).setAppTagsEnabled(enabled)

    fun setNextcloudEnabled(context: Context, enabled: Boolean) =
        store(context).setNextcloudEnabled(enabled)

    fun setConversionsEnabled(context: Context, enabled: Boolean) =
        store(context).setConversionsEnabled(enabled)

    fun setCalendarEnabled(context: Context, enabled: Boolean) =
        store(context).setCalendarEnabled(enabled)
}
