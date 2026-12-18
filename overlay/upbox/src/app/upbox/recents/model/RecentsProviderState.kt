package app.upbox.recents.model

/** Actionable states of Wobblechair as the system Recents provider. */
enum class RecentsProviderState {
    ACTIVE,
    OVERLAY_MISSING,
    PERMISSION_MISSING,
    SERVICE_INACTIVE,
    ;

    val isActive: Boolean get() = this == ACTIVE
}

/** Safe non-root diagnostics collected by RecentsStatusProbe. */
data class RecentsProviderStatus(
    val state: RecentsProviderState,
    val configuredComponentName: String?,
    val permissionGranted: Boolean,
    val recentsEnabled: Boolean,
)
