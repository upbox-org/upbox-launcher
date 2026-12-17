package app.upbox.recents.model

/** Parcel layouts for IRecentsAnimationRunner.onAnimationStart (transaction code 3). */
enum class RecentsAnimationStartLayout(
    val hasMinimizedHomeBounds: Boolean,
    val fields: List<String>,
) {
    WITH_MINIMIZED_HOME_BOUNDS(
        true,
        listOf(
            "controller",
            "apps",
            "wallpapers",
            "homeContentInsets",
            "minimizedHomeBounds",
            "extras",
            "transitionInfo",
        ),
    ),
    WITHOUT_MINIMIZED_HOME_BOUNDS(
        false,
        listOf(
            "controller",
            "apps",
            "wallpapers",
            "homeContentInsets",
            "extras",
            "transitionInfo",
        ),
    ),
}

object RecentsAnimationStartParcel {
    /** Build.VERSION.SDK_INT_FULL for Android 16 QPR (minor SDK 36.1). */
    const val ANDROID_16_QPR_SDK_FULL = 3_600_001

    /**
     * Android 16 QPR (36.1) and Android 17 (37) drop minimizedHomeBounds, matching the
     * compact layout found in the Fairphone 6 Android 16 QPR SystemUI.
     */
    @JvmStatic
    fun usesCompactLayout(
        sdkInt: Int,
        sdkIntFull: Int,
        sdkFullProperty: String? = null,
    ): Boolean {
        if (sdkInt >= 37) return true
        if (sdkInt < 36) return false
        if (sdkIntFull >= ANDROID_16_QPR_SDK_FULL) return true
        if (sdkIntFull > 0) return false
        val parts = sdkFullProperty?.trim()?.split('.') ?: return false
        if (parts.getOrNull(0)?.toIntOrNull() != 36) return false
        val minor = parts.getOrNull(1)?.toIntOrNull() ?: return false
        return minor >= 1
    }

    @JvmStatic
    fun primaryLayout(
        sdkInt: Int,
        sdkIntFull: Int,
        sdkFullProperty: String? = null,
    ): RecentsAnimationStartLayout = if (usesCompactLayout(sdkInt, sdkIntFull, sdkFullProperty)) {
        RecentsAnimationStartLayout.WITHOUT_MINIMIZED_HOME_BOUNDS
    } else {
        RecentsAnimationStartLayout.WITH_MINIMIZED_HOME_BOUNDS
    }

    @JvmStatic
    fun layoutAttempts(
        sdkInt: Int,
        sdkIntFull: Int,
        sdkFullProperty: String? = null,
    ): List<RecentsAnimationStartLayout> = layoutAttempts(
        usesCompactLayout(sdkInt, sdkIntFull, sdkFullProperty),
    )

    @JvmStatic
    fun layoutAttempts(usesCompactLayout: Boolean): List<RecentsAnimationStartLayout> =
        if (usesCompactLayout) {
            listOf(
                RecentsAnimationStartLayout.WITHOUT_MINIMIZED_HOME_BOUNDS,
                RecentsAnimationStartLayout.WITH_MINIMIZED_HOME_BOUNDS,
            )
        } else {
            listOf(
                RecentsAnimationStartLayout.WITH_MINIMIZED_HOME_BOUNDS,
                RecentsAnimationStartLayout.WITHOUT_MINIMIZED_HOME_BOUNDS,
            )
        }
}
