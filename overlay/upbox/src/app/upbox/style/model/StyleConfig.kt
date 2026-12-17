package app.upbox.style.model

/**
 * upbox: Nova-style folder and notification badge styling.
 *
 * Everything here is plain Kotlin so defaults, persistence and preview geometry can be tested on
 * the JVM. Unset colour fields and stock enum values mean "leave Lawnchair's stock rendering
 * alone"; badge content defaults to dot only like stock Lawnchair, badge shape defaults to circle,
 * and the other badge fields keep Lawnchair's existing colours until overridden.
 */
/**
 * upbox: closed folder icon shapes. [FOLLOW_APP_ICON] resolves to Lawnchair's app icon shape
 * preference; every other value is an [app.lawnchair.icons.shape.IconShape] serialized key (or a
 * custom `v1|...` corner shape).
 */
object FolderIconShapeKeys {
    const val FOLLOW_APP_ICON = "follow_icon"
    const val DEFAULT = "system"

    val BUILT_IN = setOf(
        "system",
        "circle",
        "square",
        "sharpSquare",
        "roundedSquare",
        "squircle",
        "sammy",
        "teardrop",
        "cylinder",
        "cupertino",
        "octagon",
        "hexagon",
        "diamond",
        "egg",
        "verysunny",
        "complexclover",
        "foursidedcookie",
        "sevensidedcookie",
        "arch",
        "cloudy",
        "flower",
        "heart",
        "leaf",
        "meow",
        "pebble",
        "roundedhexagon",
        "stretched",
        "vessel",
    )

    fun isValid(key: String?): Boolean =
        key != null && (
            key == FOLLOW_APP_ICON ||
                key in BUILT_IN ||
                key.startsWith("v1|")
            )

    fun sanitize(key: String?): String = if (isValid(key)) key!! else DEFAULT
}

/** upbox: shape of the opened folder container. */
enum class FolderOpenShape(val key: String) {
    SQUARE("square"),
    ROUNDED_SQUARE("rounded_square"),
    OVAL("oval"),
    CIRCLE("circle"),
    ;

    companion object {
        /** Stock Lawnchair: rounded rectangle. */
        val DEFAULT = ROUNDED_SQUARE

        fun fromKey(key: String?): FolderOpenShape =
            entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}

/**
 * upbox: maps the legacy Wobblechair `upbox_folder_shape` values and Lawnchair's old
 * `folder_shape` value to the new closed and opened folder shape settings. The legacy values are
 * only migrated once; the old keys stay in storage untouched.
 */
object FolderStyleMigration {
    fun mapLegacyClosedShape(
        legacyUpboxShape: String?,
        legacyLawnchairShape: String?,
    ): String = when (legacyUpboxShape) {
        "follow_icon" -> FolderIconShapeKeys.FOLLOW_APP_ICON
        "circle" -> "circle"
        "rounded_square" -> "roundedSquare"
        "square" -> "sharpSquare"
        else -> FolderIconShapeKeys.sanitize(legacyLawnchairShape)
    }

    fun mapLegacyOpenShape(legacyUpboxShape: String?): FolderOpenShape = when (legacyUpboxShape) {
        "square" -> FolderOpenShape.SQUARE
        "circle" -> FolderOpenShape.CIRCLE
        "rounded_square" -> FolderOpenShape.ROUNDED_SQUARE
        else -> FolderOpenShape.DEFAULT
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
    DOT("dot"),
    NUMBER("number"),
    ;

    companion object {
        /** Stock Lawnchair: notification dots without a counter. */
        val DEFAULT = DOT

        fun fromKey(key: String?): BadgeMode =
            entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}

enum class BadgeShape(val key: String) {
    CIRCLE("circle"),
    PILL("pill"),
    ROUNDED_SQUARE("rounded_square"),
    SQUARE("square"),
    ;

    companion object {
        /** Stock Lawnchair/AOSP: circular badge. */
        val DEFAULT = CIRCLE

        fun fromKey(key: String?): BadgeShape =
            entries.firstOrNull { it.key == key } ?: DEFAULT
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

/**
 * upbox: maps the two legacy notification counter preferences to the single badge content
 * setting. The old Wobblechair value "upbox_badge_mode" wins when valid because it was the value
 * the overlay actually rendered; otherwise Lawnchair's "show_notification_count" boolean is used;
 * without either value the stock Lawnchair default (dot only) applies. Lawnchair's preference
 * stays in its DataStore, it is only read here.
 */
object BadgeContentMigration {
    const val LEGACY_UPBOX_MODE_KEY = "upbox_badge_mode"
    const val LEGACY_LAWNCHAIR_COUNT_KEY = "show_notification_count"

    fun parseLegacyUpboxMode(value: String?): BadgeMode? = when (value) {
        BadgeMode.DOT.key -> BadgeMode.DOT
        BadgeMode.NUMBER.key -> BadgeMode.NUMBER
        else -> null
    }

    fun hasLegacyValue(legacyUpboxMode: String?, legacyLawnchairShowCount: Boolean?): Boolean =
        parseLegacyUpboxMode(legacyUpboxMode) != null || legacyLawnchairShowCount != null

    fun resolve(legacyUpboxMode: String?, legacyLawnchairShowCount: Boolean?): BadgeMode =
        parseLegacyUpboxMode(legacyUpboxMode)
            ?: legacyLawnchairShowCount?.let { if (it) BadgeMode.NUMBER else BadgeMode.DOT }
            ?: BadgeMode.DEFAULT
}

data class FolderStyleConfig(
    /** ARGB including alpha; null keeps Lawnchair's folder colour/opacity settings. */
    val iconBackgroundColor: Int? = null,
    val iconBorderEnabled: Boolean = false,
    val iconBorderColor: Int = DEFAULT_BORDER_COLOR,
    val iconBorderWidthDp: Float = DEFAULT_BORDER_WIDTH_DP,
    /** Closed folder icon shape: [FolderIconShapeKeys.FOLLOW_APP_ICON] or an IconShape key. */
    val iconShape: String = FolderIconShapeKeys.DEFAULT,
    val previewStyle: FolderPreviewStyle = FolderPreviewStyle.GRID,
    /** Per-folder preview style overrides keyed by folder id; missing ids use [previewStyle]. */
    val previewStyleOverrides: Map<Int, FolderPreviewStyle> = emptyMap(),
    /** ARGB including alpha; null keeps Lawnchair's opened-folder colour/opacity settings. */
    val openBackgroundColor: Int? = null,
    val openBorderEnabled: Boolean = false,
    val openBorderColor: Int = DEFAULT_BORDER_COLOR,
    val openBorderWidthDp: Float = DEFAULT_BORDER_WIDTH_DP,
    /** Shape of the opened folder container; independent of [iconShape]. */
    val openShape: FolderOpenShape = FolderOpenShape.DEFAULT,
    /** ARGB opened-folder text color; null uses automatic contrast against the background. */
    val openTextColor: Int? = null,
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
    /** Badge content: dot only (stock Lawnchair) or number. */
    val mode: BadgeMode = BadgeMode.DEFAULT,
    /** Badge background and border shape; stock is a circle. */
    val shape: BadgeShape = BadgeShape.DEFAULT,
    val backgroundSource: BadgeBackgroundSource = BadgeBackgroundSource.STOCK,
    /** Used when [backgroundSource] is CUSTOM; ARGB including alpha. */
    val backgroundColor: Int = DEFAULT_BACKGROUND_COLOR,
    val borderEnabled: Boolean = false,
    val borderColor: Int = DEFAULT_BORDER_COLOR,
    val borderWidthDp: Float = DEFAULT_BORDER_WIDTH_DP,
    /** ARGB; null keeps Lawnchair's notification text colour/contrast fallback. */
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
