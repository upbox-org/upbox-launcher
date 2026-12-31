package app.upbox.badge.model

/**
 * upbox: the tiny key/value surface the badge preferences need.
 *
 * SharedPreferences implements this through an adapter in the app module; the
 * JVM tests use an in-memory map. Keeping the interface small makes the
 * round-trip and default behaviour testable without Android.
 */
interface BadgeKeyValue {
    fun contains(key: String): Boolean
    fun getString(key: String): String?
    fun getInt(key: String, defaultValue: Int): Int
    fun getBoolean(key: String, defaultValue: Boolean): Boolean
    fun putString(key: String, value: String)
    fun putInt(key: String, value: Int)
    fun putBoolean(key: String, value: Boolean)
    fun remove(key: String)
}

/**
 * Reads and writes [BadgeConfig] under the upbox_badge_* keys.
 *
 * The keys live in the launcher's normal shared preferences file so they are
 * part of Lawnchair's backup. Only these keys are removed on reset; the file
 * itself belongs to the launcher.
 *
 * Older builds stored the styles "case_pixel" and "letter_w". [read] migrates
 * them once and writes the new values back: case_pixel becomes the Pixelarticons
 * briefcase, letter_w becomes the closest letter-W icon (or stock if an update
 * ever drops it).
 */
class BadgeStore(private val store: BadgeKeyValue) {

    fun read(): BadgeConfig {
        migrateBackgroundColor()
        val rawStyle = store.getString(KEY_STYLE)
        val storedIcon = store.getString(KEY_ICON)?.takeIf { it.isNotBlank() }
        val legacy = rawStyle?.let { LEGACY_STYLES[it] }

        val style: BadgeStyle
        val iconName: String?
        if (legacy != null) {
            style = legacy.style
            iconName = storedIcon ?: legacy.icon
        } else {
            style = BadgeStyle.fromKey(rawStyle)
            iconName = storedIcon
        }

        val config = BadgeConfig(
            style = style,
            foregroundColor = store.getInt(KEY_FG_COLOR, BadgeConfig.DEFAULT_FOREGROUND_COLOR),
            backgroundColor = store.getInt(KEY_BG_COLOR, BadgeConfig.DEFAULT_BACKGROUND_COLOR),
            drawBackground = store.getBoolean(KEY_BG_ENABLED, true),
            tintCustomImage = store.getBoolean(KEY_TINT_CUSTOM, true),
            customImageName = store.getString(KEY_CUSTOM_PATH)?.takeIf { it.isNotBlank() },
            iconName = iconName,
        )

        if (legacy != null) {
            write(config)
        }
        return config
    }

    fun write(config: BadgeConfig) {
        store.putString(KEY_STYLE, config.style.key)
        store.putInt(KEY_FG_COLOR, config.foregroundColor)
        store.putInt(KEY_BG_COLOR, config.backgroundColor)
        store.putBoolean(KEY_BG_ENABLED, config.drawBackground)
        store.putBoolean(KEY_TINT_CUSTOM, config.tintCustomImage)
        val name = config.customImageName
        if (name == null) {
            store.remove(KEY_CUSTOM_PATH)
        } else {
            store.putString(KEY_CUSTOM_PATH, name)
        }
        val icon = config.iconName?.takeIf { it.isNotBlank() }
        if (icon == null) {
            store.remove(KEY_ICON)
        } else {
            store.putString(KEY_ICON, icon)
        }
    }

    /**
     * Carries the old shared colour over to the work badge once. The old key belongs to the
     * notification badge styling now and is never changed here. A marker keeps a later reset or
     * a fresh notification badge colour from leaking into the work badge again.
     */
    fun migrateBackgroundColor(): Boolean {
        if (store.getBoolean(KEY_BG_COLOR_MIGRATED, false)) return false
        if (!store.contains(KEY_BG_COLOR) && store.contains(LEGACY_KEY_BG_COLOR)) {
            store.putInt(
                KEY_BG_COLOR,
                store.getInt(LEGACY_KEY_BG_COLOR, BadgeConfig.DEFAULT_BACKGROUND_COLOR),
            )
        }
        store.putBoolean(KEY_BG_COLOR_MIGRATED, true)
        return true
    }

    /** Restores every field to its stock default, including the recent icon list. */
    fun reset() {
        KEYS.forEach(store::remove)
        store.putBoolean(KEY_BG_COLOR_MIGRATED, true)
    }

    /**
     * Most recently picked icons first. Names that no longer exist in the
     * current Pixelarticons release are dropped silently.
     */
    fun readRecentIcons(): List<String> {
        val raw = store.getString(KEY_ICON_RECENT) ?: return emptyList()
        val known = PIXELART_ICON_NAMES.toSet()
        return raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && it in known }
            .distinct()
            .take(MAX_RECENT_ICONS)
            .toList()
    }

    /** Moves [name] to the front of the recently used list. */
    fun recordRecentIcon(name: String): List<String> {
        if (name.isBlank()) return readRecentIcons()
        val updated = (listOf(name) + readRecentIcons())
            .distinct()
            .take(MAX_RECENT_ICONS)
        store.putString(KEY_ICON_RECENT, updated.joinToString("\n"))
        return updated
    }

    private data class LegacyStyle(val style: BadgeStyle, val icon: String?)

    companion object {
        const val KEY_STYLE = "upbox_badge_style"
        const val KEY_FG_COLOR = "upbox_badge_fg_color"
        const val KEY_BG_COLOR = "upbox_work_badge_bg_color"
        /** Old shared key: notification badge background now, read once for the work badge. */
        const val LEGACY_KEY_BG_COLOR = "upbox_badge_bg_color"
        const val KEY_BG_COLOR_MIGRATED = "upbox_work_badge_bg_migrated"
        const val KEY_BG_ENABLED = "upbox_badge_bg_enabled"
        const val KEY_TINT_CUSTOM = "upbox_badge_tint_custom"
        const val KEY_CUSTOM_PATH = "upbox_badge_custom_path"
        const val KEY_ICON = "upbox_badge_icon"
        const val KEY_ICON_RECENT = "upbox_badge_icon_recent"

        const val MAX_RECENT_ICONS = 16

        val KEYS = listOf(
            KEY_STYLE,
            KEY_FG_COLOR,
            KEY_BG_COLOR,
            KEY_BG_ENABLED,
            KEY_TINT_CUSTOM,
            KEY_CUSTOM_PATH,
            KEY_ICON,
            KEY_ICON_RECENT,
        )

        private const val LEGACY_CASE_PIXEL = "case_pixel"
        private const val LEGACY_LETTER_W = "letter_w"

        private val LEGACY_STYLES: Map<String, LegacyStyle> by lazy {
            mapOf(
                LEGACY_CASE_PIXEL to LegacyStyle(
                    BadgeStyle.ICON,
                    BadgeConfig.DEFAULT_ICON_NAME,
                ),
                LEGACY_LETTER_W to legacyLetterW(),
            )
        }

        private fun legacyLetterW(): LegacyStyle {
            val closest = PixelIconSearch.resolve("letter-w", PIXELART_ICON_NAMES)
                ?: PIXELART_ICON_NAMES.firstOrNull { it.startsWith("letter-w") }
            return if (closest == null) {
                LegacyStyle(BadgeStyle.STOCK, null)
            } else {
                LegacyStyle(BadgeStyle.ICON, closest)
            }
        }
    }
}
