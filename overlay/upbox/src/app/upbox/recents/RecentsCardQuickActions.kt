package app.upbox.recents

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.PopupMenu
import android.widget.Toast
import app.upbox.recents.model.RecentsPreviewBlurPolicy
import com.android.launcher3.R
import com.android.quickstep.views.TaskContainer
import com.android.quickstep.views.TaskView
import com.android.quickstep.views.TaskViewIcon
import com.android.systemui.shared.recents.model.Task

/** Card-header long-press popup with preview blur, App info and Force stop quick actions. */
object RecentsCardQuickActions {
    private const val PERMISSION_FORCE_STOP = "android.permission.FORCE_STOP_PACKAGES"
    private const val MENU_BLUR_PREVIEW = 1
    private const val MENU_APP_INFO = 2
    private const val MENU_FORCE_STOP = 3

    @JvmStatic
    fun show(taskView: TaskView, iconView: TaskViewIcon): Boolean {
        val anchor = iconView.asView()
        val container = taskView.taskContainers.firstOrNull { it.iconView === iconView }
        return show(taskView, anchor, container)
    }

    @JvmStatic
    fun show(taskView: TaskView, anchor: View, container: TaskContainer?): Boolean {
        anchor.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        val context = anchor.context
        val packageName = container?.let { packageNameOf(it.task) }
        val blurPrefs = RecentsPreviewBlurPrefs.get(context)
        val blurConfig = blurPrefs.snapshot()
        val popup = PopupMenu(context, anchor)
        var order = 0
        if (blurConfig.blurPreviewsEnabled) {
            val blurred = RecentsPreviewBlurPolicy.shouldBlur(
                true,
                packageName,
                blurConfig.blurredPackages,
            )
            popup.menu.add(
                0,
                MENU_BLUR_PREVIEW,
                order++,
                if (blurred) {
                    R.string.upbox_recents_action_unblur_preview
                } else {
                    R.string.upbox_recents_action_blur_preview
                },
            )
        }
        popup.menu.add(0, MENU_APP_INFO, order++, R.string.upbox_recents_action_app_info)
        popup.menu.add(0, MENU_FORCE_STOP, order, R.string.upbox_recents_action_force_stop)
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                MENU_BLUR_PREVIEW -> {
                    togglePreviewBlur(context, taskView, packageName)
                    true
                }
                MENU_APP_INFO -> {
                    openAppInfo(context, packageName)
                    true
                }
                MENU_FORCE_STOP -> {
                    forceStop(context, taskView, packageName)
                    true
                }
                else -> false
            }
        }
        runCatching { popup.show() }
        return true
    }

    private fun togglePreviewBlur(context: Context, taskView: TaskView, packageName: String?) {
        if (packageName.isNullOrBlank()) {
            toast(context, R.string.upbox_recents_preview_blur_unavailable)
            return
        }
        val prefs = RecentsPreviewBlurPrefs.get(context)
        if (!prefs.snapshot().blurPreviewsEnabled) {
            prefs.setBlurPreviewsEnabled(true)
        }
        val nowBlurred = prefs.togglePackage(packageName)
        RecentsPreviewBlur.applyAll(taskView.recentsView)
        RecentsAltModeOverlay.refreshAll()
        toast(
            context,
            if (nowBlurred) {
                R.string.upbox_recents_preview_blurred
            } else {
                R.string.upbox_recents_preview_unblurred
            },
        )
    }

    private fun forceStop(context: Context, taskView: TaskView, packageName: String?) {
        if (packageName == null) {
            toast(context, R.string.upbox_recents_app_info_unavailable)
            return
        }
        val granted = context.checkSelfPermission(PERMISSION_FORCE_STOP) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) {
            fallbackForceStop(context, packageName)
            return
        }
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        if (manager == null) {
            fallbackForceStop(context, packageName)
            return
        }
        try {
            manager.forceStopPackage(packageName)
        } catch (e: SecurityException) {
            fallbackForceStop(context, packageName)
            return
        } catch (e: Exception) {
            fallbackForceStop(context, packageName)
            return
        }
        runCatching { taskView.recentsView?.dismissTaskView(taskView, true, true) }
        RecentsInfoBar.refreshAll()
        toast(
            context,
            context.getString(
                R.string.upbox_recents_force_stopped,
                appLabel(context, packageName),
            ),
        )
    }

    private fun fallbackForceStop(context: Context, packageName: String) {
        toast(context, R.string.upbox_recents_force_stop_failed)
        openAppInfo(context, packageName)
    }

    private fun openAppInfo(context: Context, packageName: String?) {
        if (packageName == null) {
            toast(context, R.string.upbox_recents_app_info_unavailable)
            return
        }
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }.onFailure {
            toast(context, R.string.upbox_recents_app_info_unavailable)
        }
    }

    private fun packageNameOf(task: Task): String? =
        task.key.baseActivity?.packageName
            ?: task.key.component?.packageName
            ?: task.key.packageName
            ?: task.key.baseIntent.component?.packageName

    private fun appLabel(context: Context, packageName: String): String =
        runCatching {
            val manager = context.packageManager
            manager.getApplicationLabel(manager.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault(packageName)

    private fun toast(context: Context, res: Int) {
        Toast.makeText(context.applicationContext, res, Toast.LENGTH_SHORT).show()
    }

    private fun toast(context: Context, text: CharSequence) {
        Toast.makeText(context.applicationContext, text, Toast.LENGTH_SHORT).show()
    }
}
