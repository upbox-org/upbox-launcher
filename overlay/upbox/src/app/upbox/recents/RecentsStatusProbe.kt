package app.upbox.recents

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import app.lawnchair.LawnchairApp
import app.upbox.recents.model.RecentsProviderEvaluator
import app.upbox.recents.model.RecentsProviderStatus

/** Non-root Android probe for the Recents provider status and diagnostics. */
object RecentsStatusProbe {
    const val PERMISSION = Manifest.permission.MANAGE_ACTIVITY_TASKS
    const val RECENTS_COMPONENT_RESOURCE = "config_recentsComponentName"

    @SuppressLint("DiscouragedApi")
    fun readConfiguredComponentName(context: Context): String? {
        val resId = context.resources.getIdentifier(
            RECENTS_COMPONENT_RESOURCE,
            "string",
            "android",
        )
        if (resId == 0) return null
        return runCatching { context.resources.getString(resId) }.getOrNull()
    }

    fun isPermissionGranted(context: Context): Boolean =
        context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    fun inspect(context: Context): RecentsProviderStatus {
        val configured = readConfiguredComponentName(context)
        val granted = isPermissionGranted(context)
        val recentsEnabled = runCatching { LawnchairApp.isRecentsEnabled }.getOrDefault(false)
        return RecentsProviderEvaluator.evaluate(
            configuredComponentName = configured,
            packageName = context.packageName,
            permissionGranted = granted,
            recentsEnabled = recentsEnabled,
        )
    }
}
