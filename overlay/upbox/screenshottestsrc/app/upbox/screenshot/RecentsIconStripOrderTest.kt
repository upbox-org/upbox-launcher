package app.upbox.screenshot

import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.core.view.children
import androidx.recyclerview.widget.RecyclerView
import app.upbox.recents.RecentsIconStrip
import app.upbox.recents.RecentsIconStripView
import app.upbox.recents.RecentsPowerPrefs
import app.upbox.recents.RecentsViewPrefs
import app.upbox.recents.model.RecentsViewMode
import com.android.quickstep.views.OverviewActionsView
import com.android.quickstep.views.RecentsView
import com.android.quickstep.views.RecentsViewUtils
import com.android.quickstep.views.TaskContainer
import com.android.quickstep.views.TaskView
import com.android.systemui.shared.recents.model.Task
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The quick strip on a row of cards while the user changes the layout in open Recents. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp-420dpi")
class RecentsIconStripOrderTest {
    private val app = RuntimeEnvironment.getApplication()
    private val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
    private val root = FrameLayout(activity)
    private val recents = mock(RecentsView::class.java)
    private val actions = mock(OverviewActionsView::class.java)
    private var cards = emptyList<TaskView>()

    @After
    fun reset() {
        RecentsPowerPrefs.get(app).setShowIconStrip(false)
        RecentsViewPrefs.get(app).setViewMode(RecentsViewMode.STANDARD)
    }

    @Test
    fun `every layout lists the newest app at the right`() {
        val strip = open(rtl = false)
        for (mode in RecentsViewMode.entries) {
            show(mode)
            // The split-screen pair keeps its apps in the order of its card.
            assertEquals("$mode", (APPS downTo 5) + listOf(3, 4) + listOf(2, 1), apps(strip))
        }
    }

    @Test
    fun `every layout lists the newest app at the left in RTL languages`() {
        val strip = open(rtl = true)
        for (mode in RecentsViewMode.entries) {
            show(mode)
            assertEquals("$mode", listOf(1, 2) + listOf(4, 3) + (5..APPS), apps(strip))
        }
    }

    @Test
    fun `changing the layout moves neither the ring nor the strip`() {
        val strip = open(rtl = false)
        for (focused in listOf(0, cards.size / 2, cards.lastIndex)) {
            `when`(recents.currentPageTaskView).thenReturn(cards[focused])
            show(RecentsViewMode.STANDARD)
            RecentsIconStrip.onPageChanged(recents)
            settle()
            val before = ringBounds(strip)
            assertTrue("card $focused at $before", before.first >= 0 && before.last <= strip.width)
            for (mode in RecentsViewMode.entries + RecentsViewMode.STANDARD) {
                show(mode)
                assertEquals("card $focused in $mode", before, ringBounds(strip))
            }
        }
    }

    /** Recents with the apps 1 (newest) to [APPS] on cards, 3 and 4 share one. */
    private fun open(rtl: Boolean): RecentsIconStripView {
        activity.setContentView(root)
        RecentsPowerPrefs.get(app).setShowIconStrip(true)
        // RecentsView lays its cards out against the direction of the language.
        val direction = if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        cards = (listOf(listOf(1), listOf(2), listOf(3, 4)) + (5..APPS).map { listOf(it) })
            .map { card(it, direction) }
        for (view in listOf(recents, actions)) {
            `when`(view.context).thenReturn(activity)
            `when`(view.resources).thenReturn(activity.resources)
            `when`(view.isAttachedToWindow).thenReturn(true)
            `when`(view.windowVisibility).thenReturn(View.VISIBLE)
            `when`(view.post(any())).thenAnswer {
                Handler(Looper.getMainLooper()).post(it.getArgument<Runnable>(0))
            }
        }
        `when`(actions.parent).thenReturn(root)
        `when`(recents.isRtl).thenReturn(!rtl)
        `when`(recents.contentAlpha).thenReturn(1f)
        `when`(recents.childCount).thenReturn(cards.size)
        `when`(recents.getChildAt(anyInt())).thenAnswer { cards[it.getArgument(0)] }
        doReturn(RecentsViewUtils.TaskViewsIterable(recents)).`when`(recents).taskViews
        `when`(recents.currentPageTaskView).thenReturn(cards.first())
        RecentsIconStrip.attach(recents, actions)
        settle()
        return root.children.filterIsInstance<RecentsIconStripView>().single()
    }

    private fun card(ids: List<Int>, direction: Int): TaskView {
        val card = mock(TaskView::class.java)
        val containers = ids.map { id ->
            val name = ComponentName("org.upbox.test.app$id", "Main")
            val key = Task.TaskKey(id, 0, Intent(), name, 0, 0, 0, name, 1, false, false)
            val task = Task(key).apply {
                title = "$id"
                icon = ColorDrawable(Color.BLUE)
            }
            mock(TaskContainer::class.java).also { `when`(it.task).thenReturn(task) }
        }
        `when`(card.taskContainers).thenReturn(containers)
        `when`(card.firstTaskContainer).thenReturn(containers.first())
        `when`(card.layoutDirection).thenReturn(direction)
        return card
    }

    private fun show(mode: RecentsViewMode) {
        RecentsViewPrefs.get(app).setViewMode(mode)
        settle()
        RecentsIconStrip.refreshAll()
        settle()
    }

    private fun settle() = repeat(4) {
        shadowOf(Looper.getMainLooper()).idle()
        root.measure(
            View.MeasureSpec.makeMeasureSpec(SCREEN, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(SCREEN, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, SCREEN, SCREEN)
    }

    /** All apps of the strip from left to right, including those outside its visible part. */
    private fun apps(strip: RecentsIconStripView): List<Int> {
        assertEquals(View.LAYOUT_DIRECTION_LTR, strip.layoutDirection)
        @Suppress("UNCHECKED_CAST")
        val adapter = strip.adapter as RecyclerView.Adapter<RecyclerView.ViewHolder>
        return (0 until adapter.itemCount).map { index ->
            val holder = adapter.createViewHolder(strip, 0)
            adapter.bindViewHolder(holder, index)
            holder.itemView.contentDescription.toString().toInt()
        }
    }

    private fun ringBounds(strip: RecentsIconStripView): IntRange =
        strip.children.single { it.isSelected }.let { it.left..it.right }

    private companion object {
        const val APPS = 14
        const val SCREEN = 1080
    }
}
