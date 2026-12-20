// upbox: non-throwing ProtoLog initialization guard for the quickstep protolog module.
package app.upbox.recents

import android.util.Log
import app.upbox.recents.model.UpboxProtoLogGuard

object RecentsProtoLogHooks {
    private const val TAG = "QuickstepProtoLogGroup"

    @JvmStatic
    fun takeOver(initialized: Boolean): Boolean = true

    @JvmStatic
    fun isProtoLogInitialized(initialized: Boolean): Boolean {
        if (UpboxProtoLogGuard.shouldWarnOnce(initialized)) {
            Log.w(TAG, "Attempting to log to ProtoLog before initializing it.")
        }
        return UpboxProtoLogGuard.shouldLog(initialized)
    }
}
