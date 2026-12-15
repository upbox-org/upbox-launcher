// upbox: readable, stable-ordered JSON export/import for launcher settings (no credentials, no layout DB).
package app.upbox.data.model

import java.math.BigDecimal
import java.math.BigInteger
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

sealed class SettingValue {
    data class StringValue(val value: String) : SettingValue()
    data class BooleanValue(val value: Boolean) : SettingValue()
    data class IntValue(val value: Int) : SettingValue()
    data class LongValue(val value: Long) : SettingValue()
    data class FloatValue(val value: Float) : SettingValue()
    data class DoubleValue(val value: Double) : SettingValue()
    data class StringSetValue(val value: Set<String>) : SettingValue()

    val typeName: String
        get() = when (this) {
            is StringValue -> "string"
            is BooleanValue -> "boolean"
            is IntValue -> "int"
            is LongValue -> "long"
            is FloatValue -> "float"
            is DoubleValue -> "double"
            is StringSetValue -> "string_set"
        }

    fun display(): String = when (this) {
        is StringValue -> value
        is BooleanValue -> value.toString()
        is IntValue -> value.toString()
        is LongValue -> value.toString()
        is FloatValue -> value.toString()
        is DoubleValue -> value.toString()
        is StringSetValue -> value.sorted().joinToString(prefix = "[", postfix = "]")
    }
}

data class SettingsSnapshot(
    val preferences: Map<String, SettingValue> = emptyMap(),
    val datastore: Map<String, SettingValue> = emptyMap(),
)

enum class SettingsSection(val jsonName: String) {
    PREFERENCES("preferences"),
    DATASTORE("datastore"),
}

data class SettingChange(
    val section: SettingsSection,
    val key: String,
    val oldValue: SettingValue?,
    val newValue: SettingValue?,
)

data class SettingsImport(
    val snapshot: SettingsSnapshot,
    val unknownKeys: List<String>,
)

data class SettingsDiff(
    val added: List<SettingChange>,
    val changed: List<SettingChange>,
    val removed: List<SettingChange>,
    val unchanged: Int,
    val unknownKeys: List<String>,
) {
    val hasChanges: Boolean get() = added.isNotEmpty() || changed.isNotEmpty() || removed.isNotEmpty()
}

class SettingsImportException(message: String) : IllegalArgumentException(message)

/** Key catalog for validation. Unknown imported keys are ignored with a warning. */
object SettingsKeys {
    // DataStore keys used by Lawnchair's PreferenceManager2 and side stores. Test fixtures and the
    // current device's own keys are accepted in addition to this catalog.
    val DATASTORE_KEYS: Set<String> = setOf(
        "accent_color", "additional_fonts", "all_apps_remember_position",
        "all_apps_search_bar_background", "all_apps_show_scrollbar", "all_apps_usage",
        "allow_widget_overlap", "always_reload_icons", "always_use_default_home_page",
        "app_drawer_bg_color", "app_drawer_haptic_feedback", "auto_show_keyboard_in_drawer",
        "back_press_gesture_handler", "closing_app_overlay", "color_style", "custom_folder_shape",
        "custom_icon_shape", "dark_status_bar", "default_home_page", "dismissed_announcement_ids",
        "dismissed_apps", "dock_search_bar_force_website", "dock_search_bar_provider",
        "double_tap_gesture_handler", "drawer_cell_height_factor", "drawer_columns",
        "drawer_columns_unfolded", "drawer_icon_label_size_factor", "drawer_icon_size_factor",
        "drawer_left_right_factor", "drawer_padding_top", "edit_home_screen_on_popup", "enabled",
        "enable_feed", "enable_font_selection", "enable_fuzzy_search", "enable_global_prediction",
        "enable_label_dock", "enable_lawn_deck", "enable_nightly_auto_updater", "enable_smartspace",
        "enable_smartspace_aag_widget", "enable_smartspace_battery_status",
        "enable_smartspace_now_playing", "enable_smartspace_onboarding",
        "enable_smartspace_torch", "enable_taskbar_on_phone", "enable_wallpaper_depth_effect",
        "endpoint", "fg_double_tap_swipe_down", "fg_double_tap_swipe_up", "fg_gesture_haptics",
        "fg_gesture_sensitivity", "fg_pinch_in", "fg_pinch_out", "fg_rotate_ccw", "fg_rotate_cw",
        "fg_swipe_left", "fg_swipe_right", "folder_animation_speed", "folder_background_opacity",
        "folder_color", "folder_columns", "folder_preview_background_opacity", "folder_shape",
        "force_widget_resize", "hidden_apps", "hidden_apps_in_search", "hide_app_drawer_search_bar",
        "home_icon_label_folder_size_factor", "home_icon_label_size_factor",
        "home_icon_size_factor", "home_press_gesture_handler", "hotseat_bg_color",
        "hotseat_bg_corner_radius", "hotseat_bottom_factor", "hotseat_mode", "hotseat_usage",
        "icon_shape", "launcher_popup_order", "lawnchair_prediction_use_weighted_usage",
        "legacy_popup_options_migrated", "live_information", "lock_home_screen",
        "lock_home_screen_on_popup", "max_files_result_count", "max_people_result_count",
        "max_recent_result_count", "max_search_result_count", "max_settings_entry_result_count",
        "max_suggestion_result_count", "max_web_suggestion_delay", "notification_dot_color",
        "notification_dot_text_color", "page_indicator_height_factor", "prediction_mode",
        "pref_show_hotseat", "rounded_widgets", "search_algorithm", "show_announcements",
        "show_component_names", "show_deck_layout", "show_icon_labels_in_drawer",
        "show_icon_labels_on_home_screen", "show_icon_labels_on_home_screen_folder",
        "show_notification_count", "show_status_bar", "show_suggested_apps_at_drawer_top",
        "show_system_settings_entry_on_popup", "show_top_shadow", "sleep_mode",
        "smartspace_calendar", "smartspace_max_count", "smartspace_mode", "smartspace_show_date",
        "smartspace_show_time", "smartspace_time_format", "status_bar_clock", "stroke_color",
        "swipe_down_gesture_handler", "swipe_up_gesture_handler", "themed_hotseat_qsb",
        "two_finger_swipe_down_gesture_handler", "two_finger_swipe_up_gesture_handler",
        "two_line_all_apps", "use_drawer_search_icon", "web_suggestion_provider",
        "web_suggestion_provider_name", "web_suggestion_provider_url",
        "web_suggestions_provider_suggestions_url", "widget_padding_factor",
        "widget_unlimited_size", "work_profile_tab_background_color",
        "work_profile_tab_container_background", "workspace_padding_horizontal",
        "workspace_padding_vertical", "workspace_text_color",
    )

    private val PREFERENCE_PREFIXES = listOf(
        "upbox_", "pref_", "prefs_", "fg_", "launcher.", "workspace_", "migration_",
        "grid_", "taskbar", "showed_", "themed_", "hidden-", "live-",
    )

    private val PREFERENCE_EXACT = setOf(
        "version", "device_search", "no_db_files_restored", "LAST_SNAPSHOT_TIME_MILLIS",
        "TASKBAR_PINNING_KEY", "TASKBAR_PINNING_DESKTOP_MODE_KEY", "hotseat_count",
        "workspace_size", "grid_type", "dbFile", "db_file", "allow_rotation",
        "fixed_landscape_mode",
    )

    private val CREDENTIAL_TOKENS = listOf(
        "password", "passwd", "token", "credential", "secret", "apikey", "api_key",
        "cookie", "oauth", "bearer", "private_key",
    )

    fun isCredentialKey(key: String): Boolean {
        val lower = key.lowercase(Locale.ROOT)
        return CREDENTIAL_TOKENS.any { lower.contains(it) }
    }

    fun isKnownPreferenceKey(key: String, currentKeys: Set<String> = emptySet()): Boolean {
        if (key in currentKeys) return true
        if (key in PREFERENCE_EXACT) return true
        return PREFERENCE_PREFIXES.any { key.startsWith(it) }
    }

    fun isKnownDatastoreKey(key: String, currentKeys: Set<String> = emptySet()): Boolean {
        if (key in currentKeys) return true
        if (key in DATASTORE_KEYS) return true
        // Per-app gesture preferences are stored as "<component>:<gesture>".
        return key.contains(':') && !key.any { it.isWhitespace() || it.code < 0x20 }
    }
}

object SettingsJson {
    const val FORMAT = "wobblechair-settings"
    const val VERSION = 1

    fun filterSensitive(snapshot: SettingsSnapshot): SettingsSnapshot = SettingsSnapshot(
        preferences = snapshot.preferences.filterKeys { !SettingsKeys.isCredentialKey(it) },
        datastore = snapshot.datastore.filterKeys { !SettingsKeys.isCredentialKey(it) },
    )

    /** Stable, pretty-printed JSON: fixed document order, sorted keys and sorted string sets. */
    fun encode(snapshot: SettingsSnapshot): String {
        val filtered = filterSensitive(snapshot)
        val out = StringBuilder()
        out.append("{\n")
        out.append("  \"format\": \"").append(FORMAT).append("\",\n")
        out.append("  \"version\": ").append(VERSION).append(",\n")
        appendSection(out, "preferences", filtered.preferences, last = false)
        appendSection(out, "datastore", filtered.datastore, last = true)
        out.append("}\n")
        return out.toString()
    }

    private fun appendSection(
        out: StringBuilder,
        name: String,
        values: Map<String, SettingValue>,
        last: Boolean,
    ) {
        out.append("  \"").append(name).append("\": {")
        val keys = values.keys.sorted()
        if (keys.isNotEmpty()) out.append('\n')
        keys.forEachIndexed { index, key ->
            val value = values.getValue(key)
            out.append("    ").append(quote(key)).append(": {\n")
            out.append("      \"type\": \"").append(value.typeName).append("\",\n")
            out.append("      \"value\": ").append(encodeValue(value)).append("\n")
            out.append("    }")
            if (index != keys.lastIndex) out.append(',')
            out.append('\n')
        }
        if (keys.isNotEmpty()) out.append("  ")
        out.append('}')
        if (!last) out.append(',')
        out.append('\n')
    }

    private fun encodeValue(value: SettingValue): String = when (value) {
        is SettingValue.StringValue -> quote(value.value)
        is SettingValue.BooleanValue -> value.value.toString()
        is SettingValue.IntValue -> value.value.toString()
        is SettingValue.LongValue -> value.value.toString()
        is SettingValue.FloatValue -> {
            require(value.value.isFinite()) { "Non-finite float cannot be exported" }
            value.value.toString()
        }
        is SettingValue.DoubleValue -> {
            require(value.value.isFinite()) { "Non-finite double cannot be exported" }
            value.value.toString()
        }
        is SettingValue.StringSetValue ->
            value.value.sorted().joinToString(prefix = "[", postfix = "]") { quote(it) }
    }

    private fun quote(text: String): String {
        val out = StringBuilder("\"")
        for (ch in text) {
            when (ch) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\b' -> out.append("\\b")
                '\u000C' -> out.append("\\f")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> if (ch.code < 0x20) {
                    out.append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                } else {
                    out.append(ch)
                }
            }
        }
        return out.append('"').toString()
    }

    fun decodeAndValidate(
        json: String,
        currentKeys: SettingsSnapshot = SettingsSnapshot(),
    ): SettingsImport {
        val root = try {
            JSONObject(json)
        } catch (t: Throwable) {
            throw SettingsImportException("Not valid JSON: ${t.message ?: "parse error"}")
        }
        val format = root.opt("format")
        if (format !is String || format != FORMAT) {
            throw SettingsImportException("Unsupported settings format")
        }
        val version = root.opt("version")
        val versionInt = version.asExactInt()
        if (versionInt == null || versionInt != VERSION) {
            throw SettingsImportException("Unsupported settings version")
        }
        val currentPrefs = currentKeys.preferences.keys
        val currentStore = currentKeys.datastore.keys
        val unknown = mutableListOf<String>()
        val prefs = parseSection(
            root,
            SettingsSection.PREFERENCES,
            currentPrefs,
            unknown,
        )
        val store = parseSection(
            root,
            SettingsSection.DATASTORE,
            currentStore,
            unknown,
        )
        val knownRootKeys = setOf("format", "version", "preferences", "datastore")
        root.keys().forEach { key ->
            if (key !in knownRootKeys) unknown.add(key)
        }
        return SettingsImport(
            snapshot = SettingsSnapshot(prefs, store),
            unknownKeys = unknown.sorted(),
        )
    }

    private fun parseSection(
        root: JSONObject,
        section: SettingsSection,
        currentKeys: Set<String>,
        unknown: MutableList<String>,
    ): Map<String, SettingValue> {
        if (!root.has(section.jsonName)) return emptyMap()
        val obj = root.opt(section.jsonName) as? JSONObject
            ?: throw SettingsImportException("${section.jsonName} must be an object")
        val result = LinkedHashMap<String, SettingValue>()
        obj.keys().forEach { key ->
            if (key.isEmpty() || key.length > 512 || key.any { it.code < 0x20 }) {
                throw SettingsImportException("Invalid key in ${section.jsonName}: $key")
            }
            val entry = obj.opt(key) as? JSONObject
                ?: throw SettingsImportException("${section.jsonName}.$key must be an object")
            val value = parseEntry(section, key, entry)
            val known = when (section) {
                SettingsSection.PREFERENCES ->
                    SettingsKeys.isKnownPreferenceKey(key, currentKeys)
                SettingsSection.DATASTORE ->
                    SettingsKeys.isKnownDatastoreKey(key, currentKeys)
            }
            if (!known || SettingsKeys.isCredentialKey(key)) {
                unknown.add("${section.jsonName}.$key")
            } else {
                result[key] = value
            }
        }
        return result
    }

    private fun parseEntry(section: SettingsSection, key: String, entry: JSONObject): SettingValue {
        val type = entry.opt("type")
        if (type !is String) {
            throw SettingsImportException("${section.jsonName}.$key: missing type")
        }
        if (!entry.has("value")) {
            throw SettingsImportException("${section.jsonName}.$key: missing value")
        }
        val raw = entry.opt("value")
        return when (type) {
            "string" -> {
                if (raw !is String) throw invalidType(section, key, type)
                SettingValue.StringValue(raw)
            }
            "boolean" -> {
                if (raw !is Boolean) throw invalidType(section, key, type)
                SettingValue.BooleanValue(raw)
            }
            "int" -> {
                val number = raw as? Number ?: throw invalidType(section, key, type)
                val exact = number.asExactLong()
                    ?: throw invalidType(section, key, type)
                if (exact < Int.MIN_VALUE || exact > Int.MAX_VALUE) {
                    throw SettingsImportException(
                        "${section.jsonName}.$key: int out of range",
                    )
                }
                SettingValue.IntValue(exact.toInt())
            }
            "long" -> {
                val number = raw as? Number ?: throw invalidType(section, key, type)
                val exact = number.asExactLong()
                    ?: throw invalidType(section, key, type)
                SettingValue.LongValue(exact)
            }
            "float" -> {
                val number = raw as? Number ?: throw invalidType(section, key, type)
                val exact = number.toDouble()
                if (!exact.isFinite() || exact < -Float.MAX_VALUE || exact > Float.MAX_VALUE) {
                    throw SettingsImportException(
                        "${section.jsonName}.$key: float out of range",
                    )
                }
                SettingValue.FloatValue(exact.toFloat())
            }
            "double" -> {
                val number = raw as? Number ?: throw invalidType(section, key, type)
                val exact = number.toDouble()
                if (!exact.isFinite()) {
                    throw SettingsImportException(
                        "${section.jsonName}.$key: double out of range",
                    )
                }
                SettingValue.DoubleValue(exact)
            }
            "string_set" -> {
                val array = raw as? JSONArray ?: throw invalidType(section, key, type)
                val values = LinkedHashSet<String>()
                for (i in 0 until array.length()) {
                    val item = array.opt(i)
                    if (item !is String) throw invalidType(section, key, type)
                    values.add(item)
                }
                SettingValue.StringSetValue(values)
            }
            else -> throw SettingsImportException(
                "${section.jsonName}.$key: unknown type $type",
            )
        }
    }

    private fun invalidType(section: SettingsSection, key: String, type: String) =
        SettingsImportException("${section.jsonName}.$key: value does not match type $type")

    private fun Any?.asExactInt(): Int? = (this as? Number)?.asExactLong()?.takeIf {
        it in Int.MIN_VALUE..Int.MAX_VALUE
    }?.toInt()

    private fun Number.asExactLong(): Long? = when (this) {
        is Int -> toLong()
        is Long -> this
        is Short -> toLong()
        is Byte -> toLong()
        is BigInteger -> if (bitLength() <= 63) toLong() else null
        is BigDecimal -> try {
            toBigIntegerExact().let { if (it.bitLength() <= 63) it.toLong() else null }
        } catch (_: ArithmeticException) {
            null
        }
        is Float -> if (isFinite() && this == toLong().toFloat()) toLong() else null
        is Double -> if (isFinite() && this == toLong().toDouble()) toLong() else null
        else -> toDouble().takeIf { it.isFinite() && it == kotlin.math.floor(it) }?.toLong()
    }

    fun diff(current: SettingsSnapshot, imported: SettingsImport): SettingsDiff {
        val cleanCurrent = filterSensitive(current)
        val added = mutableListOf<SettingChange>()
        val changed = mutableListOf<SettingChange>()
        val removed = mutableListOf<SettingChange>()
        var unchanged = 0
        compareSection(
            SettingsSection.PREFERENCES,
            cleanCurrent.preferences,
            imported.snapshot.preferences,
            added,
            changed,
            removed,
        ) { unchanged++ }
        compareSection(
            SettingsSection.DATASTORE,
            cleanCurrent.datastore,
            imported.snapshot.datastore,
            added,
            changed,
            removed,
        ) { unchanged++ }
        return SettingsDiff(
            added = added.sortedWith(compareBy({ it.section.ordinal }, { it.key })),
            changed = changed.sortedWith(compareBy({ it.section.ordinal }, { it.key })),
            removed = removed.sortedWith(compareBy({ it.section.ordinal }, { it.key })),
            unchanged = unchanged,
            unknownKeys = imported.unknownKeys,
        )
    }

    private fun compareSection(
        section: SettingsSection,
        current: Map<String, SettingValue>,
        imported: Map<String, SettingValue>,
        added: MutableList<SettingChange>,
        changed: MutableList<SettingChange>,
        removed: MutableList<SettingChange>,
        onUnchanged: () -> Unit,
    ) {
        val keys = (current.keys + imported.keys).toSortedSet()
        keys.forEach { key ->
            val old = current[key]
            val new = imported[key]
            when {
                old == null && new != null -> added.add(
                    SettingChange(section, key, null, normalize(new)),
                )
                old != null && new == null -> removed.add(
                    SettingChange(section, key, normalize(old), null),
                )
                old != null && new != null && normalize(old) != normalize(new) -> changed.add(
                    SettingChange(section, key, normalize(old), normalize(new)),
                )
                else -> onUnchanged()
            }
        }
    }

    private fun normalize(value: SettingValue): SettingValue = when (value) {
        is SettingValue.StringSetValue -> value.copy(value = value.value.toSortedSet())
        else -> value
    }
}
