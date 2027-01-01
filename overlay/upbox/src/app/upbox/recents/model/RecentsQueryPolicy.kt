package app.upbox.recents.model

import java.text.Collator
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
        items.sortedWith(comparator(order))

    @JvmStatic
    fun comparator(order: RecentsSortOrder): Comparator<RecentsQueryItem> = when (order) {
        RecentsSortOrder.RECENT -> newestFirst
        RecentsSortOrder.OLDEST_FIRST -> newestFirst.reversed()
        RecentsSortOrder.ALPHA_ASC -> byLabel().then(sameLabel)
        RecentsSortOrder.ALPHA_DESC -> byLabel().reversed().then(sameLabel)
        RecentsSortOrder.LOCKED_FIRST ->
            compareByDescending<RecentsQueryItem> { it.isLocked }.then(newestFirst)
        RecentsSortOrder.LOCKED_LAST ->
            compareBy<RecentsQueryItem> { it.isLocked }.then(newestFirst)
    }

    private val newestFirst =
        compareBy<RecentsQueryItem> { it.recencyRank }.thenBy { it.taskId }

    /** Apps with the same name stay newest first in both directions. */
    private val sameLabel = compareBy<RecentsQueryItem> { it.recencyRank }
        .thenBy { it.packageName.lowercase(Locale.ROOT) }
        .thenBy { it.taskId }

    private fun byLabel(): Comparator<RecentsQueryItem> = compareBy(labelOrder()) { it.label }

    /** As in the app drawer an umlaut goes with its base letter. Case makes no difference. */
    private fun labelOrder(): Collator =
        Collator.getInstance().apply { strength = Collator.SECONDARY }

    @JvmStatic
    fun query(
        items: List<RecentsQueryItem>,
        query: String,
        order: RecentsSortOrder,
    ): List<RecentsQueryItem> = sort(filter(items, query), order)
}
