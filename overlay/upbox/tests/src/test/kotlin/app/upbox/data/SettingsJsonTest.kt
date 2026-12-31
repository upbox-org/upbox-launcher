package app.upbox.data

import app.upbox.data.model.SettingValue
import app.upbox.data.model.SettingsImportException
import app.upbox.data.model.SettingsJson
import app.upbox.data.model.SettingsKeys
import app.upbox.data.model.SettingsSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsJsonTest {
    private val sample = SettingsSnapshot(
        preferences = mapOf(
            "upbox_badge_style" to SettingValue.StringValue("ring"),
            "upbox_badge_fg_color" to SettingValue.IntValue(0xFF112233.toInt()),
            "upbox_work_badge_bg_color" to SettingValue.IntValue(0xFF445566.toInt()),
            "upbox_recents_icon_strip_badges" to SettingValue.StringValue("number"),
            "upbox_recents_icon_strip_badge_size" to SettingValue.StringValue("large"),
            "upbox_drawer_mixed_list" to SettingValue.BooleanValue(true),
            "upbox_drawer_pause_work_apps_button" to SettingValue.BooleanValue(true),
            "upbox_drawer_search_bar_at_bottom" to SettingValue.BooleanValue(true),
            "pref_drawerOpacity" to SettingValue.FloatValue(0.75f),
            "pref_panToMoveSensitivity" to SettingValue.FloatValue(0.5f),
            "upbox_folder_shape" to SettingValue.StringValue("circle"),
            "upbox_long_value" to SettingValue.LongValue(9_000_000_000L),
            "upbox_drawer_tags" to SettingValue.StringValue("{\"tags\":[],\"assignments\":{}}"),
            "upbox_search_nextcloud_token" to SettingValue.StringValue("must-not-export"),
        ),
        datastore = mapOf(
            "hidden_apps" to SettingValue.StringSetValue(setOf("a.b#0", "c.d#0")),
            "dark_status_bar" to SettingValue.BooleanValue(true),
            "icon_shape" to SettingValue.StringValue("circle"),
            "drawer_columns" to SettingValue.IntValue(4),
            "fg_gesture_haptics" to SettingValue.BooleanValue(false),
        ),
    )

    @Test
    fun `export is stable ordered, readable and excludes credentials`() {
        val encoded = SettingsJson.encode(sample)
        val encodedAgain = SettingsJson.encode(sample.copy(preferences = sample.preferences.entries.reversed().associate { it.toPair() }))
        assertEquals(encoded, encodedAgain)
        assertTrue(encoded.contains("\"format\": \"wobblechair-settings\""))
        assertTrue(encoded.contains("\"version\": 1"))
        assertTrue(encoded.contains("  \"preferences\": {\n    \"pref_drawerOpacity\""))
        assertFalse(encoded.contains("must-not-export"))
        assertFalse(encoded.contains("upbox_search_nextcloud_token"))
        val prefIndex = encoded.indexOf("\"pref_drawerOpacity\"")
        val prefIndex2 = encoded.indexOf("\"upbox_badge_style\"")
        assertTrue(prefIndex in 0 until prefIndex2)
        assertTrue(encoded.endsWith("}\n"))
    }

    @Test
    fun `round trip restores every value and type`() {
        val encoded = SettingsJson.encode(sample)
        val decoded = SettingsJson.decodeAndValidate(encoded)
        assertTrue(decoded.unknownKeys.isEmpty())
        assertEquals(SettingsJson.filterSensitive(sample), decoded.snapshot)
        assertEquals(
            SettingValue.FloatValue(0.75f),
            decoded.snapshot.preferences["pref_drawerOpacity"],
        )
        assertEquals(
            SettingValue.LongValue(9_000_000_000L),
            decoded.snapshot.preferences["upbox_long_value"],
        )
        assertEquals(
            SettingValue.StringSetValue(setOf("a.b#0", "c.d#0")),
            decoded.snapshot.datastore["hidden_apps"],
        )
    }

    @Test
    fun `unknown keys are ignored with a warning and diff is computed`() {
        val json = SettingsJson.encode(sample).replace(
            "\"version\": 1,",
            "\"version\": 1,\n  \"extra\": 1,",
        ).replace(
            "\"pref_drawerOpacity\": {",
            "\"mystery_setting\": { \"type\": \"string\", \"value\": \"x\" },\n    \"pref_drawerOpacity\": {",
        )
        val imported = SettingsJson.decodeAndValidate(json)
        assertTrue(imported.unknownKeys.contains("preferences.mystery_setting"))
        assertTrue(imported.unknownKeys.contains("extra"))
        assertFalse(imported.snapshot.preferences.containsKey("mystery_setting"))
        assertTrue(imported.snapshot.preferences.containsKey("pref_drawerOpacity"))

        val current = SettingsSnapshot(
            preferences = mapOf(
                "upbox_badge_style" to SettingValue.StringValue("stock"),
                "upbox_removed_setting" to SettingValue.BooleanValue(true),
            ),
            datastore = mapOf("hidden_apps" to SettingValue.StringSetValue(emptySet())),
        )
        val diff = SettingsJson.diff(current, imported)
        assertTrue(diff.changed.any { it.key == "upbox_badge_style" })
        assertTrue(diff.added.any { it.key == "pref_drawerOpacity" })
        assertTrue(diff.removed.any { it.key == "upbox_removed_setting" })
        assertTrue(diff.changed.any { it.section.name == "DATASTORE" && it.key == "hidden_apps" })
        assertTrue(diff.unknownKeys.isNotEmpty())
    }

    @Test
    fun `validation rejects bad format, types and ranges`() {
        assertFailsWith<SettingsImportException> {
            SettingsJson.decodeAndValidate("{nope")
        }
        assertFailsWith<SettingsImportException> {
            SettingsJson.decodeAndValidate(
                """{"format":"other","version":1,"preferences":{},"datastore":{}}""",
            )
        }
        assertFailsWith<SettingsImportException> {
            SettingsJson.decodeAndValidate(
                """{"format":"wobblechair-settings","version":2,"preferences":{},"datastore":{}}""",
            )
        }
        assertFailsWith<SettingsImportException> {
            SettingsJson.decodeAndValidate(
                """{"format":"wobblechair-settings","version":1,"preferences":{"upbox_x":{"type":"boolean","value":"yes"}},"datastore":{}}""",
            )
        }
        assertFailsWith<SettingsImportException> {
            SettingsJson.decodeAndValidate(
                """{"format":"wobblechair-settings","version":1,"preferences":{"upbox_x":{"type":"int","value":999999999999}},"datastore":{}}""",
            )
        }
        assertFailsWith<SettingsImportException> {
            SettingsJson.decodeAndValidate(
                """{"format":"wobblechair-settings","version":1,"preferences":{"upbox_x":{"type":"string_set","value":["a",1]}},"datastore":{}}""",
            )
        }
        assertFailsWith<SettingsImportException> {
            SettingsJson.decodeAndValidate(
                """{"format":"wobblechair-settings","version":1,"preferences":{"upbox_x":{"type":"mystery","value":1}},"datastore":{}}""",
            )
        }
        assertFailsWith<SettingsImportException> {
            SettingsJson.decodeAndValidate(
                """{"format":"wobblechair-settings","version":1,"preferences":[],"datastore":{}}""",
            )
        }
    }

    @Test
    fun `known key catalog accepts lawnchair and upbox settings but rejects unknown ones`() {
        assertTrue(SettingsKeys.isKnownPreferenceKey("upbox_badge_style"))
        assertTrue(SettingsKeys.isKnownPreferenceKey("upbox_work_badge_bg_color"))
        assertTrue(SettingsKeys.isKnownPreferenceKey("upbox_badge_bg_color"))
        assertTrue(SettingsKeys.isKnownPreferenceKey("upbox_recents_icon_strip_badges"))
        assertTrue(SettingsKeys.isKnownPreferenceKey("upbox_recents_icon_strip_badge_size"))
        assertTrue(SettingsKeys.isKnownPreferenceKey("upbox_drawer_pause_work_apps_button"))
        assertTrue(SettingsKeys.isKnownPreferenceKey("pref_iconPackPackage"))
        assertTrue(SettingsKeys.isKnownPreferenceKey("launcher.apps_view_shown"))
        assertFalse(SettingsKeys.isKnownPreferenceKey("mystery_setting"))
        assertTrue(SettingsKeys.isKnownDatastoreKey("hidden_apps"))
        assertTrue(SettingsKeys.isKnownDatastoreKey("com.example/.Main#0:SWIPE_UP"))
        assertFalse(SettingsKeys.isKnownDatastoreKey("mystery_setting"))
        assertTrue(SettingsKeys.isCredentialKey("upbox_search_nextcloud_password"))
        assertTrue(SettingsKeys.isCredentialKey("some_token_key"))
        assertFalse(SettingsKeys.isCredentialKey("upbox_privacy_keyword"))
    }
    @Test
    fun `old shared work badge colour key still imports and round trips`() {
        val old = SettingsSnapshot(
            preferences = mapOf(
                "upbox_badge_bg_color" to SettingValue.IntValue(0xFF112233.toInt()),
                "upbox_recents_icon_strip_badges" to SettingValue.StringValue("dot"),
                "upbox_recents_icon_strip_badge_size" to SettingValue.StringValue("medium"),
            ),
        )
        val decoded = SettingsJson.decodeAndValidate(SettingsJson.encode(old))
        assertTrue(decoded.unknownKeys.isEmpty())
        assertEquals(old, decoded.snapshot)
        assertEquals(0xFF112233.toInt(), (old.preferences["upbox_badge_bg_color"] as SettingValue.IntValue).value)
        assertEquals("dot", (old.preferences["upbox_recents_icon_strip_badges"] as SettingValue.StringValue).value)
        assertEquals("medium", (old.preferences["upbox_recents_icon_strip_badge_size"] as SettingValue.StringValue).value)
    }

}
