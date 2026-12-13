package app.upbox.badge.model

/**
 * upbox: the tiny key/value surface the badge preferences need.
 *
 * SharedPreferences implements this through an adapter in the app module; the
 * JVM tests use an in-memory map. Keeping the interface small makes the
 * round-trip and default behaviour testable without Android.
 */
interface BadgeKeyValue {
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
 */
class BadgeStore(private val store: BadgeKeyValue) {

    fun read(): BadgeConfig = BadgeConfig(
        style = BadgeStyle.fromKey(store.getString(KEY_STYLE)),
        foregroundColor = store.getInt(KEY_FG_COLOR, BadgeConfig.DEFAULT_FOREGROUND_COLOR),
        backgroundColor = store.getInt(KEY_BG_COLOR, BadgeConfig.DEFAULT_BACKGROUND_COLOR),
        drawBackground = store.getBoolean(KEY_BG_ENABLED, true),
        tintCustomImage = store.getBoolean(KEY_TINT_CUSTOM, true),
        customImageName = store.getString(KEY_CUSTOM_PATH)?.takeIf { it.isNotBlank() },
    )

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
    }

    /** Restores every field to its stock default. */
    fun reset() {
        KEYS.forEach(store::remove)
    }

    companion object {
        const val KEY_STYLE = "upbox_badge_style"
        const val KEY_FG_COLOR = "upbox_badge_fg_color"
        const val KEY_BG_COLOR = "upbox_badge_bg_color"
        const val KEY_BG_ENABLED = "upbox_badge_bg_enabled"
        const val KEY_TINT_CUSTOM = "upbox_badge_tint_custom"
        const val KEY_CUSTOM_PATH = "upbox_badge_custom_path"

        val KEYS = listOf(
            KEY_STYLE,
            KEY_FG_COLOR,
            KEY_BG_COLOR,
            KEY_BG_ENABLED,
            KEY_TINT_CUSTOM,
            KEY_CUSTOM_PATH,
        )
    }
}
