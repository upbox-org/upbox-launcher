package app.upbox.screenshot

import android.os.Looper
import android.os.SystemClock
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import app.lawnchair.overview.LawnchairOverviewActionsView
import app.lawnchair.overview.TaskOverlayFactoryImpl
import app.lawnchair.preferences.PreferenceManager
import com.android.launcher3.R
import com.android.quickstep.views.OverviewActionsView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The real button bar: a tap counts although the flags of the bar change in the same moment. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp-420dpi")
class RecentsActionTapTest {
    private val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
    private val prefs = PreferenceManager.getInstance(activity).apply {
        recentsActionScreenshot.set(true)
        recentsActionLocked.set(true)
    }
    private val bar = LayoutInflater.from(ContextThemeWrapper(activity, R.style.AppTheme))
        .inflate(R.layout.overview_actions_container, FrameLayout(activity), false)
        as LawnchairOverviewActionsView

    @After
    fun reset() = prefs.recentsActionLocked.set(false)

    @Test
    fun `a scroll that starts or ends during a tap does not drop it`() {
        activity.setContentView(bar)
        bar.setCallbacks(mock(CALLBACKS) as TaskOverlayFactoryImpl.OverlayUICallbacks)
        val lock = bar.findViewById<View>(R.id.action_locked)
        lock.layout(0, 0, 100, 100)
        var taps = 0
        lock.setOnClickListener { taps++ }
        for (flag in listOf(
            OverviewActionsView.DISABLED_SCROLLING,
            OverviewActionsView.DISABLED_NO_THUMBNAIL,
        )) {
            touch(lock, MotionEvent.ACTION_DOWN)
            shadowOf(Looper.getMainLooper()).idle()
            bar.updateDisabledFlags(flag, true)
            touch(lock, MotionEvent.ACTION_UP)
            bar.updateDisabledFlags(flag, true)
            assertFalse(bar.findViewById<View>(R.id.action_screenshot).isEnabled)
            shadowOf(Looper.getMainLooper()).idle()
            bar.updateDisabledFlags(flag, false)
            assertTrue(bar.findViewById<View>(R.id.action_screenshot).isEnabled)
        }
        assertEquals(2, taps)
    }

    private fun touch(view: View, action: Int) {
        val now = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(now, now, action, 50f, 50f, 0)
        view.dispatchTouchEvent(event)
        event.recycle()
    }

    private companion object {
        /** The interface is sealed, so only its private class can stand in for it. */
        val CALLBACKS: Class<*> =
            Class.forName(TaskOverlayFactoryImpl.TaskOverlay::class.java.name + "\$OverlayUICallbacksImpl")
    }
}
