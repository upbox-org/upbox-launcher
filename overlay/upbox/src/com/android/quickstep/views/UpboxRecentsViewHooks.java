// upbox: shared RecentsView recovery, snapshot reload and dismiss helpers.
package com.android.quickstep.views;

import app.lawnchair.util.TaskUtilLockState;
import app.upbox.recents.model.RecentsLiveTileRecoveryPolicy;
import com.android.launcher3.Flags;
import com.android.quickstep.RecentsAnimationController;
import com.android.quickstep.RecentsAnimationTargets;

public final class UpboxRecentsViewHooks {
    private static final long DISMISS_TASK_DURATION_MS = 300L;

    private UpboxRecentsViewHooks() {
    }

    public static void dismissAllExceptFocused(RecentsView view) {
        TaskView focused = view.getFocusedTaskView();
        for (TaskView taskView : view.getTaskViews()) {
            if (taskView != focused
                    && !TaskUtilLockState.INSTANCE.isTaskViewLocked(view.getContext(), taskView)) {
                view.runDismissAnimation(
                        view.createAllTasksDismissAnimation(DISMISS_TASK_DURATION_MS, focused));
                return;
            }
        }
    }

    public static void recoverIfCleared(
            RecentsView view,
            RecentsAnimationController controller,
            RecentsAnimationTargets targets,
            boolean reloadSnapshot) {
        int targetCount = targets == null ? 0 : targets.apps.length;
        if (!RecentsLiveTileRecoveryPolicy.shouldExitLiveTileForRecovery(
                controller != null, targets != null, targetCount)) {
            return;
        }
        view.mSplitSelectStateController.setRecentsAnimationRunning(false);
        view.setEnableDrawingLiveTile(false);
        view.mBlurUtils.setDrawLiveTileBelowRecents(false);
        view.setRunningTaskViewShowScreenshot(true);
        if (reloadSnapshot) {
            reloadRunningTaskSnapshot(view);
        }
    }

    public static void reloadRunningTaskSnapshot(RecentsView view) {
        TaskView runningTask = view.getRunningTaskView();
        if (runningTask == null) {
            return;
        }
        boolean hasSnapshot = false;
        for (TaskContainer container : runningTask.getTaskContainers()) {
            if (container.getThumbnail() != null) {
                hasSnapshot = true;
                break;
            }
        }
        if (RecentsLiveTileRecoveryPolicy.needsRunningTaskSnapshotReload(true, hasSnapshot)) {
            view.reloadIfNeeded();
            view.loadVisibleTaskData(TaskView.FLAG_UPDATE_ALL);
            if (Flags.enableRefactorTaskThumbnail()) {
                view.mRecentsViewModel.refreshAllTaskData();
            }
        }
    }
}
