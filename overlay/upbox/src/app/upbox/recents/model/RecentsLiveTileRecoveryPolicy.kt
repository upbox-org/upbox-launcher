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
