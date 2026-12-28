package app.upbox.recents.model

/** How the open apps are drawn. */
enum class RecentsPresentation {
    /** Stock horizontal cards, including the Carousel, Card fan and Compact stack styles. */
    CARDS,
    VERTICAL_STACK,
    MINI_GRID,
}

/** Whether the stock cards may already follow the order of the visit. */
enum class RecentsCardPhase {
    /** Recents is closed: the cards wait in recency order. */
    CLOSED,

    /** A swipe can still end as a quick switch, which goes to the next recent app. */
    SWIPING,

    /** Recents opens or is open: the cards follow the shown order. */
    OPEN,

    /**
     * Like [OPEN], but the neighbour cards were on screen in recency order before Recents was the
     * target. Applying the default order now would reshuffle them in front of the user.
     */
    OPEN_AS_SEEN,
}

/**
 * One visit to Recents: the layout from the settings, the order picked in the sort menu and the
 * search text.
 *
 * The layout alone decides how apps are drawn and the order only arranges them, so neither ever
 * changes the other.
 */
data class RecentsSession(
    val viewMode: RecentsViewMode = RecentsViewMode.STANDARD,
    val defaultOrder: RecentsSortOrder = RecentsSortOrder.RECENT,
    val chosenOrder: RecentsSortOrder? = null,
    val query: String = "",
    val phase: RecentsCardPhase = RecentsCardPhase.CLOSED,
) {
    /** Search results of the horizontal layouts use the miniature grid; sorting has no say. */
    val presentation: RecentsPresentation
        get() = when {
            viewMode == RecentsViewMode.VERTICAL_STACK -> RecentsPresentation.VERTICAL_STACK
            viewMode == RecentsViewMode.MINI_GRID -> RecentsPresentation.MINI_GRID
            query.isNotBlank() -> RecentsPresentation.MINI_GRID
            else -> RecentsPresentation.CARDS
        }

    /** Only the stock row shows the running app live. All other views use a still image of it. */
    val showsLiveApp: Boolean
        get() = viewMode == RecentsViewMode.STANDARD && presentation == RecentsPresentation.CARDS

    /** Order of the apps on screen, which the sort chip names. */
    val shownOrder: RecentsSortOrder
        get() = chosenOrder ?: if (seenByRecency) RecentsSortOrder.RECENT else defaultOrder

    private val seenByRecency: Boolean
        get() = phase == RecentsCardPhase.OPEN_AS_SEEN ||
            (phase == RecentsCardPhase.SWIPING && viewMode.isHorizontalStyle)

    /** Order of the stock cards, which a quick switch walks through by recency. */
    val cardOrder: RecentsSortOrder
        get() = if (isOpen) shownOrder else RecentsSortOrder.RECENT

    val isOpen: Boolean
        get() = phase == RecentsCardPhase.OPEN || phase == RecentsCardPhase.OPEN_AS_SEEN

    /** Takes over changed settings; what was picked during this visit stays. */
    fun withConfig(config: RecentsViewConfig): RecentsSession = copy(
        viewMode = config.viewMode,
        defaultOrder = config.defaultSortOrder,
        query = if (config.showSearchAndSort) query else "",
    )

    fun withQuery(text: String): RecentsSession = copy(query = text)

    /** The user picked [order] in the sort menu, so the cards may move now. */
    fun withOrder(order: RecentsSortOrder): RecentsSession =
        copy(chosenOrder = order, phase = RecentsCardPhase.OPEN)

    /** A new swipe started. Nothing of the last visit is left. */
    fun swiping(): RecentsSession =
        if (phase == RecentsCardPhase.SWIPING) this else closed().copy(phase = RecentsCardPhase.SWIPING)

    /**
     * The cards are visible. A swipe from Home is a quick switch until the launcher goes to
     * Recents, and by then its cards were on screen.
     */
    fun visible(quickSwitching: Boolean): RecentsSession = when {
        isOpen -> this
        quickSwitching -> swiping()
        else -> opened(neighboursSeen = phase == RecentsCardPhase.SWIPING)
    }

    /** Recents is the target now. [neighboursSeen] tells that other cards were visible already. */
    fun opened(neighboursSeen: Boolean = false): RecentsSession = when {
        isOpen -> this
        neighboursSeen && viewMode.isHorizontalStyle -> copy(phase = RecentsCardPhase.OPEN_AS_SEEN)
        else -> copy(phase = RecentsCardPhase.OPEN)
    }

    /** Home, Back, an app launch or the screen turning off ends the visit. */
    fun closed(): RecentsSession =
        copy(chosenOrder = null, query = "", phase = RecentsCardPhase.CLOSED)
}
