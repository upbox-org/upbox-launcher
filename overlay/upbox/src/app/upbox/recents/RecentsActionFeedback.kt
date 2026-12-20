package app.upbox.recents

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.widget.Toast
import app.upbox.recents.model.RecentsActionFeedbackPolicy
import com.android.launcher3.R

/** Shows brief localized Toast feedback when Overview Screenshot/Share is not ready. */
object RecentsActionFeedback {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JvmStatic
    fun beginScreenshot(context: Context?, screenshot: Bitmap?, proxyActive: Boolean): Boolean {
        if (context == null) return false
        if (!RecentsActionFeedbackPolicy.isPreviewReady(screenshot != null)) {
            showPreviewNotReady(context)
            return false
        }
        if (!RecentsActionFeedbackPolicy.isScreenshotServiceReady(
                proxyActive,
                SystemClock.elapsedRealtime(),
            )
        ) {
            showScreenshotNotReady(context)
            return false
        }
        return true
    }

    @JvmStatic
    fun showPreviewNotReady(context: Context?): Boolean {
        toast(context, R.string.upbox_recents_preview_not_ready)
        return true
    }

    @JvmStatic
    fun showPreviewNotReady(view: View?): Boolean {
        showPreviewNotReady(view?.context)
        return true
    }

    @JvmStatic
    fun showScreenshotNotReady(context: Context?) {
        toast(context, R.string.upbox_recents_screenshot_not_ready)
    }

    @JvmStatic
    fun showShareFailed(context: Context?) {
        toast(context, R.string.upbox_recents_share_failed)
    }

    @JvmStatic
    fun shareFailed(context: Context?, callback: Runnable?) {
        showShareFailed(context)
        callback?.run()
    }

    private fun toast(context: Context?, messageRes: Int) {
        val appContext = context?.applicationContext ?: return
        val show = { Toast.makeText(appContext, messageRes, Toast.LENGTH_SHORT).show() }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            show()
        } else {
            mainHandler.post(show)
        }
    }
}
