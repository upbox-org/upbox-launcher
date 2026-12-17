package app.upbox.recents

import app.upbox.recents.model.RecentsRecoveryPolicy
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecentsRecoveryPolicyTest {
    @Test
    fun visibleHomeWithStalePausedLauncherUsesOverviewConsumer() {
        assertTrue(
            RecentsRecoveryPolicy.shouldUseOverviewForHome(
                isHomeTask = true,
                launcherActivityAvailable = true,
                launcherResumed = false,
                previousRecentsAnimationRunning = false,
                homeBehindDesktop = false,
            ),
        )
    }

    @Test
    fun appTaskWithoutResumedLauncherStillUsesOtherActivityConsumer() {
        assertFalse(
            RecentsRecoveryPolicy.shouldUseOverviewForHome(
                isHomeTask = false,
                launcherActivityAvailable = true,
                launcherResumed = false,
                previousRecentsAnimationRunning = false,
                homeBehindDesktop = false,
            ),
        )
    }

    @Test
    fun resumedLauncherAndExistingRecentsAnimationKeepPriorBehavior() {
        assertTrue(
            RecentsRecoveryPolicy.shouldUseOverviewForHome(
                isHomeTask = false,
                launcherActivityAvailable = true,
                launcherResumed = true,
                previousRecentsAnimationRunning = false,
                homeBehindDesktop = false,
            ),
        )
        assertFalse(
            RecentsRecoveryPolicy.shouldUseOverviewForHome(
                isHomeTask = true,
                launcherActivityAvailable = true,
                launcherResumed = true,
                previousRecentsAnimationRunning = true,
                homeBehindDesktop = false,
            ),
        )
        assertFalse(
            RecentsRecoveryPolicy.shouldUseOverviewForHome(
                isHomeTask = true,
                launcherActivityAvailable = true,
                launcherResumed = true,
                previousRecentsAnimationRunning = false,
                homeBehindDesktop = true,
            ),
        )
        assertFalse(
            RecentsRecoveryPolicy.shouldUseOverviewForHome(
                isHomeTask = true,
                launcherActivityAvailable = false,
                launcherResumed = false,
                previousRecentsAnimationRunning = false,
                homeBehindDesktop = false,
            ),
        )
    }

    @Test
    fun failedOrTimedOutStartAbortsPendingCallbacks() {
        assertTrue(RecentsRecoveryPolicy.shouldAbortPendingStart(false, true))
        assertFalse(RecentsRecoveryPolicy.shouldAbortPendingStart(true, true))
        assertFalse(RecentsRecoveryPolicy.shouldAbortPendingStart(false, false))
    }
}
