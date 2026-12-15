// upbox: Nextcloud Login Flow v2 and unified search OCS response parsing.
package app.upbox.search.model

import java.net.URI
import java.net.URLEncoder
import java.util.Locale
import org.json.JSONObject

data class NextcloudCredentials(
    val server: String,
    val loginName: String,
    val appPassword: String,
)

data class NextcloudLoginFlow(
    val loginUrl: String,
    val pollToken: String,
    val pollEndpoint: String,
)

data class NextcloudSearchEntry(
    val id: String,
    val title: String,
    val subline: String,
    val resourceUrl: String,
    val path: String?,
)

object NextcloudUrls {
    /** Normalizes a self-hosted server URL and rejects credentials, queries and fragments. */
    fun normalizeServer(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty().trimEnd('/')
        if (trimmed.isEmpty()) return null
        val hasScheme = Regex("^[A-Za-z][A-Za-z0-9+.-]*:").containsMatchIn(trimmed)
        val candidate = if (hasScheme) {
            if (!trimmed.startsWith("https://", ignoreCase = true) &&
                !trimmed.startsWith("http://", ignoreCase = true)
            ) {
                return null
            }
            trimmed
        } else {
            "https://$trimmed"
        }
        val uri = try {
            URI(candidate)
        } catch (_: Exception) {
            return null
        }
        if (uri.scheme?.lowercase(Locale.ROOT) !in listOf("http", "https")) return null
        if (uri.host.isNullOrBlank()) return null
        if (uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null) return null
        return candidate.trimEnd('/')
    }

    fun loginFlowStartUrl(server: String): String? =
        normalizeServer(server)?.let { "$it/index.php/login/v2" }

    fun searchFilesUrl(server: String, query: String, limit: Int): String? {
        val base = normalizeServer(server) ?: return null
        val encoded = URLEncoder.encode(query, "UTF-8").replace("+", "%20")
        return "$base/ocs/v2.php/search/providers/files/search" +
            "?term=$encoded&from=0&limit=$limit&format=json"
    }
}

object NextcloudJson {
    fun parseLoginFlowStart(json: String): NextcloudLoginFlow? {
        return try {
            val root = JSONObject(json)
            val poll = root.optJSONObject("poll") ?: return null
            val loginUrl = root.optString("login").trim()
            val token = poll.optString("token").trim()
            val endpoint = poll.optString("endpoint").trim()
            if (loginUrl.isEmpty() || token.isEmpty() || endpoint.isEmpty()) return null
            if (NextcloudUrls.normalizeServer(endpoint) == null) return null
            NextcloudLoginFlow(loginUrl, token, endpoint)
        } catch (_: Throwable) {
            null
        }
    }

    fun parseLoginFlowResult(json: String, fallbackServer: String? = null): NextcloudCredentials? {
        return try {
            val root = JSONObject(json)
            val rawServer = root.optString("server").trim().ifEmpty { fallbackServer.orEmpty() }
            val server = NextcloudUrls.normalizeServer(rawServer) ?: return null
            val loginName = root.optString("loginName").trim()
            val appPassword = root.optString("appPassword")
            if (loginName.isEmpty() || appPassword.isEmpty()) return null
            NextcloudCredentials(server, loginName, appPassword)
        } catch (_: Throwable) {
            null
        }
    }

    fun parseSearchResponse(json: String): List<NextcloudSearchEntry> {
        return try {
            val root = JSONObject(json)
            val ocs = root.optJSONObject("ocs") ?: return emptyList()
            val statusCode = ocs.optJSONObject("meta")?.optInt("statuscode", 200) ?: 200
            if (statusCode !in 200..299) return emptyList()
            val entries = ocs.optJSONObject("data")?.optJSONArray("entries") ?: return emptyList()
            buildList {
                for (i in 0 until entries.length()) {
                    val entry = entries.optJSONObject(i) ?: continue
                    val attributes = entry.optJSONObject("attributes") ?: JSONObject()
                    val resourceUrl = entry.optString("resourceUrl").trim()
                    if (resourceUrl.isEmpty()) continue
                    val title = entry.optString("title").trim().ifEmpty {
                        attributes.optString("name").trim().ifEmpty {
                            attributes.optString("path").substringAfterLast('/')
                        }
                    }
                    if (title.isEmpty()) continue
                    val subline = entry.optString("subline").trim().ifEmpty {
                        attributes.optString("path").trim()
                    }
                    val id = attributes.optString("fileid").trim().ifEmpty {
                        attributes.optString("id").trim().ifEmpty { resourceUrl }
                    }
                    val path = attributes.optString("path").trim().takeIf { it.isNotEmpty() }
                    add(
                        NextcloudSearchEntry(
                            id = id,
                            title = title,
                            subline = subline,
                            resourceUrl = resourceUrl,
                            path = path,
                        ),
                    )
                }
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }
}
