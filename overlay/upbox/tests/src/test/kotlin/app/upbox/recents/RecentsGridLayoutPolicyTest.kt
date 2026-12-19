package app.upbox.recents

import app.upbox.recents.model.RecentsGridLayoutPolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RecentsGridLayoutPolicyTest {

    @Test
    fun `columns rows and scale are clamped to their ranges`() {
        assertEquals(2, RecentsGridLayoutPolicy.clampColumns(0))
        assertEquals(2, RecentsGridLayoutPolicy.clampColumns(2))
        assertEquals(4, RecentsGridLayoutPolicy.clampColumns(4))
        assertEquals(4, RecentsGridLayoutPolicy.clampColumns(9))

        assertEquals(2, RecentsGridLayoutPolicy.clampRows(-1))
        assertEquals(3, RecentsGridLayoutPolicy.clampRows(3))
        assertEquals(4, RecentsGridLayoutPolicy.clampRows(7))

        assertEquals(70, RecentsGridLayoutPolicy.clampCardScalePct(10))
        assertEquals(85, RecentsGridLayoutPolicy.clampCardScalePct(85))
        assertEquals(100, RecentsGridLayoutPolicy.clampCardScalePct(150))

        assertEquals(3, RecentsGridLayoutPolicy.DEFAULT_COLUMNS)
        assertEquals(3, RecentsGridLayoutPolicy.DEFAULT_ROWS)
        assertEquals(90, RecentsGridLayoutPolicy.DEFAULT_CARD_SCALE_PCT)
    }

    @Test
    fun `visible card count is the product of clamped columns and rows`() {
        assertEquals(4, RecentsGridLayoutPolicy.visibleCardCount(0, 0))
        assertEquals(9, RecentsGridLayoutPolicy.visibleCardCount(3, 3))
        assertEquals(16, RecentsGridLayoutPolicy.visibleCardCount(8, 8))
        assertEquals(8, RecentsGridLayoutPolicy.visibleCardCount(2, 4))
    }

    @Test
    fun `layout computes cell and scaled card sizes plus visible count`() {
        val metrics = RecentsGridLayoutPolicy.layout(
            availableWidthPx = 1200,
            availableHeightPx = 900,
            columns = 3,
            rows = 3,
            cardScalePct = 90,
        )
        assertEquals(3, metrics.columns)
        assertEquals(3, metrics.rows)
        assertEquals(90, metrics.cardScalePct)
        assertEquals(9, metrics.visibleCount)
        assertEquals(400, metrics.cellWidthPx)
        assertEquals(300, metrics.cellHeightPx)
        assertEquals(360, metrics.cardWidthPx)
        assertEquals(270, metrics.cardHeightPx)
        assertTrue(metrics.cardWidthPx <= metrics.cellWidthPx)
        assertTrue(metrics.cardHeightPx <= metrics.cellHeightPx)
    }

    @Test
    fun `gaps are removed before splitting cells`() {
        val metrics = RecentsGridLayoutPolicy.layout(
            availableWidthPx = 1000,
            availableHeightPx = 800,
            columns = 3,
            rows = 2,
            cardScalePct = 100,
            horizontalGapPx = 20,
            verticalGapPx = 20,
        )
        assertEquals(320, metrics.cellWidthPx)
        assertEquals(390, metrics.cellHeightPx)
        assertEquals(320, metrics.cardWidthPx)
        assertEquals(390, metrics.cardHeightPx)
        assertEquals(6, metrics.visibleCount)
        assertEquals(20, metrics.horizontalGapPx)
        assertEquals(20, metrics.verticalGapPx)
    }

    @Test
    fun `columns rows and scale change per-card geometry after clamping`() {
        val clamped = RecentsGridLayoutPolicy.layout(
            availableWidthPx = 900,
            availableHeightPx = 900,
            columns = 1,
            rows = 9,
            cardScalePct = 20,
            horizontalGapPx = -10,
            verticalGapPx = -10,
        )
        // columns clamp to 2, rows clamp to 4, scale clamps to 70, negative gaps become 0.
        assertEquals(2, clamped.columns)
        assertEquals(4, clamped.rows)
        assertEquals(70, clamped.cardScalePct)
        assertEquals(8, clamped.visibleCount)
        assertEquals(450, clamped.cellWidthPx)
        assertEquals(225, clamped.cellHeightPx)
        assertEquals(315, clamped.cardWidthPx)
        assertEquals(158, clamped.cardHeightPx)
        assertEquals(0, clamped.horizontalGapPx)
        assertEquals(0, clamped.verticalGapPx)
    }

    @Test
    fun `degenerate container sizes produce zero cards instead of negative values`() {
        val metrics = RecentsGridLayoutPolicy.layout(
            availableWidthPx = -100,
            availableHeightPx = 0,
            columns = 3,
            rows = 3,
            cardScalePct = 90,
            horizontalGapPx = 10,
            verticalGapPx = 10,
        )
        assertEquals(0, metrics.cellWidthPx)
        assertEquals(0, metrics.cellHeightPx)
        assertEquals(0, metrics.cardWidthPx)
        assertEquals(0, metrics.cardHeightPx)
        assertEquals(9, metrics.visibleCount)
        assertTrue(metrics.cardWidthPx >= 0)
        assertTrue(metrics.cardHeightPx >= 0)
    }
}
