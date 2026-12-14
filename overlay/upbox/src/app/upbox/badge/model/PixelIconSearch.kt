package app.upbox.badge.model

/**
 * upbox: search and fallback helpers for the Pixelarticons catalog.
 *
 * Plain Kotlin so the JVM tests can cover the picker behaviour without an
 * Android runtime. Names are the upstream SVG filenames (lowercase, words
 * separated by hyphens).
 */
object PixelIconSearch {

    /** Case-insensitive search; hyphen and space are interchangeable. */
    fun search(names: List<String>, query: String): List<String> {
        val terms = query.lowercase()
            .replace('-', ' ')
            .split(' ', '\t', '\n')
            .filter { it.isNotEmpty() }
        if (terms.isEmpty()) return names
        return names.filter { name ->
            val haystack = name.replace('-', ' ')
            terms.all { it in haystack }
        }
    }

    /** Returns [name] only while it still exists in [available]. */
    fun resolve(name: String?, available: Collection<String>): String? {
        val wanted = name?.trim().orEmpty()
        return wanted.takeIf { it.isNotEmpty() && it in available }
    }

    /** "a-arrow-down" becomes "A Arrow Down" for the picker label. */
    fun displayName(name: String): String =
        name.split('-').joinToString(" ") { part ->
            part.replaceFirstChar { char -> char.uppercase() }
        }
}
