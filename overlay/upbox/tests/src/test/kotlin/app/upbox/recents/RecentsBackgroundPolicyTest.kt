package app.upbox.recents

import app.upbox.recents.model.RecentsBackgroundPolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecentsBackgroundPolicyTest {

    @Test
    fun `blur strength maps linearly to overview blur only`() {
        assertEquals(0.8f, RecentsBackgroundPolicy.overviewBlurAmount(0.8f, true, false, 50))
        assertEquals(0f, RecentsBackgroundPolicy.overviewBlurAmount(0.8f, true, true, 0))
        assertEquals(0.4f, RecentsBackgroundPolicy.overviewBlurAmount(0.8f, true, true, 50))
        assertEquals(0.8f, RecentsBackgroundPolicy.overviewBlurAmount(0.8f, true, true, 100))
        assertEquals(0.8f, RecentsBackgroundPolicy.overviewBlurAmount(0.8f, true, true, 150))
        assertEquals(0f, RecentsBackgroundPolicy.overviewBlurAmount(0.8f, true, true, -20))
    }

    @Test
    fun `non overview blur stays untouched`() {
        assertEquals(0.6f, RecentsBackgroundPolicy.overviewBlurAmount(0.6f, false, true, 0))
        assertEquals(1f, RecentsBackgroundPolicy.overviewBlurAmount(1.2f, false, true, 25))
        assertEquals(0f, RecentsBackgroundPolicy.overviewBlurAmount(-0.5f, true, false, 25))
    }

    @Test
    fun `blur strength defaults and clamping`() {
        assertEquals(50, RecentsBackgroundPolicy.DEFAULT_BLUR_STRENGTH)
        assertEquals(0, RecentsBackgroundPolicy.clampBlurStrength(-1))
        assertEquals(100, RecentsBackgroundPolicy.clampBlurStrength(101))
        assertEquals(55, RecentsBackgroundPolicy.clampBlurStrength(55))
        assertEquals(1f, RecentsBackgroundPolicy.blurScale(false, 0))
        assertEquals(0.25f, RecentsBackgroundPolicy.blurScale(true, 25))
    }

    @Test
    fun `image blur radius follows overview progress and strength`() {
        assertEquals(
            0f,
            RecentsBackgroundPolicy.imageBlurRadiusPx(90f, 0f, true, 80),
        )
        assertEquals(
            45f,
            RecentsBackgroundPolicy.imageBlurRadiusPx(90f, 1f, true, 50),
        )
        assertEquals(
            22.5f,
            RecentsBackgroundPolicy.imageBlurRadiusPx(90f, 0.5f, true, 50),
        )
        assertEquals(
            90f,
            RecentsBackgroundPolicy.imageBlurRadiusPx(90f, 1f, false, 10),
        )
        assertEquals(
            0f,
            RecentsBackgroundPolicy.imageBlurRadiusPx(
                maxBlurRadiusPx = 90f,
                overviewProgress = 1f,
                customBlurEnabled = false,
                blurStrengthPercent = 10,
                keepStockBlurWhenDisabled = false,
            ),
        )
        assertEquals(
            18f,
            RecentsBackgroundPolicy.imageBlurRadiusPx(
                maxBlurRadiusPx = 90f,
                overviewProgress = 1f,
                customBlurEnabled = true,
                blurStrengthPercent = 20,
                keepStockBlurWhenDisabled = false,
            ),
        )
    }

    @Test
    fun `image layer fades with overview progress and falls back cleanly`() {
        assertEquals(0f, RecentsBackgroundPolicy.imageLayerAlpha(false, true, 1f))
        assertEquals(0f, RecentsBackgroundPolicy.imageLayerAlpha(true, false, 1f))
        assertEquals(0f, RecentsBackgroundPolicy.imageLayerAlpha(true, true, 0f))
        assertEquals(0.4f, RecentsBackgroundPolicy.imageLayerAlpha(true, true, 0.4f))
        assertEquals(1f, RecentsBackgroundPolicy.imageLayerAlpha(true, true, 1.4f))

        assertTrue(
            RecentsBackgroundPolicy.shouldRenderImage(
                customBackgroundImageEnabled = true,
                fileExists = true,
                fileSizeBytes = 1200L,
                decodeOk = true,
            ),
        )
        assertFalse(RecentsBackgroundPolicy.shouldRenderImage(false, true, 1200L, true))
        assertFalse(RecentsBackgroundPolicy.shouldRenderImage(true, false, 1200L, true))
        assertFalse(RecentsBackgroundPolicy.shouldRenderImage(true, true, 0L, true))
        assertFalse(RecentsBackgroundPolicy.shouldRenderImage(true, true, 1200L, false))
    }

    @Test
    fun `downsampling keeps aspect ratio and respects max bounds`() {
        assertEquals(
            2400 to 1600,
            RecentsBackgroundPolicy.fitWithinMaxSide(4800, 3200).let {
                it.width to it.height
            },
        )
        assertEquals(
            1600 to 2400,
            RecentsBackgroundPolicy.fitWithinMaxSide(3200, 4800).let {
                it.width to it.height
            },
        )
        assertEquals(
            1200 to 800,
            RecentsBackgroundPolicy.fitWithinMaxSide(1200, 800).let {
                it.width to it.height
            },
        )
        assertEquals(
            0 to 0,
            RecentsBackgroundPolicy.fitWithinMaxSide(0, 800).let {
                it.width to it.height
            },
        )
        val extreme = RecentsBackgroundPolicy.fitWithinMaxSide(10000, 1)
        assertEquals(2400, extreme.width)
        assertTrue(extreme.height in 1..2400)
    }

    @Test
    fun `sample size is a power of two and never decodes far above the target`() {
        assertEquals(1, RecentsBackgroundPolicy.inSampleSize(2400, 1600))
        assertEquals(2, RecentsBackgroundPolicy.inSampleSize(4800, 3200))
        assertEquals(4, RecentsBackgroundPolicy.inSampleSize(9600, 6400))
        assertEquals(1, RecentsBackgroundPolicy.inSampleSize(0, 6400))
        for (size in listOf(2410, 3000, 4800, 9600, 12000)) {
            val sample = RecentsBackgroundPolicy.inSampleSize(size, size)
            assertTrue(sample > 0 && (sample and (sample - 1)) == 0)
            val decoded = size / sample
            val fitted = RecentsBackgroundPolicy.fitWithinMaxSide(decoded, decoded)
            assertTrue(fitted.width <= RecentsBackgroundPolicy.MAX_IMAGE_SIDE)
            assertTrue(fitted.width > 0)
            assertTrue(decoded < RecentsBackgroundPolicy.MAX_IMAGE_SIDE * 2)
        }
    }
}
