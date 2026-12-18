package app.upbox.recents

import app.upbox.recents.model.RecentsActionBarLayoutPolicy
import kotlin.test.Test
import kotlin.test.assertEquals

class RecentsActionBarLayoutPolicyTest {

    @Test
    fun `phone taskbar clearance is only applied to present non-tablet taskbar`() {
        assertEquals(
            240,
            RecentsActionBarLayoutPolicy.phoneTaskbarClearancePx(
                isTaskbarPresent = true,
                isTablet = false,
                taskbarHeightPx = 180,
                taskbarBottomMarginPx = 60,
            ),
        )
        assertEquals(
            0,
            RecentsActionBarLayoutPolicy.phoneTaskbarClearancePx(
                isTaskbarPresent = false,
                isTablet = false,
                taskbarHeightPx = 180,
                taskbarBottomMarginPx = 60,
            ),
        )
        assertEquals(
            0,
            RecentsActionBarLayoutPolicy.phoneTaskbarClearancePx(
                isTaskbarPresent = true,
                isTablet = true,
                taskbarHeightPx = 180,
                taskbarBottomMarginPx = 60,
            ),
        )
    }

    @Test
    fun `bottom margin is raised to the taskbar clearance`() {
        assertEquals(240, RecentsActionBarLayoutPolicy.bottomMarginPx(160, 240))
        assertEquals(260, RecentsActionBarLayoutPolicy.bottomMarginPx(260, 240))
    }

    @Test
    fun `task rect shifts up only by the missing clearance`() {
        assertEquals(
            80,
            RecentsActionBarLayoutPolicy.taskShiftPx(
                displayHeightPx = 2400,
                taskBottomPx = 2051,
                actionsTopMarginPx = 63,
                actionsHeightPx = 126,
                taskbarClearancePx = 240,
            ),
        )
        assertEquals(
            0,
            RecentsActionBarLayoutPolicy.taskShiftPx(
                displayHeightPx = 2400,
                taskBottomPx = 1900,
                actionsTopMarginPx = 63,
                actionsHeightPx = 126,
                taskbarClearancePx = 240,
            ),
        )
    }
}
