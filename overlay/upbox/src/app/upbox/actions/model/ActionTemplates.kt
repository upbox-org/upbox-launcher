/*
 * upbox-launcher: built-in action templates.
 * Pure Kotlin data so template resolution can be tested on the JVM.
 */

package app.upbox.actions.model

enum class ActionTemplateKind { INTENT, WEBHOOK }

data class WebhookTemplate(
    val label: String,
    val url: String,
    val method: String,
    val body: String,
    val timeoutSeconds: Int,
    val allowPrivateNetwork: Boolean,
)

data class ActionTemplate(
    val id: String,
    val kind: ActionTemplateKind,
    val intentLabel: String? = null,
    val intentUri: String? = null,
    val webhook: WebhookTemplate? = null,
)

/**
 * Common Android intents and the Home Assistant webhook template.
 *
 * Only platform intents are included. No app-specific intents (for example WG Tunnel) are
 * listed unless their action/extra contract is verified from public app documentation or the
 * app's manifest.
 */
object ActionTemplates {
    const val WIFI_PANEL = "wifi_panel"
    const val BLUETOOTH_SETTINGS = "bluetooth_settings"
    const val INTERNET_PANEL = "internet_panel"
    const val OPEN_URL = "open_url"
    const val DIAL = "dial"
    const val SHARE_TEXT = "share_text"
    const val HOME_ASSISTANT_WEBHOOK = "home_assistant_webhook"

    const val WIFI_PANEL_URI = "intent:#Intent;action=android.settings.panel.action.WIFI;end"
    const val BLUETOOTH_SETTINGS_URI = "intent:#Intent;action=android.settings.BLUETOOTH_SETTINGS;end"
    const val INTERNET_PANEL_URI = "intent:#Intent;action=android.settings.panel.action.INTERNET_CONNECTIVITY;end"
    const val OPEN_URL_URI = "https://example.com"
    const val DIAL_URI = "tel:123456789"
    const val SHARE_TEXT_URI =
        "intent:#Intent;action=android.intent.action.SEND;type=text/plain;S.android.intent.extra.TEXT=Hello%20from%20Wobblechair;end"

    const val HOME_ASSISTANT_URL =
        "https://homeassistant.local:8123/api/webhook/your-webhook-id"
    const val HOME_ASSISTANT_BODY = "{\"source\":\"wobblechair\"}"

    val all: List<ActionTemplate> = listOf(
        ActionTemplate(
            id = WIFI_PANEL,
            kind = ActionTemplateKind.INTENT,
            intentLabel = "Wi-Fi panel",
            intentUri = WIFI_PANEL_URI,
        ),
        ActionTemplate(
            id = BLUETOOTH_SETTINGS,
            kind = ActionTemplateKind.INTENT,
            intentLabel = "Bluetooth settings",
            intentUri = BLUETOOTH_SETTINGS_URI,
        ),
        ActionTemplate(
            id = INTERNET_PANEL,
            kind = ActionTemplateKind.INTENT,
            intentLabel = "Internet panel",
            intentUri = INTERNET_PANEL_URI,
        ),
        ActionTemplate(
            id = OPEN_URL,
            kind = ActionTemplateKind.INTENT,
            intentLabel = "Open URL",
            intentUri = OPEN_URL_URI,
        ),
        ActionTemplate(
            id = DIAL,
            kind = ActionTemplateKind.INTENT,
            intentLabel = "Dial number",
            intentUri = DIAL_URI,
        ),
        ActionTemplate(
            id = SHARE_TEXT,
            kind = ActionTemplateKind.INTENT,
            intentLabel = "Share text",
            intentUri = SHARE_TEXT_URI,
        ),
        ActionTemplate(
            id = HOME_ASSISTANT_WEBHOOK,
            kind = ActionTemplateKind.WEBHOOK,
            webhook = WebhookTemplate(
                label = "Home Assistant webhook",
                url = HOME_ASSISTANT_URL,
                method = WebhookMethod.POST.name,
                body = HOME_ASSISTANT_BODY,
                timeoutSeconds = WebhookValidator.DEFAULT_TIMEOUT_SECONDS,
                allowPrivateNetwork = false,
            ),
        ),
    )

    fun resolve(id: String): ActionTemplate? = all.firstOrNull { it.id == id }

    fun require(id: String): ActionTemplate =
        resolve(id) ?: throw IllegalArgumentException("Unknown action template: $id")
}
