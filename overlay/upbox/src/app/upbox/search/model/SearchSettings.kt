// upbox: search provider switches stored in the backed-up main launcher preferences.
// Android-free so the JVM tests can check the defaults and round trip.
package app.upbox.search.model

interface SearchSettingsKeyValue {
    fun getBoolean(key: String, defaultValue: Boolean): Boolean
    fun putBoolean(key: String, value: Boolean)
}

data class SearchSettings(
    val appTagsEnabled: Boolean = false,
    val nextcloudEnabled: Boolean = false,
    val conversionsEnabled: Boolean = false,
    val calendarEnabled: Boolean = false,
)

/**
 * Reads and writes the search result type switches under `upbox_search_*` keys.
 * Missing keys keep stock search behaviour: all new result types are off.
 */
class SearchSettingsStore(private val prefs: SearchSettingsKeyValue) {
    fun read(): SearchSettings = SearchSettings(
        appTagsEnabled = prefs.getBoolean(KEY_APP_TAGS, false),
        nextcloudEnabled = prefs.getBoolean(KEY_NEXTCLOUD, false),
        conversionsEnabled = prefs.getBoolean(KEY_CONVERSIONS, false),
        calendarEnabled = prefs.getBoolean(KEY_CALENDAR, false),
    )

    fun setAppTagsEnabled(enabled: Boolean) = prefs.putBoolean(KEY_APP_TAGS, enabled)
    fun setNextcloudEnabled(enabled: Boolean) = prefs.putBoolean(KEY_NEXTCLOUD, enabled)
    fun setConversionsEnabled(enabled: Boolean) = prefs.putBoolean(KEY_CONVERSIONS, enabled)
    fun setCalendarEnabled(enabled: Boolean) = prefs.putBoolean(KEY_CALENDAR, enabled)

    companion object {
        const val KEY_APP_TAGS = "upbox_search_app_tags"
        const val KEY_NEXTCLOUD = "upbox_search_nextcloud"
        const val KEY_CONVERSIONS = "upbox_search_conversions"
        const val KEY_CALENDAR = "upbox_search_calendar"
    }
}
