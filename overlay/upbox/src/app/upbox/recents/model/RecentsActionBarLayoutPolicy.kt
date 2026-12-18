package app.upbox.recents.model

/** Pure geometry helpers for keeping the Recents actions clear of the phone taskbar. */
object RecentsActionBarLayoutPolicy {
    @JvmStatic
    fun phoneTaskbarClearancePx(
        isTaskbarPresent: Boolean,
        isTablet: Boolean,
        taskbarHeightPx: Int,
        taskbarBottomMarginPx: Int,
    ): Int = if (isTaskbarPresent && !isTablet) {
        (taskbarHeightPx + taskbarBottomMarginPx).coerceAtLeast(0)
    } else {
        0
    }

    @JvmStatic
    fun bottomMarginPx(baseBottomMarginPx: Int, taskbarClearancePx: Int): Int =
        maxOf(baseBottomMarginPx, taskbarClearancePx)

    @JvmStatic
    fun taskShiftPx(
        displayHeightPx: Int,
        taskBottomPx: Int,
        actionsTopMarginPx: Int,
        actionsHeightPx: Int,
        taskbarClearancePx: Int,
    ): Int {
        if (taskbarClearancePx <= 0) return 0
        val currentBottomMargin =
            displayHeightPx - taskBottomPx - actionsTopMarginPx - actionsHeightPx
        return (taskbarClearancePx - currentBottomMargin).coerceAtLeast(0)
    }
}
