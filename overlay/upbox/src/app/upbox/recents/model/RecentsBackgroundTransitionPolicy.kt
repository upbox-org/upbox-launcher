package app.upbox.recents.model

/** Launcher/Recents states that are relevant for the custom Recents background. */
enum class RecentsBackgroundState {
    HOME,
    BACKGROUND_APP,
    OVERVIEW,
    ALL_APPS,
    OTHER,
}

/** Transitions that drive the custom Recents background layer. */
enum class RecentsBackgroundTransition {
    /** Home, App Drawer or any other non-Recents state at rest. */
    INACTIVE,

    /** Settled Overview / Recents state. */
    RECENTS,

    /** Home -> Overview, [progress] is the Overview progress 0..1. */
    HOME_TO_RECENTS,

    /** Overview -> Home, [progress] is the Overview progress 1..0. */
    RECENTS_TO_HOME,

    /** App (BACKGROUND_APP) -> Overview, active immediately on frame 1. */
    APP_TO_RECENTS,

    /** Overview -> app launch, stays active until the launch settles. */
    RECENTS_TO_APP,

    /** Live swipe-up gesture from an app, active immediately on frame 1. */
    LIVE_SWIPE_UP_FROM_APP,

    /** Live Overview gesture from Home, tracks Overview progress 0..1. */
    LIVE_SWIPE_UP_FROM_HOME,
}

/** Custom Recents background inputs relevant to a transition. */
data class RecentsBackgroundStyle(
    val customBackgroundImageEnabled: Boolean = false,
    val imageAvailable: Boolean = true,
    val customBlurEnabled: Boolean = false,
    val blurStrengthPercent: Int = RecentsBackgroundPolicy.DEFAULT_BLUR_STRENGTH,
    val customOpacityEnabled: Boolean = false,
    val customOpacity: Float = 0.5f,
)

/** Resolved per-frame values for the custom Recents background layer. */
data class RecentsBackgroundTransitionResult(
    val active: Boolean,
    val intensity: Float,
    val imageAlpha: Float,
    val scrimOpacityOverride: Float?,
    val blurOverride: Float?,
)

/**
 * Pure transition policy for the custom Recents background image, opacity and blur.
 *
 * [RecentsBackgroundTransitionResult.imageAlpha] is the target alpha for the custom image layer.
 * [RecentsBackgroundTransitionResult.scrimOpacityOverride] and [blurOverride] are non-null only
 * while the corresponding custom option is enabled and a Recents transition owns the background;
 * a null override means the stock scrim/blur value stays untouched. 0% opacity and 0% blur are
 * represented as explicit 0f overrides, never as "not set".
 */
object RecentsBackgroundTransitionPolicy {
    @JvmStatic
    fun transitionFor(
        from: RecentsBackgroundState,
        to: RecentsBackgroundState,
    ): RecentsBackgroundTransition = when {
        from == to && to == RecentsBackgroundState.OVERVIEW ->
            RecentsBackgroundTransition.RECENTS
        from == RecentsBackgroundState.HOME && to == RecentsBackgroundState.OVERVIEW ->
            RecentsBackgroundTransition.HOME_TO_RECENTS
        from == RecentsBackgroundState.OVERVIEW && to == RecentsBackgroundState.HOME ->
            RecentsBackgroundTransition.RECENTS_TO_HOME
        from == RecentsBackgroundState.BACKGROUND_APP && to == RecentsBackgroundState.OVERVIEW ->
            RecentsBackgroundTransition.APP_TO_RECENTS
        from == RecentsBackgroundState.OVERVIEW && to == RecentsBackgroundState.BACKGROUND_APP ->
            RecentsBackgroundTransition.RECENTS_TO_APP
        // ALL_APPS and every other non-Recents state stay strictly inactive.
        else -> RecentsBackgroundTransition.INACTIVE
    }

    @JvmStatic
    fun resolve(
        transition: RecentsBackgroundTransition,
        progress: Float = 1f,
        style: RecentsBackgroundStyle = RecentsBackgroundStyle(),
    ): RecentsBackgroundTransitionResult {
        val clampedProgress = progress.coerceIn(0f, 1f)
        val managed = transition != RecentsBackgroundTransition.INACTIVE
        val immediate = when (transition) {
            RecentsBackgroundTransition.RECENTS,
            RecentsBackgroundTransition.APP_TO_RECENTS,
            RecentsBackgroundTransition.RECENTS_TO_APP,
            RecentsBackgroundTransition.LIVE_SWIPE_UP_FROM_APP,
            -> true
            else -> false
        }
        val animated = when (transition) {
            RecentsBackgroundTransition.HOME_TO_RECENTS,
            RecentsBackgroundTransition.RECENTS_TO_HOME,
            RecentsBackgroundTransition.LIVE_SWIPE_UP_FROM_HOME,
            -> true
            else -> false
        }
        val intensity = when {
            !managed -> 0f
            immediate -> 1f
            animated -> clampedProgress
            else -> 0f
        }
        val active = managed && intensity > 0f
        val imageAlpha = if (
            style.customBackgroundImageEnabled && style.imageAvailable
        ) {
            intensity
        } else {
            0f
        }
        val scrimOpacityOverride = if (style.customOpacityEnabled && managed) {
            style.customOpacity.coerceIn(0f, 1f) * intensity
        } else {
            null
        }
        val blurOverride = if (style.customBlurEnabled && managed) {
            RecentsBackgroundPolicy.blurScale(true, style.blurStrengthPercent) * intensity
        } else {
            null
        }
        return RecentsBackgroundTransitionResult(
            active = active,
            intensity = intensity,
            imageAlpha = imageAlpha,
            scrimOpacityOverride = scrimOpacityOverride,
            blurOverride = blurOverride,
        )
    }

    /** Convenience resolver for a state-to-state transition. */
    @JvmStatic
    fun resolveStateTransition(
        from: RecentsBackgroundState,
        to: RecentsBackgroundState,
        progress: Float,
        style: RecentsBackgroundStyle,
    ): RecentsBackgroundTransitionResult = resolve(
        transition = transitionFor(from, to),
        progress = progress,
        style = style,
    )
}
