/*
 * upbox-launcher backup profile detection.
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.upbox.backup

import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Process
import android.os.UserManager
import app.upbox.backup.model.DeviceProfile

object DeviceProfiles {
    /** Existing profiles on this device, with their launcher profile serial and type. */
    fun current(context: Context): List<DeviceProfile> {
        val result = mutableListOf<DeviceProfile>()
        val mainUser = Process.myUserHandle()
        val userManager = context.getSystemService(UserManager::class.java)
        runCatching {
            val users = userManager?.userProfiles.orEmpty()
            for (user in users) {
                val serial = runCatching { userManager!!.getSerialNumberForUser(user) }.getOrDefault(-1L)
                if (serial < 0) continue
                val isMain = user == mainUser
                val managed = !isMain && isManagedProfile(context, userManager!!, user)
                result += DeviceProfile(serial = serial, isMain = isMain, isManaged = managed)
            }
        }
        if (result.none { it.isMain }) {
            val mainSerial = runCatching {
                userManager?.getSerialNumberForUser(mainUser)
            }.getOrNull() ?: 0L
            result.add(0, DeviceProfile(serial = mainSerial, isMain = true, isManaged = false))
        }
        return result
    }

    private fun isManagedProfile(context: Context, userManager: UserManager, user: android.os.UserHandle): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            runCatching {
                val info = context.getSystemService(LauncherApps::class.java)?.getLauncherUserInfo(user)
                if (info != null) {
                    return info.userType == UserManager.USER_TYPE_PROFILE_MANAGED
                }
            }
        }
        // Fallback for older releases: a work profile gets a user badge on a drawable it did not
        // have before (the same check ApiWrapper.queryAllUsers does).
        return runCatching {
            val plain = ColorDrawable(Color.TRANSPARENT)
            context.packageManager.getUserBadgedIcon(plain, user) !== plain
        }.getOrDefault(false)
    }
}
