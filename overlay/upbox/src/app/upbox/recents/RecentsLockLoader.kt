package app.upbox.recents

import android.content.Context
import com.android.launcher3.util.Executors.MAIN_EXECUTOR
import com.android.launcher3.util.LockedUserState

/** Direct Boot guard for the app locks, which are in credential encrypted storage. */
object RecentsLockLoader {
    /** Runs [load] now, or on the main thread after the first unlock of a boot. */
    @JvmStatic
    fun whenUnlocked(context: Context, load: () -> Unit) {
        val state = LockedUserState.get(context)
        if (state.isUserUnlocked) load() else state.runOnUserUnlocked { MAIN_EXECUTOR.execute(load) }
    }
}
