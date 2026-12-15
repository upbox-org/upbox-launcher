package app.upbox.actions

import app.upbox.actions.model.WebhookClient
import app.upbox.actions.model.WebhookError
import app.upbox.actions.model.WebhookRequest
import app.upbox.actions.model.WebhookResult
import app.upbox.actions.model.WebhookValidator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WebhookValidatorTest {

    private fun validate(
        url: String,
        method: String = "POST",
        timeout: Int = 10,
        allowPrivate: Boolean = false,
    ) = WebhookValidator.validate(url, method, timeout, allowPrivate)

    @Test
    fun `https is accepted without opt-in`() {
        assertNull(validate("https://homeassistant.example.com/api/webhook/abc"))
        assertNull(validate("https://example.com/hook", method = "get", timeout = 60))
        assertNull(validate("  https://example.com/hook  "))
    }

    @Test
    fun `public plain http is always rejected even with opt-in`() {
        assertEquals(WebhookError.HTTPS_REQUIRED, validate("http://example.com/hook", allowPrivate = false))
        assertEquals(WebhookError.HTTPS_REQUIRED, validate("http://example.com/hook", allowPrivate = true))
        assertEquals(WebhookError.HTTPS_REQUIRED, validate("http://8.8.8.8/hook", allowPrivate = true))
    }

    @Test
    fun `private plain http needs explicit opt-in`() {
        val privateUrls = listOf(
            "http://127.0.0.1:8123/api/webhook/test",
            "http://localhost:8080/hook",
            "http://10.0.2.2:8080/hook",
            "http://192.168.178.20/hook",
            "http://172.16.0.5/hook",
            "http://172.31.255.254/hook",
            "http://169.254.1.1/hook",
            "http://[::1]:8080/hook",
            "http://[fd00::1]:8080/hook",
            "http://homeassistant.local:8123/hook",
        )
        for (url in privateUrls) {
            assertEquals(
                WebhookError.PRIVATE_NETWORK_OPT_IN_REQUIRED,
                validate(url, allowPrivate = false),
                "$url should need opt-in",
            )
            assertNull(validate(url, allowPrivate = true), "$url should pass with opt-in")
        }
    }

    @Test
    fun `private network detection rejects public addresses and non-private hostnames`() {
        assertTrue(WebhookValidator.isPrivateNetworkHost("127.0.0.1"))
        assertTrue(WebhookValidator.isPrivateNetworkHost("10.1.2.3"))
        assertTrue(WebhookValidator.isPrivateNetworkHost("172.20.1.1"))
        assertTrue(WebhookValidator.isPrivateNetworkHost("192.168.1.1"))
        assertTrue(WebhookValidator.isPrivateNetworkHost("localhost"))
        assertTrue(WebhookValidator.isPrivateNetworkHost("nas.local"))
        assertTrue(WebhookValidator.isPrivateNetworkHost("fd12:3456::1"))
        assertTrue(!WebhookValidator.isPrivateNetworkHost("example.com"))
        assertTrue(!WebhookValidator.isPrivateNetworkHost("172.32.0.1"))
        assertTrue(!WebhookValidator.isPrivateNetworkHost("192.169.0.1"))
        assertTrue(!WebhookValidator.isPrivateNetworkHost("not an ip"))
    }

    @Test
    fun `empty, malformed and unsupported urls are rejected`() {
        assertEquals(WebhookError.EMPTY_URL, validate("   "))
        assertEquals(WebhookError.INVALID_URL, validate("not a url"))
        assertEquals(WebhookError.INVALID_URL, validate("https:///missing-host"))
        assertEquals(WebhookError.INVALID_URL, validate("https://user:pass@example.com/hook"))
        assertEquals(WebhookError.UNSUPPORTED_SCHEME, validate("ftp://example.com/hook"))
        assertEquals(WebhookError.UNSUPPORTED_SCHEME, validate("file:///etc/passwd"))
    }

    @Test
    fun `only GET and POST and bounded timeouts are accepted`() {
        assertNull(validate("https://example.com", method = "GET"))
        assertNull(validate("https://example.com", method = "post"))
        assertEquals(WebhookError.INVALID_METHOD, validate("https://example.com", method = "PUT"))
        assertEquals(WebhookError.INVALID_METHOD, validate("https://example.com", method = "DELETE"))
        assertEquals(WebhookError.INVALID_METHOD, validate("https://example.com", method = ""))
        assertEquals(WebhookError.INVALID_TIMEOUT, validate("https://example.com", timeout = 0))
        assertEquals(WebhookError.INVALID_TIMEOUT, validate("https://example.com", timeout = 61))
        assertNull(validate("https://example.com", timeout = 1))
        assertNull(validate("https://example.com", timeout = 60))
    }

    @Test
    fun `client rejects invalid requests before opening a connection`() {
        val result = WebhookClient.send(
            WebhookRequest(
                url = "http://example.com/hook",
                method = "POST",
                body = "{}",
                timeoutSeconds = 10,
                allowPrivateNetwork = true,
            ),
        )
        val failure = assertIs<WebhookResult.Failure>(result)
        assertEquals(WebhookError.HTTPS_REQUIRED, failure.error)
    }
}
