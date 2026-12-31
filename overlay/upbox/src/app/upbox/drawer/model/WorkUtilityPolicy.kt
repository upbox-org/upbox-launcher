// upbox: pure policy for the optional Pause work apps button in the app drawer.
package app.upbox.drawer.model

/** Work profile state as seen by the drawer button decision. */
enum class WorkProfileDisplayState { RUNNING, PAUSED, TRANSITION }

/**
 * Decides whether the drawer WorkUtilityView button should be shown.
 *
 * The switch only controls the pause button while work apps are running. When the profile is
 * paused the resume button stays available in non-personal tabs regardless of the switch.
 */
object WorkUtilityPolicy {
    fun shouldShowPauseButton(
        pauseButtonEnabled: Boolean,
        profileState: WorkProfileDisplayState,
        tabKind: DrawerTabKind?,
        hasWorkProfile: Boolean,
        searching: Boolean,
    ): Boolean {
        if (!pauseButtonEnabled || !hasWorkProfile || searching) return false
        if (tabKind == null || tabKind == DrawerTabKind.PERSONAL) return false
        return profileState != WorkProfileDisplayState.PAUSED
    }

    fun shouldShowResumeButton(
        profileState: WorkProfileDisplayState,
        tabKind: DrawerTabKind?,
        hasWorkProfile: Boolean,
        searching: Boolean,
    ): Boolean {
        if (profileState != WorkProfileDisplayState.PAUSED) return false
        if (!hasWorkProfile || searching) return false
        return tabKind != null && tabKind != DrawerTabKind.PERSONAL
    }

    fun shouldShowWorkUtility(
        pauseButtonEnabled: Boolean,
        profileState: WorkProfileDisplayState,
        tabKind: DrawerTabKind?,
        hasWorkProfile: Boolean,
        searching: Boolean,
    ): Boolean = shouldShowPauseButton(
        pauseButtonEnabled,
        profileState,
        tabKind,
        hasWorkProfile,
        searching,
    ) || shouldShowResumeButton(profileState, tabKind, hasWorkProfile, searching)
}
