// upbox: shared RecentsView recovery, snapshot reload, dismiss and card order helpers.
package com.android.quickstep.views;

import static com.android.launcher3.util.Executors.MAIN_EXECUTOR;

import android.os.SystemClock;
import android.view.View;

import app.lawnchair.util.TaskUtilLockState;
import app.upbox.recents.model.RecentsActionCardPolicy;
import app.upbox.recents.model.RecentsLiveTileRecoveryPolicy;
import app.upbox.recents.model.RecentsLiveTileRecoveryPolicy.DeferredReset;
import app.upbox.recents.model.RecentsThumbnailPolicy;
import com.android.launcher3.Flags;
import com.android.launcher3.LauncherState;
import com.android.launcher3.statemanager.StateManager;
import com.android.quickstep.RecentsAnimationController;
import com.android.quickstep.RecentsAnimationTargets;
import com.android.quickstep.fallback.RecentsState;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

public final class UpboxRecentsViewHooks {
    private static final long DISMISS_TASK_DURATION_MS = 300L;

    /** How often the reset of a view has waited, and when it did so last. Main thread only. */
    private static final Map<RecentsView, long[]> sResetWaits = new WeakHashMap<>();

    private UpboxRecentsViewHooks() {
    }

    /** Whether {@code reset} must not run now. It is posted again if a gesture is in the way. */
    public static boolean holdReset(RecentsView view, boolean gestureActive, Runnable reset) {
        long now = SystemClock.uptimeMillis();
        long[] waited = sResetWaits.remove(view);
        // A gesture that starts removes the posted reset. What it left here is out of date then.
        boolean goesOn = waited != null && now - waited[1] < RecentsThumbnailPolicy.RESET_MEMORY_MS;
        int waits = goesOn ? (int) waited[0] : 0;
        DeferredReset next = RecentsLiveTileRecoveryPolicy.deferredReset(
                gestureActive, waits, isRecentsVisible(view));
        if (next == DeferredReset.WAIT) {
            sResetWaits.put(view, new long[] {waits + 1, now});
            MAIN_EXECUTOR.getHandler().postDelayed(reset, RecentsThumbnailPolicy.RESET_WAIT_MS);
        }
        return next != DeferredReset.APPLY;
    }

    private static boolean isRecentsVisible(RecentsView view) {
        Object state = view.getStateManager().getState();
        return state instanceof LauncherState launcherState
                ? launcherState.isRecentsViewVisible
                : state != RecentsState.HOME && state != RecentsState.BG_LAUNCHER;
    }

    /**
     * The card the action buttons work with, or null while there is none. During a scroll this is
     * already the card it goes to.
     */
    public static TaskView getActionCard(RecentsView view) {
        return RecentsActionCardPolicy.pick(
                view.showAsGrid(), view.getFocusedTaskView(), view.getNextPageTaskView());
    }

    public static void dismissAllExceptFocused(RecentsView view) {
        TaskView kept = getActionCard(view);
        if (kept == null) {
            return;
        }
        for (TaskView taskView : view.getTaskViews()) {
            if (taskView != kept
                    && !TaskUtilLockState.INSTANCE.isTaskViewLocked(view.getContext(), taskView)) {
                view.runDismissAnimation(
                        view.createAllTasksDismissAnimation(DISMISS_TASK_DURATION_MS, kept));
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

    /**
     * Shows the still image from the last switchToScreenshot again. RecentsView itself keeps
     * working with a running app, which it still has to stop when the phone is turned.
     */
    public static void keepStillImage(RecentsView view) {
        if (Flags.enableRefactorTaskThumbnail()) {
            view.mRecentsViewModel.setRunningTaskShowScreenshot(true);
        } else if (view.getRunningTaskView() != null) {
            view.getRunningTaskView().setShouldShowScreenshot(true, null);
        }
    }

    /** Shows the running app live again after a list that only had a still image of it. */
    public static void resumeLiveTile(RecentsView view) {
        if (view.mRecentsAnimationController != null && view.mEnableDrawingLiveTile) {
            view.setRunningTaskViewShowScreenshot(false);
        }
    }

    public static void addStateListener(RecentsView view, StateManager.StateListener listener) {
        view.getStateManager().addStateListener(listener);
    }

    public static void removeStateListener(RecentsView view, StateManager.StateListener listener) {
        view.getStateManager().removeStateListener(listener);
    }

    /** Whether the launcher shows Recents itself in this state. */
    public static boolean isOverview(Object state) {
        return state == LauncherState.OVERVIEW || state == RecentsState.DEFAULT;
    }

    /** Whether the launcher shows Recents now or is on the way there. */
    public static boolean isInOverview(RecentsView view) {
        return isOverview(view.getStateManager().getState());
    }

    /** Whether the cards are visible for a swipe between apps, not because Recents is open. */
    public static boolean isQuickSwitching(RecentsView view) {
        Object state = view.getStateManager().getState();
        return state == LauncherState.QUICK_SWITCH_FROM_HOME
                || state == LauncherState.BACKGROUND_APP
                || state == RecentsState.BACKGROUND_APP;
    }

    /**
     * Puts the {@code moved} children behind the ones that stay and shows {@code shown}. The cards
     * keep their parent and their binding, so a running live tile goes on.
     */
    public static void arrangeCards(
            RecentsView view, List<View> moved, View shown, TaskView start, boolean midSwipe) {
        // Until its first layout a new row has no page position to compare the scroll with. The
        // offset would stay for good after the Recents key, because no finger lifts and snaps.
        int fingerOffset = midSwipe && view.isPageScrollsInitialized()
                ? view.getPagedOrientationHandler().getPrimaryScroll(view)
                        - view.getScrollForPage(view.getNextPage())
                : 0;
        for (View child : moved) {
            view.bringChildToFront(child);
        }
        returnTo(view, start);
        view.updateTaskSize();
        view.updateScrollSynchronously();
        view.setCurrentPageScrollDiff(fingerOffset);
        view.setCurrentPage(view.indexOfChild(shown));
    }

    /** Shows {@code card} of a new row, which has no running app. */
    public static void showCard(RecentsView view, TaskView card) {
        returnTo(view, card);
        view.setCurrentPage(view.indexOfChild(card));
    }

    /** Without a running app RecentsView returns to the focused card. */
    private static void returnTo(RecentsView view, TaskView card) {
        if (view.getRunningTaskView() == null && view.getFocusedTaskView() != null
                && !view.showAsGrid()) {
            view.setFocusedTaskViewId(card.getTaskViewId());
        }
    }
}
