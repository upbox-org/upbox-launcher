package app.upbox.recents

import app.upbox.recents.model.RecentsLiveTileRecoveryPolicy
import kotlin.test.Test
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
}
