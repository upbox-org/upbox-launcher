package app.upbox.recents.model

/** Selectable Recents layout styles. */
enum class RecentsViewMode(val storageKey: String) {
    STANDARD("standard"),
    CAROUSEL("carousel"),
    CARD_FAN("card_fan"),
    COMPACT_STACK("compact_stack"),
    VERTICAL_STACK("vertical_stack"),
    MINI_GRID("mini_grid");

    /** Styles that transform the stock horizontal Recents cards. */
    val isHorizontalStyle: Boolean
        get() = this == STANDARD || this == CAROUSEL || this == CARD_FAN || this == COMPACT_STACK

    /** Every selectable style except Standard is still experimental. */
    val isExperimental: Boolean
        get() = this != STANDARD

    companion object {
        @JvmStatic
        fun fromStorageKey(value: String?): RecentsViewMode =
            entries.firstOrNull { it.storageKey == value } ?: STANDARD
    }
}

/** What the open apps are sorted by. */
enum class RecentsSortKey { RECENCY, NAME, LOCK }

/** Deterministic open-app sort orders: both directions of every [RecentsSortKey]. */
enum class RecentsSortOrder(
    val storageKey: String,
    val key: RecentsSortKey,
    val isReversed: Boolean = false,
) {
    /** Newest first. */
    RECENT("recent", RecentsSortKey.RECENCY),
    OLDEST_FIRST("oldest_first", RecentsSortKey.RECENCY, isReversed = true),
    ALPHA_ASC("alpha_asc", RecentsSortKey.NAME),
    ALPHA_DESC("alpha_desc", RecentsSortKey.NAME, isReversed = true),
    LOCKED_FIRST("locked_first", RecentsSortKey.LOCK),
    LOCKED_LAST("locked_last", RecentsSortKey.LOCK, isReversed = true);

    /** The same order in the other direction. */
    val reversed: RecentsSortOrder
        get() = entries.first { it.key == key && it.isReversed != isReversed }

    companion object {
        /** One row per key: [current] in its direction, the others in their first one. */
        @JvmStatic
        fun menuRows(current: RecentsSortOrder): List<RecentsSortOrder> =
            RecentsSortKey.entries.map { key ->
                if (key == current.key) current else entries.first { it.key == key && !it.isReversed }
            }

        @JvmStatic
        fun fromStorageKey(value: String?): RecentsSortOrder =
            entries.firstOrNull { it.storageKey == value } ?: RECENT
    }
}

/** Persisted Recents layout, grid and search/sort options (no Android dependencies). */
data class RecentsViewConfig(
    val viewMode: RecentsViewMode = RecentsViewMode.STANDARD,
    val miniGridColumns: Int = RecentsGridLayoutPolicy.DEFAULT_COLUMNS,
    val miniGridRows: Int = RecentsGridLayoutPolicy.DEFAULT_ROWS,
    val miniGridCardScalePct: Int = RecentsGridLayoutPolicy.DEFAULT_CARD_SCALE_PCT,
    val showSearchAndSort: Boolean = false,
    val defaultSortOrder: RecentsSortOrder = RecentsSortOrder.RECENT,
)
