/*
 * upbox-launcher: handlers for HTTP webhooks and the work profile toggle.
 */

package app.lawnchair.gestures.handlers

import android.content.Context
import android.os.UserManager
import android.widget.Toast
import app.lawnchair.LawnchairLauncher
import app.lawnchair.gestures.config.Webhook
import app.upbox.actions.WebhookTexts
import app.upbox.actions.WorkProfileSupport
import app.upbox.actions.model.WebhookClient
import app.upbox.actions.model.WebhookRequest
import com.android.launcher3.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class WebhookGestureHandler(
    context: Context,
    private val config: Webhook,
) : GestureHandler(context) {

    override suspend fun onTrigger(launcher: LawnchairLauncher) {
        val result = withContext(Dispatchers.IO) {
            WebhookClient.send(
                WebhookRequest(
                    url = config.url,
                    method = config.method,
                    body = config.body,
                    timeoutSeconds = config.timeoutSeconds,
                    allowPrivateNetwork = config.allowPrivateNetwork,
                ),
            )
        }
        val message = WebhookTexts.resultMessage(launcher, result)
        Toast.makeText(launcher, message, Toast.LENGTH_SHORT).show()
    }
}

class ToggleWorkProfileGestureHandler(context: Context) : GestureHandler(context) {

    override suspend fun onTrigger(launcher: LawnchairLauncher) {
        val profile = WorkProfileSupport.findWorkProfile(launcher)
        if (profile == null) {
            toast(launcher, R.string.upbox_work_profile_missing)
            return
        }
        val userManager = launcher.getSystemService(UserManager::class.java)
        if (userManager == null) {
            toast(launcher, R.string.upbox_work_profile_failed)
            return
        }
        val quiet = runCatching { userManager.isQuietModeEnabled(profile) }.getOrDefault(false)
        val targetQuiet = !quiet
        val accepted = runCatching {
            userManager.requestQuietModeEnabled(targetQuiet, profile)
        }.getOrNull()
        if (accepted == true) {
            toast(
                launcher,
                if (targetQuiet) R.string.upbox_work_profile_paused else R.string.upbox_work_profile_resumed,
            )
        } else {
            toast(launcher, R.string.upbox_work_profile_failed)
        }
    }

    private fun toast(launcher: LawnchairLauncher, res: Int) {
        Toast.makeText(launcher, launcher.getString(res), Toast.LENGTH_SHORT).show()
    }
}
