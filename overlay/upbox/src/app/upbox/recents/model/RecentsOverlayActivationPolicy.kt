package app.upbox.recents.model

/**
 * Pure activation, settle threshold and cross-fade rules for the alternate
 * Recents overlay.
 *
 * The overlay draws the Vertical stack and the Miniature grid, which includes
 * the search results of the horizontal styles. A sort order never activates it.
 */
object RecentsOverlayActivationPolicy {
    /** Overview progress at which the alternate overlay may begin to appear. */
    const val SETTLE_THRESHOLD = 0.85f

    /** Progress at which the cross-fade is complete and stock cards are hidden. */
    const val HIDE_STOCK_THRESHOLD = 0.999f

    @JvmStatic
    fun clampProgress(value: Float): Float =
        if (!value.isFinite()) 0f else value.coerceIn(0f, 1f)

    @JvmStatic
    fun isNearSettled(progress: Float): Boolean =
        clampProgress(progress) >= SETTLE_THRESHOLD

    @JvmStatic
    fun shouldShowOverlay(progress: Float, presentation: RecentsPresentation): Boolean =
        isNearSettled(progress) && presentation != RecentsPresentation.CARDS

    /**
     * Smooth alpha for the overlay from 0 at [SETTLE_THRESHOLD] to 1 at full
     * Overview progress. Values below the threshold stay strictly 0 so stock
     * cards are never abruptly covered mid-swipe.
     */
    @JvmStatic
    fun crossfadeAlpha(progress: Float): Float {
        val clamped = clampProgress(progress)
        if (clamped < SETTLE_THRESHOLD) return 0f
        if (clamped >= 1f) return 1f
        return ((clamped - SETTLE_THRESHOLD) / (1f - SETTLE_THRESHOLD))
            .coerceIn(0f, 1f)
    }

    /** Stock cards are only hidden once the overlay cross-fade has settled. */
    @JvmStatic
    fun shouldHideStockCards(progress: Float): Boolean =
        clampProgress(progress) >= HIDE_STOCK_THRESHOLD

    @JvmStatic
    fun requiresStaticSnapshot(viewMode: RecentsViewMode): Boolean =
        viewMode != RecentsViewMode.STANDARD
}
