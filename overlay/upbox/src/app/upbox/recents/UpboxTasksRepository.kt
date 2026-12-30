package app.upbox.recents

import android.util.Log
import app.upbox.recents.model.RecentsThumbnailPolicy
import com.android.launcher3.util.coroutines.DispatcherProvider
import com.android.quickstep.recents.data.RecentTasksDataSource
import com.android.quickstep.recents.data.RecentTasksRepository
import com.android.quickstep.recents.data.TaskVisualsChangedDelegate
import com.android.quickstep.recents.data.TaskVisualsChangedDelegate.TaskThumbnailChangedCallback
import com.android.quickstep.recents.data.TasksRepository
import com.android.quickstep.task.thumbnail.data.TaskIconDataSource
import com.android.quickstep.task.thumbnail.data.TaskThumbnailDataSource
import com.android.systemui.shared.recents.model.Task
import com.android.systemui.shared.recents.model.ThumbnailData
import com.android.systemui.shared.system.ActivityManagerWrapper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The upstream [TasksRepository] without empty pictures.
 *
 * Android has no picture of an app that is on screen. Upstream asks once per visible card, takes
 * the empty answer for a finished one and draws nothing. Here a card has a real picture or none,
 * and a visible card without one asks again a few times.
 */
class UpboxTasksRepository internal constructor(
    private val tasks: RecentTasksRepository,
    private val pictures: TaskThumbnailDataSource,
    private val visuals: TaskVisualsChangedDelegate,
    private val scope: CoroutineScope,
    private val dispatchers: DispatcherProvider,
    private val pauses: List<Long> = RecentsThumbnailPolicy.RETRY_PAUSES_MS,
    private val capture: suspend (taskId: Int) -> ThumbnailData?,
) : RecentTasksRepository by tasks {
    private val visibleTasks = HashMap<Int, Set<Int>>()
    private val searches = HashMap<Int, Job>()

    override fun setVisibleTasks(displayId: Int, visibleTaskIdList: Set<Int>) {
        tasks.setVisibleTasks(displayId, visibleTaskIdList)
        synchronized(searches) {
            visibleTasks[displayId] = visibleTaskIdList
            val stillVisible = visibleTasks.values.flatten().toSet()
            searches.keys.filter { it !in stillVisible }.forEach { searches.remove(it)?.cancel() }
            for (taskId in visibleTaskIdList) {
                if (searches[taskId]?.isActive == true || hasPicture(taskId)) continue
                searches[taskId] = scope.launch(dispatchers.lightweightBackground) {
                    search(displayId, taskId)
                }
            }
        }
    }

    private fun hasPicture(taskId: Int) = tasks.getCurrentThumbnailById(taskId).isPicture()

    private suspend fun search(displayId: Int, taskId: Int) {
        for ((attempt, pause) in pauses.withIndex()) {
            delay(pause)
            if (hasPicture(taskId)) return
            val task = tasks.getTaskDataById(taskId).first()
            if (task == null) {
                Log.i(TAG, "task $taskId is visible but unknown, loading the list again")
                withContext(dispatchers.main) { tasks.getAllTaskData(displayId, true) }
                continue
            }
            val picture = pictures.getThumbnail(task).orNull()
                ?: if (RecentsThumbnailPolicy.mayCapture(attempt)) capture(taskId).orNull() else null
            Log.i(TAG, "task $taskId had no picture, request ${attempt + 1} found one: ${picture != null}")
            // Reaches the card only once upstream listens, so the next round checks again.
            if (picture != null) visuals.onTaskThumbnailChanged(taskId, picture)
        }
    }

    /**
     * Gives the cards the last pictures of the running apps and waits until they have them, but
     * never for long, because the app stays in front until this returns.
     */
    internal suspend fun showNow(
        updated: Map<Int, ThumbnailData>,
        limitMs: Long = RecentsThumbnailPolicy.SHOW_LIMIT_MS,
    ) {
        fun missing() = updated.filter { (taskId, picture) ->
            picture.isPicture() &&
                tasks.getCurrentThumbnailById(taskId)?.snapshotId != picture.snapshotId
        }
        val shown = withTimeoutOrNull(limitMs) {
            while (true) {
                missing().forEach { (taskId, picture) ->
                    visuals.onTaskThumbnailChanged(taskId, picture)
                }
                if (missing().isEmpty()) break
                delay(FRAME_MS)
            }
        }
        if (shown == null) Log.w(TAG, "no card took the pictures of ${missing().keys}")
    }

    companion object {
        private const val TAG = "UpboxTasksRepository"
        private const val FRAME_MS = 16L

        /** Same parameters as the constructor of [TasksRepository], which it replaces. */
        @JvmStatic
        fun create(
            recents: RecentTasksDataSource,
            thumbnails: TaskThumbnailDataSource,
            icons: TaskIconDataSource,
            visuals: TaskVisualsChangedDelegate,
            scope: CoroutineScope,
            dispatchers: DispatcherProvider,
        ): RecentTasksRepository {
            RecentsSnapshotListener.register()
            val system = ActivityManagerWrapper.getInstance()
            return create(
                recents, thumbnails, icons, visuals, scope, dispatchers,
                RecentsThumbnailPolicy.RETRY_PAUSES_MS,
                { taskId ->
                    withContext(dispatchers.ioBackground) { system.getTaskThumbnail(taskId, true) }
                },
                { taskId ->
                    withContext(dispatchers.ioBackground) { system.takeTaskThumbnail(taskId) }
                },
            )
        }

        internal fun create(
            recents: RecentTasksDataSource,
            thumbnails: TaskThumbnailDataSource,
            icons: TaskIconDataSource,
            visuals: TaskVisualsChangedDelegate,
            scope: CoroutineScope,
            dispatchers: DispatcherProvider,
            pauses: List<Long>,
            lowResolution: suspend (taskId: Int) -> ThumbnailData?,
            capture: suspend (taskId: Int) -> ThumbnailData?,
        ): UpboxTasksRepository {
            val pictures = PictureSource(thumbnails, lowResolution)
            val tasks = TasksRepository(
                recents, pictures, icons, PictureVisuals(visuals), scope, dispatchers,
            )
            return UpboxTasksRepository(
                tasks, pictures, visuals, scope, dispatchers, pauses, capture,
            )
        }

        /** Whether [repository] took care of the pictures. Upstream then need not wait for them. */
        @JvmStatic
        suspend fun showNow(
            repository: RecentTasksRepository,
            updated: Map<Int, ThumbnailData>,
        ): Boolean {
            (repository as? UpboxTasksRepository ?: return false).showNow(updated)
            return true
        }
    }
}

/** Answers with a real picture or null. A good picture survives an empty answer. */
internal class PictureSource(
    private val source: TaskThumbnailDataSource,
    private val lowResolution: suspend (taskId: Int) -> ThumbnailData?,
) : TaskThumbnailDataSource {
    override suspend fun getThumbnail(task: Task): ThumbnailData? =
        source.getThumbnail(task).orNull()
            ?: task.thumbnail.orNull()
            // Android 16 QPR2 keeps only the small picture in memory.
            ?: lowResolution(task.key.id).orNull()
}

/**
 * Turns an empty picture into none. Only an invalidated one arrives here empty: Android deletes the
 * picture of an app with sensitive content while the screen is shared, so it must not stay.
 *
 * Only for registering callbacks. Announce pictures to [visuals] itself: Kotlin does not delegate
 * the methods that have a default body in Java, so here they would do nothing.
 */
private class PictureVisuals(
    private val visuals: TaskVisualsChangedDelegate,
) : TaskVisualsChangedDelegate by visuals {
    override fun registerTaskThumbnailChangedCallback(
        taskKey: Task.TaskKey,
        taskThumbnailChangedCallback: TaskThumbnailChangedCallback,
    ) = visuals.registerTaskThumbnailChangedCallback(
        taskKey,
        object : TaskThumbnailChangedCallback by taskThumbnailChangedCallback {
            override fun onTaskThumbnailChanged(thumbnailData: ThumbnailData?) =
                taskThumbnailChangedCallback.onTaskThumbnailChanged(thumbnailData.orNull())
        },
    )
}

private fun ThumbnailData?.isPicture(): Boolean = this?.thumbnail != null

private fun ThumbnailData?.orNull(): ThumbnailData? = takeIf { it.isPicture() }
