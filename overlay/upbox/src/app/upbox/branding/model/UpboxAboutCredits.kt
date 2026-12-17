package app.upbox.branding.model

/** Static About screen policy: repository links, upstream grouping and third-party credits. */
data class OtherProjectCredit(
    val key: String,
    val displayName: String,
)

object UpboxAboutCredits {
    const val REPO_URL = "https://github.com/upbox-org/upbox-launcher"
    const val ISSUES_URL = "https://github.com/upbox-org/upbox-launcher/issues"

    val PROJECT_CREDITS = listOf(
        OtherProjectCredit(key = "fugueti", displayName = "Fugueti Launcher"),
        OtherProjectCredit(key = "pixelarticons", displayName = "Pixelarticons"),
        OtherProjectCredit(key = "fontsource", displayName = "Fontsource"),
    )

    /** Joins upstream core contributors and support contributors into one upstream credit group. */
    fun <T> upstreamMembers(coreTeam: List<T>, supportAndPr: List<T>): List<T> = coreTeam + supportAndPr

    /** Header links stay on the Wobblechair repository; upstream support and donation links are not used. */
    fun headerUrls(): List<String> = listOf(REPO_URL, ISSUES_URL)

    fun isAllowedHeaderUrl(url: String): Boolean = url == REPO_URL || url == ISSUES_URL
}
