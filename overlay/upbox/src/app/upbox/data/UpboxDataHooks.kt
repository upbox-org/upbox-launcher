// upbox: single install hook for automatic backups and the privacy screen.
package app.upbox.data

import android.content.Context
import app.upbox.privacy.UpboxPrivacyHooks

object UpboxDataHooks {
    @JvmStatic
    fun install(context: Context) {
        app.upbox.drawer.DrawerSearchBarPreferences.warmUp(context)
        AutoBackupManager.install(context)
        UpboxPrivacyHooks.install(context)
        app.upbox.recents.RecentsLauncherTaskCleaner.install(context)
    }
}
