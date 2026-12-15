package app.upbox.actions

import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.UserManager

/** Finds the managed/work profile without requiring a launcher model reload. */
object WorkProfileSupport {

    @JvmStatic
    fun findWorkProfile(context: Context): UserHandle? {
        val userManager = context.getSystemService(UserManager::class.java) ?: return null
        val profiles = runCatching { userManager.userProfiles }.getOrNull().orEmpty()
        return profiles.firstOrNull { it != Process.myUserHandle() && isManagedProfile(context, it) }
    }

    @JvmStatic
    fun hasWorkProfile(context: Context): Boolean = findWorkProfile(context) != null

    private fun isManagedProfile(context: Context, user: UserHandle): Boolean {
        if (Build.VERSION.SDK_INT >= 35) {
            val launcherApps = context.getSystemService(LauncherApps::class.java)
            val type = runCatching { launcherApps?.getLauncherUserInfo(user)?.userType }.getOrNull()
            if (type != null) return type == UserManager.USER_TYPE_PROFILE_MANAGED
        }
        // Same badge probe Lawnchair uses on older releases (API 26-34).
        val probe = ColorDrawable(Color.TRANSPARENT)
        val badged = runCatching {
            context.packageManager.getUserBadgedIcon(probe, user)
        }.getOrNull() ?: return false
        return badged !== probe
    }
}
