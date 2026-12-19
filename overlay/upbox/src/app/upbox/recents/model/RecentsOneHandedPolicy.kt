package app.upbox.recents.model

/** How the One-handed reach card offset is enabled. */
enum class RecentsOneHandedMode(val storageKey: String) {
    OFF("off"),
    AUTO("auto"),
    ALWAYS("always");

    companion object {
        @JvmStatic
        fun fromStorageKey(value: String?): RecentsOneHandedMode =
            entries.firstOrNull { it.storageKey == value } ?: OFF
    }
}

/**
 * Pure rules for the One-handed reach vertical offset on Recents task cards.
 *
 * OFF never moves cards, AUTO follows Android One-Handed Mode, and ALWAYS
 * applies the configured offset regardless of the system setting. The offset
 * is clamped to the configured 0..140 dp range and to the free space above
 * the bottom action bar and safe bottom edge so task cards never overlap the
 * action bar or leave the safe bounds.
 */
object RecentsOneHandedPolicy {
    const val MIN_OFFSET_DP = 0
    const val MAX_OFFSET_DP = 140
    const val DEFAULT_OFFSET_DP = 64

    @JvmStatic
    fun isActive(mode: RecentsOneHandedMode, systemOneHandedActive: Boolean): Boolean =
        when (mode) {
            RecentsOneHandedMode.OFF -> false
            RecentsOneHandedMode.AUTO -> systemOneHandedActive
            RecentsOneHandedMode.ALWAYS -> true
        }

    @JvmStatic
    fun clampOffsetDp(offsetDp: Int): Int = offsetDp.coerceIn(MIN_OFFSET_DP, MAX_OFFSET_DP)

    @JvmStatic
    fun offsetPx(offsetDp: Int, density: Float): Float {
        if (density <= 0f) return 0f
        return clampOffsetDp(offsetDp) * density
    }

    /**
     * Maximum downward offset in pixels before the task card collides with
     * the action bar or crosses the safe bottom bound. When the optional
     * Recents icon strip is enabled, [bottomClearancePx] reserves its lifted
     * headroom so cards stay clear of both bottom bars.
     */
    @JvmStatic
    fun maxAllowedOffsetPx(
        taskBottomPx: Int,
        actionBarTopPx: Int,
        safeBottomPx: Int,
        gapPx: Int = 0,
        bottomClearancePx: Int = 0,
    ): Float {
        val gap = gapPx.coerceAtLeast(0)
        val clearance = bottomClearancePx.coerceAtLeast(0)
        val actionLimit = actionBarTopPx - gap - clearance - taskBottomPx
        val safeLimit = safeBottomPx - gap - clearance - taskBottomPx
        return minOf(actionLimit, safeLimit).coerceAtLeast(0).toFloat()
    }

    @JvmStatic
    fun resolveTranslationY(
        mode: RecentsOneHandedMode,
        systemOneHandedActive: Boolean,
        offsetDp: Int,
        density: Float,
        taskBottomPx: Int,
        actionBarTopPx: Int,
        safeBottomPx: Int,
        gapPx: Int = 0,
        overviewProgress: Float = 1f,
        bottomClearancePx: Int = 0,
    ): Float {
        if (!isActive(mode, systemOneHandedActive)) return 0f
        val progress = overviewProgress.coerceIn(0f, 1f)
        if (progress <= 0f) return 0f
        val requested = offsetPx(offsetDp, density)
        val allowed = maxAllowedOffsetPx(
            taskBottomPx,
            actionBarTopPx,
            safeBottomPx,
            gapPx,
            bottomClearancePx,
        )
        return minOf(requested, allowed) * progress
    }
}
