package app.upbox.recents

import app.upbox.recents.model.RecentsAndroidVersionPolicy
import app.upbox.recents.model.RecentsAnimationStartParcel
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecentsAndroidVersionPolicyTest {
    @Test
    fun `android 16 initial 36_0 uses legacy recents transition`() {
        assertTrue(
            RecentsAndroidVersionPolicy.isAndroid16Initial(
                sdkInt = 36,
                sdkIntFull = 3_600_000,
                sdkFullProperty = "36.0",
                fingerprint = "google/example/BP2A.1/2:16/1:user/release-keys",
            ),
        )
        assertFalse(
            RecentsAnimationStartParcel.usesCompactLayout(36, 3_600_000, "36.0"),
        )
    }

    @Test
    fun `android 16 qpr 36_1 keeps compact path on fairphone 6`() {
        assertFalse(
            RecentsAndroidVersionPolicy.isAndroid16Initial(
                sdkInt = 36,
                sdkIntFull = 3_600_001,
                sdkFullProperty = "36.1",
                fingerprint = "Fairphone/FP6/FP6:16/FP6.1:user/release-keys",
            ),
        )
        assertTrue(
            RecentsAnimationStartParcel.usesCompactLayout(36, 3_600_001, "36.1"),
        )
    }

    @Test
    fun `android 17 is not android 16 initial and uses compact layout`() {
        assertFalse(
            RecentsAndroidVersionPolicy.isAndroid16Initial(
                sdkInt = 37,
                sdkIntFull = 3_700_000,
                sdkFullProperty = "37.0",
                fingerprint = "google/example/CP2A.1/2:17/1:user/release-keys",
            ),
        )
        assertTrue(RecentsAnimationStartParcel.usesCompactLayout(37, 3_700_000, "37.0"))
    }

    @Test
    fun `aosp emulator android 16_0 with BE2A fingerprint is detected by sdk full`() {
        assertTrue(
            RecentsAndroidVersionPolicy.isAndroid16Initial(
                sdkInt = 36,
                sdkIntFull = 3_600_000,
                sdkFullProperty = "36.0",
                fingerprint = "Android/sdk_phone64_x86_64/emu64x:16/BE2A.1/2:userdebug/test-keys",
            ),
        )
    }

    @Test
    fun `unknown sdk full falls back to property then fingerprint list`() {
        assertTrue(
            RecentsAndroidVersionPolicy.isAndroid16Initial(36, 0, "36.0", null),
        )
        assertFalse(
            RecentsAndroidVersionPolicy.isAndroid16Initial(36, 0, "36.1", "BP2A."),
        )
        assertTrue(
            RecentsAndroidVersionPolicy.isAndroid16Initial(36, 0, "", "BP2A."),
        )
        assertTrue(
            RecentsAndroidVersionPolicy.isAndroid16Initial(36, 0, null, "BD1A."),
        )
        assertTrue(
            RecentsAndroidVersionPolicy.isAndroid16Initial(
                36,
                0,
                "36.0",
                "Android/emu64x/BE2A.1/2:16/test-keys",
            ),
        )
        assertFalse(
            RecentsAndroidVersionPolicy.isAndroid16Initial(
                36,
                0,
                "",
                "Android/emu64x/BE2A.1/2:16/test-keys",
            ),
        )
        assertFalse(RecentsAndroidVersionPolicy.isAndroid16Initial(35, 0, "35.0", "BP2A."))
    }
}
