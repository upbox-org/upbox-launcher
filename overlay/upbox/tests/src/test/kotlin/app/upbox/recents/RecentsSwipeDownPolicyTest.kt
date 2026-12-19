package app.upbox.recents

import app.upbox.recents.model.RecentsSwipeDownAction
import app.upbox.recents.model.RecentsSwipeDownPolicy
import app.upbox.recents.model.RecentsSwipeDragKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecentsSwipeDownPolicyTest {

    @Test
    fun `drag classification separates down up horizontal and below slop`() {
        assertEquals(
            RecentsSwipeDragKind.NONE,
            RecentsSwipeDownPolicy.classifyDrag(5f, 5f, 10f),
        )
        assertEquals(
            RecentsSwipeDragKind.DOWNWARD,
            RecentsSwipeDownPolicy.classifyDrag(10f, 50f, 10f),
        )
        assertEquals(
            RecentsSwipeDragKind.UPWARD,
            RecentsSwipeDownPolicy.classifyDrag(10f, -50f, 10f),
        )
        assertEquals(
            RecentsSwipeDragKind.HORIZONTAL,
            RecentsSwipeDownPolicy.classifyDrag(50f, 10f, 10f),
        )
        assertEquals(
            RecentsSwipeDragKind.HORIZONTAL,
            RecentsSwipeDownPolicy.classifyDrag(-50f, -20f, 10f),
        )
    }

    @Test
    fun `pull threshold returns configured action only after crossing`() {
        val threshold = 168f
        assertEquals(
            RecentsSwipeDownAction.OFF,
            RecentsSwipeDownPolicy.actionToTrigger(
                RecentsSwipeDownAction.LOCK_TOGGLE,
                threshold - 1f,
                threshold,
            ),
        )
        assertEquals(
            RecentsSwipeDownAction.LOCK_TOGGLE,
            RecentsSwipeDownPolicy.actionToTrigger(
                RecentsSwipeDownAction.LOCK_TOGGLE,
                threshold,
                threshold,
            ),
        )
        assertEquals(
            RecentsSwipeDownAction.SPLIT_SCREEN,
            RecentsSwipeDownPolicy.actionToTrigger(
                RecentsSwipeDownAction.SPLIT_SCREEN,
                threshold + 25f,
                threshold,
            ),
        )
        assertEquals(
            RecentsSwipeDownAction.OFF,
            RecentsSwipeDownPolicy.actionToTrigger(
                RecentsSwipeDownAction.OFF,
                threshold * 4f,
                threshold,
            ),
        )
    }

    @Test
    fun `threshold must be positive and action must not be off`() {
        assertFalse(RecentsSwipeDownPolicy.isPastThreshold(100f, 0f))
        assertFalse(RecentsSwipeDownPolicy.shouldTrigger(RecentsSwipeDownAction.OFF, 500f, 100f))
        assertFalse(RecentsSwipeDownPolicy.shouldTrigger(RecentsSwipeDownAction.LOCK_TOGGLE, -5f, 100f))
        assertTrue(RecentsSwipeDownPolicy.shouldTrigger(RecentsSwipeDownAction.SPLIT_SCREEN, 100f, 100f))
    }

    @Test
    fun `damped pull is light capped and non negative`() {
        assertEquals(0f, RecentsSwipeDownPolicy.dampedPullPx(-10f, 90f))
        assertEquals(0f, RecentsSwipeDownPolicy.dampedPullPx(10f, 0f))
        assertEquals(3.5f, RecentsSwipeDownPolicy.dampedPullPx(10f, 90f))
        assertEquals(90f, RecentsSwipeDownPolicy.dampedPullPx(1000f, 90f))
        assertEquals(10f, RecentsSwipeDownPolicy.dampedPullPx(10f, 90f, resistance = 2f))
        assertEquals(0f, RecentsSwipeDownPolicy.dampedPullPx(10f, 90f, resistance = -1f))
    }

    @Test
    fun `storage keys round trip and unknown values fall back to off`() {
        for (action in RecentsSwipeDownAction.entries) {
            assertEquals(
                action,
                RecentsSwipeDownAction.fromStorageKey(action.storageKey),
            )
        }
        assertEquals(RecentsSwipeDownAction.OFF, RecentsSwipeDownAction.fromStorageKey(null))
        assertEquals(RecentsSwipeDownAction.OFF, RecentsSwipeDownAction.fromStorageKey("unknown"))
    }
}
