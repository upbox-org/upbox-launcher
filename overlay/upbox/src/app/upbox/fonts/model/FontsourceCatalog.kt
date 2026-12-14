package app.upbox.fonts.model

import java.net.URI
import org.json.JSONObject

/**
 * Parsed response of `https://api.fontsource.org/v1/fonts/{id}`.
 *
 * Fontsource reports every supported weight/style/subset combination together
 * with HTTPS URLs to its jsDelivr distribution. Only the TrueType URLs are kept:
 * Android's Typeface loader cannot read WOFF or WOFF2 files.
 */
data class FontsourceFont(
    val id: String,
    val family: String,
    val version: String,
    val defaultSubset: String,
    val variants: Map<Int, Map<String, Map<String, String>>>,
)

data class FontsourceFile(val subset: String, val url: String)

data class FontsourceSelection(
    val fontId: String,
    val version: String,
    val weight: Int,
    val italic: Boolean,
    val files: List<FontsourceFile>,
)

object FontsourceCatalog {

    val allowedDownloadHosts: Set<String> = setOf("cdn.jsdelivr.net")

    private val versionPattern = Regex("@([^/]+)/")

    /**
     * Parses an API response. Returns null when the document does not carry the
     * fields this client needs, so a captive portal or error page is never
     * mistaken for font metadata.
     */
    fun parse(json: String): FontsourceFont? = runCatching {
        val root = JSONObject(json)
        val id = root.optString("id").takeIf { it.isNotBlank() } ?: return null
        val family = root.optString("family").takeIf { it.isNotBlank() } ?: id
        val defaultSubset = root.optString("defSubset").takeIf { it.isNotBlank() } ?: "latin"
        val variantsJson = root.optJSONObject("variants") ?: return null

        val variants = LinkedHashMap<Int, MutableMap<String, MutableMap<String, String>>>()
        for (weightKey in variantsJson.keys()) {
            val weight = weightKey.toIntOrNull() ?: continue
            val stylesJson = variantsJson.optJSONObject(weightKey) ?: continue
            val styles = variants.computeIfAbsent(weight) { LinkedHashMap() }
            for (style in stylesJson.keys()) {
                val subsetsJson = stylesJson.optJSONObject(style) ?: continue
                val subsets = styles.computeIfAbsent(style) { LinkedHashMap() }
                for (subset in subsetsJson.keys()) {
                    val entry = subsetsJson.optJSONObject(subset) ?: continue
                    val url = entry.optJSONObject("url")?.optString("ttf").orEmpty()
                    if (url.isNotEmpty()) subsets[subset] = url
                }
            }
        }
        if (variants.isEmpty()) return null

        val version = root.optString("npmVersion").takeIf { it.isNotBlank() }
            ?: variants.values.asSequence()
                .flatMap { it.values.asSequence() }
                .flatMap { it.values.asSequence() }
                .firstNotNullOfOrNull { versionPattern.find(it)?.groupValues?.get(1) }
            ?: "unversioned"

        FontsourceFont(id, family, version, defaultSubset, variants)
    }.getOrNull()

    /**
     * Picks the files for one Lawnchair variant. The exact weight/style is used
     * when Fontsource has it; otherwise the nearest available weight of the same
     * style keeps the preview and the launcher usable instead of failing.
     *
     * The returned list contains at most two files: the `latin` subset first and
     * `latin-ext` second. Android's fallback chain renders characters that are
     * not part of the first file from the second one.
     */
    fun select(
        font: FontsourceFont,
        variant: String,
        allowedHosts: Set<String> = allowedDownloadHosts,
    ): FontsourceSelection? {
        val requestedWeight = FontsourceVariants.weight(variant)
        val requestedStyle = if (FontsourceVariants.isItalic(variant)) "italic" else "normal"

        val candidates = font.variants.entries.mapNotNull { (weight, styles) ->
            styles[requestedStyle]?.let { Candidate(weight, requestedStyle, it) }
        }
        val fallbacks = font.variants.entries.mapNotNull { (weight, styles) ->
            val style = styles.keys.firstOrNull() ?: return@mapNotNull null
            styles[style]?.let { Candidate(weight, style, it) }
        }
        val candidate = (candidates.ifEmpty { fallbacks }).minWithOrNull(
            compareBy<Candidate> { kotlin.math.abs(it.weight - requestedWeight) }.thenBy { it.weight },
        ) ?: return null
        val weight = candidate.weight
        val style = candidate.style
        val subsets = candidate.subsets

        val ordered = buildList {
            if (subsets.containsKey("latin")) add("latin")
            if (subsets.containsKey("latin-ext")) add("latin-ext")
            if (isEmpty()) {
                add(font.defaultSubset)
                subsets.keys.filter { it != font.defaultSubset }.sorted().firstOrNull()?.let(::add)
            }
        }

        val files = ordered.mapNotNull { subset ->
            val url = subsets[subset] ?: return@mapNotNull null
            if (!isAllowedDownloadUrl(url, allowedHosts)) return@mapNotNull null
            FontsourceFile(subset, url)
        }
        if (files.isEmpty()) return null

        val italic = style == "italic"
        return FontsourceSelection(font.id, font.version, weight, italic, files)
    }

    fun isAllowedDownloadUrl(url: String, allowedHosts: Set<String> = allowedDownloadHosts): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (uri.host?.lowercase() !in allowedHosts) return false
        return uri.path?.startsWith("/fontsource/") == true
    }

    private data class Candidate(
        val weight: Int,
        val style: String,
        val subsets: Map<String, String>,
    )
}
