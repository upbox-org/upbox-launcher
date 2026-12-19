package app.upbox.recents.model

import kotlin.math.roundToInt

/** Clamped miniature grid geometry for one container size. */
data class RecentsGridMetrics(
    val columns: Int,
    val rows: Int,
    val cardScalePct: Int,
    val visibleCount: Int,
    val cellWidthPx: Int,
    val cellHeightPx: Int,
    val cardWidthPx: Int,
    val cardHeightPx: Int,
    val horizontalGapPx: Int = 0,
    val verticalGapPx: Int = 0,
)

/** Pure clamping and per-card sizing for the Miniature grid mode. */
object RecentsGridLayoutPolicy {
    const val MIN_COLUMNS = 2
    const val MAX_COLUMNS = 4
    const val DEFAULT_COLUMNS = 3
    const val MIN_ROWS = 2
    const val MAX_ROWS = 4
    const val DEFAULT_ROWS = 3
    const val MIN_CARD_SCALE_PCT = 70
    const val MAX_CARD_SCALE_PCT = 100
    const val DEFAULT_CARD_SCALE_PCT = 90

    @JvmStatic
    fun clampColumns(value: Int): Int = value.coerceIn(MIN_COLUMNS, MAX_COLUMNS)

    @JvmStatic
    fun clampRows(value: Int): Int = value.coerceIn(MIN_ROWS, MAX_ROWS)

    @JvmStatic
    fun clampCardScalePct(value: Int): Int =
        value.coerceIn(MIN_CARD_SCALE_PCT, MAX_CARD_SCALE_PCT)

    @JvmStatic
    fun visibleCardCount(columns: Int, rows: Int): Int =
        clampColumns(columns) * clampRows(rows)

    @JvmStatic
    fun layout(
        availableWidthPx: Int,
        availableHeightPx: Int,
        columns: Int,
        rows: Int,
        cardScalePct: Int,
        horizontalGapPx: Int = 0,
        verticalGapPx: Int = 0,
    ): RecentsGridMetrics {
        val cols = clampColumns(columns)
        val rowCount = clampRows(rows)
        val scalePct = clampCardScalePct(cardScalePct)
        val hGap = horizontalGapPx.coerceAtLeast(0)
        val vGap = verticalGapPx.coerceAtLeast(0)
        val width = availableWidthPx.coerceAtLeast(0)
        val height = availableHeightPx.coerceAtLeast(0)
        val usableWidth = (width - hGap * (cols - 1)).coerceAtLeast(0)
        val usableHeight = (height - vGap * (rowCount - 1)).coerceAtLeast(0)
        val cellWidth = usableWidth / cols
        val cellHeight = usableHeight / rowCount
        val cardWidth = (cellWidth * scalePct / 100f).roundToInt().coerceAtLeast(0)
        val cardHeight = (cellHeight * scalePct / 100f).roundToInt().coerceAtLeast(0)
        return RecentsGridMetrics(
            columns = cols,
            rows = rowCount,
            cardScalePct = scalePct,
            visibleCount = cols * rowCount,
            cellWidthPx = cellWidth,
            cellHeightPx = cellHeight,
            cardWidthPx = cardWidth,
            cardHeightPx = cardHeight,
            horizontalGapPx = hGap,
            verticalGapPx = vGap,
        )
    }
}
