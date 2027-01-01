package app.upbox.recents.model

/** Places the stock Recents cards in a sort order without touching the other tiles of the row. */
object RecentsCardOrderPolicy {
    /** Rank of a card that is missing from the last task list, such as a just started app. */
    const val NEWEST_RANK = -1

    /**
     * Returns the current positions of [cards] in their wanted order.
     *
     * Entries that are null (Clear all, desktops, tiles of other displays) keep their position.
     * With [keepNewestFirst] the most recent card also stays in front, which the tablet grid
     * needs for its large tile.
     */
    @JvmStatic
    fun arrange(
        cards: List<RecentsQueryItem?>,
        order: RecentsSortOrder,
        keepNewestFirst: Boolean = false,
    ): List<Int> {
        val byOrder = RecentsQueryPolicy.comparator(order)
        val sorted = cards.withIndex()
            .mapNotNull { (position, card) -> card?.let { position to it } }
            .sortedWith { a, b -> byOrder.compare(a.second, b.second) }
        val newest = if (keepNewestFirst) sorted.minByOrNull { it.second.recencyRank } else null
        val next = (listOfNotNull(newest) + sorted.filter { it !== newest }).iterator()
        return cards.mapIndexed { position, card -> if (card == null) position else next.next().first }
    }

    /**
     * Current position of the card Recents opens at without a running app, or null without any
     * card: the newest app when sorted by recency, else the first card. [arranged] is the result
     * of [arrange] for the other parameters.
     */
    @JvmStatic
    fun start(
        arranged: List<Int>,
        cards: List<RecentsQueryItem?>,
        order: RecentsSortOrder,
        keepNewestFirst: Boolean = false,
    ): Int? {
        val shown = arranged.filter { cards[it] != null }
        val newestIsLast = order == RecentsSortOrder.OLDEST_FIRST && !keepNewestFirst
        return if (newestIsLast) shown.lastOrNull() else shown.firstOrNull()
    }

    /** Position of the first card that has to move, or the size when all are in place. */
    @JvmStatic
    fun firstMoved(arranged: List<Int>): Int =
        arranged.indices.firstOrNull { arranged[it] != it } ?: arranged.size
}
