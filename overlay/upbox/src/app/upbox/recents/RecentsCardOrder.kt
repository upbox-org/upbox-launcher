package app.upbox.recents

import android.content.Context
import android.content.Intent
import android.view.View
import app.lawnchair.util.TaskUtilLockState
import app.upbox.recents.model.RecentsCardOrderPolicy
import app.upbox.recents.model.RecentsQueryItem
import app.upbox.recents.model.RecentsSortKey
import app.upbox.recents.model.RecentsSortOrder
import com.android.quickstep.util.GroupTask
import com.android.quickstep.util.isExternalDisplay
import com.android.quickstep.views.DesktopTaskView
import com.android.quickstep.views.RecentsView
import com.android.quickstep.views.RecentsViewContainer
import com.android.quickstep.views.TaskView
import com.android.quickstep.views.TaskViewType
import com.android.quickstep.views.UpboxRecentsViewHooks
import com.android.systemui.shared.recents.model.Task

/**
 * Keeps the stock cards of one RecentsView in the order of the visit.
 *
 * The cards only swap places in the row. No card is bound again, recycled or
 * detached, so the live tile and the stock dismiss, lock and scroll logic work
 * as if the apps had been used in that order. While the order is Recent this
 * class never touches the row.
 */
internal class RecentsCardOrder(context: Context) {
    private val appContext = context.applicationContext
    private val ranks = HashMap<Int, Int>()

    /** Order the cards are in right now. */
    var applied = RecentsSortOrder.RECENT
        private set

    /** RecentsView opens a new row at its first card, which is the oldest app right now. */
    private var opensAtOldest = false

    /** Which card is on screen after the cards moved. */
    enum class Focus {
        /** The card that is there already. */
        CURRENT,

        /** Like [CURRENT], including the sideways offset of the finger. */
        CURRENT_MID_SWIPE,

        /** The running app, or the start of the order when Recents was opened from Home. */
        RUNNING_OR_START,
    }

    /** Recency of a task: 0 is the most recent one of the last task list. */
    fun rankOf(taskId: Int): Int = ranks[taskId] ?: RecentsCardOrderPolicy.NEWEST_RANK

    /** Orders a new task list. RecentsView adds its last entry as the first card. */
    fun sortTaskList(
        view: RecentsView<*, *>,
        groups: List<GroupTask>,
        order: RecentsSortOrder,
    ): List<GroupTask> {
        val row = groups.asReversed()
        val tasks = row.flatMap { it.tasks }
        ranks.clear()
        tasks.forEachIndexed { rank, task -> ranks[task.key.id] = rank }
        RecentsAppLabels.warmUp(appContext, tasks)
        applied = order
        opensAtOldest = order == RecentsSortOrder.OLDEST_FIRST
        if (order == RecentsSortOrder.RECENT) return groups
        val cards = row.map { group ->
            val fixed = group.taskViewType == TaskViewType.DESKTOP ||
                group.tasks.firstOrNull().isExternalDisplay
            if (fixed) null else itemOf(group.tasks, order)
        }
        return RecentsCardOrderPolicy.arrange(cards, order, keepNewestFirst(view))
            .map { row[it] }
            .reversed()
    }

    /**
     * Moves the cards into [order] and returns whether the row changed. Must not
     * be called from a layout, attach or draw pass.
     */
    fun arrange(view: RecentsView<*, *>, order: RecentsSortOrder, focus: Focus): Boolean {
        if (order == RecentsSortOrder.RECENT && applied == RecentsSortOrder.RECENT) return false
        val row = (0 until view.childCount).map { view.getChildAt(it) }
        val cards = row.map { tile -> cardOf(tile, order) }
        val newestFirst = keepNewestFirst(view)
        val arranged = RecentsCardOrderPolicy.arrange(cards, order, newestFirst)
        applied = order
        val start = RecentsCardOrderPolicy.start(arranged, cards, order, newestFirst) ?: return false
        val shown = when (focus) {
            Focus.RUNNING_OR_START -> view.runningTaskView ?: row[start]
            else -> view.getChildAt(view.nextPage) ?: row[start]
        }
        val firstMoved = RecentsCardOrderPolicy.firstMoved(arranged)
        val moved = arranged.drop(firstMoved).map { row[it] }
        if (moved.isEmpty() && focus != Focus.RUNNING_OR_START) return false
        UpboxRecentsViewHooks.arrangeCards(
            view,
            moved,
            shown,
            row[start] as TaskView,
            focus == Focus.CURRENT_MID_SWIPE,
        )
        RecentsIconStrip.refreshAll()
        return moved.isNotEmpty()
    }

    /**
     * Shows the newest app of a new row before its first frame. Called at the end of the layout
     * pass, where RecentsView has just chosen the page itself.
     */
    fun onLayout(view: RecentsView<*, *>) {
        if (!opensAtOldest) return
        opensAtOldest = false
        if (view.runningTaskView != null || view.isPageInTransition) return
        val newest = view.taskViews
            .filter { cardOf(it, RecentsSortOrder.RECENT) != null }
            .minByOrNull { rankOf(it) } ?: return
        UpboxRecentsViewHooks.showCard(view, newest)
    }

    /** The app used before the running one, or null while the next card is that app anyway. */
    fun previousApp(view: RecentsView<*, *>): TaskView? {
        if (applied == RecentsSortOrder.RECENT) return null
        val running = view.runningTaskView?.let { rankOf(it) } ?: return null
        return view.taskViews
            .filter { cardOf(it, RecentsSortOrder.RECENT) != null && rankOf(it) > running }
            .minByOrNull { rankOf(it) }
    }

    private fun rankOf(card: TaskView): Int = tasksOf(card).minOfOrNull { rankOf(it.key.id) }
        ?: RecentsCardOrderPolicy.NEWEST_RANK

    private fun tasksOf(card: TaskView): List<Task> =
        runCatching { card.taskContainers.map { it.task } }.getOrDefault(emptyList())

    /** Null for tiles that keep their place: Clear all, desktops and other displays. */
    private fun cardOf(tile: View, order: RecentsSortOrder): RecentsQueryItem? = when {
        tile !is TaskView || tile is DesktopTaskView || tile.isExternalDisplay -> null
        else -> itemOf(tasksOf(tile), order)
    }

    private fun itemOf(tasks: List<Task>, order: RecentsSortOrder): RecentsQueryItem? {
        val first = tasks.firstOrNull() ?: return null
        // The invisible tile of another home app marks the start of the row.
        if (tasks.any { it.key.baseIntent.hasCategory(Intent.CATEGORY_HOME) }) return null
        return RecentsQueryItem(
            taskId = first.key.id,
            label = if (order.key == RecentsSortKey.NAME) {
                RecentsAppLabels.of(appContext, first)
            } else {
                ""
            },
            packageName = RecentsAppLabels.packageNameOf(first).orEmpty(),
            isLocked = order.key == RecentsSortKey.LOCK &&
                tasks.any { TaskUtilLockState.isTaskLocked(appContext, it) },
            recencyRank = tasks.minOf { rankOf(it.key.id) },
        )
    }

    /** The tablet grid shows its first card as a large tile, which stays the latest app. */
    private fun keepNewestFirst(view: RecentsView<*, *>): Boolean = runCatching {
        val container: RecentsViewContainer =
            RecentsViewContainer.containerFromContext(view.context)
        container.deviceProfile.deviceProperties.isTablet
    }.getOrDefault(false)
}
