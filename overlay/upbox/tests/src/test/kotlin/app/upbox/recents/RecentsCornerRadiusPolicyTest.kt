package app.upbox.recents

import app.upbox.recents.model.RecentsCornerRadiusPolicy
import kotlin.test.Test
import kotlin.test.assertEquals

class RecentsCornerRadiusPolicyTest {

    @Test
    fun `custom recents corner radius maps to task cards`() {
        assertEquals(
            70f,
            RecentsCornerRadiusPolicy.taskCardRadius(
                customEnabled = true,
                customRadiusPx = 70,
                overrideDimensionPx = -1f,
                dialogRadiusPx = 28f,
            ),
        )
        assertEquals(
            150f,
            RecentsCornerRadiusPolicy.taskCardRadius(
                customEnabled = true,
                customRadiusPx = 150,
                overrideDimensionPx = 20f,
                dialogRadiusPx = 28f,
            ),
        )
        assertEquals(
            70f,
            RecentsCornerRadiusPolicy.taskCardRadius(true, 10, -1f, 28f),
        )
        assertEquals(
            150f,
            RecentsCornerRadiusPolicy.taskCardRadius(true, 999, -1f, 28f),
        )
    }

    @Test
    fun `disabled custom radius falls back to override dimension or dialog radius`() {
        assertEquals(
            24f,
            RecentsCornerRadiusPolicy.taskCardRadius(
                customEnabled = false,
                customRadiusPx = 150,
                overrideDimensionPx = 24f,
                dialogRadiusPx = 28f,
            ),
        )
        assertEquals(
            28f,
            RecentsCornerRadiusPolicy.taskCardRadius(
                customEnabled = false,
                customRadiusPx = 150,
                overrideDimensionPx = -1f,
                dialogRadiusPx = 28f,
            ),
        )
    }

    @Test
    fun `window transition radius follows the same custom mapping`() {
        assertEquals(
            80f,
            RecentsCornerRadiusPolicy.windowRadius(
                customEnabled = true,
                customRadiusPx = 80,
                systemRadiusPx = 30f,
            ),
        )
        assertEquals(
            30f,
            RecentsCornerRadiusPolicy.windowRadius(
                customEnabled = false,
                customRadiusPx = 150,
                systemRadiusPx = 30f,
            ),
        )
        assertEquals(150f, RecentsCornerRadiusPolicy.windowRadius(true, 400, 30f))
    }
}
