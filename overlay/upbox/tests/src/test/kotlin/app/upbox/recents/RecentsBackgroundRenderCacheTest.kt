package app.upbox.recents

import app.upbox.recents.model.RecentsBackgroundConfig
import app.upbox.recents.model.RecentsBackgroundRenderCache
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecentsBackgroundRenderCacheTest {

    private val imageConfig = RecentsBackgroundConfig(
        customBlurEnabled = false,
        blurStrength = 50,
        customBackgroundImageEnabled = true,
        imageVersion = 1L,
        imageFileName = "upbox_recents_bg.webp",
    )

    @Test
    fun `image key refreshes on attach pref change and image version only`() {
        val cache = RecentsBackgroundRenderCache()
        assertFalse(cache.hasImage)
        assertTrue(cache.needsImageRefresh(imageConfig))
        assertTrue(cache.updateImage(imageConfig, available = true))
        assertTrue(cache.hasImage)
        assertFalse(cache.needsImageRefresh(imageConfig))
        assertFalse(cache.updateImage(imageConfig, available = true))

        val blurChanged = imageConfig.copy(
            customBlurEnabled = true,
            blurStrength = 80,
        )
        assertEquals(cache.keyFor(imageConfig), cache.keyFor(blurChanged))
        assertFalse(cache.needsImageRefresh(blurChanged))

        val versionChanged = imageConfig.copy(imageVersion = 2L)
        assertNotEquals(cache.keyFor(imageConfig), cache.keyFor(versionChanged))
        assertTrue(cache.needsImageRefresh(versionChanged))
        assertTrue(cache.updateImage(versionChanged, available = false))
        assertFalse(cache.hasImage)
        assertTrue(cache.needsImageRefresh(versionChanged.copy(imageVersion = 3L)))

        cache.invalidateImage()
        assertFalse(cache.hasImage)
        assertTrue(cache.needsImageRefresh(versionChanged))
    }

    @Test
    fun `disabled image toggle changes key and availability`() {
        val cache = RecentsBackgroundRenderCache()
        cache.updateImage(imageConfig, available = true)
        val disabled = imageConfig.copy(customBackgroundImageEnabled = false)
        assertTrue(cache.needsImageRefresh(disabled))
        assertTrue(cache.updateImage(disabled, available = false))
        assertFalse(cache.hasImage)
        assertFalse(cache.needsImageRefresh(disabled))
    }

    @Test
    fun `blur radius is quantized and skipped when unchanged or hidden`() {
        val cache = RecentsBackgroundRenderCache()
        assertEquals(0, cache.quantizeBlurRadiusPx(0.4f))
        assertEquals(1, cache.quantizeBlurRadiusPx(0.6f))
        assertEquals(12, cache.quantizeBlurRadiusPx(12.4f))
        assertEquals(13, cache.quantizeBlurRadiusPx(12.6f))

        assertEquals(0, cache.nextBlurRadiusPx(radiusPx = 12f, imageAlpha = 0f))
        assertNull(cache.nextBlurRadiusPx(radiusPx = 12f, imageAlpha = 0f))
        assertEquals(12, cache.nextBlurRadiusPx(radiusPx = 12.2f, imageAlpha = 1f))
        assertNull(cache.nextBlurRadiusPx(radiusPx = 12.4f, imageAlpha = 0.5f))
        assertEquals(13, cache.nextBlurRadiusPx(radiusPx = 12.6f, imageAlpha = 1f))
        assertEquals(0, cache.nextBlurRadiusPx(radiusPx = 13f, imageAlpha = 0f))
        assertNull(cache.nextBlurRadiusPx(radiusPx = 13f, imageAlpha = 0f))

        cache.resetBlur()
        assertEquals(0, cache.nextBlurRadiusPx(radiusPx = 10f, imageAlpha = 0f))
    }

    @Test
    fun `scrim color and window blur assignments skip unchanged outputs`() {
        val cache = RecentsBackgroundRenderCache()
        assertTrue(cache.shouldUpdateScrimColor(0x11223344))
        assertFalse(cache.shouldUpdateScrimColor(0x11223344))
        assertFalse(cache.shouldUpdateScrimColor(0x11223344))
        assertTrue(cache.shouldUpdateScrimColor(0x11223345))

        assertTrue(cache.shouldUpdateWindowBlur(0))
        assertFalse(cache.shouldUpdateWindowBlur(0))
        assertTrue(cache.shouldUpdateWindowBlur(24))
        assertFalse(cache.shouldUpdateWindowBlur(24))

        cache.resetScrimAndWindowBlur()
        assertTrue(cache.shouldUpdateScrimColor(0x11223345))
        assertTrue(cache.shouldUpdateWindowBlur(24))
    }

    @Test
    fun `full reset invalidates image blur scrim and window caches`() {
        val cache = RecentsBackgroundRenderCache()
        cache.updateImage(imageConfig, available = true)
        assertEquals(10, cache.nextBlurRadiusPx(10f, 1f))
        cache.shouldUpdateScrimColor(0xFF000000.toInt())
        cache.shouldUpdateWindowBlur(16)

        cache.reset()
        assertFalse(cache.hasImage)
        assertTrue(cache.needsImageRefresh(imageConfig))
        assertEquals(0, cache.nextBlurRadiusPx(10f, 0f))
        assertTrue(cache.shouldUpdateScrimColor(0xFF000000.toInt()))
        assertTrue(cache.shouldUpdateWindowBlur(16))
    }
}
