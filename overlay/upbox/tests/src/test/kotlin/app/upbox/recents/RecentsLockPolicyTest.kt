package app.upbox.recents

import app.upbox.recents.model.RecentsLockPolicy
import kotlin.test.Test
import kotlin.test.assertEquals

class RecentsLockPolicyTest {
    @Test
    fun `a single app changes its state`() {
        assertEquals(listOf(true), RecentsLockPolicy.toggle(listOf(false)))
        assertEquals(listOf(false), RecentsLockPolicy.toggle(listOf(true)))
    }

    @Test
    fun `a split pair locks its first app`() {
        assertEquals(listOf(true, false), RecentsLockPolicy.toggle(listOf(false, false)))
    }

    @Test
    fun `a split pair is unlocked completely, whichever app was locked`() {
        for (pair in listOf(listOf(true, false), listOf(false, true), listOf(true, true))) {
            assertEquals(true, RecentsLockPolicy.isLocked(pair))
            assertEquals(listOf(false, false), RecentsLockPolicy.toggle(pair))
        }
    }

    @Test
    fun `a card without an app stays unlocked`() {
        assertEquals(emptyList(), RecentsLockPolicy.toggle(emptyList()))
        assertEquals(false, RecentsLockPolicy.isLocked(emptyList()))
    }
}
