package app.upbox.recents

import app.upbox.recents.model.TaskbarIconScale
import kotlin.test.Test
import kotlin.test.assertEquals

class TaskbarIconScaleTest {
    @Test
    fun `a taskbar without icon size keeps the icons as they are`() {
        assertEquals(1f, TaskbarIconScale.usable(120f / 0))
        assertEquals(1f, TaskbarIconScale.usable(0f / 0))
        assertEquals(1f, TaskbarIconScale.usable(-120f / 0))
    }

    @Test
    fun `a real ratio is not changed`() {
        assertEquals(1.25f, TaskbarIconScale.usable(60f / 48))
        assertEquals(0f, TaskbarIconScale.usable(0f / 48))
    }
}
