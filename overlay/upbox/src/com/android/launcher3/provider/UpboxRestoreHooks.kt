// upbox: short bridge for RestoreDbTask profile mapping hooks.
package com.android.launcher3.provider

import android.content.Context
import android.os.UserHandle
import app.upbox.backup.UpboxBackupHooks
import com.android.launcher3.model.ModelDbController

object UpboxRestoreHooks {
    @JvmStatic
    fun mapProfile(
        context: Context,
        controller: ModelDbController,
        oldProfileId: Long,
        oldManagedProfileId: Long,
        user: UserHandle?,
    ): Long {
        val ancestral = if (user == null) -1L else controller.getSerialNumberForUser(user)
        return UpboxBackupHooks.mapManagedProfile(
            context,
            controller,
            oldProfileId,
            oldManagedProfileId,
            ancestral,
        )
    }
}
