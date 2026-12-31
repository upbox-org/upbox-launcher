package app.upbox.drawer

import app.upbox.drawer.model.DrawerTabKind
import app.upbox.drawer.model.WorkProfileDisplayState
import app.upbox.drawer.model.WorkUtilityPolicy
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WorkUtilityPolicyTest {
    @Test
    fun `switch controls the pause button while work apps run`() {
        val workTabs = listOf(DrawerTabKind.ALL, DrawerTabKind.WORK, DrawerTabKind.CUSTOM)
        for (tab in workTabs) {
            assertFalse(
                WorkUtilityPolicy.shouldShowPauseButton(
                    pauseButtonEnabled = false,
                    profileState = WorkProfileDisplayState.RUNNING,
                    tabKind = tab,
                    hasWorkProfile = true,
                    searching = false,
                ),
                "off must hide pause button in $tab",
            )
            assertFalse(
                WorkUtilityPolicy.shouldShowResumeButton(
                    profileState = WorkProfileDisplayState.RUNNING,
                    tabKind = tab,
                    hasWorkProfile = true,
                    searching = false,
                ),
            )
            assertTrue(
                WorkUtilityPolicy.shouldShowPauseButton(
                    pauseButtonEnabled = true,
                    profileState = WorkProfileDisplayState.RUNNING,
                    tabKind = tab,
                    hasWorkProfile = true,
                    searching = false,
                ),
                "on keeps pause button in $tab",
            )
        }
        for (state in listOf(WorkProfileDisplayState.RUNNING, WorkProfileDisplayState.TRANSITION)) {
            assertTrue(
                WorkUtilityPolicy.shouldShowPauseButton(
                    pauseButtonEnabled = true,
                    profileState = state,
                    tabKind = DrawerTabKind.ALL,
                    hasWorkProfile = true,
                    searching = false,
                ),
            )
        }
    }

    @Test
    fun `switch never hides the resume button while the profile is paused`() {
        for (enabled in listOf(false, true)) {
            for (tab in listOf(DrawerTabKind.ALL, DrawerTabKind.WORK, DrawerTabKind.CUSTOM)) {
                assertTrue(
                    WorkUtilityPolicy.shouldShowResumeButton(
                        profileState = WorkProfileDisplayState.PAUSED,
                        tabKind = tab,
                        hasWorkProfile = true,
                        searching = false,
                    ),
                    "paused resume stays visible for switch=$enabled tab=$tab",
                )
                assertTrue(
                    WorkUtilityPolicy.shouldShowWorkUtility(
                        pauseButtonEnabled = enabled,
                        profileState = WorkProfileDisplayState.PAUSED,
                        tabKind = tab,
                        hasWorkProfile = true,
                        searching = false,
                    ),
                )
                assertFalse(
                    WorkUtilityPolicy.shouldShowPauseButton(
                        pauseButtonEnabled = enabled,
                        profileState = WorkProfileDisplayState.PAUSED,
                        tabKind = tab,
                        hasWorkProfile = true,
                        searching = false,
                    ),
                )
            }
        }
    }

    @Test
    fun `personal tab without a profile and search hide both buttons`() {
        for (enabled in listOf(false, true)) {
            for (state in WorkProfileDisplayState.entries) {
                assertFalse(
                    WorkUtilityPolicy.shouldShowWorkUtility(
                        pauseButtonEnabled = enabled,
                        profileState = state,
                        tabKind = DrawerTabKind.PERSONAL,
                        hasWorkProfile = true,
                        searching = false,
                    ),
                )
                assertFalse(
                    WorkUtilityPolicy.shouldShowWorkUtility(
                        pauseButtonEnabled = enabled,
                        profileState = state,
                        tabKind = DrawerTabKind.WORK,
                        hasWorkProfile = false,
                        searching = false,
                    ),
                )
                assertFalse(
                    WorkUtilityPolicy.shouldShowWorkUtility(
                        pauseButtonEnabled = enabled,
                        profileState = state,
                        tabKind = DrawerTabKind.ALL,
                        hasWorkProfile = true,
                        searching = true,
                    ),
                )
                assertFalse(
                    WorkUtilityPolicy.shouldShowWorkUtility(
                        pauseButtonEnabled = enabled,
                        profileState = state,
                        tabKind = null,
                        hasWorkProfile = true,
                        searching = false,
                    ),
                )
            }
        }
    }
}
