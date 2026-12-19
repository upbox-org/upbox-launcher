package app.upbox.recents

import app.upbox.recents.model.RecentsLongPressPolicy
import app.upbox.recents.model.RecentsLongPressTarget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecentsLongPressPolicyTest {

    @Test
    fun `clear others keeps focused and locked tasks open`() {
        assertFalse(RecentsLongPressPolicy.shouldCloseForClearOthers(isFocused = true, isLocked = false))
        assertFalse(RecentsLongPressPolicy.shouldCloseForClearOthers(isFocused = false, isLocked = true))
        assertFalse(RecentsLongPressPolicy.shouldCloseForClearOthers(isFocused = true, isLocked = true))
        assertTrue(RecentsLongPressPolicy.shouldCloseForClearOthers(isFocused = false, isLocked = false))

        val targets = listOf(
            RecentsLongPressTarget(taskId = 1, isFocused = true, isLocked = false),
            RecentsLongPressTarget(taskId = 2, isFocused = false, isLocked = false),
            RecentsLongPressTarget(taskId = 3, isFocused = false, isLocked = true),
            RecentsLongPressTarget(taskId = 4, isFocused = false, isLocked = false),
        )
        assertEquals(listOf(2, 4), RecentsLongPressPolicy.clearOthersTaskIds(targets))
        assertEquals(emptyList(), RecentsLongPressPolicy.clearOthersTaskIds(emptyList()))
    }

    @Test
    fun `one-time tip gating only shows a tip until seen`() {
        assertTrue(RecentsLongPressPolicy.shouldShowTip(tipSeen = false))
        assertFalse(RecentsLongPressPolicy.shouldShowTip(tipSeen = true))
    }
}
