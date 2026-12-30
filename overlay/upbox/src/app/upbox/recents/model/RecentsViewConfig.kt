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

    /** Styles rendered by the switchable Recents overlay layer. */
    val isOverlayMode: Boolean
        get() = this == VERTICAL_STACK || this == MINI_GRID

    /** Every selectable style except Standard is still experimental. */
    val isExperimental: Boolean
        get() = this != STANDARD

    companion object {
        @JvmStatic
        fun fromStorageKey(value: String?): RecentsViewMode =
            entries.firstOrNull { it.storageKey == value } ?: STANDARD
    }
}

/** Deterministic open-app sort orders. */
enum class RecentsSortOrder(val storageKey: String) {
    RECENT("recent"),
    ALPHA_ASC("alpha_asc"),
    LOCKED_FIRST("locked_first");

    companion object {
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
