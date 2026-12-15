/*
 * upbox-launcher: validation for the HTTP request (webhook) action.
 * Pure Kotlin so the rules can be tested on the JVM without Android.
 */

package app.upbox.actions.model

import java.net.InetAddress
import java.net.URI
import java.net.URISyntaxException
import java.util.Locale

enum class WebhookMethod {
    GET,
    POST,
    ;

    companion object {
        fun fromName(value: String?): WebhookMethod? =
            entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) }
    }
}

enum class WebhookError {
    EMPTY_URL,
    INVALID_URL,
    UNSUPPORTED_SCHEME,
    HTTPS_REQUIRED,
    PRIVATE_NETWORK_OPT_IN_REQUIRED,
    INVALID_METHOD,
    INVALID_TIMEOUT,
}

/**
 * Validates webhook targets without doing any network I/O.
 *
 * HTTPS is required everywhere. Plain HTTP is only accepted when the host is a private network
 * address (or local hostname) and the user explicitly opted in. This intentionally rejects
 * public HTTP even if the opt-in checkbox is set.
 */
object WebhookValidator {
    const val DEFAULT_TIMEOUT_SECONDS = 10
    const val MIN_TIMEOUT_SECONDS = 1
    const val MAX_TIMEOUT_SECONDS = 60

    fun validate(
        url: String,
        method: String,
        timeoutSeconds: Int,
        allowPrivateNetwork: Boolean,
    ): WebhookError? {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return WebhookError.EMPTY_URL
        if (WebhookMethod.fromName(method) == null) return WebhookError.INVALID_METHOD
        if (timeoutSeconds !in MIN_TIMEOUT_SECONDS..MAX_TIMEOUT_SECONDS) {
            return WebhookError.INVALID_TIMEOUT
        }

        val uri = try {
            URI(trimmed)
        } catch (_: URISyntaxException) {
            return WebhookError.INVALID_URL
        }

        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return WebhookError.INVALID_URL
        if (scheme != "http" && scheme != "https") return WebhookError.UNSUPPORTED_SCHEME
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return WebhookError.INVALID_URL
        if (uri.rawUserInfo != null) return WebhookError.INVALID_URL

        if (scheme == "https") return null
        if (!isPrivateNetworkHost(host)) return WebhookError.HTTPS_REQUIRED
        if (!allowPrivateNetwork) return WebhookError.PRIVATE_NETWORK_OPT_IN_REQUIRED
        return null
    }

    fun normalizedMethod(method: String): WebhookMethod? = WebhookMethod.fromName(method)

    /** True for loopback, RFC1918, link-local, CGNAT and IPv6 ULA/link-local hosts. */
    fun isPrivateNetworkHost(host: String): Boolean {
        val normalized = host.trim().removePrefix("[").removeSuffix("]")
            .lowercase(Locale.ROOT).trimEnd('.')
        if (normalized.isEmpty()) return false
        if (normalized == "localhost" || normalized.endsWith(".localhost")) return true
        if (normalized.endsWith(".local") || normalized.endsWith(".home.arpa")) return true

        if (normalized.contains(':')) {
            val address = try {
                // Only pass literals to InetAddress, never hostnames that could trigger DNS.
                if (!normalized.matches(Regex("[0-9a-f:.]+"))) return false
                InetAddress.getByName(normalized)
            } catch (_: Exception) {
                return false
            }
            if (address.isLoopbackAddress || address.isLinkLocalAddress || address.isSiteLocalAddress) {
                return true
            }
            val bytes = address.address
            // fc00::/7 unique local addresses.
            return bytes.isNotEmpty() && (bytes[0].toInt() and 0xfe) == 0xfc
        }

        val parts = normalized.split('.')
        if (parts.size != 4) return false
        val octets = parts.map { part ->
            if (part.isEmpty() || part.length > 3 || !part.all(Char::isDigit)) return false
            part.toIntOrNull()?.takeIf { it in 0..255 } ?: return false
        }
        val a = octets[0]
        val b = octets[1]
        return when {
            a == 127 -> true // loopback
            a == 10 -> true // RFC1918
            a == 172 && b in 16..31 -> true // RFC1918
            a == 192 && b == 168 -> true // RFC1918
            a == 169 && b == 254 -> true // link-local
            a == 100 && b in 64..127 -> true // CGNAT / shared address space
            else -> false
        }
    }
}
