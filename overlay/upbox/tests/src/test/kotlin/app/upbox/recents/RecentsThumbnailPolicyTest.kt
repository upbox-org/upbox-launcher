package app.upbox.recents

import app.upbox.recents.model.RecentsThumbnailPolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecentsThumbnailPolicyTest {
    @Test
    fun `the pauses between two requests grow and there are only a few`() {
        val pauses = RecentsThumbnailPolicy.RETRY_PAUSES_MS
        assertEquals(pauses.sorted().distinct(), pauses)
        assertTrue(pauses.size in 3..6)
        assertTrue(pauses.sum() <= 10_000)
    }

    @Test
    fun `the system may take a new picture only after plain requests`() {
        assertFalse(RecentsThumbnailPolicy.mayCapture(0))
        assertTrue(RecentsThumbnailPolicy.mayCapture(RecentsThumbnailPolicy.RETRY_PAUSES_MS.lastIndex))
    }

    @Test
    fun `a card without a picture gets the plate`() {
        assertTrue(needsPlate(backgroundKnown = true))
        assertTrue(needsPlate(backgroundKnown = false))
        assertTrue(needsPlate(backgroundKnown = true, runningTask = true))
    }

    @Test
    fun `the plate never covers a picture or the live app`() {
        assertFalse(needsPlate(snapshotShown = true))
        assertFalse(needsPlate(liveTileShown = true, runningTask = true))
        assertFalse(needsPlate(backgroundKnown = false, runningTask = true))
    }

    @Test
    fun `the plate is opaque and falls back to the colour of the theme`() {
        assertEquals(0xFF102030.toInt(), RecentsThumbnailPolicy.plateColor(0x00102030, 0x12345678))
        assertEquals(0xFF345678.toInt(), RecentsThumbnailPolicy.plateColor(0, 0x12345678))
    }

    private fun needsPlate(
        snapshotShown: Boolean = false,
        liveTileShown: Boolean = false,
        backgroundKnown: Boolean = true,
        runningTask: Boolean = false,
    ) = RecentsThumbnailPolicy.needsPlate(snapshotShown, liveTileShown, backgroundKnown, runningTask)
}
