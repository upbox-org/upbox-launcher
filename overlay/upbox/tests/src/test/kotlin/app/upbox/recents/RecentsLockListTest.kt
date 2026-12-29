package app.upbox.recents

import app.upbox.recents.model.RecentsLockList
import java.util.Collections
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RecentsLockListTest {
    private val clock = "{org.clock/.Main#0}"
    private val work = "{org.mail/org.mail.ui.Start\$Alias#10}"

    @Test
    fun `the first lock of a fresh install has a set it can go into`() {
        for (stored in listOf(null, emptySet(), Collections.emptySet<String>())) {
            val locks = RecentsLockList.copyOf(stored)
            assertTrue(locks.isEmpty())
            locks.add(clock)
            assertEquals(setOf(clock), locks)
        }
    }

    @Test
    fun `stored locks come back and changes stay away from the stored set`() {
        val stored = Collections.unmodifiableSet(setOf(clock, work))
        val locks = RecentsLockList.copyOf(stored)
        assertEquals(setOf(clock, work), locks)
        locks.remove(clock)
        assertEquals(setOf(clock, work), stored)
    }

    @Test
    fun `damaged entries are left out`() {
        val stored = setOf("", "#", "{org.clock/.Main", "{org.clock/.Main#}", "org.clock", clock)
        assertEquals(setOf(clock), RecentsLockList.copyOf(stored))
    }

    @Test
    fun `the system setting is split into whole entries`() {
        assertEquals(setOf(clock, work), RecentsLockList.fromSetting(clock + work))
        assertEquals(setOf(clock), RecentsLockList.fromSetting("$clock{org.mail/"))
        assertEquals(emptySet(), RecentsLockList.fromSetting(null))
        assertEquals(emptySet(), RecentsLockList.fromSetting("done"))
    }
}
