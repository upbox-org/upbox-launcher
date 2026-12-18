package app.upbox.recents

import app.upbox.recents.model.RecentsActionFeedbackPolicy
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecentsActionFeedbackPolicyTest {

    @Test
    fun `screenshot service needs an active proxy and the boot grace window`() {
        assertFalse(RecentsActionFeedbackPolicy.isScreenshotServiceReady(false, 120_000L))
        assertFalse(RecentsActionFeedbackPolicy.isScreenshotServiceReady(true, 0L))
        assertFalse(
            RecentsActionFeedbackPolicy.isScreenshotServiceReady(
                true,
                RecentsActionFeedbackPolicy.SCREENSHOT_BOOT_GRACE_MS - 1L,
            ),
        )
        assertTrue(
            RecentsActionFeedbackPolicy.isScreenshotServiceReady(
                true,
                RecentsActionFeedbackPolicy.SCREENSHOT_BOOT_GRACE_MS,
            ),
        )
        assertTrue(RecentsActionFeedbackPolicy.isScreenshotServiceReady(true, 120_000L))
    }

    @Test
    fun `missing preview is never ready`() {
        assertFalse(RecentsActionFeedbackPolicy.isPreviewReady(false))
        assertTrue(RecentsActionFeedbackPolicy.isPreviewReady(true))
    }
}
