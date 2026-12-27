package app.upbox.recents

import android.content.ComponentName
import android.content.Context
import android.os.LocaleList
import com.android.launcher3.util.Executors
import com.android.systemui.shared.recents.model.Task
import com.android.systemui.shared.system.PackageManagerWrapper
import java.util.concurrent.ConcurrentHashMap

/**
 * App names for searching and sorting Recents.
 *
 * Uses the same activity label as the stock card header, so the order does not
 * change once a header has loaded. Names are loaded ahead in the background.
 */
internal object RecentsAppLabels {
    private data class Key(
        val packageName: String,
        val component: ComponentName?,
        val userId: Int,
        val locales: LocaleList,
    )

    private val labels = ConcurrentHashMap<Key, String>()

    fun packageNameOf(task: Task): String? =
        task.key.baseActivity?.packageName
            ?: task.key.component?.packageName
            ?: task.key.packageName
            ?: task.key.baseIntent.component?.packageName

    fun of(context: Context, task: Task): String {
        task.title?.takeIf { it.isNotBlank() }?.let { return it }
        val key = keyOf(context, task) ?: return ""
        return labels[key] ?: load(context, key).also { labels[key] = it }
    }

    /** Loads missing names in the background, so that the next sort finds them. */
    fun warmUp(context: Context, tasks: List<Task>) {
        val missing = tasks
            .filter { it.title.isNullOrBlank() }
            .mapNotNull { keyOf(context, it) }
            .filterNot(labels::containsKey)
        if (missing.isEmpty()) return
        Executors.UI_HELPER_EXECUTOR.execute {
            for (key in missing) labels[key] = load(context, key)
        }
    }

    private fun keyOf(context: Context, task: Task): Key? = Key(
        packageName = packageNameOf(task) ?: return null,
        component = task.key.component,
        userId = task.key.userId,
        locales = context.resources.configuration.locales,
    )

    private fun load(context: Context, key: Key): String {
        val manager = context.packageManager
        val activityLabel = runCatching {
            key.component
                ?.let { PackageManagerWrapper.getInstance().getActivityInfo(it, key.userId) }
                ?.loadLabel(manager)
        }.getOrNull()
        return (activityLabel?.takeIf { it.isNotBlank() } ?: appLabel(context, key.packageName))
            .toString()
            .trim()
    }

    private fun appLabel(context: Context, packageName: String): CharSequence = runCatching {
        val manager = context.packageManager
        manager.getApplicationLabel(manager.getApplicationInfo(packageName, 0))
    }.getOrDefault(packageName)
}
