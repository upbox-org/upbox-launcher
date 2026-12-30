package app.upbox.screenshot

import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.ColorDrawable
import app.upbox.recents.UpboxTasksRepository
import com.android.launcher3.util.coroutines.DispatcherProvider
import com.android.quickstep.HighResLoadingState.HighResLoadingStateChangedCallback
import com.android.quickstep.TaskIconCache.TaskCacheEntry
import com.android.quickstep.recents.data.HighResLoadingStateNotifier
import com.android.quickstep.recents.data.RecentTasksDataSource
import com.android.quickstep.recents.data.RecentTasksRepository
import com.android.quickstep.recents.data.TaskVisualsChangeNotifier
import com.android.quickstep.recents.data.TaskVisualsChangedDelegateImpl
import com.android.quickstep.recents.viewmodel.RecentsViewData
import com.android.quickstep.recents.viewmodel.RecentsViewModel
import com.android.quickstep.task.thumbnail.data.TaskIconDataSource
import com.android.quickstep.task.thumbnail.data.TaskThumbnailDataSource
import com.android.quickstep.util.GroupTask
import com.android.quickstep.util.SingleTask
import com.android.quickstep.util.TaskVisualsChangeListener
import com.android.systemui.shared.recents.model.Task
import com.android.systemui.shared.recents.model.ThumbnailData
import java.util.concurrent.atomic.AtomicInteger
import java.util.function.Consumer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Recents cards when Android has no picture of an app at first and a real one later. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RecentsPicturesTest {
    private val dispatchers = object : DispatcherProvider {
        override val default: CoroutineDispatcher = Dispatchers.Default
        override val main: CoroutineDispatcher = Dispatchers.Default
        override val ioBackground: CoroutineDispatcher = Dispatchers.Default
        override val lightweightBackground: CoroutineDispatcher = Dispatchers.Default
        override val unconfined: CoroutineDispatcher = Dispatchers.Unconfined
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val visuals = TaskVisualsChangedDelegateImpl(
        object : TaskVisualsChangeNotifier {
            override fun addThumbnailChangeListener(listener: TaskVisualsChangeListener) = Unit
            override fun removeThumbnailChangeListener(listener: TaskVisualsChangeListener) = Unit
        },
        object : HighResLoadingStateNotifier {
            override fun addCallback(callback: HighResLoadingStateChangedCallback) = Unit
            override fun removeCallback(callback: HighResLoadingStateChangedCallback) = Unit
        },
    )
    private val empty = ThumbnailData()
    private val real = picture(7)
    private val requests = AtomicInteger()

    @Volatile private var answer: ThumbnailData? = empty
    @Volatile private var lowResolution: ThumbnailData? = empty
    @Volatile private var captured: ThumbnailData? = null

    @After
    fun stop() = scope.cancel()

    @Test
    fun `an empty answer is asked again and the card gets the later picture`() = runBlocking {
        val tasks = open()
        eventually { requests.get() >= 1 }
        assertNull(tasks.getCurrentThumbnailById(TASK)?.thumbnail)
        answer = real
        eventually { tasks.getCurrentThumbnailById(TASK) === real }
    }

    @Test
    fun `a request that survived the swipe does not keep the card empty`() = runBlocking {
        val tasks = open(pauses = listOf(1L))
        eventually { requests.get() >= 2 }
        delay(50)
        answer = real
        // Recents opens again. Upstream still has the request and does not ask.
        tasks.setVisibleTasks(0, setOf(TASK, 99))
        eventually { tasks.getCurrentThumbnailById(TASK) === real }
    }

    @Test
    fun `an empty picture is no picture, so the card draws its plate`() = runBlocking {
        val tasks = open(pauses = emptyList())
        eventually { requests.get() >= 1 }
        delay(50)
        assertNull(tasks.getCurrentThumbnailById(TASK))
    }

    @Test
    fun `an empty answer never replaces a good picture`() = runBlocking {
        answer = picture(7, reduced = true)
        val tasks = open()
        eventually { tasks.getCurrentThumbnailById(TASK) === answer }
        val before = answer
        answer = empty
        delay(50)
        val asked = requests.get()
        visuals.onHighResLoadingStateChanged(true)
        eventually { requests.get() > asked }
        delay(50)
        assertSame(before, tasks.getCurrentThumbnailById(TASK))
    }

    @Test
    fun `the small picture is used while there is no large one`() = runBlocking {
        lowResolution = picture(8, reduced = true)
        val tasks = open(pauses = emptyList())
        eventually { tasks.getCurrentThumbnailById(TASK) === lowResolution }
    }

    @Test
    fun `the system takes a picture if there is none at all`() = runBlocking {
        captured = real
        val tasks = open()
        eventually { tasks.getCurrentThumbnailById(TASK) === real }
    }

    @Test
    fun `a card that is no longer visible does not ask on`() = runBlocking {
        val tasks = open(pauses = List(200) { 10L })
        eventually { requests.get() >= 3 }
        tasks.setVisibleTasks(0, emptySet())
        delay(50)
        val asked = requests.get()
        delay(100)
        assertEquals(asked, requests.get())
    }

    @Test
    fun `the end of a gesture hands its picture to the card`() = runBlocking {
        val tasks = open(pauses = emptyList())
        eventually { requests.get() >= 1 }
        assertTrue(endGesture(tasks, real))
        assertSame(real, tasks.getCurrentThumbnailById(TASK))
    }

    @Test
    fun `the end of a gesture never waits for an empty picture`() = runBlocking {
        answer = real
        val tasks = open(pauses = emptyList())
        eventually { tasks.getCurrentThumbnailById(TASK) === real }
        assertTrue(endGesture(tasks, empty))
        assertSame(real, tasks.getCurrentThumbnailById(TASK))
    }

    @Test
    fun `the end of a gesture does not wait forever for a card that is gone`() = runBlocking {
        val tasks = open(pauses = emptyList(), known = false)
        assertTrue(endGesture(tasks, real))
    }

    /** Whether waiting for the pictures ends in time. */
    private suspend fun endGesture(tasks: RecentTasksRepository, last: ThumbnailData): Boolean {
        val model = RecentsViewModel(tasks, RecentsViewData(), 0)
        model.updateVisibleTasks(listOf(TASK))
        return withTimeoutOrNull(2_000) {
            model.waitForThumbnailsToUpdate(mapOf(TASK to last))
            true
        } ?: false
    }

    private fun open(
        pauses: List<Long> = List(100) { 10L },
        known: Boolean = true,
    ): RecentTasksRepository {
        val task = Task(Task.TaskKey(TASK, 0, Intent(), ComponentName("a", "b"), 0, 2000))
        val recents = object : RecentTasksDataSource {
            override fun getTasks(callback: Consumer<List<GroupTask>>?): Int {
                callback?.accept(if (known) listOf(SingleTask(task)) else emptyList())
                return 0
            }
        }
        val pictures = object : TaskThumbnailDataSource {
            override suspend fun getThumbnail(task: Task): ThumbnailData? {
                requests.incrementAndGet()
                return answer
            }
        }
        val icons = object : TaskIconDataSource {
            override suspend fun getIcon(task: Task) = TaskCacheEntry(ColorDrawable(0), "", "")
        }
        return UpboxTasksRepository.create(
            recents, pictures, icons, visuals, scope, dispatchers, pauses,
            { lowResolution }, { captured },
        ).also {
            it.getAllTaskData(0, true)
            it.setVisibleTasks(0, setOf(TASK))
        }
    }

    private fun picture(id: Long, reduced: Boolean = false) = ThumbnailData(
        thumbnail = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888),
        reducedResolution = reduced,
        snapshotId = id,
    )

    private suspend fun eventually(condition: () -> Boolean) = assertNotNull(
        "nothing happened within 2 s",
        withTimeoutOrNull(2_000) { while (!condition()) delay(5); true },
    )

    private companion object {
        const val TASK = 3
    }
}
