package app.upbox.fonts.model

/**
 * Translates Lawnchair's variant names ("regular", "500italic", ...) into the
 * weight and style that Fontsource uses in its file names.
 */
object FontsourceVariants {

    fun weight(variant: String): Int {
        if (variant == "regular" || variant == "italic") return 400
        return variant.filter { it.isDigit() }.toIntOrNull() ?: 400
    }

    fun isItalic(variant: String): Boolean = variant.contains("italic")
}
