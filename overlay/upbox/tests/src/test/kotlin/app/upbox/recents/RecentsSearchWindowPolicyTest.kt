package app.upbox.recents

import app.upbox.recents.model.RecentsSearchHost
import app.upbox.recents.model.RecentsSearchWindowFlagState
import app.upbox.recents.model.RecentsSearchWindowPolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecentsSearchWindowPolicyTest {
    private val notFocusable = RecentsSearchWindowPolicy.FLAG_NOT_FOCUSABLE
    private val altFocusableIm = RecentsSearchWindowPolicy.FLAG_ALT_FOCUSABLE_IM

    @Test
    fun `flag values match Android window manager constants`() {
        assertEquals(0x00000008, notFocusable)
        assertEquals(0x00000020, RecentsSearchWindowPolicy.FLAG_NOT_TOUCH_MODAL)
        assertEquals(0x00000100, RecentsSearchWindowPolicy.FLAG_LAYOUT_IN_SCREEN)
        assertEquals(0x00020000, altFocusableIm)
        assertEquals(0x01000000, RecentsSearchWindowPolicy.FLAG_HARDWARE_ACCELERATED)
        assertEquals(
            notFocusable or RecentsSearchWindowPolicy.FLAG_NOT_TOUCH_MODAL or
                RecentsSearchWindowPolicy.FLAG_LAYOUT_IN_SCREEN or
                RecentsSearchWindowPolicy.FLAG_HARDWARE_ACCELERATED,
            RecentsSearchWindowPolicy.INITIAL_OVERLAY_FLAGS,
        )
        assertTrue(
            RecentsSearchWindowPolicy.hasNotFocusable(
                RecentsSearchWindowPolicy.INITIAL_OVERLAY_FLAGS,
            ),
        )
        assertFalse(
            RecentsSearchWindowPolicy.hasAltFocusableIm(
                RecentsSearchWindowPolicy.INITIAL_OVERLAY_FLAGS,
            ),
        )
    }

    @Test
    fun `activate clears both IME flags and preserves unrelated flags`() {
        val original = RecentsSearchWindowPolicy.INITIAL_OVERLAY_FLAGS or altFocusableIm
        val (active, state) = RecentsSearchWindowPolicy.activate(original)
        assertTrue(state.isActive)
        assertFalse(RecentsSearchWindowPolicy.hasNotFocusable(active))
        assertFalse(RecentsSearchWindowPolicy.hasAltFocusableIm(active))
        assertTrue(RecentsSearchWindowPolicy.isImeFocusable(active))
        assertEquals(
            RecentsSearchWindowPolicy.FLAG_NOT_TOUCH_MODAL or
                RecentsSearchWindowPolicy.FLAG_LAYOUT_IN_SCREEN or
                RecentsSearchWindowPolicy.FLAG_HARDWARE_ACCELERATED,
            active,
        )
        assertEquals(original, state.savedFlags)
    }

    @Test
    fun `restore returns the exact saved flags for every flag combination`() {
        val unrelated = RecentsSearchWindowPolicy.FLAG_NOT_TOUCH_MODAL or
            RecentsSearchWindowPolicy.FLAG_LAYOUT_IN_SCREEN
        val combinations = listOf(0, notFocusable, altFocusableIm, notFocusable or altFocusableIm)
        for (combination in combinations) {
            val original = unrelated or combination
            val (active, state) = RecentsSearchWindowPolicy.activate(original)
            assertFalse(RecentsSearchWindowPolicy.hasNotFocusable(active))
            assertFalse(RecentsSearchWindowPolicy.hasAltFocusableIm(active))
            assertEquals(unrelated, active)
            assertEquals(original, RecentsSearchWindowPolicy.restore(state))
        }
    }

    @Test
    fun `activating again keeps the first saved flags and restore resets state`() {
        val original = RecentsSearchWindowPolicy.INITIAL_OVERLAY_FLAGS
        val (first, saved) = RecentsSearchWindowPolicy.activate(original)
        val (second, kept) = RecentsSearchWindowPolicy.activate(first, saved)
        assertEquals(first, second)
        assertEquals(original, kept.savedFlags)

        val restored = RecentsSearchWindowPolicy.restore(kept)
        assertNotNull(restored)
        assertEquals(original, restored)
        assertNull(RecentsSearchWindowPolicy.restore(RecentsSearchWindowFlagState()))
    }

    @Test
    fun `addView failure falls back to the in-overlay search field`() {
        assertEquals(
            RecentsSearchHost.OVERLAY_WINDOW,
            RecentsSearchWindowPolicy.hostForAddResult(addSucceeded = true),
        )
        assertEquals(
            RecentsSearchHost.IN_OVERLAY,
            RecentsSearchWindowPolicy.hostForAddResult(addSucceeded = false),
        )
    }

    @Test
    fun `restore without a save does nothing`() {
        assertNull(RecentsSearchWindowPolicy.restore(RecentsSearchWindowFlagState()))
        assertFalse(RecentsSearchWindowFlagState().isActive)
        assertTrue(RecentsSearchWindowFlagState(savedFlags = 0).isActive)
    }
}
