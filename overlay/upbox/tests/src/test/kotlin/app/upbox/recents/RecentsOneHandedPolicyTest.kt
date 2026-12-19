package app.upbox.recents

import app.upbox.recents.model.RecentsErgonomicsConfig
import app.upbox.recents.model.RecentsOneHandedMode
import app.upbox.recents.model.RecentsOneHandedPolicy
import app.upbox.recents.model.RecentsSwipeDownAction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecentsOneHandedPolicyTest {

    @Test
    fun `off mode is never active`() {
        assertFalse(RecentsOneHandedPolicy.isActive(RecentsOneHandedMode.OFF, true))
        assertFalse(RecentsOneHandedPolicy.isActive(RecentsOneHandedMode.OFF, false))
    }

    @Test
    fun `auto mode follows the Android one handed setting`() {
        assertTrue(RecentsOneHandedPolicy.isActive(RecentsOneHandedMode.AUTO, true))
        assertFalse(RecentsOneHandedPolicy.isActive(RecentsOneHandedMode.AUTO, false))
    }

    @Test
    fun `always mode is active regardless of the Android setting`() {
        assertTrue(RecentsOneHandedPolicy.isActive(RecentsOneHandedMode.ALWAYS, true))
        assertTrue(RecentsOneHandedPolicy.isActive(RecentsOneHandedMode.ALWAYS, false))
    }

    @Test
    fun `defaults and offset range are clamped`() {
        val config = RecentsErgonomicsConfig()
        assertEquals(RecentsOneHandedMode.OFF, config.oneHandedMode)
        assertEquals(RecentsOneHandedPolicy.DEFAULT_OFFSET_DP, config.oneHandedOffsetDp)
        assertEquals(RecentsSwipeDownAction.OFF, config.swipeDownAction)
        assertEquals(64, RecentsOneHandedPolicy.DEFAULT_OFFSET_DP)
        assertEquals(0, RecentsOneHandedPolicy.clampOffsetDp(-20))
        assertEquals(140, RecentsOneHandedPolicy.clampOffsetDp(200))
        assertEquals(72, RecentsOneHandedPolicy.clampOffsetDp(72))
    }

    @Test
    fun `translation is zero for off mode and zero overview progress`() {
        assertEquals(
            0f,
            RecentsOneHandedPolicy.resolveTranslationY(
                mode = RecentsOneHandedMode.OFF,
                systemOneHandedActive = true,
                offsetDp = 140,
                density = 2f,
                taskBottomPx = 1000,
                actionBarTopPx = 2000,
                safeBottomPx = 2400,
            ),
        )
        assertEquals(
            0f,
            RecentsOneHandedPolicy.resolveTranslationY(
                mode = RecentsOneHandedMode.ALWAYS,
                systemOneHandedActive = false,
                offsetDp = 64,
                density = 2f,
                taskBottomPx = 1000,
                actionBarTopPx = 2000,
                safeBottomPx = 2400,
                overviewProgress = 0f,
            ),
        )
    }

    @Test
    fun `translation clamps to the gap above the bottom action bar`() {
        val max = RecentsOneHandedPolicy.maxAllowedOffsetPx(
            taskBottomPx = 1000,
            actionBarTopPx = 1100,
            safeBottomPx = 2000,
            gapPx = 20,
        )
        assertEquals(80f, max)
        assertEquals(
            80f,
            RecentsOneHandedPolicy.resolveTranslationY(
                mode = RecentsOneHandedMode.ALWAYS,
                systemOneHandedActive = true,
                offsetDp = 140,
                density = 2f,
                taskBottomPx = 1000,
                actionBarTopPx = 1100,
                safeBottomPx = 2000,
                gapPx = 20,
            ),
        )
    }

    @Test
    fun `translation clamps to the safe bottom bound`() {
        assertEquals(
            70f,
            RecentsOneHandedPolicy.resolveTranslationY(
                mode = RecentsOneHandedMode.AUTO,
                systemOneHandedActive = true,
                offsetDp = 64,
                density = 2f,
                taskBottomPx = 1000,
                actionBarTopPx = 5000,
                safeBottomPx = 1080,
                gapPx = 10,
            ),
        )
    }

    @Test
    fun `translation never goes negative when already at the action bar`() {
        assertEquals(
            0f,
            RecentsOneHandedPolicy.resolveTranslationY(
                mode = RecentsOneHandedMode.ALWAYS,
                systemOneHandedActive = true,
                offsetDp = 64,
                density = 2f,
                taskBottomPx = 1200,
                actionBarTopPx = 1100,
                safeBottomPx = 2000,
            ),
        )
    }

    @Test
    fun `translation scales smoothly with overview progress`() {
        assertEquals(
            32f,
            RecentsOneHandedPolicy.resolveTranslationY(
                mode = RecentsOneHandedMode.ALWAYS,
                systemOneHandedActive = false,
                offsetDp = 64,
                density = 1f,
                taskBottomPx = 1000,
                actionBarTopPx = 2000,
                safeBottomPx = 3000,
                overviewProgress = 0.5f,
            ),
        )
        assertEquals(
            64f,
            RecentsOneHandedPolicy.resolveTranslationY(
                mode = RecentsOneHandedMode.AUTO,
                systemOneHandedActive = true,
                offsetDp = 64,
                density = 1f,
                taskBottomPx = 1000,
                actionBarTopPx = 2000,
                safeBottomPx = 3000,
                overviewProgress = 1.5f,
            ),
        )
    }
}
