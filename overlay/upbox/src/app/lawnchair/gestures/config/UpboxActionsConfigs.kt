/*
 * upbox-launcher: gesture action configs for HTTP webhooks and the work profile toggle.
 * They live in the upstream package because GestureHandlerConfig is a sealed class.
 */

package app.lawnchair.gestures.config

import android.content.Context
import android.graphics.drawable.Icon
import app.lawnchair.gestures.handlers.ToggleWorkProfileGestureHandler
import app.lawnchair.gestures.handlers.WebhookGestureHandler
import com.android.launcher3.R
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Sends an HTTP(S) request; HTTP is only allowed for private networks with explicit opt-in. */
@Serializable
@SerialName("upboxWebhook")
data class Webhook(
    val label: String,
    val url: String,
    val method: String,
    val body: String,
    val timeoutSeconds: Int,
    val allowPrivateNetwork: Boolean,
) : GestureHandlerConfig() {
    override fun getIcon(context: Context): Icon = Icon.createWithResource(context, iconRes)

    override fun getLabel(context: Context): String =
        if (label.isBlank()) {
            context.getString(R.string.upbox_action_webhook_option)
        } else {
            context.getString(R.string.upbox_action_webhook_config, label)
        }

    override fun getDisplayLabel(context: Context): String = getLabel(context)

    override fun createHandler(context: Context) = WebhookGestureHandler(context, this)
}

/** Toggles quiet mode of the managed work profile; shown in the picker only if one exists. */
@Serializable
@SerialName("upboxToggleWorkProfile")
object ToggleWorkProfile : GestureHandlerConfig() {
    override val iconRes: Int get() = R.drawable.ic_setting

    override fun getIcon(context: Context): Icon = Icon.createWithResource(context, iconRes)

    override fun getLabel(context: Context): String =
        context.getString(R.string.upbox_action_work_profile_toggle)

    override fun getDisplayLabel(context: Context): String = getLabel(context)

    override fun createHandler(context: Context) = ToggleWorkProfileGestureHandler(context)
}
