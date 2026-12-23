package app.upbox.drawer

import app.upbox.drawer.model.DrawerSearchBarBackground
import app.upbox.drawer.model.DrawerSearchBarBackgroundPolicy
import app.upbox.drawer.model.DrawerSearchBarPrefs
import app.upbox.drawer.model.DrawerSearchBarStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DrawerSearchBarBackgroundPolicyTest {

    @Test
    fun `top search bar keeps the stock focused and query rule`() {
        for (background in DrawerSearchBarBackground.entries) {
            assertEquals(
                100,
                DrawerSearchBarBackgroundPolicy.alpha(
                    atBottom = false,
                    focused = false,
                    queryEmpty = true,
                    background = background,
                ),
            )
            assertEquals(
                0,
                DrawerSearchBarBackgroundPolicy.alpha(
                    atBottom = false,
                    focused = true,
                    queryEmpty = true,
                    background = background,
                ),
            )
            assertEquals(
                0,
                DrawerSearchBarBackgroundPolicy.alpha(
                    atBottom = false,
                    focused = false,
                    queryEmpty = false,
                    background = background,
                ),
            )
        }
    }

    @Test
    fun `bottom transparent returns zero alpha in every state`() {
        for (focused in listOf(false, true)) {
            for (queryEmpty in listOf(false, true)) {
                assertEquals(
                    0,
                    DrawerSearchBarBackgroundPolicy.alpha(
                        atBottom = true,
                        focused = focused,
                        queryEmpty = queryEmpty,
                        background = DrawerSearchBarBackground.TRANSPARENT,
                    ),
                )
            }
        }
    }

    @Test
    fun `bottom pill stays opaque while idle focused and typing`() {
        for (focused in listOf(false, true)) {
            for (queryEmpty in listOf(false, true)) {
                assertEquals(
                    100,
                    DrawerSearchBarBackgroundPolicy.alpha(
                        atBottom = true,
                        focused = focused,
                        queryEmpty = queryEmpty,
                        background = DrawerSearchBarBackground.PILL,
                    ),
                )
            }
        }
    }

    @Test
    fun `storage keys round trip and unset or unknown values fall back to pill`() {
        assertEquals(
            DrawerSearchBarBackground.TRANSPARENT,
            DrawerSearchBarBackground.fromStorageKey("transparent"),
        )
        assertEquals(
            DrawerSearchBarBackground.PILL,
            DrawerSearchBarBackground.fromStorageKey("pill"),
        )
        assertEquals(
            DrawerSearchBarBackground.PILL,
            DrawerSearchBarBackground.fromStorageKey(null),
        )
        assertEquals(
            DrawerSearchBarBackground.PILL,
            DrawerSearchBarBackground.fromStorageKey("other"),
        )
    }

    @Test
    fun `store defaults to pill and keeps explicit choices without touching legacy`() {
        val strings = mutableMapOf<String, String>()
        var legacyChecks = 0
        val prefs = object : DrawerSearchBarPrefs {
            override fun contains(key: String): Boolean = false
            override fun getBoolean(key: String, defaultValue: Boolean): Boolean = defaultValue
            override fun putBoolean(key: String, value: Boolean) = Unit
            override fun getString(key: String, defaultValue: String?): String? =
                strings[key] ?: defaultValue

            override fun putString(key: String, value: String) {
                strings[key] = value
            }

            override fun legacyFileExists(): Boolean {
                legacyChecks++
                return false
            }

            override fun legacyContains(key: String): Boolean = false
            override fun legacyGetBoolean(key: String, defaultValue: Boolean): Boolean = defaultValue
            override fun deleteLegacyFile() = Unit
        }
        val store = DrawerSearchBarStore(prefs)
        assertEquals(DrawerSearchBarBackground.PILL, store.readBackgroundCurrent())
        assertEquals(0, legacyChecks)
        store.writeBackgroundCurrent(DrawerSearchBarBackground.TRANSPARENT)
        assertEquals(
            DrawerSearchBarBackground.TRANSPARENT,
            store.readBackgroundCurrent(),
        )
        assertEquals("transparent", strings[DrawerSearchBarStore.BACKGROUND_KEY])
        store.writeBackgroundCurrent(DrawerSearchBarBackground.PILL)
        assertEquals(DrawerSearchBarBackground.PILL, store.readBackgroundCurrent())
        assertEquals("pill", strings[DrawerSearchBarStore.BACKGROUND_KEY])
        assertEquals(0, legacyChecks)
        assertEquals(DrawerSearchBarBackground.PILL, store.readBackground())
        assertTrue(legacyChecks > 0)
        assertFalse(strings.isEmpty())
    }
}
