package app.upbox.badge.model

/**
 * upbox: the configurable work-profile badge.
 *
 * Everything here is plain Kotlin so the preference logic can be tested on a
 * normal JVM without an Android runtime. The defaults describe the stock badge:
 * [BadgeStyle.STOCK] with the stock colours means the provider stays out of the
 * way entirely. Any other style, or stock with custom colours, is painted by
 * [app.upbox.badge.BadgeArt].
 */
data class BadgeConfig(
    val style: BadgeStyle = BadgeStyle.STOCK,
    val foregroundColor: Int = DEFAULT_FOREGROUND_COLOR,
    val backgroundColor: Int = DEFAULT_BACKGROUND_COLOR,
    val drawBackground: Boolean = true,
    val tintCustomImage: Boolean = true,
    val customImageName: String? = null,
    /** Pixelarticons name without the .svg suffix, e.g. "briefcase". */
    val iconName: String? = null,
) {
    companion object {
        val DEFAULT_FOREGROUND_COLOR: Int = 0xFF1A73E8.toInt()
        val DEFAULT_BACKGROUND_COLOR: Int = 0xFFFFFFFF.toInt()

        /** Suggested icon for the Icon style; also the old Pixel briefcase. */
        const val DEFAULT_ICON_NAME: String = "briefcase"

        val DEFAULT: BadgeConfig = BadgeConfig()
    }
}

enum class BadgeStyle(val key: String) {
    STOCK("stock"),
    ICON("icon"),
    DOT("dot"),
    RING("ring"),
    CUSTOM("custom"),
    ;

    companion object {
        fun fromKey(key: String?): BadgeStyle =
            entries.firstOrNull { it.key == key } ?: STOCK
    }
}
