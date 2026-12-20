// upbox: non-throwing ProtoLog initialization guard for the quickstep protolog module.
package app.upbox.recents

import android.util.Log
import app.upbox.recents.model.UpboxProtoLogGuard

object RecentsProtoLogHooks {
    private const val TAG = "QuickstepProtoLogGroup"

    @JvmStatic
    fun takeOver(): Boolean = true

    @JvmStatic
    fun takeOver(initialized: Boolean): Boolean = true

    @JvmStatic
    fun isProtoLogInitialized(initialized: Boolean): Boolean {
        if (UpboxProtoLogGuard.shouldWarnOnce(initialized)) {
            Log.w(TAG, "Attempting to log to ProtoLog before initializing it.")
        }
        return UpboxProtoLogGuard.shouldLog(initialized)
    }

    @JvmStatic
    fun guard(initialized: Boolean): Boolean =
        if (takeOver(initialized)) isProtoLogInitialized(initialized) else initialized
}
