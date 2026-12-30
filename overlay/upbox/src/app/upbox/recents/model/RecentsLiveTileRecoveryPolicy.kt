package app.upbox.recents.model

/**
 * Pure recovery rules for canceled or unavailable Recents animations and live tiles.
 *
 * When WM Shell cancels a transition without targets or snapshots, RecentsView must
 * leave live-tile mode and show static snapshots instead of leaving a transparent
 * LiveTile punch-through hole. During cancellation the pending wallpaper-open
 * invisibility hint is only preserved when the launcher has started and the gesture
 * was actually heading home so a normal wallpaper-open transition can consume it.
 */
object RecentsLiveTileRecoveryPolicy {
    /** Running-task presentation state guarded against deferred reset races. */
    data class RunningTaskUiState(
        val runningTaskIds: Set<Int> = emptySet(),
        val showScreenshot: Boolean = false,
    )

    /** Null or empty animation targets are not a running Recents animation. */
    @JvmStatic
    fun hasAnimationTargets(targetCount: Int): Boolean = targetCount > 0

    /** Only a null controller together with null targets is a fully cleared transition. */
    @JvmStatic
    fun shouldRecoverClearedTargets(
        controllerPresent: Boolean,
        targetsPresent: Boolean,
    ): Boolean = !controllerPresent && !targetsPresent

    /** Without an active controller, switchToScreenshot still needs static mode. */
    @JvmStatic
    fun shouldForceScreenshot(controllerPresent: Boolean): Boolean = !controllerPresent

    /** A canceled animation always completes its recovery, even without snapshots. */
    @JvmStatic
    @Suppress("UNUSED_PARAMETER")
    fun shouldCompleteCanceledAnimation(snapshotsAvailable: Boolean): Boolean = true

    /**
     * A deferred reset must be dropped only while a new gesture is active: clearing
     * runningTaskIds and forcing static screenshot mode mid-gesture would wipe the live
     * card. After a normal swipe to Home the gesture is no longer active, so the reset
     * still runs even though a running task view exists.
     */
    @JvmStatic
    fun shouldApplyDeferredReset(gestureActive: Boolean): Boolean = !gestureActive

    /** Compatibility overload; running task presence alone never blocks the reset. */
    @JvmStatic
    @Suppress("UNUSED_PARAMETER")
    fun shouldApplyDeferredReset(
        gestureActive: Boolean,
        runningTaskPresent: Boolean,
    ): Boolean = shouldApplyDeferredReset(gestureActive)

    enum class DeferredReset { APPLY, WAIT, SKIP }

    /**
     * A reset that meets an active gesture waits for its end instead of getting lost. Otherwise the
     * cards of a quick swipe to Home keep what they had in the middle of the swipe, which can be no
     * picture at all. If the gesture ended in Recents the reset belongs to an older visit and must
     * not touch the cards. A new gesture cancels a waiting reset.
     *
     * @param waits how often this reset has waited already
     */
    @JvmStatic
    fun deferredReset(gestureActive: Boolean, waits: Int, recentsVisible: Boolean): DeferredReset =
        when {
            gestureActive ->
                if (waits < RecentsThumbnailPolicy.RESET_WAIT_LIMIT) DeferredReset.WAIT
                else DeferredReset.SKIP
            waits > 0 && recentsVisible -> DeferredReset.SKIP
            else -> DeferredReset.APPLY
        }

    /** Pending reset callbacks are cancelled when showCurrentTask or a gesture starts. */
    @JvmStatic
    fun shouldCancelDeferredReset(gestureActive: Boolean): Boolean =
        !shouldApplyDeferredReset(gestureActive)

    /** Compatibility overload; running task presence alone never blocks the reset. */
    @JvmStatic
    @Suppress("UNUSED_PARAMETER")
    fun shouldCancelDeferredReset(
        gestureActive: Boolean,
        runningTaskPresent: Boolean,
    ): Boolean = shouldCancelDeferredReset(gestureActive)

    /**
     * Applies the reset transition to the running-task view model only when no gesture
     * is active; otherwise the current state is preserved.
     */
    @JvmStatic
    fun applyDeferredReset(
        state: RunningTaskUiState,
        gestureActive: Boolean,
        runningTaskPresent: Boolean,
    ): RunningTaskUiState =
        if (shouldApplyDeferredReset(gestureActive, runningTaskPresent)) {
            RunningTaskUiState(runningTaskIds = emptySet(), showScreenshot = true)
        } else {
            state
        }

    /**
     * Leaving live-tile mode softly requires static snapshot data. When the running task
     * has no snapshot bitmap yet, task/thumbnail data must be reloaded instead of showing
     * an empty BackgroundOnly/Uninitialized card.
     */
    @JvmStatic
    fun needsRunningTaskSnapshotReload(
        hasRunningTask: Boolean,
        hasSnapshot: Boolean,
    ): Boolean = hasRunningTask && !hasSnapshot

    /**
     * Normal app-to-Recents swipes keep a controller and animation targets and therefore
     * stay in live-tile mode. Only a fully cleared animation exits live-tile mode.
     */
    @JvmStatic
    fun shouldExitLiveTileForRecovery(
        controllerPresent: Boolean,
        targetsPresent: Boolean,
        animationTargetCount: Int,
    ): Boolean = shouldRecoverClearedTargets(controllerPresent, targetsPresent) &&
        !hasAnimationTargets(animationTargetCount)

    /**
     * Keep the pending wallpaper-open invisibility flag only when Launcher started and
     * the transition is heading home; otherwise clear the full handler visibility mask.
     */
    @JvmStatic
    fun shouldKeepPendingInvisibilityFlag(
        launcherStarted: Boolean,
        endTargetHome: Boolean,
    ): Boolean = launcherStarted && endTargetHome

    @JvmStatic
    fun shouldClearHandlerInvisibilityFlags(
        launcherStarted: Boolean,
        endTargetHome: Boolean,
    ): Boolean = !shouldKeepPendingInvisibilityFlag(launcherStarted, endTargetHome)
}
