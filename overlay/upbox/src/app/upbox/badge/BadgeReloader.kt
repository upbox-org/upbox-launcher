package app.upbox.badge

import android.content.Context
import com.android.launcher3.LauncherAppState
import com.android.launcher3.util.Executors

/**
 * upbox: refreshes launcher icons after a badge change.
 *
 * This mirrors ReloadHelper.reloadIcons(): clear the icon memory cache on the
 * model executor and let the active model reload. No restart is needed.
 */
object BadgeReloader {
    fun reloadNow(context: Context) {
        val appContext = context.applicationContext
        Executors.MODEL_EXECUTOR.execute {
            runCatching {
                LauncherAppState.INSTANCE.get(appContext)?.let { state ->
                    state.iconCache.clearMemoryCache()
                    state.model.reloadIfActive()
                }
            }
        }
    }
}
