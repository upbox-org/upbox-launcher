package app.upbox.recents

import app.upbox.recents.model.RecentsCornerRadiusPolicy
import kotlin.test.Test
import kotlin.test.assertEquals

class RecentsCornerRadiusPolicyTest {

    @Test
    fun `custom recents corner radius spans 0 to 150 and maps to task cards`() {
        assertEquals(0, RecentsCornerRadiusPolicy.MIN_CUSTOM_RADIUS_PX)
        assertEquals(150, RecentsCornerRadiusPolicy.MAX_CUSTOM_RADIUS_PX)
        assertEquals(
            0f,
            RecentsCornerRadiusPolicy.taskCardRadius(
                customEnabled = true,
                customRadiusPx = 0,
                overrideDimensionPx = -1f,
                dialogRadiusPx = 28f,
            ),
        )
        assertEquals(
            75f,
            RecentsCornerRadiusPolicy.taskCardRadius(
                customEnabled = true,
                customRadiusPx = 75,
                overrideDimensionPx = 20f,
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
            0f,
            RecentsCornerRadiusPolicy.taskCardRadius(true, -10, -1f, 28f),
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
    fun `window transition radius follows clamps and keeps zero square`() {
        assertEquals(
            0f,
            RecentsCornerRadiusPolicy.windowRadius(
                customEnabled = true,
                customRadiusPx = 0,
                systemRadiusPx = 30f,
            ),
        )
        assertEquals(
            75f,
            RecentsCornerRadiusPolicy.windowRadius(
                customEnabled = true,
                customRadiusPx = 75,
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
        assertEquals(0f, RecentsCornerRadiusPolicy.windowRadius(true, -1, 30f))
    }
}
