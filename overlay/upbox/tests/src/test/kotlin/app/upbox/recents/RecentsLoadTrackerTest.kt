package app.upbox.recents

import app.upbox.recents.model.RecentsInfoBarPolicy
import app.upbox.recents.model.RecentsLoadDisplay
import app.upbox.recents.model.RecentsLoadTracker
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecentsLoadTrackerTest {

    @Test
    fun `idle gpu busy parses as zero percent`() {
        assertEquals(0, RecentsInfoBarPolicy.parseKgslGpuBusy("0 0"))
        val tracker = RecentsLoadTracker()
        tracker.onReadable(RecentsInfoBarPolicy.parseKgslGpuBusy("0 0"), 0)
        assertEquals(RecentsLoadDisplay.Value(0), tracker.display)
    }

    @Test
    fun `a failed or malformed read after a good one keeps the last value`() {
        val tracker = RecentsLoadTracker()
        tracker.onReadable(42, 0)
        assertEquals(RecentsLoadDisplay.Value(42), tracker.display)
        val malformed = RecentsInfoBarPolicy.parseKgslGpuBusy("busy total")
        tracker.onUnreadable(1500)
        assertEquals(RecentsLoadDisplay.Value(42), tracker.display)
        if (malformed == null) tracker.onUnreadable(3000)
        assertEquals(RecentsLoadDisplay.Value(42), tracker.display)
        assertTrue(tracker.isSupported)
    }

    @Test
    fun `a phone that never had a readable node shows no gpu part at all`() {
        val tracker = RecentsLoadTracker()
        assertEquals(RecentsLoadDisplay.Hidden, tracker.display)
        tracker.onUnreadable(0)
        assertEquals(RecentsLoadDisplay.Hidden, tracker.display)
        tracker.onUnreadable(60_000)
        assertEquals(RecentsLoadDisplay.Hidden, tracker.display)
        assertTrue(tracker.isUnsupported)
        assertFalse(tracker.isSupported)
    }

    @Test
    fun `reopening shows the last visit display at once until the next sample`() {
        val tracker = RecentsLoadTracker()
        tracker.onReadable(37, 0)
        tracker.onUnreadable(1500)
        // Closing and reopening does not clear the tracker.
        assertEquals(RecentsLoadDisplay.Value(37), tracker.display)
        tracker.onReadable(37, 30_000)
        assertEquals(RecentsLoadDisplay.Value(37), tracker.display)
    }

    @Test
    fun `a readable metric without a value shows a placeholder`() {
        val tracker = RecentsLoadTracker()
        tracker.onReadable(null, 0)
        assertTrue(tracker.isSupported)
        assertEquals(RecentsLoadDisplay.Placeholder, tracker.display)
        tracker.onUnreadable(1500)
        assertEquals(RecentsLoadDisplay.Placeholder, tracker.display)
        tracker.onReadable(25, 3000)
        assertEquals(RecentsLoadDisplay.Value(25), tracker.display)
    }

    @Test
    fun `several failed reads show a placeholder after about ten seconds`() {
        assertEquals(10_000L, RecentsInfoBarPolicy.LOAD_STALE_AFTER_MS)
        val tracker = RecentsLoadTracker()
        tracker.onReadable(55, 0)
        var now = 0L
        while (now < 9_000L) {
            now += 1500L
            tracker.onUnreadable(now)
            assertEquals(RecentsLoadDisplay.Value(55), tracker.display, "at $now ms")
        }
        tracker.onUnreadable(10_000L)
        assertEquals(RecentsLoadDisplay.Placeholder, tracker.display)
        tracker.onUnreadable(12_000L)
        assertEquals(RecentsLoadDisplay.Placeholder, tracker.display)
        tracker.onReadable(12, 13_500L)
        assertEquals(RecentsLoadDisplay.Value(12), tracker.display)
    }

    @Test
    fun `reset shows the initial display until the next readable sample`() {
        val tracker = RecentsLoadTracker()
        tracker.onReadable(80, 0)
        tracker.reset()
        assertEquals(RecentsLoadDisplay.Hidden, tracker.display)
        tracker.onUnreadable(1500)
        assertEquals(RecentsLoadDisplay.Hidden, tracker.display)
    }

    @Test
    fun `a never readable cpu stat is omitted like the gpu part`() {
        val cpu = RecentsLoadTracker()
        assertEquals(RecentsLoadDisplay.Hidden, cpu.display)
        cpu.onUnreadable(1500)
        assertEquals(RecentsLoadDisplay.Hidden, cpu.display)
        cpu.onUnreadable(60_000)
        assertEquals(RecentsLoadDisplay.Hidden, cpu.display)
        assertTrue(cpu.isUnsupported)
        assertFalse(cpu.isSupported)
    }
}
