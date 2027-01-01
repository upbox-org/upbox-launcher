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
import java.time.Duration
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
    fun `animated centering reaches the exact target for 14 and 20 entries`() {
        for (count in listOf(14, 20)) {
            val targets = listOf(
                Triple(0, count - 1, "first from last"),
                Triple(1, 0, "first from second"),
                Triple(count / 2, count - 1, "middle from last"),
                Triple(count / 2 - 1, count / 2, "middle from neighbour"),
                Triple(count - 1, 0, "last from first"),
                Triple(count - 2, count - 1, "last from penultimate"),
            )
            for (rtl in listOf(false, true)) {
                for ((from, target, label) in targets) {
                    assertAnimatedCenter(count, target, from, rtl, label)
                }
            }
        }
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
        itemCount: Int = 20,
    ): RecentsIconStripView = RecentsIconStripView(context).apply {
        visibility = View.VISIBLE
        alpha = 1f
        setInsets(Rect())
        submit(entries(focused, notificationCount, itemCount), {}, { _, _ -> })
    }

    private fun entries(
        focused: Int,
        notificationCount: Int,
        itemCount: Int = 20,
    ): List<RecentsIconStripView.Entry> =
        (0 until itemCount).map { index ->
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

    private fun stripWidth(density: Float, availableWidthPx: Int, itemCount: Int = 20): Int =
        RecentsIconStripPolicy.stripWidthPx(itemCount, density, availableWidthPx)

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

    private fun assertAnimatedCenter(
        itemCount: Int,
        target: Int,
        from: Int,
        rtl: Boolean,
        label: String,
    ) {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val context = if (rtl) rtlContext(activity) else activity
        val density = context.resources.displayMetrics.density
        val width = stripWidth(density, 1000, itemCount)
        val height = RecentsIconStripPolicy.heightPx(density)
        val strip = newStrip(context, focused = from, notificationCount = 0, itemCount = itemCount)
        strip.centerOn(from, smooth = false)
        val root = FrameLayout(context)
        root.addView(strip, FrameLayout.LayoutParams(width, height))
        activity.setContentView(root)
        settle(root, width, height)
        strip.centerOn(target, smooth = true)
        settleAnimated(root, width, height)
        val manager = strip.layoutManager as LinearLayoutManager
        val child = manager.findViewByPosition(target)
        assertNotNull("$label item $target not laid out in $itemCount item strip (rtl=$rtl)", child)
        child!!
        val expectedLeft = strip.paddingLeft +
            RecentsIconStripPolicy.centerItemOffset(target, itemCount, width, density)
        assertEquals(
            "$label item $target left in $itemCount item strip (rtl=$rtl)",
            expectedLeft.toFloat(),
            child.left.toFloat(),
            1.0f,
        )
        assertTrue(
            "$label item $target bounds [${child.left},${child.right}] outside strip $width",
            child.left >= 0 && child.right <= width,
        )
        assertTrue(
            "$label item $target lacks normal padding: [${child.left},${child.right}]/$width",
            child.left >= strip.paddingLeft - 1 && child.right <= width - strip.paddingRight + 1,
        )
    }

    private fun settleAnimated(root: FrameLayout, width: Int, height: Int) {
        val widthSpec = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY)
        val heightSpec = View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        repeat(100) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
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
