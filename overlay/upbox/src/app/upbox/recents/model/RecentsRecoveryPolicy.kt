package app.upbox.recents.model

object RecentsRecoveryPolicy {
    /**
     * Route home swipes through OverviewInputConsumer when the top task is home and Launcher
     * still has an activity, even if its resumed flag is stale after an aborted recents
     * transition. Otherwise OtherActivityInputConsumer calls startRecentsTransition on already
     * visible home and WM Shell aborts it with onTransitionConsumed.
     */
    @JvmStatic
    fun shouldUseOverviewForHome(
        isHomeTask: Boolean,
        launcherActivityAvailable: Boolean,
        launcherResumed: Boolean,
        previousRecentsAnimationRunning: Boolean,
        homeBehindDesktop: Boolean,
    ): Boolean {
        if (previousRecentsAnimationRunning || homeBehindDesktop) return false
        return launcherResumed || (isHomeTask && launcherActivityAvailable)
    }

    /**
     * A recents start that returned false or timed out without onAnimationStart must cancel its
     * pending callbacks immediately so handler, gesture state and TouchInteractionService recover.
     */
    @JvmStatic
    fun shouldAbortPendingStart(
        startSucceeded: Boolean,
        hasPendingCallbacks: Boolean,
    ): Boolean = !startSucceeded && hasPendingCallbacks
}
