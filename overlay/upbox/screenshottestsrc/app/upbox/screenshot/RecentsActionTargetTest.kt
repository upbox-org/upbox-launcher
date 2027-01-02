package app.upbox.screenshot

import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Matrix
import android.view.View
import android.widget.Button
import androidx.activity.ComponentActivity
import app.lawnchair.overview.LawnchairOverviewActionsView
import app.lawnchair.overview.TaskOverlayFactoryImpl
import app.lawnchair.util.TaskUtilLockState
import app.upbox.recents.RecentsActionButtons
import app.upbox.recents.RecentsAltModeOverlay
import app.upbox.recents.RecentsIconStrip
import app.upbox.recents.RecentsLongPressActions
import com.android.launcher3.LauncherState
import com.android.launcher3.R
import com.android.launcher3.statemanager.StateManager
import com.android.quickstep.TaskOverlayFactory
import com.android.quickstep.views.RecentsView
import com.android.quickstep.views.TaskContainer
import com.android.quickstep.views.TaskThumbnailViewDeprecated
import com.android.quickstep.views.TaskView
import com.android.systemui.shared.recents.model.Task
import com.android.systemui.shared.recents.model.ThumbnailData
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyBoolean
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Which card the Recents buttons work with while the row scrolls. Only the views are mocks. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp-420dpi")
class RecentsActionTargetTest {
    private val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
    private val recents = mock(RecentsView::class.java)
    private val states = mock(StateManager::class.java)
    private val actions = mock(LawnchairOverviewActionsView::class.java)
    private val share = Button(activity)
    private val lock = Button(activity)
    private val screenshot = Button(activity)

    private var callbacks: TaskOverlayFactoryImpl.OverlayUICallbacks? = null
    private var showsUnlock = false
    private val first = card(1)
    private val second = card(2)
    private val pair = card(3, 4)

    @Before
    fun setUp() {
        // The base class sets its own callbacks first.
        doAnswer {
            callbacks = it.getArgument<Any?>(0) as? TaskOverlayFactoryImpl.OverlayUICallbacks
        }.`when`(actions).setCallbacks(any())
        doAnswer { showsUnlock = it.getArgument(0) }.`when`(actions).updateLockAction(anyBoolean())
        `when`(actions.context).thenReturn(activity)
        for ((id, button) in listOf(
            R.id.action_share to share,
            R.id.action_screenshot to screenshot,
            R.id.action_locked to lock,
        )) {
            `when`(actions.findViewById<View>(id)).thenReturn(button)
            `when`(actions.requireViewById<View>(id)).thenReturn(button)
        }
        `when`(recents.context).thenReturn(activity)
        doAnswer { states }.`when`(recents).stateManager
        doAnswer { LauncherState.OVERVIEW }.`when`(states).state
        RecentsLongPressActions.bind(actions) { callbacks }
        RecentsActionButtons.attach(recents, actions)
        scrollTo(first)
        connectsItself(first)
    }

    @After
    fun unlockAll() = (1..4).forEach { lockApp(it, false) }

    @Test
    fun `a tap while the row still scrolls locks the card it goes to`() {
        scrollTo(second)
        lock.performClick()
        assertEquals(setOf(2), lockedApps())
        assertTrue(showsUnlock)
        lock.performClick()
        assertEquals(emptySet<Int>(), lockedApps())
        assertFalse(showsUnlock)
    }

    @Test
    fun `the button shows the state of the card the row goes to`() {
        lockApp(2, true)
        scrollTo(second)
        assertTrue(showsUnlock)
        scrollTo(first)
        assertFalse(showsUnlock)
    }

    @Test
    fun `the card that just left cannot take the buttons back`() {
        lockApp(1, true)
        scrollTo(second)
        connectsItself(second)
        connectsItself(first)
        assertFalse(showsUnlock)
        callbacks!!.onLocked()
        assertEquals(setOf(1, 2), lockedApps())
    }

    @Test
    fun `the buttons follow without a scroll when the next card takes the place`() {
        lockApp(2, true)
        `when`(recents.nextPageTaskView).thenReturn(second)
        RecentsIconStrip.onPageChanged(recents)
        assertTrue(showsUnlock)
    }

    @Test
    fun `a split pair is unlocked as a whole`() {
        lockApp(4, true)
        scrollTo(pair)
        assertTrue(showsUnlock)
        lock.performClick()
        assertEquals(emptySet<Int>(), lockedApps())
        lock.performClick()
        assertEquals(setOf(3), lockedApps())
    }

    @Test
    fun `without a card the buttons do nothing`() {
        scrollTo(null)
        assertNull(callbacks)
        lock.performClick()
        assertEquals(emptySet<Int>(), lockedApps())
    }

    private fun scrollTo(card: TaskView?) {
        `when`(recents.nextPageTaskView).thenReturn(card)
        RecentsAltModeOverlay.onScroll(recents)
    }

    /** What the background flow of a card does as soon as it has its state. */
    private fun connectsItself(card: TaskView) {
        val container = card.firstTaskContainer!!
        container.overlay.initOverlay(container.task, PICTURE, Matrix(), false)
    }

    private fun lockedApps() =
        (1..4).filter { TaskUtilLockState.isTaskLocked(activity, TASKS.getValue(it)) }.toSet()

    private fun lockApp(id: Int, locked: Boolean) {
        val key = TASKS.getValue(id).key
        TaskUtilLockState.setTaskLockState(activity.applicationContext, key.component, locked, key)
    }

    private fun card(vararg ids: Int): TaskView {
        val card = mock(TaskView::class.java)
        `when`(card.context).thenReturn(activity)
        val containers = ids.map { id ->
            val container = mock(TaskContainer::class.java)
            `when`(container.task).thenReturn(TASKS.getValue(id))
            `when`(container.taskView).thenReturn(card)
            `when`(container.thumbnail).thenReturn(PICTURE)
            `when`(container.thumbnailData).thenReturn(ThumbnailData(thumbnail = PICTURE))
            // The feature flags are off here, then the overlay asks the old picture view.
            val picture = mock(TaskThumbnailViewDeprecated::class.java)
            `when`(picture.isRealSnapshot).thenReturn(true)
            `when`(container.thumbnailViewDeprecated).thenReturn(picture)
            val overlay = TaskOverlayFactoryImpl.TaskOverlay(container)
            TaskOverlayFactory.TaskOverlay::class.java.getDeclaredField("mActionsView")
                .apply { isAccessible = true }
                .set(overlay, actions)
            `when`(container.overlay).thenReturn(overlay)
            container
        }
        `when`(card.taskContainers).thenReturn(containers)
        `when`(card.firstTaskContainer).thenReturn(containers.first())
        return card
    }

    private companion object {
        val PICTURE: Bitmap = Bitmap.createBitmap(4, 8, Bitmap.Config.ARGB_8888)
        val TASKS = (1..4).associateWith { id ->
            val name = ComponentName("org.upbox.test.app$id", "Main")
            val intent = Intent().setComponent(name)
            Task(Task.TaskKey(id, 0, intent, name, 0, 0, 0, name, 1, false, false))
        }
    }
}
