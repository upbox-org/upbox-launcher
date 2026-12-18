package app.upbox.recents

import app.upbox.recents.model.RecentsActionButtonPolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecentsActionButtonPolicyTest {

    @Test
    fun `thumbnail actions are gated by scrolling rotation and thumbnail flags`() {
        assertTrue(RecentsActionButtonPolicy.isThumbnailActionEnabled(0))
        assertFalse(
            RecentsActionButtonPolicy.isThumbnailActionEnabled(
                RecentsActionButtonPolicy.DISABLED_SCROLLING,
            ),
        )
        assertFalse(
            RecentsActionButtonPolicy.isThumbnailActionEnabled(
                RecentsActionButtonPolicy.DISABLED_ROTATED,
            ),
        )
        assertFalse(
            RecentsActionButtonPolicy.isThumbnailActionEnabled(
                RecentsActionButtonPolicy.DISABLED_NO_THUMBNAIL,
            ),
        )
        assertFalse(
            RecentsActionButtonPolicy.isThumbnailActionEnabled(
                RecentsActionButtonPolicy.DISABLED_SCROLLING or
                    RecentsActionButtonPolicy.DISABLED_NO_THUMBNAIL,
            ),
        )
    }

    @Test
    fun `lock and clear all stay independent of thumbnail and rotation flags`() {
        assertTrue(RecentsActionButtonPolicy.isLockEnabled(true))
        assertFalse(RecentsActionButtonPolicy.isLockEnabled(false))
        assertTrue(RecentsActionButtonPolicy.isClearAllEnabled(true))
        assertFalse(RecentsActionButtonPolicy.isClearAllEnabled(false))
    }

    @Test
    fun `thumbnail bind clears stale no-thumbnail and scrolling flags`() {
        val stale = RecentsActionButtonPolicy.DISABLED_NO_THUMBNAIL or
            RecentsActionButtonPolicy.DISABLED_SCROLLING
        val bound = RecentsActionButtonPolicy.forFocusedTask(
            disabledFlags = stale,
            hasThumbnail = true,
            rotated = false,
            settled = true,
        )
        assertTrue(RecentsActionButtonPolicy.isThumbnailActionEnabled(bound))
        assertEquals(0, bound)
    }

    @Test
    fun `focused task flags track rotation and missing thumbnails before settle`() {
        val missing = RecentsActionButtonPolicy.forFocusedTask(
            disabledFlags = 0,
            hasThumbnail = false,
            rotated = true,
            settled = false,
        )
        assertEquals(
            RecentsActionButtonPolicy.DISABLED_NO_THUMBNAIL or
                RecentsActionButtonPolicy.DISABLED_ROTATED,
            missing,
        )

        val unrotatedWithThumbnail = RecentsActionButtonPolicy.forFocusedTask(
            disabledFlags = missing,
            hasThumbnail = true,
            rotated = false,
            settled = false,
        )
        assertEquals(0, unrotatedWithThumbnail)

        val settledScrolling = RecentsActionButtonPolicy.forFocusedTask(
            disabledFlags = RecentsActionButtonPolicy.DISABLED_SCROLLING,
            hasThumbnail = true,
            rotated = false,
            settled = true,
        )
        assertEquals(0, settledScrolling)
    }
}
