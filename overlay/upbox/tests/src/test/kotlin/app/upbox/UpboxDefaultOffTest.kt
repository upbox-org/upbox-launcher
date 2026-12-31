package app.upbox

import app.upbox.badge.model.BadgeConfig
import app.upbox.badge.model.BadgeKeyValue
import app.upbox.badge.model.BadgeStore
import app.upbox.badge.model.BadgeStyle
import app.upbox.data.model.AutoBackupPolicy
import app.upbox.drawer.model.DrawerOrgConfig
import app.upbox.drawer.model.DrawerOrgKeyValue
import app.upbox.drawer.model.DrawerOrgStore
import app.upbox.drawer.model.DrawerSearchBarPrefs
import app.upbox.drawer.model.DrawerSearchBarStore
import app.upbox.fallback.model.FallbackConfig
import app.upbox.fallback.model.FallbackKeyValue
import app.upbox.fallback.model.FallbackMode
import app.upbox.fallback.model.FallbackStore
import app.upbox.nogoogle.model.NoGoogleDefaults
import app.upbox.recents.model.RecentsBackgroundConfig
import app.upbox.recents.model.RecentsBackgroundPolicy
import app.upbox.recents.model.RecentsErgonomicsConfig
import app.upbox.recents.model.RecentsGridLayoutPolicy
import app.upbox.recents.model.RecentsInfoBarStyle
import app.upbox.recents.model.RecentsOneHandedMode
import app.upbox.recents.model.RecentsOneHandedPolicy
import app.upbox.recents.model.RecentsSwipeDownAction
import app.upbox.recents.model.RecentsViewConfig
import app.upbox.recents.model.RecentsViewMode
import app.upbox.search.model.SearchSettings
import app.upbox.search.model.SearchSettingsKeyValue
import app.upbox.search.model.SearchSettingsStore
import app.upbox.style.model.BadgeBackgroundSource
import app.upbox.style.model.BadgeMode
import app.upbox.style.model.BadgeShape
import app.upbox.style.model.BadgeStyleConfig
import app.upbox.style.model.FolderIconShapeKeys
import app.upbox.style.model.FolderOpenShape
import app.upbox.style.model.FolderPreviewStyle
import app.upbox.style.model.FolderStyleConfig
import app.upbox.style.model.LabelStyleConfig
import app.upbox.style.model.StyleConfig
import app.upbox.style.model.StyleKeyValue
import app.upbox.style.model.StyleStore
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Enforces the default-off rule for Wobblechair features.
 *
 * Reads every upbox_* preference key and its default from the overlay Prefs
 * stores and asserts each is off or keeps the stock value. Intentional
 * exceptions live in [allowlist] with a one-line reason.
 */
class UpboxDefaultOffTest {
    private val allowlist = mapOf(
        "upbox_badge_bg_enabled" to
            "Stock work badge draws its background; custom badge art is opt-in.",
        "upbox_badge_tint_custom" to
            "Tint only affects the opt-in custom badge image; the stock badge ignores it.",
        "upbox_privacy_keyword" to
            "Default secret keyword is inert while the privacy screen switch is off.",
        "default_search_provider" to
            "Google-free build intentionally defaults web and dock search to Brave.",
        "upbox_drawer_search_bar_background" to
            "Matches v0.2.0: unset bottom search bar background defaults to Pill.",
    )

    @Test
    fun `compiled stores resolve empty preferences to off or stock`() {
        val badge = BadgeStore(object : BadgeKeyValue {
            private val values = mutableMapOf<String, Any>()
            override fun contains(key: String): Boolean = values.containsKey(key)
            override fun getString(key: String): String? = values[key] as? String
            override fun getInt(key: String, defaultValue: Int): Int =
                values[key] as? Int ?: defaultValue
            override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
                values[key] as? Boolean ?: defaultValue
            override fun putString(key: String, value: String) {
                values[key] = value
            }
            override fun putInt(key: String, value: Int) {
                values[key] = value
            }
            override fun putBoolean(key: String, value: Boolean) {
                values[key] = value
            }
            override fun remove(key: String) {
                values.remove(key)
            }
        }).read()
        assertEquals(BadgeConfig.DEFAULT, badge)
        assertEquals(BadgeStyle.STOCK, badge.style)
        assertTrue(badge.drawBackground)
        assertTrue(badge.tintCustomImage)
        assertNull(badge.customImageName)
        assertNull(badge.iconName)

        val styles = StyleStore(object : StyleKeyValue {
            private val values = mutableMapOf<String, Any>()
            override fun contains(key: String): Boolean = values.containsKey(key)
            override fun getString(key: String): String? = values[key] as? String
            override fun getInt(key: String, defaultValue: Int): Int =
                values[key] as? Int ?: defaultValue
            override fun getFloat(key: String, defaultValue: Float): Float =
                values[key] as? Float ?: defaultValue
            override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
                values[key] as? Boolean ?: defaultValue
            override fun putString(key: String, value: String) {
                values[key] = value
            }
            override fun putInt(key: String, value: Int) {
                values[key] = value
            }
            override fun putFloat(key: String, value: Float) {
                values[key] = value
            }
            override fun putBoolean(key: String, value: Boolean) {
                values[key] = value
            }
            override fun remove(key: String) {
                values.remove(key)
            }
        }).read()
        assertEquals(StyleConfig.DEFAULT, styles)
        assertEquals(FolderStyleConfig.DEFAULT, styles.folder)
        assertEquals(LabelStyleConfig.DEFAULT, styles.labels)
        assertEquals(BadgeStyleConfig.DEFAULT, styles.badge)
        assertEquals(FolderIconShapeKeys.DEFAULT, styles.folder.iconShape)
        assertEquals(FolderPreviewStyle.GRID, styles.folder.previewStyle)
        assertEquals(FolderOpenShape.DEFAULT, styles.folder.openShape)
        assertEquals(BadgeMode.DEFAULT, styles.badge.mode)
        assertEquals(BadgeShape.DEFAULT, styles.badge.shape)
        assertEquals(BadgeBackgroundSource.STOCK, styles.badge.backgroundSource)
        assertFalse(styles.folder.iconBorderEnabled)
        assertFalse(styles.folder.openBorderEnabled)
        assertFalse(styles.badge.borderEnabled)
        assertFalse(styles.labels.hideDockLabels)

        val drawer = DrawerOrgStore(object : DrawerOrgKeyValue {
            private val values = mutableMapOf<String, Any>()
            override fun contains(key: String): Boolean = values.containsKey(key)
            override fun getString(key: String): String? = values[key] as? String
            override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
                values[key] as? Boolean ?: defaultValue
            override fun putString(key: String, value: String) {
                values[key] = value
            }
            override fun putBoolean(key: String, value: Boolean) {
                values[key] = value
            }
            override fun remove(key: String) {
                values.remove(key)
            }
        }).read()
        assertEquals(DrawerOrgConfig(), drawer)
        assertTrue(drawer.tabs.customTabs.isEmpty())
        assertFalse(drawer.tabs.mixedList)
        assertTrue(drawer.tags.tags.isEmpty())

        val searchBar = DrawerSearchBarStore(object : DrawerSearchBarPrefs {
            private val values = mutableMapOf<String, Boolean>()
            override fun contains(key: String): Boolean = values.containsKey(key)
            override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
                values[key] ?: defaultValue
            override fun putBoolean(key: String, value: Boolean) {
                values[key] = value
            }
            override fun getString(key: String, defaultValue: String?): String? =
                defaultValue
            override fun putString(key: String, value: String) = Unit
            override fun legacyFileExists(): Boolean = false
            override fun legacyContains(key: String): Boolean = false
            override fun legacyGetBoolean(key: String, defaultValue: Boolean): Boolean =
                defaultValue
            override fun deleteLegacyFile() = Unit
        }).read()
        assertFalse(searchBar)
        assertEquals(
            app.upbox.drawer.model.DrawerSearchBarBackground.PILL,
            app.upbox.drawer.model.DrawerSearchBarBackground.fromStorageKey(null),
        )
        assertEquals(
            app.upbox.drawer.model.DrawerSearchBarBackground.PILL,
            DrawerSearchBarStore(object : DrawerSearchBarPrefs {
                override fun contains(key: String): Boolean = false
                override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
                    defaultValue
                override fun putBoolean(key: String, value: Boolean) = Unit
                override fun getString(key: String, defaultValue: String?): String? =
                    defaultValue
                override fun putString(key: String, value: String) = Unit
                override fun legacyFileExists(): Boolean = false
                override fun legacyContains(key: String): Boolean = false
                override fun legacyGetBoolean(key: String, defaultValue: Boolean): Boolean =
                    defaultValue
                override fun deleteLegacyFile() = Unit
            }).readBackground(),
        )

        val fallback = FallbackStore(object : FallbackKeyValue {
            private val values = mutableMapOf<String, String>()
            override fun getString(key: String): String? = values[key]
            override fun putString(key: String, value: String) {
                values[key] = value
            }
            override fun remove(key: String) {
                values.remove(key)
            }
        }).read()
        assertEquals(FallbackConfig(), fallback)
        assertEquals(FallbackMode.OFF, fallback.mode)
        assertFalse(fallback.enabled)
        assertNull(fallback.tintColor)

        val search = SearchSettingsStore(object : SearchSettingsKeyValue {
            private val values = mutableMapOf<String, Boolean>()
            override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
                values[key] ?: defaultValue
            override fun putBoolean(key: String, value: Boolean) {
                values[key] = value
            }
        }).read()
        assertEquals(SearchSettings(), search)
        assertFalse(search.appTagsEnabled)
        assertFalse(search.nextcloudEnabled)
        assertFalse(search.conversionsEnabled)
        assertFalse(search.calendarEnabled)

        assertEquals(RecentsViewConfig(), RecentsViewConfig(
            viewMode = RecentsViewMode.STANDARD,
            miniGridColumns = RecentsGridLayoutPolicy.DEFAULT_COLUMNS,
            miniGridRows = RecentsGridLayoutPolicy.DEFAULT_ROWS,
            miniGridCardScalePct = RecentsGridLayoutPolicy.DEFAULT_CARD_SCALE_PCT,
            showSearchAndSort = false,
            defaultSortOrder = app.upbox.recents.model.RecentsSortOrder.RECENT,
        ))
        assertEquals(RecentsBackgroundConfig(), RecentsBackgroundConfig(
            customBlurEnabled = false,
            blurStrength = RecentsBackgroundPolicy.DEFAULT_BLUR_STRENGTH,
            customBackgroundImageEnabled = false,
            imageVersion = 0L,
            imageFileName = null,
        ))
        assertEquals(RecentsErgonomicsConfig(), RecentsErgonomicsConfig(
            oneHandedMode = RecentsOneHandedMode.OFF,
            oneHandedOffsetDp = RecentsOneHandedPolicy.DEFAULT_OFFSET_DP,
            swipeDownAction = RecentsSwipeDownAction.OFF,
        ))
        assertEquals(RecentsInfoBarStyle.MINIMAL, RecentsInfoBarStyle.fromStorageKey(null))
    }

    @Test
    fun `every upbox preference default is off or stock and allowlisted exceptions are justified`() {
        val files = workRoot().resolve("upbox/src")
            .walkTopDown()
            .filter { it.isFile && it.extension in setOf("kt", "java") }
            .sortedBy { it.path }
            .toList()
        val keyConstants = collectKeyConstants(files)
        val discoveredKeys = keyConstants.values.flatten().toSet()

        val expectedKeys = expectedBooleanDefaults.keys +
            expectedNumericDefaults.keys +
            expectedStringDefaults.keys +
            stockAbsentKeys
        assertEquals(
            expectedKeys,
            discoveredKeys,
            "upbox_* preference keys changed; review defaults and update this test",
        )

        val booleanDefaults = HashMap<String, String>()
        for (file in files) {
            val text = stripCommentsAndBlank(file.readText())
            for (call in findCalls(text, setOf("getBoolean"))) {
                if (call.args.size < 2) continue
                val key = resolveKey(call.args[0], file, keyConstants) ?: continue
                if (!key.startsWith("upbox_")) continue
                booleanDefaults[key] = normalize(call.args[1])
            }
        }
        assertEquals(
            expectedBooleanDefaults.keys,
            booleanDefaults.keys,
            "boolean upbox_* preference keys changed; update expectedBooleanDefaults",
        )
        for ((key, expected) in expectedBooleanDefaults) {
            val actual = booleanDefaults[key]
            assertEquals(expected, actual == "true", "default for $key")
            if (actual == "true") {
                assertTrue(
                    allowlist.containsKey(key),
                    "$key defaults on without an allowlist reason",
                )
            } else if (key !in allowlist) {
                assertEquals("false", actual, "$key must default off")
            }
        }
        val discoveredTrue = booleanDefaults.filterValues { it == "true" }.keys
        assertEquals(
            setOf("upbox_badge_bg_enabled", "upbox_badge_tint_custom"),
            discoveredTrue,
            "only stock badge behavior may default a boolean on",
        )

        val numericDefaults = HashMap<String, String>()
        for (file in files) {
            val text = stripCommentsAndBlank(file.readText())
            for (call in findCalls(text, setOf("getInt", "getFloat", "getLong"))) {
                if (call.args.size < 2) continue
                val key = resolveKey(call.args[0], file, keyConstants) ?: continue
                if (!key.startsWith("upbox_")) continue
                numericDefaults[key] = normalize(call.args[1])
            }
        }
        assertEquals(
            expectedNumericDefaults.keys,
            numericDefaults.keys,
            "numeric upbox_* preference keys changed; update expectedNumericDefaults",
        )
        for ((key, expected) in expectedNumericDefaults) {
            val accepted = numericDefaultAlternatives[key] ?: setOf(expected)
            assertTrue(
                numericDefaults[key] in accepted,
                "stock default for $key was ${numericDefaults[key]}, expected $accepted",
            )
        }

        val stringDefaults = HashMap<String, String>()
        for (file in files) {
            val text = stripCommentsAndBlank(file.readText())
            for (call in findCalls(text, setOf("getString", "getStringSet"))) {
                val key = resolveKey(call.args.firstOrNull().orEmpty(), file, keyConstants) ?: continue
                if (!key.startsWith("upbox_")) continue
                stringDefaults[key] = if (call.args.size < 2) {
                    "null"
                } else {
                    normalize(call.args[1])
                }
            }
        }
        val discoveredStringKeys = stringDefaults.keys + stockAbsentKeys
        assertEquals(
            expectedStringDefaults.keys + stockAbsentKeys,
            discoveredStringKeys,
            "string/optional upbox_* preference keys changed; update expectedStringDefaults",
        )
        for ((key, expected) in expectedStringDefaults) {
            assertEquals(expected, stringDefaults[key], "off/stock default for $key")
        }

        for (key in allowlist.keys) {
            if (key == "default_search_provider") continue
            assertTrue(
                key in discoveredKeys,
                "allowlist entry $key is not an upbox_* preference key",
            )
        }
        assertEquals(
            "brave",
            NoGoogleDefaults.resolveDefault(null, ""),
            "Brave remains the documented default-search exception",
        )
        assertEquals(
            "brave",
            NoGoogleDefaults.resolveDefault("google", "brave"),
        )
    }

    private val stockAbsentKeys = setOf(
        "upbox_folder_icon_bg_color",
        "upbox_folder_open_bg_color",
        "upbox_folder_open_text_color",
        "upbox_badge_number_color",
    )

    private val expectedBooleanDefaults = mapOf(
        "upbox_swipe_hint_enabled" to false,
        "upbox_badge_bg_enabled" to true,
        "upbox_badge_tint_custom" to true,
        "upbox_auto_backup_enabled" to false,
        "upbox_drawer_mixed_list" to false,
        "upbox_drawer_pause_work_apps_button" to false,
        "upbox_drawer_search_bar_at_bottom" to false,
        "upbox_privacy_enabled" to false,
        "upbox_folder_icon_border_enabled" to false,
        "upbox_folder_open_border_enabled" to false,
        "upbox_folder_style_migrated" to false,
        "upbox_hide_dock_labels" to false,
        "upbox_badge_border_enabled" to false,
        "upbox_badge_content_migrated" to false,
        "upbox_recents_custom_blur_enabled" to false,
        "upbox_recents_custom_image_enabled" to false,
        "upbox_recents_show_info_bar" to false,
        "upbox_recents_show_cpu_load" to false,
        "upbox_recents_show_gpu_load" to false,
        "upbox_recents_show_icon_strip" to false,
        "upbox_recents_tip_clear_all" to false,
        "upbox_recents_tip_lock" to false,
        "upbox_recents_tip_screenshot" to false,
        "upbox_recents_tip_share" to false,
        "upbox_work_badge_bg_migrated" to false,
        "upbox_recents_blur_previews_enabled" to false,
        "upbox_recents_show_search_and_sort" to false,
        "upbox_search_app_tags" to false,
        "upbox_search_nextcloud" to false,
        "upbox_search_conversions" to false,
        "upbox_search_calendar" to false,
    )

    private val expectedNumericDefaults = mapOf(
        "upbox_badge_fg_color" to "BadgeConfig.DEFAULT_FOREGROUND_COLOR",
        "upbox_badge_bg_color" to "BadgeConfig.DEFAULT_BACKGROUND_COLOR",
        "upbox_work_badge_bg_color" to "BadgeConfig.DEFAULT_BACKGROUND_COLOR",
        "upbox_auto_backup_keep" to "AutoBackupPolicy.DEFAULT_KEEP",
        "upbox_auto_backup_delay_minutes" to "AutoBackupPolicy.DEFAULT_DELAY_MINUTES",
        "upbox_folder_icon_border_color" to "FolderStyleConfig.DEFAULT_BORDER_COLOR",
        "upbox_folder_icon_border_width" to "FolderStyleConfig.DEFAULT_BORDER_WIDTH_DP",
        "upbox_folder_open_border_color" to "FolderStyleConfig.DEFAULT_BORDER_COLOR",
        "upbox_folder_open_border_width" to "FolderStyleConfig.DEFAULT_BORDER_WIDTH_DP",
        "upbox_badge_border_color" to "BadgeStyleConfig.DEFAULT_BORDER_COLOR",
        "upbox_badge_border_width" to "BadgeStyleConfig.DEFAULT_BORDER_WIDTH_DP",
        "upbox_recents_blur_strength" to "RecentsBackgroundPolicy.DEFAULT_BLUR_STRENGTH",
        "upbox_recents_bg_version" to "0L",
        "upbox_recents_one_handed_offset_dp" to "RecentsOneHandedPolicy.DEFAULT_OFFSET_DP",
        "upbox_recents_mini_grid_columns" to "RecentsGridLayoutPolicy.DEFAULT_COLUMNS",
        "upbox_recents_mini_grid_rows" to "RecentsGridLayoutPolicy.DEFAULT_ROWS",
        "upbox_recents_mini_grid_card_scale_pct" to
            "RecentsGridLayoutPolicy.DEFAULT_CARD_SCALE_PCT",
    )

    private val numericDefaultAlternatives = mapOf(
        // Legacy BadgeStore and consolidated StyleStore share this key with their stock colours.
        "upbox_badge_bg_color" to setOf(
            "BadgeConfig.DEFAULT_BACKGROUND_COLOR",
            "BadgeStyleConfig.DEFAULT_BACKGROUND_COLOR",
        ),
    )

    private val expectedStringDefaults = mapOf(
        "upbox_badge_style" to "null",
        "upbox_badge_custom_path" to "null",
        "upbox_badge_icon" to "null",
        "upbox_badge_icon_recent" to "null",
        "upbox_auto_backup_folder" to "null",
        "upbox_drawer_tags" to "null",
        "upbox_drawer_tabs" to "null",
        "upbox_drawer_search_bar_background" to "null",
        "upbox_fallback_mode" to "null",
        "upbox_fallback_color" to "null",
        "upbox_privacy_keyword" to "PrivacyPolicy.DEFAULT_KEYWORD",
        "upbox_privacy_gesture" to "\"\"",
        "upbox_recents_bg_filename" to "null",
        "upbox_recents_one_handed_mode" to "null",
        "upbox_recents_swipe_down_action" to "null",
        "upbox_recents_info_bar_style" to "null",
        "upbox_recents_blurred_packages" to "emptySet()",
        "upbox_recents_view_mode" to "null",
        "upbox_recents_default_sort_order" to "null",
        "upbox_recents_icon_strip_badges" to "null",
        "upbox_recents_icon_strip_badge_size" to "null",
        "upbox_folder_shape" to "null",
        "upbox_folder_icon_shape" to "null",
        "upbox_folder_preview_style" to "null",
        "upbox_folder_preview_style_overrides" to "null",
        "upbox_folder_open_shape" to "null",
        "upbox_hidden_folder_labels" to "null",
        "upbox_badge_content" to "null",
        "upbox_badge_mode" to "null",
        "upbox_badge_shape" to "null",
        "upbox_badge_bg_source" to "null",
    )

    private data class SourceCall(val name: String, val args: List<String>)

    private fun findCalls(text: String, names: Set<String>): List<SourceCall> {
        val pattern = Regex("""\b(${names.joinToString("|")})\s*\(""")
        val calls = ArrayList<SourceCall>()
        for (match in pattern.findAll(text)) {
            val open = text.indexOf('(', match.range.last)
            val close = findMatching(text, open, '(', ')') ?: continue
            val argText = text.substring(open + 1, close)
            calls += SourceCall(match.groupValues[1], splitTopLevelArgs(argText).map(::normalize))
        }
        return calls
    }

    private fun splitTopLevelArgs(text: String): List<String> {
        val args = ArrayList<String>()
        var depth = 0
        var start = 0
        for (index in text.indices) {
            when (text[index]) {
                '(', '[', '{' -> depth++
                ')', ']', '}' -> depth--
                ',' -> if (depth == 0) {
                    args += text.substring(start, index)
                    start = index + 1
                }
            }
        }
        args += text.substring(start)
        return args.filter { it.isNotBlank() }
    }

    private fun findMatching(text: String, openIndex: Int, open: Char, close: Char): Int? {
        if (openIndex !in text.indices || text[openIndex] != open) return null
        var depth = 0
        for (index in openIndex until text.length) {
            when (text[index]) {
                open -> depth++
                close -> {
                    depth--
                    if (depth == 0) return index
                }
            }
        }
        return null
    }

    private fun normalize(expression: String): String =
        expression.trim().replace(Regex("""\s+"""), " ")

    private fun collectKeyConstants(files: List<File>): Map<File, List<String>> {
        val pattern = Regex(
            """\b(?:const\s+val|static\s+final\s+String)\s+([A-Z][A-Z0-9_]*)\s*(?::\s*String\s*)?=\s*"(upbox_[a-z0-9_]+)"""",
        )
        val result = LinkedHashMap<File, List<String>>()
        for (file in files) {
            val keys = pattern.findAll(stripCommentsAndBlank(file.readText()))
                .filterNot { it.groupValues[1] in nonPreferenceKeyConstants }
                .filter { it.groupValues[1].contains("KEY") }
                .map { it.groupValues[2] }
                .toList()
            if (keys.isNotEmpty()) result[file] = keys
        }
        return result
    }

    private val nonPreferenceKeyConstants = setOf("KEY_ALIAS")

    private fun resolveKey(
        expression: String,
        file: File,
        keyConstants: Map<File, List<String>>,
    ): String? {
        val expr = normalize(expression)
        val literal = Regex("""^"(upbox_[a-z0-9_]+)"$""").find(expr)?.groupValues?.get(1)
        if (literal != null) return literal
        if (expr.contains('(')) return null
        val qualified = expr.split('.')
        val constantName = qualified.last()
        val objectName = qualified.getOrNull(qualified.size - 2)
        val pattern = Regex(
            """\b(?:const\s+val|static\s+final\s+String)\s+${Regex.escape(constantName)}\s*(?::\s*String\s*)?=\s*"(upbox_[a-z0-9_]+)"""",
        )
        if (objectName != null) {
            for (candidate in keyConstants.keys) {
                val text = stripCommentsAndBlank(candidate.readText())
                if (!containsObject(text, objectName)) continue
                val value = pattern.find(text)?.groupValues?.get(1)
                if (value != null) return value
            }
        }
        val localText = stripCommentsAndBlank(file.readText())
        return pattern.find(localText)?.groupValues?.get(1)
    }

    private fun containsObject(text: String, objectName: String): Boolean =
        Regex("""\b(?:object|class)\s+${Regex.escape(objectName)}\b""").containsMatchIn(text)

    /** Removes comments but keeps strings so key constants and defaults remain readable. */
    private fun stripCommentsAndBlank(source: String): String {
        val out = StringBuilder(source.length)
        var index = 0
        var inBlockComment = false
        var inLineComment = false
        var quote: Char? = null
        var triple = false
        while (index < source.length) {
            val c = source[index]
            val next = source.getOrNull(index + 1)
            if (inBlockComment) {
                if (c == '*' && next == '/') {
                    out.append("  ")
                    index += 2
                    inBlockComment = false
                } else {
                    out.append(if (c == '\n') '\n' else ' ')
                    index++
                }
                continue
            }
            if (inLineComment) {
                if (c == '\n') {
                    out.append('\n')
                    inLineComment = false
                } else {
                    out.append(' ')
                }
                index++
                continue
            }
            val activeQuote = quote
            if (activeQuote != null) {
                out.append(c)
                if (triple && c == activeQuote && next == activeQuote &&
                    source.getOrNull(index + 2) == activeQuote
                ) {
                    out.append(next)
                    out.append(activeQuote)
                    index += 3
                    quote = null
                    triple = false
                    continue
                }
                if (!triple && c == '\\' && next != null) {
                    out.append(next)
                    index += 2
                    continue
                }
                if (!triple && c == activeQuote) {
                    quote = null
                }
                index++
                continue
            }
            when {
                c == '/' && next == '*' -> {
                    out.append("  ")
                    index += 2
                    inBlockComment = true
                }
                c == '/' && next == '/' -> {
                    out.append("  ")
                    index += 2
                    inLineComment = true
                }
                c == '"' && next == '"' && source.getOrNull(index + 2) == '"' -> {
                    out.append("\"\"\"")
                    index += 3
                    quote = '"'
                    triple = true
                }
                c == '"' || c == '\'' -> {
                    out.append(c)
                    index++
                    quote = c
                    triple = false
                }
                else -> {
                    out.append(c)
                    index++
                }
            }
        }
        return out.toString()
    }

    private fun workRoot(): File {
        var current = File(System.getProperty("user.dir")).absoluteFile
        while (current.parentFile != null) {
            if (current.resolve("upbox/src").isDirectory &&
                current.resolve("quickstep/src/com/android/quickstep").isDirectory
            ) {
                return current
            }
            current = current.parentFile
        }
        fail("could not locate the applied work/ checkout from ${System.getProperty("user.dir")}")
    }
}
