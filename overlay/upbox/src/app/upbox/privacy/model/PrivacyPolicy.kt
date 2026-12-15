// upbox: Android-free rules for the hidden-app privacy screen (secret entry and hidden filtering).
package app.upbox.privacy.model

/** Pure filtering and secret-entry rules so the launcher hooks stay one-liners. */
object PrivacyPolicy {
    const val DEFAULT_KEYWORD = "vault"
    const val KEY_ENABLED = "upbox_privacy_enabled"
    const val KEY_KEYWORD = "upbox_privacy_keyword"
    const val KEY_GESTURE = "upbox_privacy_gesture"

    fun normalizeKeyword(raw: String?): String = raw?.trim().orEmpty()

    fun matchesKeyword(query: String?, keyword: String?): Boolean {
        val secret = normalizeKeyword(keyword)
        if (secret.isEmpty()) return false
        return query?.trim().equals(secret, ignoreCase = true)
    }

    /** Hidden apps are always absent from the drawer. */
    fun filterDrawer(keys: List<String>, hiddenApps: Set<String>): List<String> =
        keys.filterNot { it in hiddenApps }

    /** With the privacy screen on, hidden apps never appear in search, overriding stock search options. */
    fun filterSearch(keys: List<String>, hiddenApps: Set<String>, privacyEnabled: Boolean): List<String> =
        if (privacyEnabled) keys.filterNot { it in hiddenApps } else keys

    fun blocksHiddenInSearch(privacyEnabled: Boolean): Boolean = privacyEnabled

    /** Recents row and suggested apps keep stock behaviour unless the privacy screen is active. */
    fun filterPredicted(keys: List<String>, hiddenApps: Set<String>, privacyEnabled: Boolean): List<String> =
        if (privacyEnabled) keys.filterNot { it in hiddenApps } else keys

    fun isExcludedFromPrediction(key: String, hiddenApps: Set<String>, privacyEnabled: Boolean): Boolean =
        privacyEnabled && key in hiddenApps

    fun isExcludedFromSearch(key: String, hiddenApps: Set<String>, privacyEnabled: Boolean): Boolean =
        privacyEnabled && key in hiddenApps

    fun matchesSecretGesture(configuredGesture: String?, kindName: String): Boolean =
        !configuredGesture.isNullOrBlank() && configuredGesture == kindName
}
