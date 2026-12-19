package app.upbox.recents.model

import java.util.Locale

/** Minimal task data needed for live Recents filtering and sorting. */
data class RecentsQueryItem(
    val taskId: Int,
    val label: String,
    val packageName: String,
    val isLocked: Boolean = false,
    val recencyRank: Int = 0,
)

/** Case-insensitive label/package filtering and deterministic sort orders. */
object RecentsQueryPolicy {
    @JvmStatic
    fun matches(item: RecentsQueryItem, query: String): Boolean {
        val needle = query.trim()
        if (needle.isEmpty()) return true
        return item.label.contains(needle, ignoreCase = true) ||
            item.packageName.contains(needle, ignoreCase = true)
    }

    @JvmStatic
    fun filter(items: List<RecentsQueryItem>, query: String): List<RecentsQueryItem> {
        val needle = query.trim()
        if (needle.isEmpty()) return items.toList()
        return items.filter { matches(it, needle) }
    }

    @JvmStatic
    fun sort(items: List<RecentsQueryItem>, order: RecentsSortOrder): List<RecentsQueryItem> =
        when (order) {
            RecentsSortOrder.RECENT -> items.sortedWith(
                compareBy<RecentsQueryItem> { it.recencyRank }.thenBy { it.taskId },
            )
            RecentsSortOrder.ALPHA_ASC -> items.sortedWith(
                compareBy<RecentsQueryItem, String>(String.CASE_INSENSITIVE_ORDER) { it.label }
                    .thenBy { it.recencyRank }
                    .thenBy { it.packageName.lowercase(Locale.ROOT) }
                    .thenBy { it.taskId },
            )
            RecentsSortOrder.LOCKED_FIRST -> items.sortedWith(
                compareBy<RecentsQueryItem> { if (it.isLocked) 0 else 1 }
                    .thenBy { it.recencyRank }
                    .thenBy { it.taskId },
            )
        }

    @JvmStatic
    fun query(
        items: List<RecentsQueryItem>,
        query: String,
        order: RecentsSortOrder,
    ): List<RecentsQueryItem> = sort(filter(items, query), order)
}
