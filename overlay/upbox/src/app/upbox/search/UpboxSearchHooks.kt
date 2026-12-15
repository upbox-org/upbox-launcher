// upbox: bridge called by the minimal upstream search hooks.
package app.upbox.search

import android.content.Context
import app.lawnchair.search.adapter.SPACE
import app.lawnchair.search.adapter.SearchTargetCompat
import app.lawnchair.search.adapter.SearchTargetFactory
import app.lawnchair.search.algorithms.engine.SearchResult
import app.lawnchair.search.algorithms.engine.UpboxSearchResult
import app.lawnchair.search.algorithms.engine.UpboxSection
import app.upbox.drawer.UpboxDrawerOrgPrefs
import app.upbox.search.model.TagSearch
import com.android.launcher3.R
import com.android.launcher3.model.AllAppsList
import com.android.launcher3.model.data.AppInfo

object UpboxSearchHooks {
    private const val MAX_TAG_RESULTS = 5

    @JvmStatic
    fun withTagResults(
        context: Context,
        query: String,
        apps: AllAppsList,
        base: List<SearchResult.App>,
    ): List<SearchResult.App> {
        if (query.isBlank() || !UpboxSearchPrefs.appTagsEnabled(context)) return base
        val catalog = UpboxDrawerOrgPrefs.readTags(context)
        val keys = TagSearch.matchingAppKeys(catalog, query)
        if (keys.isEmpty()) return base
        val existing = base.mapTo(HashSet()) { it.data.toComponentKey().toString() }
        val appsByKey = LinkedHashMap<String, AppInfo>()
        apps.data.forEach { app -> appsByKey.getOrPut(app.toComponentKey().toString()) { app } }
        val extras = keys.asSequence()
            .filter { it !in existing }
            .filter { !app.upbox.privacy.UpboxPrivacyHooks.isHiddenInPrivacy(context, it) }
            .mapNotNull { appsByKey[it] }
            .take(MAX_TAG_RESULTS)
            .map { SearchResult.App(data = it) }
            .toList()
        return if (extras.isEmpty()) base else base + extras
    }

    @JvmStatic
    fun targets(
        context: Context,
        factory: SearchTargetFactory,
        results: List<SearchResult>,
    ): List<SearchTargetCompat> {
        val upboxResults = results.filterIsInstance<UpboxSearchResult>()
        if (upboxResults.isEmpty()) return emptyList()
        val targets = mutableListOf<SearchTargetCompat>()
        UpboxSection.entries.forEach { section ->
            val items = upboxResults.filter { it.section == section }
            if (items.isEmpty()) return@forEach
            val header = when (section) {
                UpboxSection.NEXTCLOUD -> R.string.upbox_search_nextcloud_header
                UpboxSection.CALENDAR -> R.string.upbox_search_calendar_header
            }
            targets.add(factory.createHeaderTarget(context.getString(header)))
            items.forEach { targets.add(it.target) }
            targets.add(factory.createHeaderTarget(SPACE))
        }
        return targets
    }
}
