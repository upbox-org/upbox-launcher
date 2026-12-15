// upbox: Nextcloud Login Flow v2 and OCS file search HTTP client.
package app.upbox.search

import android.util.Base64
import app.upbox.search.model.NextcloudCredentials
import app.upbox.search.model.NextcloudJson
import app.upbox.search.model.NextcloudLoginFlow
import app.upbox.search.model.NextcloudSearchEntry
import app.upbox.search.model.NextcloudUrls
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface NextcloudPollResult {
    data object Pending : NextcloudPollResult
    data class Done(val credentials: NextcloudCredentials) : NextcloudPollResult
    data class Failed(val message: String) : NextcloudPollResult
}

object NextcloudClient {
    private const val CONNECT_TIMEOUT_MS = 5000
    private const val READ_TIMEOUT_MS = 8000
    private const val USER_AGENT = "Wobblechair"

    suspend fun startLoginFlow(server: String): Result<NextcloudLoginFlow> = withContext(Dispatchers.IO) {
        runCatching {
            val url = NextcloudUrls.loginFlowStartUrl(server)
                ?: throw IOException("Invalid server URL")
            val connection = open(url, "POST").apply {
                setRequestProperty("Accept", "application/json")
                doOutput = true
                setFixedLengthStreamingMode(0)
                outputStream.use { }
            }
            val response = readResponse(connection)
            if (response.code !in 200..299) {
                throw IOException("HTTP ${response.code}")
            }
            NextcloudJson.parseLoginFlowStart(response.body)
                ?: throw IOException("Invalid login flow response")
        }
    }

    suspend fun pollLoginFlow(
        flow: NextcloudLoginFlow,
        server: String,
    ): NextcloudPollResult = withContext(Dispatchers.IO) {
        try {
            val body = "token=" + URLEncoder.encode(flow.pollToken, "UTF-8")
            val connection = open(flow.pollEndpoint, "POST").apply {
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                doOutput = true
                connectionOutput(body.toByteArray(Charsets.UTF_8))
            }
            val response = readResponse(connection)
            when {
                response.code == HttpURLConnection.HTTP_NOT_FOUND || response.code == 202 -> {
                    NextcloudPollResult.Pending
                }
                response.code in 200..299 -> {
                    val credentials = NextcloudJson.parseLoginFlowResult(response.body, server)
                    if (credentials != null) {
                        NextcloudPollResult.Done(credentials)
                    } else {
                        NextcloudPollResult.Failed("Invalid login response")
                    }
                }
                else -> NextcloudPollResult.Failed("HTTP ${response.code}")
            }
        } catch (e: Exception) {
            NextcloudPollResult.Failed(e.message ?: "Network error")
        }
    }

    suspend fun search(
        server: String,
        credentials: NextcloudCredentials,
        query: String,
        limit: Int,
    ): List<NextcloudSearchEntry> = withContext(Dispatchers.IO) {
        try {
            val url = NextcloudUrls.searchFilesUrl(server, query, limit) ?: return@withContext emptyList()
            val token = Base64.encodeToString(
                "${credentials.loginName}:${credentials.appPassword}".toByteArray(Charsets.UTF_8),
                Base64.NO_WRAP,
            )
            val connection = open(url, "GET").apply {
                setRequestProperty("Accept", "application/json")
                setRequestProperty("OCS-APIRequest", "true")
                setRequestProperty("Authorization", "Basic $token")
            }
            val response = readResponse(connection)
            if (response.code !in 200..299) return@withContext emptyList()
            NextcloudJson.parseSearchResponse(response.body)
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun open(url: String, method: String): HttpURLConnection {
        return (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            useCaches = false
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", USER_AGENT)
        }
    }

    private fun HttpURLConnection.connectionOutput(bytes: ByteArray) {
        setFixedLengthStreamingMode(bytes.size)
        outputStream.use { it.write(bytes) }
    }

    private data class Response(val code: Int, val body: String)

    private fun readResponse(connection: HttpURLConnection): Response {
        return try {
            connection.connect()
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            Response(code, body)
        } finally {
            connection.disconnect()
        }
    }
}
