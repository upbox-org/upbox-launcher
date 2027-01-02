package app.upbox.recents

import android.content.Context
import app.lawnchair.util.TaskUtilLockState
import app.upbox.recents.model.RecentsLockPolicy
import com.android.quickstep.views.TaskView

/** Lock state of a whole card, shared by the Lock button and the swipe down. */
object RecentsCardLock {
    fun isLocked(context: Context, card: TaskView): Boolean =
        RecentsLockPolicy.isLocked(states(context, card))

    /** Locks or unlocks [card] and returns its new state, or null when it has no app to lock. */
    fun toggle(context: Context, card: TaskView): Boolean? {
        val tasks = card.taskContainers.map { it.task }
        if (tasks.firstOrNull()?.key?.component == null) return null
        val before = states(context, card)
        val after = RecentsLockPolicy.toggle(before)
        tasks.forEachIndexed { index, task ->
            val component = task.key.component ?: return@forEachIndexed
            if (before[index] != after[index]) {
                TaskUtilLockState.setTaskLockState(context, component, after[index], task.key)
            }
        }
        return RecentsLockPolicy.isLocked(after)
    }

    private fun states(context: Context, card: TaskView): List<Boolean> =
        card.taskContainers.map { TaskUtilLockState.isTaskLocked(context, it.task) }
}
