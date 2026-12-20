// upbox: Brave Search provider for drawer web search (default, no Google required).
package app.upbox.nogoogle

import android.util.Log
import app.lawnchair.search.algorithms.engine.provider.web.WebSearchProvider
import app.upbox.nogoogle.model.NoGoogleDefaults
import com.android.launcher3.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray

object BraveWebSearchProvider : WebSearchProvider {
    override val label = R.string.search_provider_brave

    override val iconRes = R.drawable.ic_brave

    override val id: String = NoGoogleDefaults.BRAVE_ID

    private val client by lazy { OkHttpClient() }

    override fun getSuggestions(query: String): Flow<List<String>> = flow {
        if (query.isBlank()) {
            emit(emptyList())
            return@flow
        }
        try {
            val url = "https://search.brave.com/api/suggest".toHttpUrl().newBuilder()
                .addQueryParameter("q", query)
                .addQueryParameter("source", "web")
                .build()
            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    emit(parseSuggestions(response.body?.string().orEmpty()))
                } else {
                    Log.w(TAG, "Failed to retrieve suggestions: ${response.code}")
                    emit(emptyList())
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error during suggestion retrieval", e)
            emit(emptyList())
        }
    }.flowOn(Dispatchers.IO)

    override fun getSearchUrl(query: String): String = NoGoogleDefaults.braveSearchUrl(query)

    private fun parseSuggestions(body: String): List<String> = try {
        val array = JSONArray(body)
        val suggestions = array.getJSONArray(1)
        (0 until suggestions.length()).map { suggestions.getString(it) }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to parse Brave response", e)
        emptyList()
    }

    private const val TAG = "BraveWebSearchProvider"

    override fun toString(): String = id
}
