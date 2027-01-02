package app.upbox.recents

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.Toast
import androidx.core.view.ViewCompat
import app.lawnchair.overview.LawnchairOverviewActionsView
import app.lawnchair.overview.TaskOverlayFactoryImpl
import app.lawnchair.util.TaskUtilLockState
import app.upbox.recents.model.RecentsLongPressPolicy
import app.upbox.recents.model.RecentsLongPressTarget
import app.upbox.recents.model.RecentsLongPressTip
import com.android.launcher3.R
import com.android.launcher3.util.Executors
import com.android.quickstep.util.ImageActionUtils
import com.android.quickstep.views.RecentsView
import com.android.quickstep.views.RecentsViewContainer
import com.android.quickstep.views.UpboxRecentsViewHooks

/** Short-tap one-time tips and long-press actions for the four Recents buttons. */
object RecentsLongPressActions {
    private const val TAG = "UpboxRecentsLongPress"
    private val mainHandler = Handler(Looper.getMainLooper())

    @JvmStatic
    fun bind(host: LawnchairOverviewActionsView, callbacks: () -> TaskOverlayFactoryImpl.OverlayUICallbacks?) {
        val share = ViewCompat.requireViewById<View>(host, R.id.action_share)
        val locked = ViewCompat.requireViewById<View>(host, R.id.action_locked)
        val screenshot = ViewCompat.requireViewById<View>(host, R.id.action_screenshot)
        bind(
            host,
            share,
            locked,
            screenshot,
            { callbacks()?.onShare() },
            { RecentsActionButtons.toggleLock(host) },
            { callbacks()?.onScreenshot() },
        )
    }

    @JvmStatic
    fun bind(
        host: View,
        share: View,
        locked: View,
        screenshot: View,
        onShare: () -> Unit,
        onLocked: () -> Unit,
        onScreenshot: () -> Unit,
    ) {
        bindShortAndLong(
            host = host,
            button = share,
            tip = RecentsLongPressTip.SHARE,
            tipRes = R.string.upbox_recents_tip_share,
            onClick = onShare,
            onLongClick = { sharePreview(host) },
        )
        bindShortAndLong(
            host = host,
            button = locked,
            tip = RecentsLongPressTip.LOCK,
            tipRes = R.string.upbox_recents_tip_locked,
            onClick = {
                onLocked()
                RecentsInfoBar.scheduleRefresh(host)
            },
            onLongClick = { unlockAll(host) },
        )
        bindShortAndLong(
            host = host,
            button = screenshot,
            tip = RecentsLongPressTip.SCREENSHOT,
            tipRes = R.string.upbox_recents_tip_screenshot,
            onClick = onScreenshot,
            onLongClick = { editPreview(host) },
        )
    }

    @JvmStatic
    fun bindClearAll(host: View, button: View, listener: View.OnClickListener?) {
        button.setOnClickListener { view ->
            showTipOnce(
                view.context,
                RecentsLongPressTip.CLEAR_ALL,
                R.string.upbox_recents_tip_clear_all,
            )
            listener?.onClick(view)
            RecentsInfoBar.scheduleRefresh(host)
        }
        button.setOnLongClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            clearOthers(host, it)
            true
        }
    }

    private fun bindShortAndLong(
        host: View,
        button: View,
        tip: RecentsLongPressTip,
        tipRes: Int,
        onClick: () -> Unit,
        onLongClick: () -> Unit,
    ) {
        button.setOnClickListener {
            showTipOnce(host.context, tip, tipRes)
            RecentsActionButtons.beforeAction(host)
            onClick()
        }
        button.setOnLongClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            onLongClick()
            true
        }
    }

    private fun showTipOnce(context: Context, tip: RecentsLongPressTip, tipRes: Int) {
        if (RecentsPowerPrefs.get(context).markTipSeen(tip)) {
            toast(context, tipRes)
        }
    }

    private fun clearOthers(host: View, button: View) {
        val context = host.context
        val recentsView = recentsView(context) ?: return
        val taskViews = recentsView.taskViews.toList()
        val kept = UpboxRecentsViewHooks.getActionCard(recentsView)
        val targets = taskViews.map { taskView ->
            RecentsLongPressTarget(
                taskId = taskView.taskViewId,
                isFocused = taskView === kept,
                isLocked = TaskUtilLockState.isTaskViewLocked(context, taskView),
            )
        }
        val toClose = if (kept == null) {
            emptyList()
        } else {
            RecentsLongPressPolicy.clearOthersTaskIds(targets)
        }
        if (toClose.isNotEmpty()) {
            recentsView.dismissAllTasksExceptFocused()
            toast(
                context,
                context.getString(R.string.upbox_recents_clear_others_done, toClose.size),
            )
        } else {
            toast(context, R.string.upbox_recents_clear_others_none)
        }
        RecentsInfoBar.scheduleRefresh(host)
    }

    private fun unlockAll(host: View) {
        val context = host.context
        val recentsView = recentsView(context)
        var unlocked = 0
        val seen = HashSet<String>()
        if (recentsView != null) {
            for (taskView in recentsView.taskViews) {
                val containers = runCatching { taskView.taskContainers }.getOrNull() ?: continue
                for (container in containers) {
                    val task = container.task
                    if (!TaskUtilLockState.isTaskLocked(context, task)) continue
                    val component = task.key.component ?: continue
                    val key = component.flattenToString() + "#" + task.key.userId
                    TaskUtilLockState.setTaskLockState(context, component, false, task.key)
                    if (seen.add(key)) unlocked++
                }
            }
        }
        if (unlocked > 0) {
            (host as? LawnchairOverviewActionsView)?.updateLockAction(false)
            val text = if (unlocked == 1) {
                context.getString(R.string.upbox_recents_unlocked_app_one)
            } else {
                context.getString(R.string.upbox_recents_unlocked_apps, unlocked)
            }
            toast(context, text)
        } else {
            toast(context, R.string.upbox_recents_no_locked_apps)
        }
        RecentsInfoBar.scheduleRefresh(host)
    }

    private fun editPreview(host: View) {
        val context = host.context
        val bitmap = focusedPreview(context)
        if (bitmap == null) {
            RecentsActionFeedback.showPreviewNotReady(context)
            return
        }
        val appContext = context.applicationContext
        Executors.UI_HELPER_EXECUTOR.execute {
            val uri = runCatching {
                ImageActionUtils.getImageUri(bitmap, null, appContext, TAG)
            }.getOrNull()
            mainHandler.post {
                if (uri == null) {
                    toast(appContext, R.string.upbox_recents_edit_failed)
                    return@post
                }
                val clip = ClipData.newUri(
                    appContext.contentResolver,
                    appContext.getString(R.string.upbox_recents_clip_label),
                    uri,
                )
                val intent = Intent(Intent.ACTION_EDIT)
                    .setDataAndType(uri, "image/png")
                    .addFlags(
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                            Intent.FLAG_ACTIVITY_NEW_TASK,
                    )
                    .apply { clipData = clip }
                if (intent.resolveActivity(appContext.packageManager) == null) {
                    toast(appContext, R.string.upbox_recents_no_editor)
                    return@post
                }
                runCatching { appContext.startActivity(intent) }.onFailure {
                    toast(appContext, R.string.upbox_recents_no_editor)
                }
            }
        }
    }

    private fun sharePreview(host: View) {
        val context = host.context
        val bitmap = focusedPreview(context)
        if (bitmap == null) {
            RecentsActionFeedback.showPreviewNotReady(context)
            return
        }
        val appContext = context.applicationContext
        Executors.UI_HELPER_EXECUTOR.execute {
            val uri = runCatching {
                ImageActionUtils.getImageUri(bitmap, null, appContext, TAG)
            }.getOrNull()
            mainHandler.post {
                if (uri == null) {
                    RecentsActionFeedback.showShareFailed(appContext)
                    return@post
                }
                val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE)
                    as? ClipboardManager
                if (clipboard == null) {
                    RecentsActionFeedback.showShareFailed(appContext)
                    return@post
                }
                runCatching {
                    val clip = ClipData.newUri(
                        appContext.contentResolver,
                        appContext.getString(R.string.upbox_recents_clip_label),
                        uri,
                    )
                    clipboard.setPrimaryClip(clip)
                }.onSuccess {
                    toast(appContext, R.string.upbox_recents_share_copied)
                }.onFailure {
                    RecentsActionFeedback.showShareFailed(appContext)
                }
            }
        }
    }

    private fun focusedPreview(context: Context): Bitmap? {
        val recentsView = recentsView(context) ?: return null
        return UpboxRecentsViewHooks.getActionCard(recentsView)?.firstTaskContainer?.thumbnail
    }

    private fun recentsView(context: Context): RecentsView<*, *>? =
        runCatching {
            val container: RecentsViewContainer =
                RecentsViewContainer.containerFromContext(context)
            container.getOverviewPanel<RecentsView<*, *>>()
        }.getOrNull()

    private fun toast(context: Context, res: Int) {
        toast(context, context.getString(res))
    }

    private fun toast(context: Context, text: CharSequence) {
        Toast.makeText(context.applicationContext, text, Toast.LENGTH_SHORT).show()
    }
}
