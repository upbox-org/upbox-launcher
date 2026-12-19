package app.upbox.recents.model

/** Persisted Recents ergonomics options (no Android dependencies). */
data class RecentsErgonomicsConfig(
    val oneHandedMode: RecentsOneHandedMode = RecentsOneHandedMode.OFF,
    val oneHandedOffsetDp: Int = RecentsOneHandedPolicy.DEFAULT_OFFSET_DP,
    val swipeDownAction: RecentsSwipeDownAction = RecentsSwipeDownAction.OFF,
)
