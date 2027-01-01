// upbox: removes the launcher's own app card once it is the home app.
package app.upbox.recents

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.app.WindowConfiguration.ACTIVITY_TYPE_HOME
import android.content.Context
import android.os.Bundle
import android.util.Log
import app.upbox.recents.model.RecentsLauncherTaskPolicy
import com.android.launcher3.Launcher
import com.android.launcher3.util.Executors

/**
 * Opened from its icon while another launcher is the home app, the launcher gets an ordinary task.
 * That task stays when it becomes the home app. Opened again, its second launcher instance takes
 * over the home gestures, which then wait forever for a stopped instance to lay out its Recents.
 */
object RecentsLauncherTaskCleaner : Application.ActivityLifecycleCallbacks {
    private const val TAG = "RecentsLauncherTask"

    @JvmStatic
    fun install(context: Context) {
        (context.applicationContext as? Application)?.registerActivityLifecycleCallbacks(this)
    }

    override fun onActivityStarted(activity: Activity) {
        if (activity !is Launcher) return
        val type = activity.resources.configuration.windowConfiguration.activityType
        if (type != ACTIVITY_TYPE_HOME) return
        val tracker = Launcher.ACTIVITY_TRACKER
        if (tracker.getCreatedContext<Launcher>() !== activity) tracker.handleCreate(activity)
        val app = activity.applicationContext
        val taskId = activity.taskId
        val launcher = activity.componentName.className
        Executors.UI_HELPER_EXECUTOR.execute { removeLeftovers(app, taskId, launcher) }
    }

    private fun removeLeftovers(context: Context, homeTaskId: Int, launcher: String) {
        val tasks = context.getSystemService(ActivityManager::class.java).appTasks.mapNotNull { task ->
            try {
                val info = task.taskInfo
                val isHome = info.activityType == ACTIVITY_TYPE_HOME
                task to RecentsLauncherTaskPolicy.Task(info.taskId, info.baseIntent.component?.className, isHome)
            } catch (e: IllegalArgumentException) {
                null // The task ended after it was listed.
            }
        }
        val leftovers = RecentsLauncherTaskPolicy.leftovers(homeTaskId, launcher, tasks.map { it.second })
        tasks.filter { it.second.id in leftovers }.forEach { (task, info) ->
            try {
                task.finishAndRemoveTask()
                Log.i(TAG, "Removed launcher app task ${info.id}, home task is $homeTaskId")
            } catch (e: IllegalArgumentException) {
                Log.i(TAG, "Launcher app task ${info.id} was already gone")
            }
        }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
