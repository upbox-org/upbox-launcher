/*
 * upbox-launcher: thresholds shared by per-item swipe actions and folder cover mode.
 * Pure Kotlin so tap, swipe and drag/long-press disambiguation can be tested on the JVM.
 */

package app.upbox.actions.model

import kotlin.math.abs

/**
 * Mirrors the thresholds of Lawnchair's DirectionalGestureListener used by icons, dock icons and
 * cover-mode folders: a fling needs more than 100 px displacement and more than 100 px/s
 * velocity. A tap stays below those thresholds, and a long press starts drag & drop (the
 * GestureDetector suppresses onFling after a long press).
 */
object ItemSwipeDisambiguation {
    const val MIN_DISPLACEMENT_PX = 100f
    const val MIN_VELOCITY_PX_PER_SECOND = 100f
    const val LONG_PRESS_TIMEOUT_MS = 500L

    enum class Outcome { NONE, SWIPE_UP, SWIPE_DOWN, SWIPE_LEFT, SWIPE_RIGHT }

    @JvmStatic
    fun reactsToSwipe(diff: Float, velocity: Float): Boolean =
        abs(diff) > MIN_DISPLACEMENT_PX && abs(velocity) > MIN_VELOCITY_PX_PER_SECOND

    @JvmStatic
    fun isSwipeUp(diffY: Float, velocityY: Float): Boolean =
        diffY < 0f && reactsToSwipe(diffY, velocityY)

    /**
     * Pure decision used by tests: long press/drag wins over any fling; otherwise the dominant
     * axis decides when displacement and velocity pass the shared thresholds. Taps and slow drags
     * return [Outcome.NONE], leaving the touch to the normal click/long-press/drag handling.
     */
    @JvmStatic
    fun classify(
        diffX: Float,
        diffY: Float,
        velocityX: Float,
        velocityY: Float,
        longPressTriggered: Boolean = false,
    ): Outcome {
        if (longPressTriggered) return Outcome.NONE
        return if (abs(diffY) >= abs(diffX)) {
            when {
                reactsToSwipe(diffY, velocityY) && diffY < 0f -> Outcome.SWIPE_UP
                reactsToSwipe(diffY, velocityY) && diffY > 0f -> Outcome.SWIPE_DOWN
                else -> Outcome.NONE
            }
        } else {
            when {
                reactsToSwipe(diffX, velocityX) && diffX < 0f -> Outcome.SWIPE_LEFT
                reactsToSwipe(diffX, velocityX) && diffX > 0f -> Outcome.SWIPE_RIGHT
                else -> Outcome.NONE
            }
        }
    }
}

/** SharedPreferences key names for the new per-item swipe settings. */
object ItemSwipeSettings {
    const val ITEM_PREFIX = "upbox_item_swipe_up_"
    const val HINT_ENABLED_KEY = "upbox_swipe_hint_enabled"

    fun itemKey(componentKey: String): String = ITEM_PREFIX + componentKey
}
