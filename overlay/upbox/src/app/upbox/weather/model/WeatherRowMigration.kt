// upbox: Android-free planner that relocates home-screen items out of the reserved bitweather rows.
package app.upbox.weather.model

data class GridItem(
    val id: Int,
    val screenId: Int,
    val cellX: Int,
    val cellY: Int,
    val spanX: Int,
    val spanY: Int,
)

data class GridMove(
    val id: Int,
    val screenId: Int,
    val cellX: Int,
    val cellY: Int,
)

data class MigrationPlan(
    val moves: List<GridMove>,
    val newScreenIds: List<Int>,
)

/**
 * Plans non-overlapping moves for first-page items that intersect the top
 * [reservedRows] rows. Moved items keep their span and are placed on the first
 * free cell of the first page (below the reserved rows), then later pages in
 * order, creating new pages with ids starting at [firstNewScreenId] if needed.
 * Items outside the reserved rows stay where they are.
 */
object WeatherRowMigration {
    const val DEFAULT_RESERVED_ROWS = 2

    fun plan(
        columns: Int,
        rows: Int,
        firstScreenId: Int,
        orderedScreenIds: List<Int>,
        items: List<GridItem>,
        reservedRows: Int = DEFAULT_RESERVED_ROWS,
        firstNewScreenId: Int = (orderedScreenIds.maxOrNull() ?: 0) + 1,
    ): MigrationPlan {
        if (columns <= 0 || rows <= 0 || reservedRows <= 0) {
            return MigrationPlan(emptyList(), emptyList())
        }
        val screenOrder = ArrayList<Int>()
        if (orderedScreenIds.contains(firstScreenId)) {
            screenOrder.add(firstScreenId)
        }
        orderedScreenIds.forEach { if (it != firstScreenId) screenOrder.add(it) }
        if (!screenOrder.contains(firstScreenId)) screenOrder.add(0, firstScreenId)

        val occupancy = LinkedHashMap<Int, Array<BooleanArray>>()
        fun board(screenId: Int): Array<BooleanArray> =
            occupancy.getOrPut(screenId) {
                Array(columns) { BooleanArray(rows) }
            }

        // Reserve the bitweather rows on the first page.
        val firstBoard = board(firstScreenId)
        for (x in 0 until columns) {
            for (y in 0 until minOf(reservedRows, rows)) {
                firstBoard[x][y] = true
            }
        }

        val normalized = items.map {
            it.copy(
                spanX = it.spanX.coerceAtLeast(1),
                spanY = it.spanY.coerceAtLeast(1),
            )
        }
        val toMove = normalized
            .filter { it.screenId == firstScreenId && overlapsReserved(it, reservedRows) }
            .sortedWith(compareBy<GridItem> { it.cellY }.thenBy { it.cellX }.thenBy { it.id })
        val movingIds = toMove.map { it.id }.toSet()

        // Mark all items that stay in place; moved items free their old cells (already
        // reserved on the first page) and are placed below.
        for (item in normalized) {
            if (item.id in movingIds) continue
            if (item.screenId == firstScreenId && overlapsReserved(item, reservedRows)) continue
            val target = board(item.screenId)
            mark(target, item.cellX, item.cellY, item.spanX, item.spanY, columns, rows, true)
        }

        val moves = ArrayList<GridMove>()
        val newScreenIds = ArrayList<Int>()
        var nextNewId = maxOf(firstNewScreenId, (screenOrder.maxOrNull() ?: 0) + 1)

        for (item in toMove) {
            var placed: GridMove? = null
            for (screenId in screenOrder) {
                val startY = if (screenId == firstScreenId) reservedRows else 0
                val spot = findFree(board(screenId), columns, rows, startY, item.spanX, item.spanY)
                if (spot != null) {
                    placed = GridMove(item.id, screenId, spot.first, spot.second)
                    break
                }
            }
            if (placed == null) {
                val screenId = nextNewId
                val newBoard = board(screenId)
                unmark(board(screenId), columns, rows)
                val spot = findFree(newBoard, columns, rows, 0, item.spanX, item.spanY)
                if (spot == null) {
                    // The grid cannot fit the item's original span even on an empty page;
                    // keep it in place instead of ever dropping or shrinking a user item.
                    occupancy.remove(screenId)
                    continue
                }
                nextNewId++
                screenOrder.add(screenId)
                newScreenIds.add(screenId)
                placed = GridMove(item.id, screenId, spot.first, spot.second)
            }
            mark(
                board(placed.screenId),
                placed.cellX,
                placed.cellY,
                item.spanX,
                item.spanY,
                columns,
                rows,
                true,
            )
            moves.add(placed)
        }
        return MigrationPlan(moves, newScreenIds)
    }

    private fun overlapsReserved(item: GridItem, reservedRows: Int): Boolean {
        return item.cellY < reservedRows && item.cellY + item.spanY > 0
    }

    private fun findFree(
        board: Array<BooleanArray>,
        columns: Int,
        rows: Int,
        startY: Int,
        spanX: Int,
        spanY: Int,
    ): Pair<Int, Int>? {
        if (spanX > columns || spanY > rows) return null
        for (y in startY..(rows - spanY)) {
            for (x in 0..(columns - spanX)) {
                var free = true
                for (dx in 0 until spanX) {
                    for (dy in 0 until spanY) {
                        if (board[x + dx][y + dy]) {
                            free = false
                            break
                        }
                    }
                    if (!free) break
                }
                if (free) return x to y
            }
        }
        return null
    }

    private fun mark(
        board: Array<BooleanArray>,
        cellX: Int,
        cellY: Int,
        spanX: Int,
        spanY: Int,
        columns: Int,
        rows: Int,
        occupied: Boolean,
    ) {
        for (x in cellX until (cellX + spanX)) {
            for (y in cellY until (cellY + spanY)) {
                if (x in 0 until columns && y in 0 until rows) {
                    board[x][y] = occupied
                }
            }
        }
    }

    private fun unmark(board: Array<BooleanArray>, columns: Int, rows: Int) {
        for (x in 0 until columns) {
            for (y in 0 until rows) {
                board[x][y] = false
            }
        }
    }
}
