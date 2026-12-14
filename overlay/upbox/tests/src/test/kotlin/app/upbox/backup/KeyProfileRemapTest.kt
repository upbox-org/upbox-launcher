package app.upbox.backup

import app.upbox.backup.model.KeyProfileRemap
import app.upbox.backup.model.ProfileMapping
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.json.JSONObject

class KeyProfileRemapTest {
    private val mapping = ProfileMapping(
        oldMainProfileId = 0,
        newMainProfileId = 0,
        oldToNew = mapOf(0L to 0L, 11L to 20L),
        droppedProfiles = emptySet(),
    )

    @Test
    fun remapsComponentKeySuffix() {
        assertEquals(
            "com.example.one/.MainActivity#20",
            KeyProfileRemap.remapComponentKey("com.example.one/.MainActivity#11", mapping),
        )
        assertEquals(
            "com.example.one/.MainActivity#0",
            KeyProfileRemap.remapComponentKey("com.example.one/.MainActivity#0", mapping),
        )
    }

    @Test
    fun remapsAppNameMapKeysAndKeepsLabels() {
        val input = """
            {
              "com.example.one/.MainActivity#0": "Label One",
              "com.example.two/.MainActivity#11": "Label Two"
            }
        """.trimIndent()
        val result = KeyProfileRemap.remapAppNameMapJson(input, mapping)

        assertEquals(0, result.dropped)
        val json = JSONObject(result.json)
        assertEquals("Label One", json.getString("com.example.one/.MainActivity#0"))
        assertEquals("Label Two", json.getString("com.example.two/.MainActivity#20"))
        assertEquals(2, json.length())
    }

    @Test
    fun droppedProfileRemovesOverrideAndLabel() {
        val dropped = ProfileMapping(
            oldMainProfileId = 0,
            newMainProfileId = 0,
            oldToNew = mapOf(0L to 0L),
            droppedProfiles = setOf(11L),
        )

        assertNull(
            KeyProfileRemap.remapComponentKey("com.example.one/.MainActivity#11", dropped),
        )
        val result = KeyProfileRemap.remapAppNameMapJson(
            """
                {
                  "com.example.one/.MainActivity#0": "Label One",
                  "com.example.two/.MainActivity#11": "Label Two"
                }
            """.trimIndent(),
            dropped,
        )
        assertEquals(1, result.dropped)
        val json = JSONObject(result.json)
        assertEquals(1, json.length())
        assertEquals("Label One", json.getString("com.example.one/.MainActivity#0"))
    }

    @Test
    fun unknownSuffixIsLeftAlone() {
        assertEquals(
            "com.example.one/.MainActivity#99",
            KeyProfileRemap.remapComponentKey("com.example.one/.MainActivity#99", mapping),
        )
        assertEquals(
            "not-a-component-key",
            KeyProfileRemap.remapComponentKey("not-a-component-key", mapping),
        )
    }
}
