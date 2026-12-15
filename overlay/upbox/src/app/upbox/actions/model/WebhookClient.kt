/*
 * upbox-launcher: executes the HTTP request (webhook) action with HttpURLConnection.
 * No Android types are used here, so it can also be exercised from JVM code.
 */

package app.upbox.actions.model

import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

data class WebhookRequest(
    val url: String,
    val method: String,
    val body: String,
    val timeoutSeconds: Int,
    val allowPrivateNetwork: Boolean,
)

sealed class WebhookResult {
    data class Success(val status: Int) : WebhookResult()
    data class Failure(val error: WebhookError? = null, val detail: String? = null) : WebhookResult()
}

object WebhookClient {
    /**
     * Validates [request] and performs one HTTP request. Blocks, so callers must run it off the
     * main thread. Reads and closes the response stream before returning.
     */
    fun send(request: WebhookRequest): WebhookResult {
        val error = WebhookValidator.validate(
            url = request.url,
            method = request.method,
            timeoutSeconds = request.timeoutSeconds,
            allowPrivateNetwork = request.allowPrivateNetwork,
        )
        if (error != null) return WebhookResult.Failure(error = error)

        val method = WebhookValidator.normalizedMethod(request.method)
            ?: return WebhookResult.Failure(error = WebhookError.INVALID_METHOD)
        val timeoutMs = request.timeoutSeconds * 1000
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(request.url.trim()).openConnection() as HttpURLConnection).apply {
                requestMethod = method.name
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = method == WebhookMethod.GET
                useCaches = false
            }
            if (method == WebhookMethod.POST) {
                connection.doOutput = true
                if (request.body.isNotEmpty()) {
                    connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                connection.outputStream.use { stream ->
                    if (request.body.isNotEmpty()) {
                        stream.write(request.body.toByteArray(Charsets.UTF_8))
                    }
                }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            stream?.use { it.readBytes() }
            if (status in 200..299) {
                WebhookResult.Success(status)
            } else {
                WebhookResult.Failure(detail = "HTTP $status")
            }
        } catch (_: SocketTimeoutException) {
            WebhookResult.Failure(detail = "timeout")
        } catch (e: IOException) {
            WebhookResult.Failure(detail = e.message ?: "network error")
        } catch (e: IllegalArgumentException) {
            WebhookResult.Failure(error = WebhookError.INVALID_URL, detail = e.message)
        } finally {
            connection?.disconnect()
        }
    }
}
