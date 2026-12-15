package app.upbox.actions

import app.upbox.actions.model.ActionTemplateKind
import app.upbox.actions.model.ActionTemplates
import app.upbox.actions.model.WebhookValidator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ActionTemplatesTest {

    @Test
    fun `all required templates resolve`() {
        val ids = listOf(
            "wifi_panel",
            "bluetooth_settings",
            "internet_panel",
            "open_url",
            "dial",
            "share_text",
            "home_assistant_webhook",
        )
        for (id in ids) {
            assertNotNull(ActionTemplates.resolve(id), "missing template $id")
        }
        assertEquals(ids.toSet(), ActionTemplates.all.map { it.id }.toSet())
    }

    @Test
    fun `android intent templates carry the expected actions and URIs`() {
        val wifi = ActionTemplates.require(ActionTemplates.WIFI_PANEL)
        assertEquals(ActionTemplateKind.INTENT, wifi.kind)
        assertEquals("intent:#Intent;action=android.settings.panel.action.WIFI;end", wifi.intentUri)

        val bluetooth = ActionTemplates.require(ActionTemplates.BLUETOOTH_SETTINGS)
        assertEquals("intent:#Intent;action=android.settings.BLUETOOTH_SETTINGS;end", bluetooth.intentUri)

        val internet = ActionTemplates.require(ActionTemplates.INTERNET_PANEL)
        assertEquals(
            "intent:#Intent;action=android.settings.panel.action.INTERNET_CONNECTIVITY;end",
            internet.intentUri,
        )

        val url = ActionTemplates.require(ActionTemplates.OPEN_URL)
        assertEquals("https://example.com", url.intentUri)

        val dial = ActionTemplates.require(ActionTemplates.DIAL)
        assertTrue(dial.intentUri!!.startsWith("tel:"))
        assertTrue(dial.intentUri!!.length > 4)

        val share = ActionTemplates.require(ActionTemplates.SHARE_TEXT)
        assertTrue(share.intentUri!!.contains("action=android.intent.action.SEND"))
        assertTrue(share.intentUri!!.contains("S.android.intent.extra.TEXT="))
    }

    @Test
    fun `home assistant template is a valid POST webhook`() {
        val template = ActionTemplates.require(ActionTemplates.HOME_ASSISTANT_WEBHOOK)
        assertEquals(ActionTemplateKind.WEBHOOK, template.kind)
        val webhook = assertNotNull(template.webhook)
        assertEquals("POST", webhook.method)
        assertTrue(webhook.url.startsWith("https://"))
        assertTrue(webhook.url.endsWith("/api/webhook/your-webhook-id"))
        assertTrue(webhook.body.contains("wobblechair"))
        assertEquals(WebhookValidator.DEFAULT_TIMEOUT_SECONDS, webhook.timeoutSeconds)
        assertEquals(
            null,
            WebhookValidator.validate(
                webhook.url,
                webhook.method,
                webhook.timeoutSeconds,
                webhook.allowPrivateNetwork,
            ),
        )
    }

    @Test
    fun `unknown template ids return null`() {
        assertNull(ActionTemplates.resolve("does_not_exist"))
        assertNull(ActionTemplates.resolve("wg_tunnel"))
    }
}
