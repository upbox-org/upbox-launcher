package app.upbox.screenshot

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Looper
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.view.children
import app.upbox.recents.RecentsAltCardView
import app.upbox.recents.RecentsAltEntry
import app.upbox.recents.RecentsAltModeRecyclerView
import app.upbox.recents.RecentsSortMenu
import app.upbox.recents.RecentsViewPrefs
import app.upbox.recents.model.RecentsSortOrder
import app.upbox.recents.model.RecentsViewMode
import com.android.launcher3.LauncherFiles
import com.android.quickstep.views.TaskContainer
import com.android.quickstep.views.TaskView
import com.android.systemui.shared.recents.model.Task
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The sort menu, the stored default order and where the lists above the stock cards open. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp-420dpi")
class RecentsSortMenuTest {
    private val app = RuntimeEnvironment.getApplication()
    private val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
    private val chip = Button(activity).also {
        activity.setContentView(it)
        idle()
    }
    private val chosen = mutableListOf<RecentsSortOrder>()
    private val menu = RecentsSortMenu(activity, chosen::add)

    @After
    fun reset() {
        menu.dismiss()
    }

    @Test
    fun `a tap on the current row reverses it and keeps the menu open`() {
        val rows = open(RecentsSortOrder.RECENT)
        assertEquals(listOf("Newest first", "A to Z", "Locked first"), titles(rows))
        val width = shadowOf(app).latestPopupWindow.width
        rows.getChildAt(0).performClick()
        assertEquals(listOf("Oldest first", "A to Z", "Locked first"), titles(rows))
        rows.getChildAt(0).performClick()
        assertEquals(listOf("Newest first", "A to Z", "Locked first"), titles(rows))
        rows.getChildAt(0).performClick()
        assertEquals(
            listOf(RecentsSortOrder.OLDEST_FIRST, RecentsSortOrder.RECENT, RecentsSortOrder.OLDEST_FIRST),
            chosen,
        )
        assertTrue(menu.isShowing)
        assertEquals(width, shadowOf(app).latestPopupWindow.width)
    }

    @Test
    @Config(qualifiers = "de-rDE-w411dp-h891dp-420dpi")
    fun `both directions have a German title that fits`() {
        for ((order, title) in mapOf(
            RecentsSortOrder.RECENT to "Neueste zuerst",
            RecentsSortOrder.OLDEST_FIRST to "Älteste zuerst",
            RecentsSortOrder.ALPHA_ASC to "A bis Z",
            RecentsSortOrder.ALPHA_DESC to "Z bis A",
            RecentsSortOrder.LOCKED_FIRST to "Gesperrte zuerst",
            RecentsSortOrder.LOCKED_LAST to "Gesperrte zuletzt",
        )) {
            val rows = open(order)
            val row = current(rows)
            assertEquals(title, row.text.toString())
            val needed = View.MeasureSpec.UNSPECIFIED
            row.measure(needed, needed)
            assertTrue("$order", row.measuredWidth <= shadowOf(app).latestPopupWindow.width)
        }
    }

    @Test
    fun `a tap on another row picks its first direction and closes the menu`() {
        for (order in RecentsSortOrder.entries) {
            for (index in 0..2) {
                val rows = open(order)
                if (rows.getChildAt(index).isSelected) continue
                rows.getChildAt(index).performClick()
                assertFalse("$order, row $index", menu.isShowing)
                assertEquals(RecentsSortOrder.menuRows(RecentsSortOrder.RECENT)[index], chosen.last())
            }
        }
    }

    @Test
    fun `only the current row has an arrow and tells screen readers that it reverses`() {
        for (order in RecentsSortOrder.entries) {
            val rows = open(order)
            val row = current(rows)
            for (other in rows.children) {
                val info = AccessibilityNodeInfo.obtain()
                other.onInitializeAccessibilityNodeInfo(info)
                val label = info.actionList
                    .single { it.id == AccessibilityNodeInfo.ACTION_CLICK }.label
                assertEquals("$order", other === row, info.isSelected)
                if (other === row) {
                    assertNotNull((other as TextView).compoundDrawablesRelative[2])
                    assertEquals("reverse the order", label.toString())
                } else {
                    assertNull((other as TextView).compoundDrawablesRelative[2])
                    assertNull(label)
                }
            }
        }
    }

    @Test
    fun `every default order survives a restart and a restored backup`() {
        val stored = app.getSharedPreferences(LauncherFiles.SHARED_PREFERENCES_KEY, Context.MODE_PRIVATE)
        for (order in RecentsSortOrder.entries) {
            restarted().setDefaultSortOrder(order)
            assertEquals(order.storageKey, stored.getString(RecentsViewPrefs.KEY_DEFAULT_SORT_ORDER, null))
            stored.edit().remove(RecentsViewPrefs.KEY_DEFAULT_SORT_ORDER).commit()
            assertEquals(RecentsSortOrder.RECENT, restarted().snapshot().defaultSortOrder)
            stored.edit().putString(RecentsViewPrefs.KEY_DEFAULT_SORT_ORDER, order.storageKey).commit()
            assertEquals(order, restarted().snapshot().defaultSortOrder)
        }
    }

    @Test
    fun `oldest first opens the stack and the grid at the newest app until they are scrolled`() {
        for (mode in listOf(RecentsViewMode.VERTICAL_STACK, RecentsViewMode.MINI_GRID)) {
            val list = RecentsAltModeRecyclerView(activity)
            activity.setContentView(FrameLayout(activity).apply { addView(list) })
            val apps = (1..30).map(::entry)
            list.submit(apps, startsAtEnd = true)
            list.layoutConfig = list.layoutConfig.copy(mode = mode)
            list.updateLayoutConfig()
            settle()
            assertTrue("$mode ${shown(list)}", "30" in shown(list) && "1" !in shown(list))
            // The newest card stands at the end of the list and is not cut off.
            val newest = list.children.last() as FrameLayout
            val card = newest.children.filterIsInstance<RecentsAltCardView>().single()
            assertEquals("$mode", list.height, newest.bottom)
            assertTrue("$mode", card.top >= 0 && card.bottom <= newest.height)

            list.submit(apps + entry(31), startsAtEnd = true)
            settle()
            assertTrue("$mode ${shown(list)}", "31" in shown(list))

            list.smoothScrollBy(0, -400)
            settle()
            val scrolled = shown(list).first() to list.getChildAt(0).top
            list.submit(apps + entry(31) + entry(32), startsAtEnd = true)
            settle()
            assertEquals("$mode", scrolled, shown(list).first() to list.getChildAt(0).top)

            list.returnToStart()
            list.submit(apps, startsAtEnd = false)
            settle()
            assertTrue("$mode ${shown(list)}", "1" in shown(list) && "30" !in shown(list))
        }
    }

    @Test
    fun `all cards of a grid row stand at the same height`() {
        for (columns in 2..3) {
            val list = RecentsAltModeRecyclerView(activity)
            activity.setContentView(FrameLayout(activity).apply { addView(list) })
            list.layoutConfig = list.layoutConfig.copy(mode = RecentsViewMode.MINI_GRID, gridColumns = columns)
            list.updateLayoutConfig()
            // The last row is full, then one card short, and full again in the next round.
            for (count in columns * 2 downTo 1) {
                list.submit((1..count).map(::entry), startsAtEnd = false)
                settle()
                assertGridRows(list, columns, "$count cards")
            }
            list.submit((1..columns * 2 + 1).map(::entry), startsAtEnd = false)
            settle()
            list.removeEntryAt(columns + 1)
            settle()
            assertGridRows(list, columns, "after a card was closed")
        }
    }

    private fun assertGridRows(list: RecentsAltModeRecyclerView, columns: Int, state: String) {
        val tops = list.children.map { row ->
            row.top + (row as FrameLayout).children.filterIsInstance<RecentsAltCardView>().single().top
        }.toList()
        assertEquals(state, list.entries().size, tops.size)
        tops.chunked(columns).forEach { row ->
            assertEquals("$columns columns, $state: $tops", 1, row.toSet().size)
        }
    }

    /** The settings as a new process reads them. The shared instance outlives a test. */
    private fun restarted(): RecentsViewPrefs =
        RecentsViewPrefs::class.java.getDeclaredConstructor(Context::class.java)
            .apply { isAccessible = true }
            .newInstance(app)

    private fun open(order: RecentsSortOrder): LinearLayout {
        menu.show(chip, order)
        idle()
        assertTrue(menu.isShowing)
        return shadowOf(app).latestPopupWindow.contentView as LinearLayout
    }

    private fun current(rows: LinearLayout) = rows.children.single { it.isSelected } as TextView

    private fun titles(rows: LinearLayout) = rows.children.map { (it as TextView).text.toString() }.toList()

    private fun shown(list: RecentsAltModeRecyclerView): List<String> = list.children.map { row ->
        (row as FrameLayout).children.filterIsInstance<RecentsAltCardView>().single()
            .contentDescription.toString()
    }.toList()

    private fun entry(id: Int): RecentsAltEntry {
        val name = ComponentName("org.upbox.test.app$id", "Main")
        val task = Task(Task.TaskKey(id, 0, Intent(), name, 0, 0, 0, name, 1, false, false)).apply {
            title = "$id"
            icon = ColorDrawable(Color.BLUE)
        }
        val container = mock(TaskContainer::class.java)
        `when`(container.task).thenReturn(task)
        val card = mock(TaskView::class.java)
        return RecentsAltEntry(id, card, container, "$id", name.packageName, false, 0, 0)
    }

    /** Layout passes of the window, and the scrolling between them. */
    private fun settle() = repeat(8) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
}
