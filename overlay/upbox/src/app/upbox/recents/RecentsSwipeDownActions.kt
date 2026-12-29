package app.upbox.recents

import android.content.Context
import android.content.Intent
import android.widget.Toast
import app.lawnchair.overview.LawnchairOverviewActionsView
import app.lawnchair.util.TaskUtilLockState
import app.upbox.recents.model.RecentsPreviewBlurPolicy
import app.upbox.recents.model.RecentsSwipeDownAction
import com.android.launcher3.R
import com.android.quickstep.views.RecentsView
import com.android.quickstep.views.RecentsViewContainer
import com.android.quickstep.views.TaskView
import com.android.quickstep.views.UpboxRecentsViewHooks
import com.android.systemui.shared.recents.model.Task

/** Executes the configured swipe-down card action with safe fallbacks. */
object RecentsSwipeDownActions {
    @JvmStatic
    fun perform(
        recentsView: RecentsView<*, *>,
        taskView: TaskView,
        action: RecentsSwipeDownAction,
    ) {
        when (action) {
            RecentsSwipeDownAction.OFF -> Unit
            RecentsSwipeDownAction.LOCK_TOGGLE -> toggleLock(recentsView, taskView)
            RecentsSwipeDownAction.SPLIT_SCREEN -> enterSplitScreen(recentsView, taskView)
            RecentsSwipeDownAction.BLUR_PREVIEW -> togglePreviewBlur(recentsView, taskView)
        }
    }

    private fun togglePreviewBlur(recentsView: RecentsView<*, *>, taskView: TaskView) {
        val context = taskView.context.applicationContext
        val task = taskView.firstTaskContainer?.task
            ?: taskView.taskContainers.firstOrNull()?.task
        val packageName = task?.let { packageNameOf(it) }
        if (packageName.isNullOrBlank()) {
            toast(context, R.string.upbox_recents_preview_blur_unavailable)
            return
        }
        val prefs = RecentsPreviewBlurPrefs.get(context)
        val autoEnabled = !prefs.snapshot().blurPreviewsEnabled
        if (autoEnabled) {
            prefs.setBlurPreviewsEnabled(true)
            prefs.addPackage(packageName)
        } else {
            prefs.togglePackage(packageName)
        }
        RecentsPreviewBlur.applyAll(recentsView)
        RecentsAltModeOverlay.refreshAll()
        val message = if (autoEnabled) {
            context.getString(
                R.string.upbox_recents_preview_blur_auto_enabled,
                appLabel(context, packageName),
            )
        } else {
            val nowBlurred = RecentsPreviewBlurPolicy.shouldBlur(
                true,
                packageName,
                prefs.snapshot().blurredPackages,
            )
            context.getString(
                if (nowBlurred) {
                    R.string.upbox_recents_preview_blurred
                } else {
                    R.string.upbox_recents_preview_unblurred
                },
            )
        }
        toast(context, message)
    }

    private fun toggleLock(recentsView: RecentsView<*, *>, taskView: TaskView) {
        val context = taskView.context.applicationContext
        val task = taskView.firstTaskContainer?.task
        val component = task?.key?.component
        if (task == null || component == null) {
            toast(context, R.string.upbox_recents_swipe_lock_failed)
            return
        }
        val wasLocked = runCatching {
            TaskUtilLockState.isTaskLocked(context, task)
        }.getOrDefault(false)
        val nextLocked = !wasLocked
        val updated = runCatching {
            TaskUtilLockState.setTaskLockState(context, component, nextLocked, task.key)
        }.isSuccess
        if (!updated) {
            toast(context, R.string.upbox_recents_swipe_lock_failed)
            return
        }
        refreshLockUi(recentsView, nextLocked)
        val label = appLabel(context, component.packageName)
        val res = if (nextLocked) {
            R.string.upbox_recents_swipe_locked
        } else {
            R.string.upbox_recents_swipe_unlocked
        }
        toast(context, context.getString(res, label))
    }

    private fun refreshLockUi(recentsView: RecentsView<*, *>, toggledLocked: Boolean) {
        val context = recentsView.context.applicationContext
        val actions = runCatching {
            val container: RecentsViewContainer =
                RecentsViewContainer.containerFromContext(recentsView.context)
            container.getActionsView() as? LawnchairOverviewActionsView
        }.getOrNull()
        val locked = UpboxRecentsViewHooks.getActionCard(recentsView)?.let {
            runCatching { TaskUtilLockState.isTaskViewLocked(context, it) }.getOrDefault(false)
        } ?: toggledLocked
        actions?.updateLockAction(locked)
        RecentsInfoBar.refreshAll()
    }

    private fun enterSplitScreen(recentsView: RecentsView<*, *>, taskView: TaskView) {
        val context = taskView.context.applicationContext
        val taskContainer = taskView.firstTaskContainer
        if (taskContainer == null) {
            toast(context, R.string.upbox_recents_swipe_split_unsupported)
            return
        }
        val task = taskContainer.task
        val supported = task.isDockable &&
            (task.key.baseIntent.flags and Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS) == 0
        if (!supported) {
            toast(context, R.string.upbox_recents_swipe_split_unsupported)
            return
        }
        if (recentsView.isSplitSelectionActive) return
        val entered = runCatching {
            recentsView.initiateSplitSelect(taskContainer)
        }.isSuccess
        if (!entered) {
            toast(context, R.string.upbox_recents_swipe_split_unsupported)
        }
    }

    private fun packageNameOf(task: Task): String? =
        task.key.baseActivity?.packageName
            ?: task.key.component?.packageName
            ?: task.key.packageName
            ?: task.key.baseIntent.component?.packageName

    private fun appLabel(context: Context, packageName: String): String =
        runCatching {
            val manager = context.packageManager
            manager.getApplicationLabel(manager.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault(packageName)

    private fun toast(context: Context, res: Int) {
        Toast.makeText(context, res, Toast.LENGTH_SHORT).show()
    }

    private fun toast(context: Context, text: CharSequence) {
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    }
}
