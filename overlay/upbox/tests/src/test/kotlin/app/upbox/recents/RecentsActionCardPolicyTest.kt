package app.upbox.recents

import app.upbox.recents.model.RecentsActionCardPolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RecentsActionCardPolicyTest {
    @Test
    fun `the row uses the card at rest, also without a focused one`() {
        assertEquals("resting", RecentsActionCardPolicy.pick(false, null, "resting"))
    }

    @Test
    fun `after scrolling the row does not go back to the focused card`() {
        assertEquals("resting", RecentsActionCardPolicy.pick(false, "focused", "resting"))
    }

    @Test
    fun `the tablet grid uses its large card first`() {
        assertEquals("focused", RecentsActionCardPolicy.pick(true, "focused", "resting"))
        assertEquals("resting", RecentsActionCardPolicy.pick(true, null, "resting"))
    }

    @Test
    fun `no card at rest means no card`() {
        assertNull(RecentsActionCardPolicy.pick(false, "focused", null))
        assertNull(RecentsActionCardPolicy.pick<String>(true, null, null))
    }
}
