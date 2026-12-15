// upbox: overlay search result type that carries a ready-made search target.
// Implemented in the same package as the upstream sealed SearchResult interface.
package app.lawnchair.search.algorithms.engine

import app.lawnchair.search.adapter.SearchTargetCompat

enum class UpboxSection { NEXTCLOUD, CALENDAR }

data class UpboxSearchResult(
    val section: UpboxSection,
    val target: SearchTargetCompat,
) : SearchResult
