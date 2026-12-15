package app.upbox.fallback.model

/**
 * upbox: settings for generated fallback icons.
 *
 * The store lives in the backed-up main launcher preferences under upbox_*
 * keys. Missing keys mean [FallbackMode.OFF], which keeps stock behaviour.
 */
enum class FallbackMode(
    val key: String,
    val pixelated: Boolean,
) {
    OFF("off", false),
    TINTED("tinted", false),
    TINTED_PIXELATED("tinted_pixelated", true),
    MONOGRAM("monogram", false);

    companion object {
        fun fromKey(key: String?): FallbackMode =
            entries.firstOrNull { it.key == key } ?: OFF
    }
}

data class FallbackConfig(
    val mode: FallbackMode = FallbackMode.OFF,
    /** Explicit ARGB tint; null uses the first colour of the extracted pack palette. */
    val tintColor: Int? = null,
) {
    val enabled: Boolean get() = mode != FallbackMode.OFF
}

/** upbox: tiny key/value surface so the fallback settings stay JVM-testable. */
interface FallbackKeyValue {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
}

class FallbackStore(private val store: FallbackKeyValue) {
    fun read(): FallbackConfig {
        val mode = FallbackMode.fromKey(store.getString(KEY_MODE))
        val tint = store.getString(KEY_TINT)?.trim()?.takeIf { it.isNotEmpty() }?.let(::parseColor)
        return FallbackConfig(mode = mode, tintColor = tint)
    }

    fun write(config: FallbackConfig) {
        store.putString(KEY_MODE, config.mode.key)
        val color = config.tintColor
        if (color == null) {
            store.remove(KEY_TINT)
        } else {
            store.putString(KEY_TINT, formatColor(color))
        }
    }

    fun reset() {
        store.remove(KEY_MODE)
        store.remove(KEY_TINT)
    }

    companion object {
        const val KEY_MODE = "upbox_fallback_mode"
        const val KEY_TINT = "upbox_fallback_color"

        fun formatColor(color: Int): String = "#%08X".format(java.util.Locale.ROOT, color)

        /** Accepts #RRGGBB, RRGGBB, #AARRGGBB and AARRGGBB. */
        fun parseColor(input: String): Int? {
            val text = input.trim().removePrefix("#")
            if (text.length != 6 && text.length != 8) return null
            if (!text.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }) return null
            val value = text.toLong(16)
            return if (text.length == 6) {
                (0xFF000000L or value).toInt()
            } else {
                value.toInt()
            }
        }
    }
}

/** upbox: pure decision whether a fallback icon applies at all. */
object FallbackPolicy {
    fun shouldApply(
        config: FallbackConfig,
        activePackPackage: String?,
        covered: Boolean,
    ): Boolean = config.enabled && !activePackPackage.isNullOrBlank() && !covered
}
