package app.upbox.recents.model

/** Parsed Android component string (package/class). */
data class ConfiguredRecentsComponent(
    val packageName: String,
    val className: String,
)

/**
 * Evaluates the non-root Recents provider checks in priority order:
 * system config_recentsComponentName package, MANAGE_ACTIVITY_TASKS, Quickstep enabled.
 */
object RecentsProviderEvaluator {
    fun evaluate(
        configuredComponentName: String?,
        packageName: String,
        permissionGranted: Boolean,
        recentsEnabled: Boolean,
    ): RecentsProviderStatus {
        val parsed = parseComponent(configuredComponentName)
        val overlayMatches = parsed != null &&
            packageName.isNotEmpty() &&
            parsed.packageName == packageName
        val state = when {
            !overlayMatches -> RecentsProviderState.OVERLAY_MISSING
            !permissionGranted -> RecentsProviderState.PERMISSION_MISSING
            !recentsEnabled -> RecentsProviderState.SERVICE_INACTIVE
            else -> RecentsProviderState.ACTIVE
        }
        return RecentsProviderStatus(
            state = state,
            configuredComponentName = configuredComponentName?.takeIf { it.isNotBlank() },
            permissionGranted = permissionGranted,
            recentsEnabled = recentsEnabled,
        )
    }

    /** Parses package/class, package/.Class and package/short.Class; null if malformed or empty. */
    fun parseComponent(raw: String?): ConfiguredRecentsComponent? {
        if (raw.isNullOrEmpty()) return null
        if (raw.any { it.isWhitespace() }) return null
        val slash = raw.indexOf('/')
        if (slash <= 0 || slash != raw.lastIndexOf('/') || slash == raw.lastIndex) return null
        val pkg = raw.substring(0, slash)
        if (!isValidPackage(pkg)) return null
        val rawClass = raw.substring(slash + 1)
        if (rawClass == "." || rawClass.endsWith(".")) return null
        val cls = if (rawClass.startsWith(".")) pkg + rawClass else rawClass
        if (!isValidClassName(cls)) return null
        return ConfiguredRecentsComponent(pkg, cls)
    }

    private fun isValidPackage(value: String): Boolean =
        value.split('.').all { segment ->
            segment.isNotEmpty() && segment.all { it.isLetterOrDigit() || it == '_' }
        }

    private fun isValidClassName(value: String): Boolean =
        value.isNotEmpty() &&
            !value.startsWith(".") &&
            !value.endsWith(".") &&
            !value.contains("..") &&
            value.all { it.isLetterOrDigit() || it == '.' || it == '_' || it == '$' }
}
