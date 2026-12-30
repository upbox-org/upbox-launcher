package app.upbox.style.model

import kotlin.test.Test
import kotlin.test.assertEquals

class ClosingFolderTouchTest {
    private val flags = listOf(false, true)

    @Test
    fun `an open folder gets every touch`() {
        for (isDown in flags) for (isCancel in flags) for (isOnOutline in flags) for (isOnIcon in flags) {
            assertEquals(
                ClosingFolderTouch.DELIVER,
                ClosingFolderTouch.of(false, isDown, isCancel, isOnOutline, isOnIcon),
            )
        }
    }

    @Test
    fun `a closing folder only gets the end of an old gesture`() {
        for (isDown in flags) for (isOnOutline in flags) for (isOnIcon in flags) {
            val touch = ClosingFolderTouch.of(true, isDown, false, isOnOutline, isOnIcon)
            assertEquals(false, touch == ClosingFolderTouch.DELIVER)
        }
        assertEquals(ClosingFolderTouch.DELIVER, ClosingFolderTouch.of(true, false, true, true, true))
    }

    @Test
    fun `new gestures reach the folder icon and everything beside the visible folder`() {
        fun down(isOnOutline: Boolean, isOnIcon: Boolean) =
            ClosingFolderTouch.of(true, true, false, isOnOutline, isOnIcon)
        assertEquals(ClosingFolderTouch.PASS_BELOW, down(isOnOutline = true, isOnIcon = true))
        assertEquals(ClosingFolderTouch.PASS_BELOW, down(isOnOutline = false, isOnIcon = true))
        assertEquals(ClosingFolderTouch.PASS_BELOW, down(isOnOutline = false, isOnIcon = false))
        assertEquals(ClosingFolderTouch.IGNORE, down(isOnOutline = true, isOnIcon = false))
    }

    @Test
    fun `the rest of a running gesture is never passed on`() {
        for (isOnOutline in flags) for (isOnIcon in flags) {
            assertEquals(
                ClosingFolderTouch.IGNORE,
                ClosingFolderTouch.of(true, false, false, isOnOutline, isOnIcon),
            )
        }
    }
}
