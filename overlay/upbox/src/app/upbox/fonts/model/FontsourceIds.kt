package app.upbox.fonts.model

/**
 * Maps a Google Fonts family name to the Fontsource font id.
 *
 * Fontsource uses lowercase ids with hyphens instead of spaces, for example
 * "JetBrains Mono" becomes "jetbrains-mono". The mapping is verified against
 * `https://api.fontsource.org/v1/fonts/{id}` before a font is downloaded, so a
 * mismatch is reported instead of silently downloading the wrong family.
 */
object FontsourceIds {

    private val whitespace = Regex("\\s+")

    fun fromFamily(family: String): String =
        family.trim().lowercase().replace(whitespace, "-")
}
