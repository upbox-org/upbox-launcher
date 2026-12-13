package app.upbox.badge.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BadgeStoreTest {

    private class FakeKeyValue : BadgeKeyValue {
        private val values = mutableMapOf<String, Any>()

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
}
