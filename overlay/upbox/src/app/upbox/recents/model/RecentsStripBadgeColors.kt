package app.upbox.recents.model

/**
 * Cached badge colours for the quick strip, keyed by task id.
 *
 * The launcher's own in-memory icon entry for the component and user wins when it is available.
 * Until (or instead of) that, the dominant colour of the loaded task icon is used. Both update the
 * effective colour immediately so an arriving icon or launcher entry repaints the badge.
 */
class RecentsStripBadgeColors {
    private val launcherColors = HashMap<Int, Int>()
    private val iconColors = HashMap<Int, Int>()
    private val launcherQueried = HashSet<Int>()

    fun needsLauncherLookup(taskId: Int): Boolean = taskId !in launcherQueried

    fun beginLauncherLookup(taskId: Int): Boolean = launcherQueried.add(taskId)

    fun updateLauncher(taskId: Int, color: Int): Boolean {
        launcherQueried.add(taskId)
        val before = colorFor(taskId)
        if (color != 0) launcherColors[taskId] = color
        return colorFor(taskId) != before
    }

    fun updateIcon(taskId: Int, color: Int): Boolean {
        val before = colorFor(taskId)
        if (color != 0) iconColors[taskId] = color
        return colorFor(taskId) != before
    }

    fun colorFor(taskId: Int): Int =
        launcherColors[taskId]?.takeIf { it != 0 }
            ?: iconColors[taskId]?.takeIf { it != 0 }
            ?: 0

    fun retain(taskIds: Set<Int>) {
        launcherColors.keys.retainAll(taskIds)
        iconColors.keys.retainAll(taskIds)
        launcherQueried.retainAll(taskIds)
    }

    fun clear() {
        launcherColors.clear()
        iconColors.clear()
        launcherQueried.clear()
    }
}
