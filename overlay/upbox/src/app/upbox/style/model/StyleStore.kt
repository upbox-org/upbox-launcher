package app.upbox.style.model

/**
 * upbox: the small key/value surface the style preferences need.
 *
 * SharedPreferences implements this in the launcher; the JVM tests use an in-memory map.
 */
interface StyleKeyValue {
    fun contains(key: String): Boolean
    fun getString(key: String): String?
    fun getInt(key: String, defaultValue: Int): Int
    fun getFloat(key: String, defaultValue: Float): Float
    fun getBoolean(key: String, defaultValue: Boolean): Boolean
    fun putString(key: String, value: String)
    fun putInt(key: String, value: Int)
    fun putFloat(key: String, value: Float)
    fun putBoolean(key: String, value: Boolean)
    fun remove(key: String)
}

/**
 * Reads and writes [StyleConfig] under the upbox_* keys in the launcher's backed-up main
 * SharedPreferences file. Missing keys always mean stock behaviour.
 */
class StyleStore(private val store: StyleKeyValue) {

    fun read(legacyLawnchairShowCount: Boolean? = null): StyleConfig = StyleConfig(
        folder = FolderStyleConfig(
            iconBackgroundColor = readOptionalInt(KEY_FOLDER_ICON_BG_COLOR),
            iconBorderEnabled = store.getBoolean(KEY_FOLDER_ICON_BORDER_ENABLED, false),
            iconBorderColor = store.getInt(
                KEY_FOLDER_ICON_BORDER_COLOR,
                FolderStyleConfig.DEFAULT_BORDER_COLOR,
            ),
            iconBorderWidthDp = store.getFloat(
                KEY_FOLDER_ICON_BORDER_WIDTH,
                FolderStyleConfig.DEFAULT_BORDER_WIDTH_DP,
            ),
            iconShape = readFolderIconShape(),
            previewStyle = FolderPreviewStyle.fromKey(store.getString(KEY_FOLDER_PREVIEW_STYLE)),
            previewStyleOverrides = readPreviewStyleOverrides(),
            openBackgroundColor = readOptionalInt(KEY_FOLDER_OPEN_BG_COLOR),
            openBorderEnabled = store.getBoolean(KEY_FOLDER_OPEN_BORDER_ENABLED, false),
            openBorderColor = store.getInt(
                KEY_FOLDER_OPEN_BORDER_COLOR,
                FolderStyleConfig.DEFAULT_BORDER_COLOR,
            ),
            openBorderWidthDp = store.getFloat(
                KEY_FOLDER_OPEN_BORDER_WIDTH,
                FolderStyleConfig.DEFAULT_BORDER_WIDTH_DP,
            ),
            openShape = readFolderOpenShape(),
            openTextColor = readOptionalInt(KEY_FOLDER_OPEN_TEXT_COLOR),
        ),
        labels = LabelStyleConfig(
            hideDockLabels = store.getBoolean(KEY_HIDE_DOCK_LABELS, false),
            hiddenFolderIds = readHiddenFolderIds(),
        ),
        badge = BadgeStyleConfig(
            mode = readBadgeMode(legacyLawnchairShowCount),
            shape = BadgeShape.fromKey(store.getString(KEY_BADGE_SHAPE)),
            backgroundSource = BadgeBackgroundSource.fromKey(
                store.getString(KEY_BADGE_BG_SOURCE),
            ),
            backgroundColor = store.getInt(
                KEY_BADGE_BG_COLOR,
                BadgeStyleConfig.DEFAULT_BACKGROUND_COLOR,
            ),
            borderEnabled = store.getBoolean(KEY_BADGE_BORDER_ENABLED, false),
            borderColor = store.getInt(
                KEY_BADGE_BORDER_COLOR,
                BadgeStyleConfig.DEFAULT_BORDER_COLOR,
            ),
            borderWidthDp = store.getFloat(
                KEY_BADGE_BORDER_WIDTH,
                BadgeStyleConfig.DEFAULT_BORDER_WIDTH_DP,
            ),
            numberColor = readOptionalInt(KEY_BADGE_NUMBER_COLOR),
        ),
    )

    fun write(config: StyleConfig) {
        writeOptionalInt(KEY_FOLDER_ICON_BG_COLOR, config.folder.iconBackgroundColor)
        store.putBoolean(KEY_FOLDER_ICON_BORDER_ENABLED, config.folder.iconBorderEnabled)
        store.putInt(KEY_FOLDER_ICON_BORDER_COLOR, config.folder.iconBorderColor)
        store.putFloat(KEY_FOLDER_ICON_BORDER_WIDTH, config.folder.iconBorderWidthDp)
        store.putString(KEY_FOLDER_ICON_SHAPE, config.folder.iconShape)
        store.putString(KEY_FOLDER_PREVIEW_STYLE, config.folder.previewStyle.key)
        writePreviewStyleOverrides(config.folder.previewStyleOverrides)
        writeOptionalInt(KEY_FOLDER_OPEN_BG_COLOR, config.folder.openBackgroundColor)
        store.putBoolean(KEY_FOLDER_OPEN_BORDER_ENABLED, config.folder.openBorderEnabled)
        store.putInt(KEY_FOLDER_OPEN_BORDER_COLOR, config.folder.openBorderColor)
        store.putFloat(KEY_FOLDER_OPEN_BORDER_WIDTH, config.folder.openBorderWidthDp)
        store.putString(KEY_FOLDER_OPEN_SHAPE, config.folder.openShape.key)
        writeOptionalInt(KEY_FOLDER_OPEN_TEXT_COLOR, config.folder.openTextColor)

        store.putBoolean(KEY_HIDE_DOCK_LABELS, config.labels.hideDockLabels)
        writeHiddenFolderIds(config.labels.hiddenFolderIds)

        store.putString(KEY_BADGE_CONTENT, config.badge.mode.key)
        store.putString(KEY_BADGE_SHAPE, config.badge.shape.key)
        store.putString(KEY_BADGE_BG_SOURCE, config.badge.backgroundSource.key)
        store.putInt(KEY_BADGE_BG_COLOR, config.badge.backgroundColor)
        store.putBoolean(KEY_BADGE_BORDER_ENABLED, config.badge.borderEnabled)
        store.putInt(KEY_BADGE_BORDER_COLOR, config.badge.borderColor)
        store.putFloat(KEY_BADGE_BORDER_WIDTH, config.badge.borderWidthDp)
        writeOptionalInt(KEY_BADGE_NUMBER_COLOR, config.badge.numberColor)
    }

    /**
     * Migrates both legacy counter preferences to [KEY_BADGE_CONTENT] once. The old Lawnchair
     * "show_notification_count" value is passed in by the Android layer and never modified; the
     * old Wobblechair mode key stays in storage untouched for downgrade safety. A marker prevents
     * a reset from picking up the legacy value again.
     */
    fun migrateBadgeContent(legacyLawnchairShowCount: Boolean?): Boolean {
        if (store.contains(KEY_BADGE_CONTENT)) return false
        if (store.getBoolean(KEY_BADGE_CONTENT_MIGRATED, false)) return false
        val legacyUpboxMode = store.getString(KEY_BADGE_MODE)
        if (!BadgeContentMigration.hasLegacyValue(legacyUpboxMode, legacyLawnchairShowCount)) {
            return false
        }
        val mode = BadgeContentMigration.resolve(legacyUpboxMode, legacyLawnchairShowCount)
        store.putString(KEY_BADGE_CONTENT, mode.key)
        store.putBoolean(KEY_BADGE_CONTENT_MIGRATED, true)
        return true
    }

    /**
     * Migrates the old Wobblechair folder shape and Lawnchair's `folder_shape`/`folder_color`
     * values once into the consolidated folder style keys. Existing new keys always win; the
     * legacy keys stay in storage untouched. Returns true when the migration ran.
     */
    fun migrateFolderStyle(
        legacyLawnchairShape: String?,
        legacyLawnchairIconColor: Int?,
        legacyLawnchairOpenColor: Int?,
    ): Boolean {
        if (store.getBoolean(KEY_FOLDER_STYLE_MIGRATED, false)) return false
        val legacyShape = store.getString(KEY_FOLDER_SHAPE)
        val hasLegacy = legacyShape != null ||
            legacyLawnchairShape != null ||
            legacyLawnchairIconColor != null ||
            legacyLawnchairOpenColor != null
        if (!hasLegacy) return false
        if (!store.contains(KEY_FOLDER_ICON_SHAPE)) {
            store.putString(
                KEY_FOLDER_ICON_SHAPE,
                FolderStyleMigration.mapLegacyClosedShape(legacyShape, legacyLawnchairShape),
            )
        }
        if (!store.contains(KEY_FOLDER_OPEN_SHAPE)) {
            store.putString(
                KEY_FOLDER_OPEN_SHAPE,
                FolderStyleMigration.mapLegacyOpenShape(legacyShape).key,
            )
        }
        if (!store.contains(KEY_FOLDER_ICON_BG_COLOR) && legacyLawnchairIconColor != null) {
            store.putInt(KEY_FOLDER_ICON_BG_COLOR, legacyLawnchairIconColor)
        }
        if (!store.contains(KEY_FOLDER_OPEN_BG_COLOR) && legacyLawnchairOpenColor != null) {
            store.putInt(KEY_FOLDER_OPEN_BG_COLOR, legacyLawnchairOpenColor)
        }
        store.putBoolean(KEY_FOLDER_STYLE_MIGRATED, true)
        return true
    }

    /** Restores every styling field to its stock default. */
    fun reset() {
        KEYS.forEach(store::remove)
    }

    fun readHiddenFolderIds(): Set<Int> {
        val raw = store.getString(KEY_HIDDEN_FOLDER_IDS) ?: return emptySet()
        return raw.split(',')
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it > 0 }
            .toSet()
    }

    fun setFolderLabelHidden(folderId: Int, hidden: Boolean): Set<Int> {
        val current = readHiddenFolderIds().toMutableSet()
        if (hidden) current.add(folderId) else current.remove(folderId)
        writeHiddenFolderIds(current)
        return current
    }

    fun isFolderLabelHidden(folderId: Int): Boolean = folderId in readHiddenFolderIds()

    private fun readFolderIconShape(): String {
        val explicit = store.getString(KEY_FOLDER_ICON_SHAPE)
        if (explicit != null) return FolderIconShapeKeys.sanitize(explicit)
        val legacy = store.getString(KEY_FOLDER_SHAPE)
        return FolderStyleMigration.mapLegacyClosedShape(legacy, null)
    }

    private fun readFolderOpenShape(): FolderOpenShape {
        val explicit = store.getString(KEY_FOLDER_OPEN_SHAPE)
        if (explicit != null) return FolderOpenShape.fromKey(explicit)
        return FolderStyleMigration.mapLegacyOpenShape(store.getString(KEY_FOLDER_SHAPE))
    }

    private fun readBadgeMode(legacyLawnchairShowCount: Boolean?): BadgeMode {
        val content = store.getString(KEY_BADGE_CONTENT)
        if (content != null) return BadgeMode.fromKey(content)
        if (store.getBoolean(KEY_BADGE_CONTENT_MIGRATED, false)) return BadgeMode.DEFAULT
        return BadgeContentMigration.resolve(
            legacyUpboxMode = store.getString(KEY_BADGE_MODE),
            legacyLawnchairShowCount = legacyLawnchairShowCount,
        )
    }

    private fun readOptionalInt(key: String): Int? =
        if (store.contains(key)) store.getInt(key, 0) else null

    private fun writeOptionalInt(key: String, value: Int?) {
        if (value == null) store.remove(key) else store.putInt(key, value)
    }

    private fun writeHiddenFolderIds(ids: Set<Int>) {
        val sorted = ids.filter { it > 0 }.sorted()
        if (sorted.isEmpty()) {
            store.remove(KEY_HIDDEN_FOLDER_IDS)
        } else {
            store.putString(KEY_HIDDEN_FOLDER_IDS, sorted.joinToString(","))
        }
    }

    private fun readPreviewStyleOverrides(): Map<Int, FolderPreviewStyle> {
        val raw = store.getString(KEY_FOLDER_PREVIEW_STYLE_OVERRIDES) ?: return emptyMap()
        val result = linkedMapOf<Int, FolderPreviewStyle>()
        raw.split(',').forEach { entry ->
            val parts = entry.split(':')
            if (parts.size != 2) return@forEach
            val folderId = parts[0].trim().toIntOrNull() ?: return@forEach
            if (folderId <= 0) return@forEach
            val value = parts[1].trim()
            val style = FolderPreviewStyle.entries.firstOrNull { it.key == value } ?: return@forEach
            result[folderId] = style
        }
        return result
    }

    private fun writePreviewStyleOverrides(overrides: Map<Int, FolderPreviewStyle>) {
        val entries = overrides.filterKeys { it > 0 }.toSortedMap().entries
        if (entries.isEmpty()) {
            store.remove(KEY_FOLDER_PREVIEW_STYLE_OVERRIDES)
        } else {
            store.putString(
                KEY_FOLDER_PREVIEW_STYLE_OVERRIDES,
                entries.joinToString(",") { "${it.key}:${it.value.key}" },
            )
        }
    }

    companion object {
        const val KEY_FOLDER_ICON_BG_COLOR = "upbox_folder_icon_bg_color"
        const val KEY_FOLDER_ICON_BORDER_ENABLED = "upbox_folder_icon_border_enabled"
        const val KEY_FOLDER_ICON_BORDER_COLOR = "upbox_folder_icon_border_color"
        const val KEY_FOLDER_ICON_BORDER_WIDTH = "upbox_folder_icon_border_width"
        /** Legacy Wobblechair shape key, read once for migration, never written any more. */
        const val KEY_FOLDER_SHAPE = "upbox_folder_shape"
        const val KEY_FOLDER_ICON_SHAPE = "upbox_folder_icon_shape"
        const val KEY_FOLDER_PREVIEW_STYLE = "upbox_folder_preview_style"
        const val KEY_FOLDER_PREVIEW_STYLE_OVERRIDES =
            "upbox_folder_preview_style_overrides"
        const val KEY_FOLDER_OPEN_BG_COLOR = "upbox_folder_open_bg_color"
        const val KEY_FOLDER_OPEN_BORDER_ENABLED = "upbox_folder_open_border_enabled"
        const val KEY_FOLDER_OPEN_BORDER_COLOR = "upbox_folder_open_border_color"
        const val KEY_FOLDER_OPEN_BORDER_WIDTH = "upbox_folder_open_border_width"
        const val KEY_FOLDER_OPEN_SHAPE = "upbox_folder_open_shape"
        const val KEY_FOLDER_OPEN_TEXT_COLOR = "upbox_folder_open_text_color"
        /** Internal marker: legacy folder shape/color values were already migrated once. */
        const val KEY_FOLDER_STYLE_MIGRATED = "upbox_folder_style_migrated"
        const val KEY_HIDE_DOCK_LABELS = "upbox_hide_dock_labels"
        const val KEY_HIDDEN_FOLDER_IDS = "upbox_hidden_folder_labels"
        /** Single badge content setting replacing the two legacy counter preferences. */
        const val KEY_BADGE_CONTENT = "upbox_badge_content"
        /** Internal marker: legacy badge content values were already migrated once. */
        const val KEY_BADGE_CONTENT_MIGRATED = "upbox_badge_content_migrated"
        /** Legacy Wobblechair key, read and cleaned on reset, never written any more. */
        const val KEY_BADGE_MODE = "upbox_badge_mode"
        const val KEY_BADGE_SHAPE = "upbox_badge_shape"
        const val KEY_BADGE_BG_SOURCE = "upbox_badge_bg_source"
        const val KEY_BADGE_BG_COLOR = "upbox_badge_bg_color"
        const val KEY_BADGE_BORDER_ENABLED = "upbox_badge_border_enabled"
        const val KEY_BADGE_BORDER_COLOR = "upbox_badge_border_color"
        const val KEY_BADGE_BORDER_WIDTH = "upbox_badge_border_width"
        const val KEY_BADGE_NUMBER_COLOR = "upbox_badge_number_color"

        val KEYS = listOf(
            KEY_FOLDER_ICON_BG_COLOR,
            KEY_FOLDER_ICON_BORDER_ENABLED,
            KEY_FOLDER_ICON_BORDER_COLOR,
            KEY_FOLDER_ICON_BORDER_WIDTH,
            KEY_FOLDER_SHAPE,
            KEY_FOLDER_ICON_SHAPE,
            KEY_FOLDER_PREVIEW_STYLE,
            KEY_FOLDER_PREVIEW_STYLE_OVERRIDES,
            KEY_FOLDER_OPEN_BG_COLOR,
            KEY_FOLDER_OPEN_BORDER_ENABLED,
            KEY_FOLDER_OPEN_BORDER_COLOR,
            KEY_FOLDER_OPEN_BORDER_WIDTH,
            KEY_FOLDER_OPEN_SHAPE,
            KEY_FOLDER_OPEN_TEXT_COLOR,
            KEY_HIDE_DOCK_LABELS,
            KEY_HIDDEN_FOLDER_IDS,
            KEY_BADGE_CONTENT,
            KEY_BADGE_MODE,
            KEY_BADGE_SHAPE,
            KEY_BADGE_BG_SOURCE,
            KEY_BADGE_BG_COLOR,
            KEY_BADGE_BORDER_ENABLED,
            KEY_BADGE_BORDER_COLOR,
            KEY_BADGE_BORDER_WIDTH,
            KEY_BADGE_NUMBER_COLOR,
        )
    }
}
