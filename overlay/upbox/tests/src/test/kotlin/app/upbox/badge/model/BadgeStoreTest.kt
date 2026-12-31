package app.upbox.badge.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BadgeStoreTest {

    private class FakeKeyValue : BadgeKeyValue {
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
    }

    @Test
    fun `empty preferences use stock defaults for every field`() {
        val config = BadgeStore(FakeKeyValue()).read()

        assertEquals(BadgeConfig.DEFAULT, config)
        assertEquals(BadgeStyle.STOCK, config.style)
        assertEquals(BadgeConfig.DEFAULT_FOREGROUND_COLOR, config.foregroundColor)
        assertEquals(BadgeConfig.DEFAULT_BACKGROUND_COLOR, config.backgroundColor)
        assertTrue(config.drawBackground)
        assertTrue(config.tintCustomImage)
        assertNull(config.customImageName)
    }

    @Test
    fun `all fields survive a round trip`() {
        val backing = FakeKeyValue()
        val store = BadgeStore(backing)
        val config = BadgeConfig(
            style = BadgeStyle.CUSTOM,
            foregroundColor = 0x7F123456,
            backgroundColor = 0x00ABCDEF,
            drawBackground = false,
            tintCustomImage = false,
            customImageName = "upbox_badge_custom.png",
        )

        store.write(config)

        assertEquals(config, store.read())
    }

    @Test
    fun `reset restores stock after a custom configuration`() {
        val backing = FakeKeyValue()
        val store = BadgeStore(backing)
        store.write(
            BadgeConfig(
                style = BadgeStyle.RING,
                foregroundColor = 0xFF00FF00.toInt(),
                backgroundColor = 0x00000000,
                drawBackground = false,
                tintCustomImage = false,
                customImageName = "some.png",
            ),
        )

        store.reset()

        assertEquals(BadgeConfig.DEFAULT, store.read())
    }

    @Test
    fun `an unknown style falls back to stock`() {
        val backing = FakeKeyValue()
        backing.putString(BadgeStore.KEY_STYLE, "does-not-exist")

        assertEquals(BadgeStyle.STOCK, BadgeStore(backing).read().style)
    }

    @Test
    fun `a blank custom image name is treated as missing`() {
        val backing = FakeKeyValue()
        backing.putString(BadgeStore.KEY_CUSTOM_PATH, "   ")

        assertNull(BadgeStore(backing).read().customImageName)
    }

    @Test
    fun `atomic writes leave no stale paths`() {
        val backing = FakeKeyValue()
        val store = BadgeStore(backing)
        store.write(BadgeConfig(customImageName = "first.png"))

        store.write(BadgeConfig(customImageName = null))

        assertNull(store.read().customImageName)
    }

    @Test
    fun `old case_pixel style migrates to the briefcase icon and is persisted`() {
        val backing = FakeKeyValue()
        backing.putString(BadgeStore.KEY_STYLE, "case_pixel")

        val config = BadgeStore(backing).read()

        assertEquals(BadgeStyle.ICON, config.style)
        assertEquals(BadgeConfig.DEFAULT_ICON_NAME, config.iconName)
        assertEquals("icon", backing.getString(BadgeStore.KEY_STYLE))
        assertEquals("briefcase", backing.getString(BadgeStore.KEY_ICON))
    }

    @Test
    fun `old letter_w style migrates to the closest letter-W icon`() {
        val backing = FakeKeyValue()
        backing.putString(BadgeStore.KEY_STYLE, "letter_w")

        val config = BadgeStore(backing).read()

        assertEquals(BadgeStyle.ICON, config.style)
        assertEquals("letter-w", config.iconName)
        assertEquals("icon", backing.getString(BadgeStore.KEY_STYLE))
        assertEquals("letter-w", backing.getString(BadgeStore.KEY_ICON))
    }

    @Test
    fun `a stored icon survives a round trip`() {
        val backing = FakeKeyValue()
        val store = BadgeStore(backing)
        val config = BadgeConfig(style = BadgeStyle.ICON, iconName = "camera")

        store.write(config)

        assertEquals(config, store.read())
        assertEquals("camera", backing.getString(BadgeStore.KEY_ICON))
    }

    @Test
    fun `recent icons are unique, newest first and limited`() {
        val backing = FakeKeyValue()
        val store = BadgeStore(backing)

        repeat(BadgeStore.MAX_RECENT_ICONS + 4) { index ->
            store.recordRecentIcon(PIXELART_ICON_NAMES[index])
        }
        store.recordRecentIcon(PIXELART_ICON_NAMES[3])

        val recent = store.readRecentIcons()
        assertEquals(BadgeStore.MAX_RECENT_ICONS, recent.size)
        assertEquals(PIXELART_ICON_NAMES[3], recent.first())
        assertEquals(recent.distinct(), recent)
    }

    @Test
    fun `recent icons drop names that no longer exist`() {
        val backing = FakeKeyValue()
        backing.putString(BadgeStore.KEY_ICON_RECENT, "gone-icon\nbriefcase")

        assertEquals(listOf("briefcase"), BadgeStore(backing).readRecentIcons())
    }

    @Test
    fun `reset clears the selected and recent icons`() {
        val backing = FakeKeyValue()
        val store = BadgeStore(backing)
        store.write(BadgeConfig(style = BadgeStyle.ICON, iconName = "briefcase"))
        store.recordRecentIcon("briefcase")

        store.reset()

        assertNull(backing.getString(BadgeStore.KEY_ICON))
        assertNull(backing.getString(BadgeStore.KEY_ICON_RECENT))
        assertTrue(store.readRecentIcons().isEmpty())
        assertEquals(BadgeConfig.DEFAULT, store.read())
    }
    @Test
    fun `work badge owns its background colour key and leaves the notification colour alone`() {
        val backing = FakeKeyValue()
        backing.putInt("upbox_badge_bg_color", 0xFF123456.toInt())
        val store = BadgeStore(backing)

        store.write(BadgeConfig(backgroundColor = 0xFFABCDEF.toInt()))

        assertEquals(0xFF123456.toInt(), backing.getInt("upbox_badge_bg_color", 0))
        assertEquals(0xFFABCDEF.toInt(), backing.getInt("upbox_work_badge_bg_color", 0))
        assertEquals(0xFFABCDEF.toInt(), store.read().backgroundColor)
    }

    @Test
    fun `legacy shared colour is carried over once and survives reset`() {
        val backing = FakeKeyValue()
        backing.putInt("upbox_badge_bg_color", 0xFFAA5500.toInt())

        assertEquals(0xFFAA5500.toInt(), BadgeStore(backing).read().backgroundColor)
        assertEquals(0xFFAA5500.toInt(), backing.getInt("upbox_work_badge_bg_color", 0))

        backing.putInt("upbox_badge_bg_color", 0xFF00AA55.toInt())
        assertEquals(0xFFAA5500.toInt(), BadgeStore(backing).read().backgroundColor)

        BadgeStore(backing).reset()
        backing.putInt("upbox_badge_bg_color", 0xFF00AA55.toInt())
        assertEquals(BadgeConfig.DEFAULT.backgroundColor, BadgeStore(backing).read().backgroundColor)
    }

}
