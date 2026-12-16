// upbox: migrates first-page items out of the 2-row bitweather area via the launcher model writer.
package app.upbox.weather

import android.view.View
import app.upbox.weather.model.GridItem
import app.upbox.weather.model.WeatherRowMigration
import com.android.launcher3.CellLayout
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherSettings
import com.android.launcher3.WorkspaceLayoutManager.FIRST_SCREEN_ID
import com.android.launcher3.celllayout.CellLayoutLayoutParams
import com.android.launcher3.celllayout.CellPosMapper
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.model.data.WorkspaceData
import com.android.launcher3.util.IntArray

object UpboxBitweatherMigration {
    /**
     * Called before workspace items are bound. When the bitweather view is active,
     * moves every desktop item intersecting rows 0..1 of the first page to free
     * cells (first page below the reserved rows, then later pages, then new pages)
     * and persists the moves through ModelWriter. Returns true if anything moved.
     */
    @JvmStatic
    fun migrate(
        launcher: Launcher,
        itemIdMap: WorkspaceData,
        orderedScreenIds: IntArray,
    ): Boolean {
        if (!UpboxBitweather.isActive(launcher)) return false
        val inv = launcher.deviceProfile.inv
        val columns = inv.numColumns
        val rows = inv.numRows
        if (columns <= 0 || rows <= 0) return false

        val itemsById = HashMap<Int, ItemInfo>()
        val gridItems = ArrayList<GridItem>()
        for (item in itemIdMap) {
            if (item.container != LauncherSettings.Favorites.CONTAINER_DESKTOP) continue
            if (item.id == ItemInfo.NO_ID) continue
            itemsById[item.id] = item
            gridItems.add(
                GridItem(
                    id = item.id,
                    screenId = item.screenId,
                    cellX = item.cellX,
                    cellY = item.cellY,
                    spanX = item.spanX,
                    spanY = item.spanY,
                ),
            )
        }
        if (gridItems.isEmpty()) return false

        val order = orderedScreenIds.toArray().toList()
        val dbNext = launcher.model.modelDbController.getNewScreenId()
        val firstNewId = maxOf(dbNext, (order.maxOrNull() ?: 0) + 1)
        val plan = WeatherRowMigration.plan(
            columns = columns,
            rows = rows,
            firstScreenId = FIRST_SCREEN_ID,
            orderedScreenIds = order,
            items = gridItems,
            reservedRows = WeatherRowMigration.DEFAULT_RESERVED_ROWS,
            firstNewScreenId = firstNewId,
        )
        if (plan.moves.isEmpty()) return false

        val writer = launcher.model.getWriter(false, CellPosMapper.DEFAULT, null)
        for (move in plan.moves) {
            val info = itemsById[move.id] ?: continue
            writer.moveItemInDatabase(info, info.container, move.screenId, move.cellX, move.cellY)
        }
        if (plan.newScreenIds.isNotEmpty()) {
            for (screenId in plan.newScreenIds) {
                if (!orderedScreenIds.contains(screenId)) orderedScreenIds.add(screenId)
            }
            writer.persistWorkspaceScreenOrderSync(orderedScreenIds)
        }
        return true
    }

    /**
     * Runtime variant used when the bitweather view replaces the original Smartspace in place.
     * It plans the same first-page move, updates the already bound views and persists the moves
     * through ModelWriter. Calling it again once items are below the reserved rows is a no-op.
     */
    @JvmStatic
    fun migrateWorkspace(launcher: Launcher): Boolean {
        if (!UpboxBitweather.isActive(launcher)) return false
        val inv = launcher.deviceProfile.inv
        val columns = inv.numColumns
        val rows = inv.numRows
        if (columns <= 0 || rows <= 0) return false
        val workspace = launcher.workspace
        val screenOrder = workspace.screenOrder.toArray().toList()
        val itemsById = HashMap<Int, ItemInfo>()
        val viewsById = HashMap<Int, View>()
        val gridItems = ArrayList<GridItem>()
        for (screenId in screenOrder) {
            val cellLayout = workspace.getScreenWithId(screenId) ?: continue
            val container = cellLayout.shortcutsAndWidgets
            for (index in 0 until container.childCount) {
                val child = container.getChildAt(index)
                val info = child.tag as? ItemInfo ?: continue
                if (info.container != LauncherSettings.Favorites.CONTAINER_DESKTOP) continue
                if (info.id == ItemInfo.NO_ID) continue
                itemsById[info.id] = info
                viewsById[info.id] = child
                gridItems.add(
                    GridItem(
                        id = info.id,
                        screenId = info.screenId,
                        cellX = info.cellX,
                        cellY = info.cellY,
                        spanX = info.spanX,
                        spanY = info.spanY,
                    ),
                )
            }
        }
        if (gridItems.isEmpty()) return false

        val dbNext = launcher.model.modelDbController.getNewScreenId()
        val firstNewId = maxOf(dbNext, (screenOrder.maxOrNull() ?: 0) + 1)
        val plan = WeatherRowMigration.plan(
            columns = columns,
            rows = rows,
            firstScreenId = FIRST_SCREEN_ID,
            orderedScreenIds = screenOrder,
            items = gridItems,
            reservedRows = WeatherRowMigration.DEFAULT_RESERVED_ROWS,
            firstNewScreenId = firstNewId,
        )
        if (plan.moves.isEmpty()) return false

        val writer = launcher.model.getWriter(false, CellPosMapper.DEFAULT, null)
        var createdScreen = false
        for (move in plan.moves) {
            val info = itemsById[move.id] ?: continue
            val view = viewsById[move.id]
            val oldLayout = view?.parent?.parent as? CellLayout
            if (view != null && oldLayout != null) {
                oldLayout.removeView(view)
            }
            writer.moveItemInDatabase(info, info.container, move.screenId, move.cellX, move.cellY)
            if (view != null) {
                var targetLayout = workspace.getScreenWithId(move.screenId)
                if (targetLayout == null) {
                    targetLayout = workspace.insertNewWorkspaceScreen(
                        move.screenId,
                        workspace.screenOrder.size(),
                    )
                    createdScreen = true
                }
                val lp = CellLayoutLayoutParams(move.cellX, move.cellY, info.spanX, info.spanY)
                lp.canReorder = true
                val parent = targetLayout.shortcutsAndWidgets
                targetLayout.addViewToCellLayout(view, parent.childCount, view.id, lp, true)
                view.requestLayout()
            }
        }
        if (createdScreen || plan.newScreenIds.isNotEmpty()) {
            writer.persistWorkspaceScreenOrderSync(workspace.screenOrder)
        }
        workspace.requestLayout()
        return true
    }
}
