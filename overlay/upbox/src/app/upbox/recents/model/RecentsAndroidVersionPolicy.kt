package app.upbox.recents.model

/**
 * Pure Android-version rules for the Recents animation AIDL selection.
 *
 * Android 16.0 (SDK_INT 36, SDK_INT_FULL 3600000) still uses the legacy
 * recents transition layout, while Android 16 QPR (36.1, SDK_INT_FULL
 * 3600001) and Android 17 (37) use the compact layout. The build fingerprint
 * list is only consulted when SDK_INT_FULL and the ro.build.version.sdk_full
 * fallback are unavailable, so emulator images and non-Pixel builds are
 * detected by platform version instead of their fingerprint prefix.
 */
object RecentsAndroidVersionPolicy {
    const val SDK_ANDROID_16 = 36
    const val SDK_ANDROID_17 = 37
    const val SDK_FULL_ANDROID_16_INITIAL = 3_600_000
    const val SDK_FULL_ANDROID_16_QPR = 3_600_001

    private val INITIAL_FINGERPRINT_PREFIXES = arrayOf("BP2A.", "BD1A.")

    @JvmStatic
    fun isAndroid16Initial(
        sdkInt: Int,
        sdkIntFull: Int,
        sdkFullProperty: String? = null,
        fingerprint: String? = null,
    ): Boolean {
        if (sdkInt != SDK_ANDROID_16) return false
        if (sdkIntFull > 0) {
            return sdkIntFull < SDK_FULL_ANDROID_16_QPR
        }
        val minor = parseMinorSdk(sdkInt = SDK_ANDROID_16, sdkFullProperty = sdkFullProperty)
        if (minor != null) return minor == 0
        return INITIAL_FINGERPRINT_PREFIXES.any { prefix ->
            fingerprint?.contains(prefix) == true
        }
    }

    private fun parseMinorSdk(sdkInt: Int, sdkFullProperty: String?): Int? {
        val parts = sdkFullProperty?.trim()?.split('.') ?: return null
        if (parts.getOrNull(0)?.toIntOrNull() != sdkInt) return null
        return parts.getOrNull(1)?.toIntOrNull()
    }
}
