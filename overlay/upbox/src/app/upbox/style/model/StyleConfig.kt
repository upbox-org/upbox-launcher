package app.upbox.style.model

/**
 * upbox: Nova-style folder and notification badge styling.
 *
 * Everything here is plain Kotlin so defaults, persistence and preview geometry can be tested on
 * the JVM. Unset colour fields and stock enum values mean "leave Lawnchair's stock rendering
 * alone"; the only deliberate stock-default of its own is the badge style (number, as on stock
 * Android), while the other badge fields keep Lawnchair's existing colours until overridden.
 */
enum class FolderShapeOption(val key: String) {
    STOCK("stock"),
    FOLLOW_ICON("follow_icon"),
    CIRCLE("circle"),
    ROUNDED_SQUARE("rounded_square"),
    SQUARE("square"),
    ;

    companion object {
        fun fromKey(key: String?): FolderShapeOption =
            entries.firstOrNull { it.key == key } ?: STOCK
    }
}

enum class FolderPreviewStyle(val key: String) {
    GRID("grid"),
    STACK("stack"),
    FIRST_APP("first_app"),
    ;

    companion object {
        fun fromKey(key: String?): FolderPreviewStyle =
            entries.firstOrNull { it.key == key } ?: GRID
    }
}

enum class BadgeMode(val key: String) {
    NUMBER("number"),
    DOT("dot"),
    ;

    companion object {
        fun fromKey(key: String?): BadgeMode =
            entries.firstOrNull { it.key == key } ?: NUMBER
    }
}

enum class BadgeBackgroundSource(val key: String) {
    STOCK("stock"),
    CUSTOM("custom"),
    APP_ICON("app_icon"),
    ;

    companion object {
        fun fromKey(key: String?): BadgeBackgroundSource =
            entries.firstOrNull { it.key == key } ?: STOCK
    }
}

data class FolderStyleConfig(
    /** ARGB including alpha; null keeps Lawnchair's folder colour/opacity settings. */
    val iconBackgroundColor: Int? = null,
    val iconBorderEnabled: Boolean = false,
    val iconBorderColor: Int = DEFAULT_BORDER_COLOR,
    val iconBorderWidthDp: Float = DEFAULT_BORDER_WIDTH_DP,
    val shape: FolderShapeOption = FolderShapeOption.STOCK,
    val previewStyle: FolderPreviewStyle = FolderPreviewStyle.GRID,
    /** Per-folder preview style overrides keyed by folder id; missing ids use [previewStyle]. */
    val previewStyleOverrides: Map<Int, FolderPreviewStyle> = emptyMap(),
    /** ARGB including alpha; null keeps Lawnchair's opened-folder colour/opacity settings. */
    val openBackgroundColor: Int? = null,
    val openBorderEnabled: Boolean = false,
    val openBorderColor: Int = DEFAULT_BORDER_COLOR,
    val openBorderWidthDp: Float = DEFAULT_BORDER_WIDTH_DP,
) {
    /** Resolves the preview style for a folder, falling back to the global style. */
    fun previewStyleFor(folderId: Int): FolderPreviewStyle =
        if (folderId > 0) previewStyleOverrides[folderId] ?: previewStyle else previewStyle

    /** Returns a copy with a per-folder override; null removes the override (use global). */
    fun withPreviewStyle(folderId: Int, style: FolderPreviewStyle?): FolderStyleConfig {
        if (folderId <= 0) return this
        val overrides = previewStyleOverrides.toMutableMap()
        if (style == null) overrides.remove(folderId) else overrides[folderId] = style
        return copy(previewStyleOverrides = overrides)
    }

    companion object {
        const val DEFAULT_BORDER_COLOR: Int = 0xFFFFFFFF.toInt()
        const val DEFAULT_BORDER_WIDTH_DP: Float = 1.5f

        val DEFAULT = FolderStyleConfig()
    }
}

data class LabelStyleConfig(
    val hideDockLabels: Boolean = false,
    val hiddenFolderIds: Set<Int> = emptySet(),
) {
    companion object {
        val DEFAULT = LabelStyleConfig()
    }
}

data class BadgeStyleConfig(
    /** Default: number, matching stock Android badges. */
    val mode: BadgeMode = BadgeMode.NUMBER,
    val backgroundSource: BadgeBackgroundSource = BadgeBackgroundSource.STOCK,
    /** Used when [backgroundSource] is CUSTOM; ARGB including alpha. */
    val backgroundColor: Int = DEFAULT_BACKGROUND_COLOR,
    val borderEnabled: Boolean = false,
    val borderColor: Int = DEFAULT_BORDER_COLOR,
    val borderWidthDp: Float = DEFAULT_BORDER_WIDTH_DP,
    /** ARGB; null keeps Lawnchair's notification dot text colour/contrast fallback. */
    val numberColor: Int? = null,
) {
    companion object {
        const val DEFAULT_BACKGROUND_COLOR: Int = 0xFFE5484D.toInt()
        const val DEFAULT_BORDER_COLOR: Int = 0xFFFFFFFF.toInt()
        const val DEFAULT_BORDER_WIDTH_DP: Float = 1.5f

        val DEFAULT = BadgeStyleConfig()
    }
}

data class StyleConfig(
    val folder: FolderStyleConfig = FolderStyleConfig.DEFAULT,
    val labels: LabelStyleConfig = LabelStyleConfig.DEFAULT,
    val badge: BadgeStyleConfig = BadgeStyleConfig.DEFAULT,
) {
    companion object {
        val DEFAULT = StyleConfig()
    }
}
