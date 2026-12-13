package app.upbox.badge.model

/**
 * upbox: the configurable work-profile badge.
 *
 * Everything here is plain Kotlin so the preference logic can be tested on a
 * normal JVM without an Android runtime. The defaults describe the stock badge:
 * [BadgeStyle.STOCK] means the provider stays out of the way entirely.
 */
data class BadgeConfig(
    val style: BadgeStyle = BadgeStyle.STOCK,
    val foregroundColor: Int = DEFAULT_FOREGROUND_COLOR,
    val backgroundColor: Int = DEFAULT_BACKGROUND_COLOR,
    val drawBackground: Boolean = true,
    val tintCustomImage: Boolean = true,
    val customImageName: String? = null,
) {
    companion object {
        val DEFAULT_FOREGROUND_COLOR: Int = 0xFF1A73E8.toInt()
        val DEFAULT_BACKGROUND_COLOR: Int = 0xFFFFFFFF.toInt()
        val DEFAULT: BadgeConfig = BadgeConfig()
    }
}

enum class BadgeStyle(val key: String) {
    STOCK("stock"),
    PIXEL_CASE("case_pixel"),
    DOT("dot"),
    RING("ring"),
    LETTER_W("letter_w"),
    CUSTOM("custom"),
    ;

    companion object {
        fun fromKey(key: String?): BadgeStyle =
            entries.firstOrNull { it.key == key } ?: STOCK
    }
}
