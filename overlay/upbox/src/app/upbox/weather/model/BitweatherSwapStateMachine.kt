// upbox: Android-free state machine deciding when the bitweather view replaces the original Smartspace.
package app.upbox.weather.model

enum class SmartspaceContent {
    ORIGINAL,
    BITWEATHER,
}

data class BitweatherAvailability(
    val settingEnabled: Boolean = false,
    val installed: Boolean = false,
    val permissionGranted: Boolean = false,
    val snapshotPresent: Boolean = false,
    val fontPresent: Boolean = true,
) {
    val bitweatherActive: Boolean
        get() = settingEnabled && installed && permissionGranted && snapshotPresent && fontPresent
}

/**
 * Pure swap state machine for the Smartspace slot. Every condition change re-evaluates the
 * target content: the bitweather view is shown only when the setting is on, bitweather is
 * installed, the weather permission is granted and a non-empty snapshot (plus font) exists.
 * Missing permission, an empty snapshot, revocation or uninstall fall back to the original view.
 */
class BitweatherSwapStateMachine(
    initialConditions: BitweatherAvailability = BitweatherAvailability(),
    initialContent: SmartspaceContent? = null,
) {
    var conditions: BitweatherAvailability = initialConditions
        private set

    var content: SmartspaceContent = initialContent ?: targetFor(initialConditions)
        private set

    val bitweatherActive: Boolean
        get() = conditions.bitweatherActive

    /** Applies a complete fresh evaluation (for example after launcher resume or observer tick). */
    fun evaluate(updated: BitweatherAvailability): SmartspaceContent = update { updated }

    /** Alias for [evaluate] matching the swap event wording. */
    fun refresh(updated: BitweatherAvailability): SmartspaceContent = evaluate(updated)

    fun setSettingEnabled(enabled: Boolean): SmartspaceContent =
        update { it.copy(settingEnabled = enabled) }

    fun setPermissionGranted(granted: Boolean): SmartspaceContent =
        update {
            if (granted) {
                it.copy(permissionGranted = true)
            } else {
                // Losing the permission also makes any cached snapshot unreadable.
                it.copy(permissionGranted = false, snapshotPresent = false)
            }
        }

    fun setSnapshotPresent(present: Boolean): SmartspaceContent =
        update { it.copy(snapshotPresent = present) }

    fun setFontPresent(present: Boolean): SmartspaceContent =
        update { it.copy(fontPresent = present) }

    fun onPackageInstalled(): SmartspaceContent =
        update { it.copy(installed = true) }

    fun onPackageRemoved(): SmartspaceContent =
        update {
            it.copy(
                installed = false,
                permissionGranted = false,
                snapshotPresent = false,
                fontPresent = false,
            )
        }

    private inline fun update(transform: (BitweatherAvailability) -> BitweatherAvailability): SmartspaceContent {
        conditions = transform(conditions)
        content = targetFor(conditions)
        return content
    }

    private companion object {
        fun targetFor(conditions: BitweatherAvailability): SmartspaceContent =
            if (conditions.bitweatherActive) {
                SmartspaceContent.BITWEATHER
            } else {
                SmartspaceContent.ORIGINAL
            }
    }
}
