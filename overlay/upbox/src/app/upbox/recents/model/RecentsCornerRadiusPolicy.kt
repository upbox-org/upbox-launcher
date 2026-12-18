package app.upbox.recents.model

/** Maps the custom screen corner radius preference to Recents card and window radii. */
object RecentsCornerRadiusPolicy {
    const val MIN_CUSTOM_RADIUS_PX = 0
    const val MAX_CUSTOM_RADIUS_PX = 150

    @JvmStatic
    fun taskCardRadius(
        customEnabled: Boolean,
        customRadiusPx: Int,
        overrideDimensionPx: Float,
        dialogRadiusPx: Float,
    ): Float {
        if (customEnabled) return clampCustomRadius(customRadiusPx)
        return if (overrideDimensionPx > 0f) overrideDimensionPx else dialogRadiusPx
    }

    @JvmStatic
    fun windowRadius(
        customEnabled: Boolean,
        customRadiusPx: Int,
        systemRadiusPx: Float,
    ): Float =
        if (customEnabled) clampCustomRadius(customRadiusPx) else systemRadiusPx

    /** 0 means completely sharp corners; values outside 0..150 are clamped. */
    @JvmStatic
    fun clampCustomRadius(customRadiusPx: Int): Float =
        customRadiusPx.coerceIn(MIN_CUSTOM_RADIUS_PX, MAX_CUSTOM_RADIUS_PX).toFloat()
}
