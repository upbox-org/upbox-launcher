package app.upbox.recents.model

/** Source data for one open Recents task shown in the icon quick strip. */
data class RecentsIconStripTask(
    val taskId: Int,
    val packageName: String,
    val contentDescription: String,
    val isLocked: Boolean = false,
    val notificationCount: Int = 0,
)

/** One icon entry in the Recents-only App icon quick strip. */
data class RecentsIconStripItem(
    val taskId: Int,
    val packageName: String,
    val contentDescription: String,
    val isFocused: Boolean,
    val isLocked: Boolean,
    val notificationCount: Int = 0,
)

/**
 * Pure JVM mapping and geometry for the Recents-only App icon quick strip.
 *
 * The strip is anchored above the navigation-bar inset with a small bottom
 * gap. When enabled, the Overview action bar is lifted by the strip height
 * plus a small gap and task cards shift up by the same amount, preserving
 * their original spacing above the action bar. One-handed downward offsets
 * are clamped against both the lifted action bar and the strip top.
 */
object RecentsIconStripPolicy {
    const val STRIP_HEIGHT_DP = 48
    const val STRIP_SIDE_MARGIN_DP = 16
    const val STRIP_HORIZONTAL_PADDING_DP = 8
    const val STRIP_VERTICAL_PADDING_DP = 4
    const val STRIP_ITEM_SIZE_DP = 40
    const val STRIP_ITEM_ICON_DP = 32
    const val STRIP_ITEM_GAP_DP = 4
    const val STRIP_BOTTOM_GAP_DP = 6
    const val STRIP_ACTION_GAP_DP = 6
    const val STRIP_FOCUS_RING_DP = 1.5f
    const val CARD_CLEARANCE_SCALE_REDUCTION = 0.03f
    const val CARD_CLEARANCE_EXTRA_DP = 4

    /** Cards are one screen column each; each card holds one app or a split-screen pair. */
    data class Card<T>(val tasks: List<T>)

    /**
     * Visible order of the strip items from screen left to right.
     *
     * The stock horizontal cards put page 0 at the right in LTR and at the left in RTL
     * ([cardsRightToLeft] is RecentsView.isRtl()). Reading-order layouts (vertical stack and
     * miniature grid) keep the card order itself. Each card already carries its tasks in the
     * order they appear on that card.
     */
    @JvmStatic
    fun <T> orderForStrip(
        cards: List<Card<T>>,
        cardsRightToLeft: Boolean,
        readingOrder: Boolean,
    ): List<T> {
        val ordered = if (readingOrder || !cardsRightToLeft) cards else cards.asReversed()
        return ordered.flatMap { it.tasks }
    }

    /** Split-screen pair order inside one card: RTL card children mirror the two apps. */
    @JvmStatic
    fun <T> withinCard(tasks: List<T>, cardLayoutRtl: Boolean): List<T> =
        if (cardLayoutRtl) tasks.asReversed() else tasks

    @JvmStatic
    fun mapTasks(
        tasks: List<RecentsIconStripTask>,
        focusedTaskId: Int?,
    ): List<RecentsIconStripItem> = tasks.map { task ->
        RecentsIconStripItem(
            taskId = task.taskId,
            packageName = task.packageName,
            contentDescription = task.contentDescription,
            isFocused = focusedTaskId != null && task.taskId == focusedTaskId,
            isLocked = task.isLocked,
            notificationCount = task.notificationCount,
        )
    }

    @JvmStatic
    fun heightPx(density: Float): Int = dp(STRIP_HEIGHT_DP, density)

    @JvmStatic
    fun itemSizePx(density: Float): Int = dp(STRIP_ITEM_SIZE_DP, density)

    @JvmStatic
    fun itemIconPx(density: Float): Int = dp(STRIP_ITEM_ICON_DP, density)

    @JvmStatic
    fun itemGapPx(density: Float): Int = dp(STRIP_ITEM_GAP_DP, density)

    @JvmStatic
    fun horizontalPaddingPx(density: Float): Int = dp(STRIP_HORIZONTAL_PADDING_DP, density)

    @JvmStatic
    fun verticalPaddingPx(density: Float): Int = dp(STRIP_VERTICAL_PADDING_DP, density)

    @JvmStatic
    fun sideMarginPx(density: Float): Int = dp(STRIP_SIDE_MARGIN_DP, density)

    @JvmStatic
    fun bottomMarginPx(density: Float, navBarInsetPx: Int): Int =
        dp(STRIP_BOTTOM_GAP_DP, density) + navBarInsetPx.coerceAtLeast(0)

    @JvmStatic
    fun actionGapPx(density: Float): Int = dp(STRIP_ACTION_GAP_DP, density)

    @JvmStatic
    fun actionBarLiftPx(enabled: Boolean, density: Float): Int =
        if (enabled) heightPx(density) + actionGapPx(density) else 0

    /**
     * Subtle card scale when the icon strip is enabled so the shifted cards
     * keep extra clearance from the lifted action buttons and never clip.
     */
    @JvmStatic
    fun cardClearanceScale(enabled: Boolean, overviewProgress: Float): Float {
        if (!enabled) return 1f
        val progress = if (!overviewProgress.isFinite()) {
            0f
        } else {
            overviewProgress.coerceIn(0f, 1f)
        }
        return 1f - CARD_CLEARANCE_SCALE_REDUCTION * progress
    }

    /** Extra vertical gap added above the lifted action bar for overlay cards. */
    @JvmStatic
    fun overlayCardClearancePx(enabled: Boolean, density: Float): Int =
        if (enabled) dp(CARD_CLEARANCE_EXTRA_DP, density) else 0

    @JvmStatic
    fun stripTopPx(displayHeightPx: Int, density: Float, navBarInsetPx: Int): Int =
        displayHeightPx - bottomMarginPx(density, navBarInsetPx) - heightPx(density)

    /** Top edge of the Overview action bar after lifting it for the strip. */
    @JvmStatic
    fun liftedActionBarTopPx(baseActionBarTopPx: Int, enabled: Boolean, density: Float): Int =
        baseActionBarTopPx - actionBarLiftPx(enabled, density)

    /**
     * Highest safe bottom edge for task cards so they stay clear of the
     * lifted action bar, the strip and the requested card gap.
     */
    @JvmStatic
    fun safeCardBottomPx(
        displayHeightPx: Int,
        density: Float,
        navBarInsetPx: Int,
        liftedActionBarTopPx: Int,
        enabled: Boolean,
        gapPx: Int = 0,
    ): Int {
        val gap = gapPx.coerceAtLeast(0)
        if (!enabled) return liftedActionBarTopPx - gap
        val stripTop = stripTopPx(displayHeightPx, density, navBarInsetPx)
        return minOf(liftedActionBarTopPx, stripTop) - gap
    }

    /**
     * Upward card shift matching the action-bar lift so cards and actions keep
     * their original relative spacing.
     */
    @JvmStatic
    fun taskShiftPx(enabled: Boolean, density: Float): Int =
        actionBarLiftPx(enabled, density)

    /**
     * Maximum additional one-handed downward offset in pixels that keeps the
     * card above both the lifted action bar and the strip.
     */
    @JvmStatic
    fun oneHandedHeadroomPx(
        enabled: Boolean,
        density: Float,
        displayHeightPx: Int,
        navBarInsetPx: Int,
        baseTaskBottomPx: Int,
        liftedActionBarTopPx: Int,
        gapPx: Int = 0,
    ): Float {
        val effectiveTaskBottom = baseTaskBottomPx - taskShiftPx(enabled, density)
        val safeBottom = safeCardBottomPx(
            displayHeightPx = displayHeightPx,
            density = density,
            navBarInsetPx = navBarInsetPx,
            liftedActionBarTopPx = liftedActionBarTopPx,
            enabled = enabled,
            gapPx = gapPx,
        )
        return (safeBottom - effectiveTaskBottom).coerceAtLeast(0).toFloat()
    }

    @JvmStatic
    fun stripContentWidthPx(itemCount: Int, density: Float): Int {
        val count = itemCount.coerceAtLeast(0)
        if (count == 0) return 0
        val padding = horizontalPaddingPx(density)
        val itemSize = itemSizePx(density)
        val gap = itemGapPx(density)
        return padding * 2 + count * itemSize + (count - 1) * gap
    }

    @JvmStatic
    fun stripWidthPx(itemCount: Int, density: Float, availableWidthPx: Int): Int {
        val content = stripContentWidthPx(itemCount, density)
        val maxWidth = (availableWidthPx - 2 * sideMarginPx(density)).coerceAtLeast(0)
        return if (maxWidth > 0) minOf(content, maxWidth) else content
    }

    /** Scroll offset in pixels that centers the item at [index] in the strip. */
    @JvmStatic
    fun centerScrollX(
        index: Int,
        itemCount: Int,
        stripWidthPx: Int,
        density: Float,
    ): Int {
        if (index < 0 || itemCount <= 0 || stripWidthPx <= 0) return 0
        val safeIndex = index.coerceAtMost(itemCount - 1)
        val itemSize = itemSizePx(density)
        val gap = itemGapPx(density)
        val itemCenter = horizontalPaddingPx(density) +
            safeIndex * (itemSize + gap) + itemSize / 2
        val contentWidth = stripContentWidthPx(itemCount, density)
        val maxScroll = (contentWidth - stripWidthPx).coerceAtLeast(0)
        return (itemCenter - stripWidthPx / 2).coerceIn(0, maxScroll)
    }

    /**
     * Item start offset from the strip start for [LinearLayoutManager.scrollToPositionWithOffset]
     * so the item lands at the same clamped scroll position as [centerScrollX].
     */
    @JvmStatic
    fun centerItemOffset(
        index: Int,
        itemCount: Int,
        stripWidthPx: Int,
        density: Float,
    ): Int {
        if (index < 0 || itemCount <= 0 || stripWidthPx <= 0) return 0
        val safeIndex = index.coerceAtMost(itemCount - 1)
        val itemStart = safeIndex * (itemSizePx(density) + itemGapPx(density))
        return itemStart - centerScrollX(safeIndex, itemCount, stripWidthPx, density)
    }

    @JvmStatic
    fun fadeAlpha(
        enabled: Boolean,
        visible: Boolean,
        hasTasks: Boolean,
        overviewProgress: Float,
    ): Float = if (!enabled || !visible || !hasTasks) {
        0f
    } else {
        overviewProgress.coerceIn(0f, 1f)
    }

    private fun dp(value: Int, density: Float): Int =
        (value * density.coerceAtLeast(0f) + 0.5f).toInt()
}
