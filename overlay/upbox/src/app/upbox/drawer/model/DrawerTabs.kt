// upbox: custom drawer tab model and pure filtering rules.
// Android-free so the JVM tests can check tag/manual filtering, mixed list and work badges.
package app.upbox.drawer.model

import org.json.JSONArray
import org.json.JSONObject

enum class TabMatchMode(val key: String) {
    TAGS_ANY("tags_any"),
    TAGS_ALL("tags_all"),
    MANUAL("manual"),
    ;

    companion object {
        fun fromKey(key: String?): TabMatchMode =
            entries.firstOrNull { it.key == key } ?: TAGS_ANY
    }
}

data class CustomTab(
    val id: String,
    val title: String,
    val mode: TabMatchMode = TabMatchMode.TAGS_ANY,
    val tags: List<String> = emptyList(),
    val appKeys: List<String> = emptyList(),
    val enabled: Boolean = true,
) {
    fun normalized(): CustomTab {
        val cleanTags = tags.mapNotNull(DrawerTagCatalog::normalizeTag).distinct()
        val cleanKeys = appKeys.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        return copy(
            title = title.trim(),
            tags = cleanTags,
            appKeys = cleanKeys,
        )
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("mode", mode.key)
        put("tags", JSONArray(tags))
        put("apps", JSONArray(appKeys))
        put("enabled", enabled)
    }

    companion object {
        fun fromJson(obj: JSONObject): CustomTab? {
            val id = obj.optString("id").trim()
            val title = obj.optString("title").trim()
            if (id.isEmpty() || title.isEmpty()) return null
            val tags = mutableListOf<String>()
            obj.optJSONArray("tags")?.let { array ->
                for (i in 0 until array.length()) tags.add(array.optString(i))
            }
            val apps = mutableListOf<String>()
            obj.optJSONArray("apps")?.let { array ->
                for (i in 0 until array.length()) apps.add(array.optString(i))
            }
            return CustomTab(
                id = id,
                title = title,
                mode = TabMatchMode.fromKey(obj.optString("mode")),
                tags = tags,
                appKeys = apps,
                enabled = obj.optBoolean("enabled", true),
            ).normalized()
        }
    }
}

data class DrawerTabsConfig(
    val customTabs: List<CustomTab> = emptyList(),
    val mixedList: Boolean = false,
) {
    fun enabledCustomTabs(): List<CustomTab> = customTabs.filter { it.enabled }

    fun toJson(): String {
        val root = JSONObject()
        val array = JSONArray()
        customTabs.forEach { array.put(it.toJson()) }
        root.put("tabs", array)
        return root.toString()
    }

    fun remapAppKeys(transform: (String) -> String?): DrawerTabsConfig =
        copy(
            customTabs = customTabs.map { tab ->
                tab.copy(appKeys = tab.appKeys.mapNotNull(transform).distinct())
            },
        )

    fun renameTagReference(oldName: String, newName: String): DrawerTabsConfig {
        val from = DrawerTagCatalog.normalizeTag(oldName) ?: return this
        val to = DrawerTagCatalog.normalizeTag(newName) ?: return this
        if (from == to) return this
        return copy(
            customTabs = customTabs.map { tab ->
                if (from in tab.tags) {
                    tab.copy(tags = tab.tags.map { if (it == from) to else it }.distinct())
                } else {
                    tab
                }
            },
        )
    }

    fun removeTagReference(tagName: String): DrawerTabsConfig {
        val tag = DrawerTagCatalog.normalizeTag(tagName) ?: return this
        return copy(
            customTabs = customTabs.map { tab ->
                if (tag in tab.tags) tab.copy(tags = tab.tags - tag) else tab
            },
        )
    }

    fun mergeTagReference(source: String, target: String): DrawerTabsConfig {
        val from = DrawerTagCatalog.normalizeTag(source) ?: return this
        val to = DrawerTagCatalog.normalizeTag(target) ?: return this
        if (from == to) return this
        return copy(
            customTabs = customTabs.map { tab ->
                if (from in tab.tags) {
                    tab.copy(tags = tab.tags.map { if (it == from) to else it }.distinct())
                } else {
                    tab
                }
            },
        )
    }

    companion object {
        fun fromJson(raw: String?, mixedList: Boolean = false): DrawerTabsConfig {
            if (raw.isNullOrBlank()) return DrawerTabsConfig(mixedList = mixedList)
            return try {
                val root = JSONObject(raw)
                val tabs = mutableListOf<CustomTab>()
                root.optJSONArray("tabs")?.let { array ->
                    for (i in 0 until array.length()) {
                        array.optJSONObject(i)?.let { obj ->
                            CustomTab.fromJson(obj)?.let(tabs::add)
                        }
                    }
                }
                DrawerTabsConfig(tabs, mixedList)
            } catch (_: Throwable) {
                DrawerTabsConfig(mixedList = mixedList)
            }
        }
    }
}

enum class DrawerTabKind { ALL, PERSONAL, WORK, CUSTOM }

data class DrawerTab(
    val id: String,
    val title: String,
    val kind: DrawerTabKind,
    val custom: CustomTab? = null,
)

/**
 * Builds the active tab list and applies tab filters. Stock behaviour (no custom tabs, no mixed
 * list) is represented by [DrawerTabsConfig]'s defaults: no tabs without a work profile and
 * Personal/Work with one.
 */
object DrawerTabs {
    const val ID_ALL = "all"
    const val ID_PERSONAL = "personal"
    const val ID_WORK = "work"

    fun activeTabs(config: DrawerTabsConfig, hasWorkProfile: Boolean): List<DrawerTab> {
        val custom = config.enabledCustomTabs().map { tab ->
            DrawerTab(tab.id, tab.title, DrawerTabKind.CUSTOM, tab)
        }
        if (!hasWorkProfile) {
            return if (custom.isNotEmpty()) listOf(allTab()) + custom else emptyList()
        }
        if (config.mixedList) {
            // The mixed list is the All tab; custom tabs follow it in configured order.
            return listOf(allTab()) + custom
        }
        if (custom.isNotEmpty()) {
            return listOf(allTab(), personalTab(), workTab()) + custom
        }
        return listOf(personalTab(), workTab())
    }

    fun isDynamicMode(config: DrawerTabsConfig, hasWorkProfile: Boolean): Boolean =
        config.enabledCustomTabs().isNotEmpty() || (config.mixedList && hasWorkProfile)

    /**
     * Whether the pinned tab bar is shown. Zero or one effective tab hides the whole bar;
     * stock work-profile tabs without custom or mixed tabs keep their two tabs.
     */
    fun shouldShowTabBar(
        config: DrawerTabsConfig,
        hasWorkProfile: Boolean,
        hasWorkApps: Boolean,
    ): Boolean {
        if (!isDynamicMode(config, hasWorkProfile)) return hasWorkApps
        return activeTabs(config, hasWorkProfile).size > 1
    }

    fun findTab(tabs: List<DrawerTab>, id: String?): DrawerTab? =
        if (id == null) null else tabs.firstOrNull { it.id == id }

    fun allTab() = DrawerTab(ID_ALL, "All", DrawerTabKind.ALL)
    fun personalTab() = DrawerTab(ID_PERSONAL, "Personal", DrawerTabKind.PERSONAL)
    fun workTab() = DrawerTab(ID_WORK, "Work", DrawerTabKind.WORK)

    fun showsWorkUtility(tab: DrawerTab?, hasWorkProfile: Boolean): Boolean {
        if (tab == null || !hasWorkProfile) return false
        return tab.kind != DrawerTabKind.PERSONAL
    }

    fun tabIncludesWorkApps(tab: DrawerTab?, hasWorkProfile: Boolean): Boolean =
        tab != null && hasWorkProfile && tab.kind != DrawerTabKind.PERSONAL

    /** Stock Work tab hides profile badges; mixed, All and custom tabs show them. */
    fun showsWorkBadge(tab: DrawerTab?): Boolean = tab != null && tab.kind != DrawerTabKind.WORK
}

data class DrawerApp(
    val key: String,
    val isWork: Boolean = false,
    val isPrivate: Boolean = false,
)

object DrawerTabFilter {
    fun matchesCustom(tab: CustomTab, key: String, tags: Set<String>): Boolean =
        when (tab.mode) {
            TabMatchMode.MANUAL -> key in tab.appKeys
            TabMatchMode.TAGS_ANY -> tab.tags.isNotEmpty() && tab.tags.any { it in tags }
            TabMatchMode.TAGS_ALL -> tab.tags.isNotEmpty() && tab.tags.all { it in tags }
        }

    fun matches(
        tab: DrawerTab,
        app: DrawerApp,
        catalog: DrawerTagCatalog,
        hasWorkProfile: Boolean,
        workAppsVisible: Boolean = true,
    ): Boolean {
        if (app.isPrivate) return false
        if (app.isWork && (!hasWorkProfile || !workAppsVisible)) return false
        return when (tab.kind) {
            DrawerTabKind.ALL -> true
            DrawerTabKind.PERSONAL -> !app.isWork
            DrawerTabKind.WORK -> app.isWork
            DrawerTabKind.CUSTOM -> {
                val custom = tab.custom ?: return false
                matchesCustom(custom, app.key, catalog.tagsFor(app.key))
            }
        }
    }

    fun filter(
        tab: DrawerTab,
        apps: List<DrawerApp>,
        catalog: DrawerTagCatalog,
        hasWorkProfile: Boolean,
        workAppsVisible: Boolean = true,
    ): List<DrawerApp> = apps.filter { matches(tab, it, catalog, hasWorkProfile, workAppsVisible) }
}
