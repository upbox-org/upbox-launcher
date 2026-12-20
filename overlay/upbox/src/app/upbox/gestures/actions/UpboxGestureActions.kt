// upbox: overlay implementation for the upstream OpenAppGestureHandler shortcut branch.
package app.upbox.gestures.actions

import androidx.core.content.getSystemService
import android.content.pm.LauncherApps
import app.lawnchair.LawnchairLauncher
import app.lawnchair.gestures.handlers.OpenAppTarget

object UpboxGestureActions {
    @JvmStatic
    fun openShortcut(launcher: LawnchairLauncher, target: OpenAppTarget.Shortcut) {
        runCatching {
            launcher.getSystemService<LauncherApps>()?.startShortcut(
                target.packageName,
                target.id,
                null,
                null,
                target.user,
            )
        }.onFailure { ActionErrors.report(launcher, it) }
    }
}
