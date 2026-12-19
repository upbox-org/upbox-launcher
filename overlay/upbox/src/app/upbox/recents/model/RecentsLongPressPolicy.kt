package app.upbox.recents.model

/** One-time discoverability tips for the four Recents buttons with long-press actions. */
enum class RecentsLongPressTip {
    CLEAR_ALL,
    LOCK,
    SCREENSHOT,
    SHARE,
}

/** Minimal task description used by the pure clear-others filter. */
data class RecentsLongPressTarget(
    val taskId: Int,
    val isFocused: Boolean,
    val isLocked: Boolean,
)

/** Pure rules for Recents long-press actions and their one-time tips. */
object RecentsLongPressPolicy {
    /** Clear all (long-press) closes other unlocked apps and keeps focused and locked tasks. */
    @JvmStatic
    fun shouldCloseForClearOthers(isFocused: Boolean, isLocked: Boolean): Boolean =
        !isFocused && !isLocked

    @JvmStatic
    fun clearOthersTaskIds(targets: List<RecentsLongPressTarget>): List<Int> =
        targets.filter { shouldCloseForClearOthers(it.isFocused, it.isLocked) }
            .map { it.taskId }

    /** A tip is shown only the first time; false once the persisted flag is set. */
    @JvmStatic
    fun shouldShowTip(tipSeen: Boolean): Boolean = !tipSeen
}
