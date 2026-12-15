package app.upbox.actions

import android.content.Context
import androidx.annotation.StringRes
import app.upbox.actions.model.WebhookError
import app.upbox.actions.model.WebhookResult
import com.android.launcher3.R

object WebhookTexts {
    @StringRes
    fun errorRes(error: WebhookError): Int = when (error) {
        WebhookError.EMPTY_URL -> R.string.upbox_webhook_error_empty_url
        WebhookError.INVALID_URL -> R.string.upbox_webhook_error_invalid_url
        WebhookError.UNSUPPORTED_SCHEME -> R.string.upbox_webhook_error_unsupported_scheme
        WebhookError.HTTPS_REQUIRED -> R.string.upbox_webhook_error_https_required
        WebhookError.PRIVATE_NETWORK_OPT_IN_REQUIRED -> R.string.upbox_webhook_error_private_opt_in
        WebhookError.INVALID_METHOD -> R.string.upbox_webhook_error_invalid_method
        WebhookError.INVALID_TIMEOUT -> R.string.upbox_webhook_error_invalid_timeout
    }

    fun errorMessage(context: Context, error: WebhookError?): String =
        if (error == null) {
            context.getString(R.string.upbox_webhook_error_generic)
        } else {
            context.getString(errorRes(error))
        }

    fun resultMessage(context: Context, result: WebhookResult): String = when (result) {
        is WebhookResult.Success -> context.getString(R.string.upbox_webhook_success, result.status)
        is WebhookResult.Failure -> context.getString(
            R.string.upbox_webhook_failed,
            result.error?.let { errorMessage(context, it) }
                ?: result.detail
                ?: errorMessage(context, null),
        )
    }
}
