package app.upbox.recents.model

import kotlin.math.abs

/**
 * Swipe-down action executed when a task card is pulled down past the
 * threshold. New actions (for example a preview blur gesture) only need a new
 * enum entry with a stable storage key.
 */
enum class RecentsSwipeDownAction(val storageKey: String) {
    OFF("off"),
    LOCK_TOGGLE("lock_toggle"),
    SPLIT_SCREEN("split_screen"),
    BLUR_PREVIEW("blur_preview");

    companion object {
        @JvmStatic
        fun fromStorageKey(value: String?): RecentsSwipeDownAction =
            entries.firstOrNull { it.storageKey == value } ?: OFF
    }
}

/** Result of classifying a card drag relative to its touch down position. */
enum class RecentsSwipeDragKind {
    NONE,
    DOWNWARD,
    UPWARD,
    HORIZONTAL,
}

/** Pure classification, threshold and damped pull rules for the swipe-down gesture. */
object RecentsSwipeDownPolicy {
    const val DEFAULT_THRESHOLD_DP = 64f
    const val MAX_FEEDBACK_PULL_DP = 36f
    const val PULL_RESISTANCE = 0.35f

    @JvmStatic
    fun classifyDrag(dxPx: Float, dyPx: Float, touchSlopPx: Float): RecentsSwipeDragKind {
        val slop = touchSlopPx.coerceAtLeast(0f)
        val absX = abs(dxPx)
        val absY = abs(dyPx)
        if (absX < slop && absY < slop) return RecentsSwipeDragKind.NONE
        if (absX > absY) return RecentsSwipeDragKind.HORIZONTAL
        return when {
            dyPx > 0f -> RecentsSwipeDragKind.DOWNWARD
            dyPx < 0f -> RecentsSwipeDragKind.UPWARD
            else -> RecentsSwipeDragKind.NONE
        }
    }

    @JvmStatic
    fun isPastThreshold(distancePx: Float, thresholdPx: Float): Boolean =
        thresholdPx > 0f && distancePx >= thresholdPx

    @JvmStatic
    fun shouldTrigger(
        action: RecentsSwipeDownAction,
        distancePx: Float,
        thresholdPx: Float,
    ): Boolean = action != RecentsSwipeDownAction.OFF && isPastThreshold(distancePx, thresholdPx)

    /** Returns the configured action once pulled past the threshold, otherwise OFF. */
    @JvmStatic
    fun actionToTrigger(
        action: RecentsSwipeDownAction,
        distancePx: Float,
        thresholdPx: Float,
    ): RecentsSwipeDownAction =
        if (shouldTrigger(action, distancePx, thresholdPx)) action else RecentsSwipeDownAction.OFF

    /** Light capped resistance while the card is pulled down. */
    @JvmStatic
    fun dampedPullPx(
        distancePx: Float,
        maxPullPx: Float,
        resistance: Float = PULL_RESISTANCE,
    ): Float {
        if (distancePx <= 0f || maxPullPx <= 0f) return 0f
        val clampedResistance = resistance.coerceIn(0f, 1f)
        return (distancePx * clampedResistance).coerceAtMost(maxPullPx)
    }
}
