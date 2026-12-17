package app.upbox.branding.model

/** Rules for Wobblechair self-references in user-facing text. */
object BrandingPolicy {
    const val APP_NAME = "Wobblechair"
    const val UPSTREAM_NAME = "Lawnchair"

    private val provenanceMarkers = listOf(
        "Unofficial fork based on Lawnchair 16-dev",
        "Inoffizieller Fork auf Basis von Lawnchair 16-dev",
    )

    private val preservedReferences = listOf(
        ".lawnchairbackup",
        "Lawnchair_Backup ",
        "LawnchairLauncher/lawnchair",
    )

    fun isProvenanceNote(text: String): Boolean = provenanceMarkers.any { text.contains(it) }

    fun isPreservedReference(text: String): Boolean = preservedReferences.any { text.contains(it) }

    fun shouldPreserveReference(text: String): Boolean =
        isProvenanceNote(text) || isPreservedReference(text)

    fun rebrandUserFacingText(text: String): String =
        if (shouldPreserveReference(text)) text else text.replace(UPSTREAM_NAME, APP_NAME)

    fun hasUnrebrandedSelfReference(text: String): Boolean =
        text.contains(UPSTREAM_NAME) && !shouldPreserveReference(text)
}
