package app.upbox.screenshot

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.recyclerview.widget.LinearLayoutManager
import app.upbox.recents.RecentsIconStripView
import app.upbox.recents.model.RecentsIconStripItem
import app.upbox.recents.model.RecentsIconStripPolicy
import com.android.quickstep.views.TaskContainer
import com.android.systemui.shared.recents.model.Task
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Real RecyclerView layout checks for the quick strip's initial focus position. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp-420dpi")
class RecentsIconStripCenteringTest {

    @Test
    fun `first centering keeps the focused item inside the strip`() {
        for (rtl in listOf(false, true)) {
            for (focusedIndex in listOf(0, 10, 19)) {
                assertFirstCenteringVisible(focusedIndex, rtl)
            }
        }
    }

    @Test
    fun `width change recenters the focused item inside the strip`() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val density = activity.resources.displayMetrics.density
        val height = RecentsIconStripPolicy.heightPx(density)
        val strip = newStrip(activity, focused = 10, notificationCount = 0)
        strip.centerOn(10, smooth = false)
        val root = FrameLayout(activity)
        root.addView(strip, FrameLayout.LayoutParams(stripWidth(density, 1000), height))
        activity.setContentView(root)
        settle(root, stripWidth(density, 1000), height)
        assertFocusedInside(strip, 10, stripWidth(density, 1000))

        val newWidth = stripWidth(density, 600)
        strip.layoutParams = (strip.layoutParams as FrameLayout.LayoutParams).apply {
            width = newWidth
        }
        strip.centerOn(19, smooth = false)
        settle(root, newWidth, height)
        assertFocusedInside(strip, 19, newWidth, "after width change")
    }

    @Test
    fun `refresh without a focus change does not pull user scrolling back`() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val density = activity.resources.displayMetrics.density
        val width = stripWidth(density, 1000)
        val height = RecentsIconStripPolicy.heightPx(density)
        val strip = newStrip(activity, focused = 19, notificationCount = 0)
        strip.centerOn(19, smooth = false)
        val root = FrameLayout(activity)
        root.addView(strip, FrameLayout.LayoutParams(width, height))
        activity.setContentView(root)
        settle(root, width, height)
        assertFocusedInside(strip, 19, width)
        val endOffset = strip.computeHorizontalScrollOffset()

        strip.scrollBy(-300, 0)
        shadowOf(Looper.getMainLooper()).idle()
        val before = strip.computeHorizontalScrollOffset()
        assertTrue("user scroll should move away from the end", before < endOffset)
        val refreshed = entries(focused = 19, notificationCount = 7)
        strip.submit(refreshed, {}, { _, _ -> })
        settle(root, width, height)
        assertEquals(before, strip.computeHorizontalScrollOffset())
    }

    private fun assertFirstCenteringVisible(focusedIndex: Int, rtl: Boolean) {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val context = if (rtl) rtlContext(activity) else activity
        val density = context.resources.displayMetrics.density
        val width = stripWidth(density, 1000)
        val height = RecentsIconStripPolicy.heightPx(density)
        val strip = newStrip(context, focusedIndex, notificationCount = 0)
        strip.centerOn(focusedIndex, smooth = false)
        val root = FrameLayout(context)
        root.addView(strip, FrameLayout.LayoutParams(width, height))
        activity.setContentView(root)
        settle(root, width, height)
        assertFocusedInside(strip, focusedIndex, width, if (rtl) "rtl" else "ltr")
    }

    private fun newStrip(
        context: Context,
        focused: Int,
        notificationCount: Int,
    ): RecentsIconStripView = RecentsIconStripView(context).apply {
        visibility = View.VISIBLE
        alpha = 1f
        setInsets(Rect())
        submit(entries(focused, notificationCount), {}, { _, _ -> })
    }

    private fun entries(focused: Int, notificationCount: Int): List<RecentsIconStripView.Entry> =
        (0 until 20).map { index ->
            val task = Task().apply {
                icon = ColorDrawable(Color.rgb(60 + index, 120, 200))
                colorPrimary = Color.rgb(60 + index, 120, 200)
            }
            val container = Mockito.mock(TaskContainer::class.java)
            Mockito.`when`(container.task).thenReturn(task)
            RecentsIconStripView.Entry(
                item = RecentsIconStripItem(
                    taskId = index + 1,
                    packageName = "org.upbox.test.app$index",
                    contentDescription = "App $index",
                    isFocused = index == focused,
                    isLocked = false,
                    notificationCount = if (index == 0) notificationCount else 0,
                ),
                container = container,
            )
        }

    private fun rtlContext(base: Context): Context {
        val config = Configuration(base.resources.configuration)
        val locale = Locale.forLanguageTag("ar")
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        val context = base.createConfigurationContext(config)
        assertEquals(View.LAYOUT_DIRECTION_RTL, context.resources.configuration.layoutDirection)
        return context
    }

    private fun stripWidth(density: Float, availableWidthPx: Int): Int =
        RecentsIconStripPolicy.stripWidthPx(20, density, availableWidthPx)

    private fun settle(root: FrameLayout, width: Int, height: Int) {
        val widthSpec = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY)
        val heightSpec = View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        repeat(4) {
            shadowOf(Looper.getMainLooper()).idle()
            root.measure(widthSpec, heightSpec)
            root.layout(0, 0, width, height)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun assertFocusedInside(
        strip: RecentsIconStripView,
        focusedIndex: Int,
        width: Int,
        label: String = "",
    ) {
        val manager = strip.layoutManager as LinearLayoutManager
        val child = manager.findViewByPosition(focusedIndex)
        assertNotNull("$label focused item $focusedIndex is not laid out", child)
        child!!
        assertTrue(
            "$label focused item $focusedIndex bounds [${child.left},${child.right}] outside 0..$width",
            child.left >= 0 && child.right <= width,
        )
    }
}
