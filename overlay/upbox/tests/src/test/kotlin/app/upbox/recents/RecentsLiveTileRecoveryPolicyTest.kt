package app.upbox.recents

import app.upbox.recents.model.RecentsLiveTileRecoveryPolicy
import app.upbox.recents.model.RecentsLiveTileRecoveryPolicy.DeferredReset
import app.upbox.recents.model.RecentsLiveTileRecoveryPolicy.RunningTaskUiState
import app.upbox.recents.model.RecentsThumbnailPolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecentsLiveTileRecoveryPolicyTest {

    @Test
    fun `empty animation targets are not a running recents animation`() {
        assertFalse(RecentsLiveTileRecoveryPolicy.hasAnimationTargets(0))
        assertFalse(RecentsLiveTileRecoveryPolicy.hasAnimationTargets(-1))
        assertTrue(RecentsLiveTileRecoveryPolicy.hasAnimationTargets(1))
        assertTrue(RecentsLiveTileRecoveryPolicy.hasAnimationTargets(2))
    }

    @Test
    fun `only a missing controller and missing targets triggers static recovery`() {
        assertTrue(
            RecentsLiveTileRecoveryPolicy.shouldRecoverClearedTargets(
                controllerPresent = false,
                targetsPresent = false,
            ),
        )
        assertFalse(
            RecentsLiveTileRecoveryPolicy.shouldRecoverClearedTargets(
                controllerPresent = true,
                targetsPresent = false,
            ),
        )
        assertFalse(
            RecentsLiveTileRecoveryPolicy.shouldRecoverClearedTargets(
                controllerPresent = false,
                targetsPresent = true,
            ),
        )
        assertFalse(
            RecentsLiveTileRecoveryPolicy.shouldRecoverClearedTargets(
                controllerPresent = true,
                targetsPresent = true,
            ),
        )
    }

    @Test
    fun `switch to screenshot forces static mode without a controller`() {
        assertTrue(RecentsLiveTileRecoveryPolicy.shouldForceScreenshot(controllerPresent = false))
        assertFalse(RecentsLiveTileRecoveryPolicy.shouldForceScreenshot(controllerPresent = true))
    }

    @Test
    fun `canceled animation completes with and without snapshots`() {
        assertTrue(
            RecentsLiveTileRecoveryPolicy.shouldCompleteCanceledAnimation(snapshotsAvailable = true),
        )
        assertTrue(
            RecentsLiveTileRecoveryPolicy.shouldCompleteCanceledAnimation(snapshotsAvailable = false),
        )
    }

    @Test
    fun `handler invisibility clears before launcher start or without home target`() {
        assertTrue(
            RecentsLiveTileRecoveryPolicy.shouldClearHandlerInvisibilityFlags(
                launcherStarted = false,
                endTargetHome = false,
            ),
        )
        assertTrue(
            RecentsLiveTileRecoveryPolicy.shouldClearHandlerInvisibilityFlags(
                launcherStarted = false,
                endTargetHome = true,
            ),
        )
        assertTrue(
            RecentsLiveTileRecoveryPolicy.shouldClearHandlerInvisibilityFlags(
                launcherStarted = true,
                endTargetHome = false,
            ),
        )
        assertFalse(
            RecentsLiveTileRecoveryPolicy.shouldClearHandlerInvisibilityFlags(
                launcherStarted = true,
                endTargetHome = true,
            ),
        )
        assertTrue(
            RecentsLiveTileRecoveryPolicy.shouldKeepPendingInvisibilityFlag(
                launcherStarted = true,
                endTargetHome = true,
            ),
        )
        assertFalse(
            RecentsLiveTileRecoveryPolicy.shouldKeepPendingInvisibilityFlag(
                launcherStarted = true,
                endTargetHome = false,
            ),
        )
        assertFalse(
            RecentsLiveTileRecoveryPolicy.shouldKeepPendingInvisibilityFlag(
                launcherStarted = false,
                endTargetHome = true,
            ),
        )
    }

    @Test
    fun `deferred reset is skipped only during an active gesture`() {
        assertFalse(
            RecentsLiveTileRecoveryPolicy.shouldApplyDeferredReset(
                gestureActive = true,
                runningTaskPresent = false,
            ),
        )
        assertFalse(
            RecentsLiveTileRecoveryPolicy.shouldApplyDeferredReset(
                gestureActive = true,
                runningTaskPresent = true,
            ),
        )
        assertTrue(
            RecentsLiveTileRecoveryPolicy.shouldApplyDeferredReset(
                gestureActive = false,
                runningTaskPresent = true,
            ),
        )
        assertTrue(
            RecentsLiveTileRecoveryPolicy.shouldApplyDeferredReset(
                gestureActive = false,
                runningTaskPresent = false,
            ),
        )
        assertTrue(
            RecentsLiveTileRecoveryPolicy.shouldCancelDeferredReset(
                gestureActive = true,
                runningTaskPresent = true,
            ),
        )
        assertFalse(
            RecentsLiveTileRecoveryPolicy.shouldCancelDeferredReset(
                gestureActive = false,
                runningTaskPresent = true,
            ),
        )
        assertFalse(
            RecentsLiveTileRecoveryPolicy.shouldCancelDeferredReset(
                gestureActive = false,
                runningTaskPresent = false,
            ),
        )
    }

    @Test
    fun `deferred reset is applied after swipe to Home and skipped during a gesture`() {
        val liveTile = RunningTaskUiState(
            runningTaskIds = setOf(42),
            showScreenshot = false,
        )
        assertEquals(
            liveTile,
            RecentsLiveTileRecoveryPolicy.applyDeferredReset(
                state = liveTile,
                gestureActive = true,
                runningTaskPresent = true,
            ),
        )
        assertEquals(
            RunningTaskUiState(runningTaskIds = emptySet(), showScreenshot = true),
            RecentsLiveTileRecoveryPolicy.applyDeferredReset(
                state = liveTile,
                gestureActive = false,
                runningTaskPresent = true,
            ),
        )
        assertEquals(
            RunningTaskUiState(runningTaskIds = emptySet(), showScreenshot = true),
            RecentsLiveTileRecoveryPolicy.applyDeferredReset(
                state = liveTile,
                gestureActive = false,
                runningTaskPresent = false,
            ),
        )
    }

    @Test
    fun `normal swipe with targets stays live and only cleared animations recover`() {
        assertFalse(
            RecentsLiveTileRecoveryPolicy.shouldExitLiveTileForRecovery(
                controllerPresent = true,
                targetsPresent = true,
                animationTargetCount = 1,
            ),
        )
        assertFalse(
            RecentsLiveTileRecoveryPolicy.shouldExitLiveTileForRecovery(
                controllerPresent = true,
                targetsPresent = false,
                animationTargetCount = 0,
            ),
        )
        assertFalse(
            RecentsLiveTileRecoveryPolicy.shouldExitLiveTileForRecovery(
                controllerPresent = false,
                targetsPresent = true,
                animationTargetCount = 0,
            ),
        )
        assertTrue(
            RecentsLiveTileRecoveryPolicy.shouldExitLiveTileForRecovery(
                controllerPresent = false,
                targetsPresent = false,
                animationTargetCount = 0,
            ),
        )
        assertFalse(
            RecentsLiveTileRecoveryPolicy.shouldExitLiveTileForRecovery(
                controllerPresent = false,
                targetsPresent = false,
                animationTargetCount = 2,
            ),
        )
    }

    @Test
    fun `recovery reloads a missing running task snapshot`() {
        assertTrue(
            RecentsLiveTileRecoveryPolicy.needsRunningTaskSnapshotReload(
                hasRunningTask = true,
                hasSnapshot = false,
            ),
        )
        assertFalse(
            RecentsLiveTileRecoveryPolicy.needsRunningTaskSnapshotReload(
                hasRunningTask = true,
                hasSnapshot = true,
            ),
        )
        assertFalse(
            RecentsLiveTileRecoveryPolicy.needsRunningTaskSnapshotReload(
                hasRunningTask = false,
                hasSnapshot = false,
            ),
        )
    }

    @Test
    fun `a reset during a quick swipe to Home runs after the swipe`() {
        assertEquals(
            DeferredReset.WAIT,
            RecentsLiveTileRecoveryPolicy.deferredReset(true, waits = 0, recentsVisible = true),
        )
        assertEquals(
            DeferredReset.APPLY,
            RecentsLiveTileRecoveryPolicy.deferredReset(false, waits = 3, recentsVisible = false),
        )
    }

    @Test
    fun `a reset that waited leaves an open Recents alone`() {
        assertEquals(
            DeferredReset.SKIP,
            RecentsLiveTileRecoveryPolicy.deferredReset(false, waits = 1, recentsVisible = true),
        )
        assertEquals(
            DeferredReset.APPLY,
            RecentsLiveTileRecoveryPolicy.deferredReset(false, waits = 0, recentsVisible = true),
        )
    }

    @Test
    fun `a reset never waits forever`() {
        val limit = RecentsThumbnailPolicy.RESET_WAIT_LIMIT
        assertEquals(
            DeferredReset.SKIP,
            RecentsLiveTileRecoveryPolicy.deferredReset(true, waits = limit, recentsVisible = false),
        )
    }
}
