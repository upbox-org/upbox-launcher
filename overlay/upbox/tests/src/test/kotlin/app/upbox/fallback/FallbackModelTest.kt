package app.upbox.fallback

import app.upbox.fallback.model.FallbackCacheKeys
import app.upbox.fallback.model.FallbackConfig
import app.upbox.fallback.model.FallbackKeyValue
import app.upbox.fallback.model.FallbackMode
import app.upbox.fallback.model.FallbackPalette
import app.upbox.fallback.model.FallbackPolicy
import app.upbox.fallback.model.FallbackStore
import app.upbox.fallback.model.Monogram
import app.upbox.fallback.model.PackAnalysis
import app.upbox.fallback.model.PackShape
import app.upbox.fallback.model.PackStyle
import app.upbox.fallback.model.Pixelator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class FallbackModelTest {

    private class FakeKeyValue : FallbackKeyValue {
        val values = mutableMapOf<String, String>()
        override fun getString(key: String): String? = values[key]
        override fun putString(key: String, value: String) {
            values[key] = value
        }
        override fun remove(key: String) {
            values.remove(key)
        }
    }

    @Test
    fun `empty preferences default to Off and stock behaviour`() {
        val store = FallbackStore(FakeKeyValue())
        val config = store.read()

        assertEquals(FallbackMode.OFF, config.mode)
        assertFalse(config.enabled)
        assertEquals(null, config.tintColor)
        assertFalse(FallbackPolicy.shouldApply(config, "com.example.pack", covered = false))
        assertFalse(FallbackPolicy.shouldApply(FallbackConfig(FallbackMode.TINTED), "", covered = false))
        assertFalse(FallbackPolicy.shouldApply(FallbackConfig(FallbackMode.TINTED), "com.example.pack", covered = true))
        assertTrue(FallbackPolicy.shouldApply(FallbackConfig(FallbackMode.TINTED), "com.example.pack", covered = false))
    }

    @Test
    fun `settings round trip and unknown mode falls back to Off`() {
        val backing = FakeKeyValue()
        val store = FallbackStore(backing)
        val config = FallbackConfig(FallbackMode.TINTED_PIXELATED, 0xFF12AB34.toInt())
        store.write(config)

        assertEquals(config, store.read())
        backing.putString(FallbackStore.KEY_MODE, "bogus")
        assertEquals(FallbackMode.OFF, store.read().mode)
        backing.putString(FallbackStore.KEY_TINT, "not-a-color")
        assertEquals(null, store.read().tintColor)
        store.reset()
        assertEquals(FallbackConfig(), store.read())
    }

    @Test
    fun `palette extraction returns dominant opaque colours and skips transparent pixels`() {
        val pixels = IntArray(100) { 0x00000000 }
        // 60 red pixels, 30 blue pixels, 10 transparent green pixels.
        for (i in 0 until 60) pixels[i] = 0xFFE53935.toInt()
        for (i in 60 until 90) pixels[i] = 0xFF1E88E5.toInt()
        for (i in 90 until 100) pixels[i] = 0x7F14A44C.toInt()

        val palette = FallbackPalette.extractPalette(pixels, maxColors = 4)

        assertEquals(2, palette.size)
        assertEquals(0xFFE53935.toInt(), palette[0])
        assertEquals(0xFF1E88E5.toInt(), palette[1])
        assertTrue(FallbackPalette.extractPalette(IntArray(10) { 0x00123456 }).isEmpty())
    }

    @Test
    fun `palette extraction merges near colours and respects maxColors`() {
        val pixels = IntArray(60)
        for (i in 0 until 20) pixels[i] = 0xFFE53935.toInt()
        for (i in 20 until 40) pixels[i] = 0xFFE53936.toInt()
        for (i in 40 until 60) pixels[i] = 0xFF00FF00.toInt()

        val palette = FallbackPalette.extractPalette(pixels, maxColors = 1)

        assertEquals(1, palette.size)
        assertEquals(0xFFE53935.toInt(), palette[0])
    }

    @Test
    fun `pixelation downsamples to 24x24 with nearest neighbour`() {
        val size = 48
        val source = IntArray(size * size) { index ->
            val x = index % size
            val y = index / size
            (0xFF000000.toInt() or (x shl 16) or (y shl 8) or 0x5A)
        }

        val small = Pixelator.downsample(source, size)

        assertEquals(24, Pixelator.GRID)
        assertEquals(24 * 24, small.size)
        // Nearest neighbour picks source (2x, 2y) for target (x, y).
        assertEquals(source[0], small[0])
        val x = 7
        val y = 11
        assertEquals(source[(2 * y) * size + (2 * x)], small[y * 24 + x])
        assertEquals(source[(2 * 23 + 1) * size + (2 * 23 + 1)], source[47 * size + 47])
        assertNotEquals(source[47 * size + 47], small[23 * 24 + 23])
    }

    @Test
    fun `monogram uses first letters of the first two words`() {
        assertEquals("TR", Monogram.initials("Trade Republic"))
        assertEquals("V", Monogram.initials("Vulcan"))
        assertEquals("AL", Monogram.initials("ARK-Launcher"))
        assertEquals("1", Monogram.initials("1Password"))
        assertEquals("?", Monogram.initials("   "))
        assertEquals("letter-t", Monogram.pixelFontName('T'))
        assertEquals(null, Monogram.pixelFontName('1'))
    }

    @Test
    fun `pack style detection handles transparent glyphs and shaped backgrounds`() {
        val size = 32
        val transparentGlyph = IntArray(size * size) { 0 }
        for (y in 10..20) for (x in 10..12) transparentGlyph[y * size + x] = 0xFFFFFFFF.toInt()
        val transparent = FallbackPalette.detectPackStyle(listOf(transparentGlyph), size)
        assertEquals(PackShape.TRANSPARENT, transparent.shape)
        assertEquals(0, transparent.backgroundColor)

        val circle = IntArray(size * size) { 0 }
        for (y in 0 until size) for (x in 0 until size) {
            val dx = x - size / 2.0 + 0.5
            val dy = y - size / 2.0 + 0.5
            if (dx * dx + dy * dy <= (size / 2.0) * (size / 2.0)) {
                circle[y * size + x] = 0xFF123456.toInt()
            }
        }
        val circleStyle = FallbackPalette.detectPackStyle(listOf(circle), size)
        assertEquals(PackShape.CIRCLE, circleStyle.shape)
        assertEquals(0xFF123456.toInt(), circleStyle.backgroundColor)
    }

    @Test
    fun `cache keys change with pack and settings`() {
        val style = PackStyle(PackShape.TRANSPARENT, 0)
        val off = FallbackCacheKeys.settingsKey("pack", "1", FallbackConfig(), 0xFF000000.toInt(), style)
        val tinted = FallbackCacheKeys.settingsKey(
            "pack",
            "1",
            FallbackConfig(FallbackMode.TINTED),
            0xFF000000.toInt(),
            style,
        )
        val otherPack = FallbackCacheKeys.settingsKey(
            "pack2",
            "1",
            FallbackConfig(FallbackMode.TINTED),
            0xFF000000.toInt(),
            style,
        )
        assertNotEquals(off, tinted)
        assertNotEquals(tinted, otherPack)
        assertNotNull(FallbackCacheKeys.hash(tinted))
    }
}
