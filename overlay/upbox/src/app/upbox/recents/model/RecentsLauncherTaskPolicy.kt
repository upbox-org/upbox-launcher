// upbox: which tasks of the launcher are leftovers once its home instance runs.
package app.upbox.recents.model

object RecentsLauncherTaskPolicy {
    data class Task(val id: Int, val component: String?, val isHome: Boolean)

    /** Tasks that show the launcher as an ordinary app, next to the home task [homeTaskId]. */
    fun leftovers(homeTaskId: Int, launcher: String, tasks: List<Task>): List<Int> =
        tasks.filter { it.id != homeTaskId && !it.isHome && it.component == launcher }.map { it.id }
}
