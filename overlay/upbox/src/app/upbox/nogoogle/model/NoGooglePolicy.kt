// upbox: Android-free policy for Google-free defaults, store links and hidden modes.
package app.upbox.nogoogle.model

import java.net.URLEncoder

object NoGoogleDefaults {
    const val BRAVE_ID = "brave"
    const val GOOGLE_ID = "google"
    const val BRAVE_SEARCH_BASE = "https://search.brave.com/search?q="

    /**
     * Remote live-information defaults may override a fresh install, but not back to Google.
     * Existing user choices are stored separately and are not affected.
     */
    fun resolveDefault(remote: String?, configured: String): String {
        val candidate = remote?.trim().orEmpty()
        if (candidate.isNotEmpty() && candidate != GOOGLE_ID) return candidate
        return configured.ifBlank { BRAVE_ID }
    }

    fun braveSearchUrl(query: String): String =
        BRAVE_SEARCH_BASE + URLEncoder.encode(query, "UTF-8").replace("+", "%20")
}

object NoGoogleStore {
    fun marketDetailsUri(packageName: String): String = "market://details?id=$packageName"

    /**
     * Resolves a market://details URI through the given resolver. A null result means that no
     * installed store handles it, so the action must be hidden.
     */
    fun resolveMarketHandler(packageName: String, resolve: (String) -> String?): String? =
        resolve(marketDetailsUri(packageName))

    fun canOpenMarket(handlerPackage: String?): Boolean = !handlerPackage.isNullOrBlank()

    fun showDownloadAction(downloadable: Boolean, appInstalled: Boolean, marketAvailable: Boolean): Boolean =
        downloadable && !appInstalled && marketAvailable

    fun showProvider(isAppOnly: Boolean, appInstalled: Boolean, marketAvailable: Boolean): Boolean =
        !isAppOnly || appInstalled || marketAvailable
}

object NoGoogleModes {
    fun showGoogleMode(requiredAppInstalled: Boolean): Boolean = requiredAppInstalled

    fun showLens(lensInstalled: Boolean): Boolean = lensInstalled
}
