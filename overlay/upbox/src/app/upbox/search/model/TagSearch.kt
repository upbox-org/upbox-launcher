// upbox: match search queries against the app tags from the drawer organization feature.
package app.upbox.search.model

import app.upbox.drawer.model.DrawerTagCatalog
import app.upbox.drawer.model.DrawerTagCatalog.Companion.normalizeTag

object TagSearch {
    /**
     * Tags matching [query]. Exact matches come first, then prefix and substring matches.
     * Multi-word queries also match when every query word is a prefix of a tag word.
     */
    fun matchingTags(catalog: DrawerTagCatalog, query: String): List<String> {
        val normalized = normalizeTag(query) ?: return emptyList()
        val queryTokens = normalized.split(' ').filter { it.isNotBlank() }
        if (queryTokens.isEmpty()) return emptyList()
        return catalog.tags
            .filter { tag ->
                tag == normalized ||
                    tag.startsWith(normalized) ||
                    tag.contains(normalized) ||
                    queryTokens.all { token -> tag.split(' ').any { it.startsWith(token) } }
            }
            .sortedWith(
                compareBy(
                    { if (it == normalized) 0 else if (it.startsWith(normalized)) 1 else 2 },
                    { it },
                ),
            )
    }

    /** Full ComponentKey strings of the apps assigned to any tag matching [query]. */
    fun matchingAppKeys(catalog: DrawerTagCatalog, query: String): Set<String> {
        val tags = matchingTags(catalog, query).toSet()
        if (tags.isEmpty()) return emptySet()
        return catalog.assignments
            .filterValues { values -> values.any { it in tags } }
            .keys
            .toSortedSet()
    }
}
