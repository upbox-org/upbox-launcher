package app.upbox.recents.model

/** Which card the Recents action buttons work with. */
object RecentsActionCardPolicy {
    /**
     * RecentsView connects the buttons to the card at rest in the row. Only the tablet grid,
     * which shows many cards at once, prefers its large [focused] card. The row also has a
     * focused card, but it stays behind on the app Recents was opened from.
     */
    @JvmStatic
    fun <T : Any> pick(isGrid: Boolean, focused: T?, resting: T?): T? =
        if (isGrid) focused ?: resting else resting
}
