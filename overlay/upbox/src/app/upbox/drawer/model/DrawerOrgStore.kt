// upbox: drawer organization settings stored in the backed-up main launcher preferences.
// Android-free so the JVM tests can round-trip tags/tabs through a synthetic prefs XML.
package app.upbox.drawer.model

/** The key/value surface of the launcher's backed-up SharedPreferences. */
interface DrawerOrgKeyValue {
    fun contains(key: String): Boolean
    fun getString(key: String): String?
    fun getBoolean(key: String, defaultValue: Boolean): Boolean
    fun putString(key: String, value: String)
    fun putBoolean(key: String, value: Boolean)
    fun remove(key: String)
}

data class DrawerOrgConfig(
    val tags: DrawerTagCatalog = DrawerTagCatalog(),
    val tabs: DrawerTabsConfig = DrawerTabsConfig(),
    val pauseWorkAppsButton: Boolean = false,
) {
    fun renameTag(oldName: String, newName: String): DrawerOrgConfig = copy(
        tags = tags.renameTag(oldName, newName),
        tabs = tabs.renameTagReference(oldName, newName),
    )

    fun deleteTag(tagName: String): DrawerOrgConfig = copy(
        tags = tags.deleteTag(tagName),
        tabs = tabs.removeTagReference(tagName),
    )

    fun mergeTag(source: String, target: String): DrawerOrgConfig = copy(
        tags = tags.mergeTag(source, target),
        tabs = tabs.mergeTagReference(source, target),
    )

    fun setAppTags(appKey: String, appTags: Collection<String>): DrawerOrgConfig =
        copy(tags = tags.setAppTags(appKey, appTags))

    fun addTagToApp(appKey: String, tag: String): DrawerOrgConfig =
        copy(tags = tags.addTagToApp(appKey, tag))

    fun removeTagFromApp(appKey: String, tag: String): DrawerOrgConfig =
        copy(tags = tags.removeTagFromApp(appKey, tag))
}

/**
 * Reads and writes app tags, custom tabs and the mixed-list switch under `upbox_` keys.
 * Missing keys mean stock behaviour.
 */
class DrawerOrgStore(private val prefs: DrawerOrgKeyValue) {
    fun read(): DrawerOrgConfig = DrawerOrgConfig(
        tags = DrawerTagCatalog.fromJson(prefs.getString(KEY_TAGS)),
        tabs = DrawerTabsConfig.fromJson(
            prefs.getString(KEY_TABS),
            prefs.getBoolean(KEY_MIXED_LIST, false),
        ),
        pauseWorkAppsButton = prefs.getBoolean(KEY_PAUSE_WORK_APPS_BUTTON, false),
    )

    fun readTags(): DrawerTagCatalog =
        DrawerTagCatalog.fromJson(prefs.getString(KEY_TAGS))

    fun readTabs(): DrawerTabsConfig = DrawerTabsConfig.fromJson(
        prefs.getString(KEY_TABS),
        prefs.getBoolean(KEY_MIXED_LIST, false),
    )

    fun writeTags(catalog: DrawerTagCatalog) {
        if (catalog.tags.isEmpty() && catalog.assignments.isEmpty()) {
            prefs.remove(KEY_TAGS)
        } else {
            prefs.putString(KEY_TAGS, catalog.toJson())
        }
    }

    fun writeTabs(config: DrawerTabsConfig) {
        if (config.customTabs.isEmpty()) {
            prefs.remove(KEY_TABS)
        } else {
            prefs.putString(KEY_TABS, config.toJson())
        }
        prefs.putBoolean(KEY_MIXED_LIST, config.mixedList)
    }

    fun write(config: DrawerOrgConfig) {
        writeTags(config.tags)
        writeTabs(config.tabs)
        prefs.putBoolean(KEY_PAUSE_WORK_APPS_BUTTON, config.pauseWorkAppsButton)
    }

    companion object {
        const val KEY_TAGS = "upbox_drawer_tags"
        const val KEY_TABS = "upbox_drawer_tabs"
        const val KEY_MIXED_LIST = "upbox_drawer_mixed_list"
        const val KEY_PAUSE_WORK_APPS_BUTTON = "upbox_drawer_pause_work_apps_button"
    }
}
