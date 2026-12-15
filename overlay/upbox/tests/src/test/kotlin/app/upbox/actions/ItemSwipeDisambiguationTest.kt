package app.upbox.actions

import app.upbox.actions.model.ItemSwipeDisambiguation
import app.upbox.actions.model.ItemSwipeDisambiguation.Outcome
import app.upbox.actions.model.ItemSwipeSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ItemSwipeDisambiguationTest {

    @Test
    fun `fast upward fling past thresholds is a swipe up`() {
        assertEquals(Outcome.SWIPE_UP, ItemSwipeDisambiguation.classify(0f, -120f, 0f, -900f))
        assertTrue(ItemSwipeDisambiguation.isSwipeUp(-101f, -101f))
        assertTrue(ItemSwipeDisambiguation.reactsToSwipe(-500f, -500f))
    }

    @Test
    fun `tap stays a tap and runs no swipe action`() {
        assertEquals(Outcome.NONE, ItemSwipeDisambiguation.classify(4f, -6f, 10f, -20f))
        assertEquals(Outcome.NONE, ItemSwipeDisambiguation.classify(0f, 0f, 0f, 0f))
        assertFalse(ItemSwipeDisambiguation.isSwipeUp(-20f, -900f))
    }

    @Test
    fun `long press and drag win over a fling`() {
        assertEquals(
            Outcome.NONE,
            ItemSwipeDisambiguation.classify(0f, -500f, 0f, -2000f, longPressTriggered = true),
        )
        // Slow drag below the velocity threshold is not a swipe either.
        assertEquals(Outcome.NONE, ItemSwipeDisambiguation.classify(0f, -300f, 0f, 80f))
        // Short fast movement below displacement threshold is not a swipe.
        assertEquals(Outcome.NONE, ItemSwipeDisambiguation.classify(0f, -80f, 0f, -1200f))
    }

    @Test
    fun `thresholds are strict and match the documented values`() {
        assertEquals(100f, ItemSwipeDisambiguation.MIN_DISPLACEMENT_PX)
        assertEquals(100f, ItemSwipeDisambiguation.MIN_VELOCITY_PX_PER_SECOND)
        assertFalse(ItemSwipeDisambiguation.reactsToSwipe(100f, 1000f))
        assertFalse(ItemSwipeDisambiguation.reactsToSwipe(1000f, 100f))
        assertTrue(ItemSwipeDisambiguation.reactsToSwipe(101f, 101f))
    }

    @Test
    fun `other directions classify on the dominant axis`() {
        assertEquals(Outcome.SWIPE_LEFT, ItemSwipeDisambiguation.classify(-200f, 10f, -900f, 50f))
        assertEquals(Outcome.SWIPE_RIGHT, ItemSwipeDisambiguation.classify(200f, 10f, 900f, 50f))
        assertEquals(Outcome.SWIPE_DOWN, ItemSwipeDisambiguation.classify(10f, 200f, 50f, 900f))
    }

    @Test
    fun `item swipe keys use the upbox prefix and hint defaults off`() {
        assertTrue(ItemSwipeSettings.itemKey("com.example/.Main#0").startsWith("upbox_"))
        assertTrue(ItemSwipeSettings.HINT_ENABLED_KEY.startsWith("upbox_"))
        assertEquals("upbox_swipe_hint_enabled", ItemSwipeSettings.HINT_ENABLED_KEY)
    }
}
