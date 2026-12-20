// upbox: strict mode diagnostics for debug builds only.
package app.upbox.debug

import android.content.Context
import android.os.StrictMode
import com.android.launcher3.BuildConfig
import com.android.launcher3.logging.FileLog
import com.android.launcher3.util.LockedUserState
import java.io.File

/**
 * Installs StrictMode logging in debug builds so main-thread disk, network and
 * slow work in Wobblechair code is reported during emulator QA. Release builds
 * skip the entire block and keep the stock policies.
 */
object UpboxDebugHooks {
    @JvmStatic
    fun install(context: Context) {
        if (!BuildConfig.DEBUG) return
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectDiskReads()
                .detectDiskWrites()
                .detectNetwork()
                .detectCustomSlowCalls()
                .penaltyLog()
                .build(),
        )
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder()
                .detectLeakedClosableObjects()
                .detectLeakedRegistrationObjects()
                .penaltyLog()
                .build(),
        )
    }

    @JvmStatic
    fun deferFileLog(context: Context) {
        LockedUserState.get(context).runOnUserUnlocked(Runnable {
            FileLog.setDir(File(context.applicationInfo.dataDir, "files"))
        })
    }
}
