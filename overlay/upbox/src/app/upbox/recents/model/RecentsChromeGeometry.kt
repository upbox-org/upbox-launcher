package app.upbox.recents.model

import kotlin.math.max
import kotlin.math.roundToInt

/** Vertical geometry of the Recents top chrome and card safe area in pixels. */
data class RecentsChromeMetrics(
    val infoBarTopPx: Int,
    val infoBarHeightPx: Int,
    val infoBarBottomPx: Int,
    val searchBarTopPx: Int,
    val searchBarHeightPx: Int,
    val searchBarBottomPx: Int,
    val contentTopPx: Int,
    val contentBottomPx: Int,
)

/** Result of fitting one task card into the safe area between top and bottom chrome. */
data class RecentsTaskFit(
    val scale: Float,
    val translationYPx: Float,
    val finalLeftPx: Int,
    val finalTopPx: Int,
    val finalRightPx: Int,
    val finalBottomPx: Int,
)

/**
 * Single source of truth for Recents overlay placement (info bar and search
 * bar) and the clear vertical area left for task cards.
 *
 * The info bar always sits below the status-bar inset plus 8 dp. The search
 * bar sits below it with a 6 dp gap (or at the same status-bar inset when the
 * info bar is hidden), and the task card area starts 8 dp below whichever top
 * element is lowest. The card area ends 8 dp above the action bar or icon
 * strip, whichever is higher, leaving room for one-handed clamping and
 * compact screens by fitting/scaling the task cards.
 */
object RecentsChromeGeometry {
    const val INFO_BAR_TOP_GAP_DP = 8
    const val SEARCH_BAR_HEIGHT_DP = 44
    const val SEARCH_BAR_HORIZONTAL_MARGIN_DP = 12
    const val SEARCH_BAR_GAP_AFTER_INFO_DP = 6
    const val CONTENT_TOP_GAP_DP = 8
    const val CONTENT_BOTTOM_GAP_DP = 8
    const val FALLBACK_ACTION_BAR_HEIGHT_DP = 120

    @JvmStatic
    fun dpToPx(dp: Int, density: Float): Int =
        (dp * density.coerceAtLeast(0f) + 0.5f).toInt()

    @JvmStatic
    fun infoBarTopPx(statusBarInsetPx: Int, density: Float): Int =
        statusBarInsetPx.coerceAtLeast(0) + dpToPx(INFO_BAR_TOP_GAP_DP, density)

    @JvmStatic
    fun infoBarHeightPx(
        style: RecentsInfoBarStyle,
        density: Float,
        measuredHeightPx: Int = 0,
    ): Int = if (measuredHeightPx > 0) {
        measuredHeightPx
    } else {
        dpToPx(RecentsInfoBarPolicy.preferredHeightDp(style), density)
    }

    @JvmStatic
    fun searchBarHeightPx(density: Float): Int =
        dpToPx(SEARCH_BAR_HEIGHT_DP, density)

    @JvmStatic
    fun searchBarLeftPx(insetLeftPx: Int, density: Float): Int =
        insetLeftPx.coerceAtLeast(0) + dpToPx(SEARCH_BAR_HORIZONTAL_MARGIN_DP, density)

    @JvmStatic
    fun searchBarRightMarginPx(insetRightPx: Int, density: Float): Int =
        insetRightPx.coerceAtLeast(0) + dpToPx(SEARCH_BAR_HORIZONTAL_MARGIN_DP, density)

    @JvmStatic
    fun searchBarTopPx(
        statusBarInsetPx: Int,
        density: Float,
        showInfoBar: Boolean,
        infoBarHeightPx: Int,
    ): Int {
        val base = infoBarTopPx(statusBarInsetPx, density)
        if (!showInfoBar) return base
        val infoBottom = base + infoBarHeightPx.coerceAtLeast(0)
        return max(base, infoBottom + dpToPx(SEARCH_BAR_GAP_AFTER_INFO_DP, density))
    }

    @JvmStatic
    fun chromeMetrics(
        statusBarInsetPx: Int,
        navBarInsetPx: Int,
        displayHeightPx: Int,
        density: Float,
        showInfoBar: Boolean,
        infoBarStyle: RecentsInfoBarStyle = RecentsInfoBarStyle.MINIMAL,
        infoBarMeasuredHeightPx: Int = 0,
        showSearchBar: Boolean = false,
        showIconStrip: Boolean = false,
        actionBarTopPx: Int = 0,
        actionBarTopMarginPx: Int = 0,
        actionBarHeightPx: Int = 0,
    ): RecentsChromeMetrics {
        val statusInset = statusBarInsetPx.coerceAtLeast(0)
        val height = displayHeightPx.coerceAtLeast(0)
        val navInset = navBarInsetPx.coerceAtLeast(0)

        val infoTop = if (showInfoBar) infoBarTopPx(statusInset, density) else 0
        val infoHeight = if (showInfoBar) {
            infoBarHeightPx(infoBarStyle, density, infoBarMeasuredHeightPx)
        } else {
            0
        }
        val infoBottom = if (showInfoBar) infoTop + infoHeight else 0

        val searchHeight = if (showSearchBar) searchBarHeightPx(density) else 0
        val searchTop = if (showSearchBar) {
            searchBarTopPx(
                statusBarInsetPx = statusInset,
                density = density,
                showInfoBar = showInfoBar,
                infoBarHeightPx = infoHeight,
            )
        } else {
            0
        }
        val searchBottom = if (showSearchBar) searchTop + searchHeight else 0

        val contentTop = when {
            showSearchBar -> searchBottom + dpToPx(CONTENT_TOP_GAP_DP, density)
            showInfoBar -> infoBottom + dpToPx(CONTENT_TOP_GAP_DP, density)
            else -> statusInset + dpToPx(CONTENT_TOP_GAP_DP, density)
        }

        val gap = dpToPx(CONTENT_BOTTOM_GAP_DP, density)
        val stripTop = if (showIconStrip) {
            RecentsIconStripPolicy.stripTopPx(height, density, navInset)
        } else {
            height
        }
        val stripClearance = if (showIconStrip) {
            RecentsIconStripPolicy.overlayCardClearancePx(true, density)
        } else {
            0
        }
        val contentBottom = if (actionBarTopPx > 0 && actionBarTopPx < height) {
            // Overlay content: stop above the measured action bar and strip.
            val actionLimit = actionBarTopPx - gap - stripClearance
            val stripLimit = if (showIconStrip) stripTop - gap - stripClearance else height
            minOf(actionLimit, stripLimit)
                .coerceAtLeast(contentTop + 1)
                .coerceAtMost(height)
        } else {
            // Stock card rect: reserve the action bar below the card and the
            // strip plus navigation inset below both.
            val safeEdge = if (showIconStrip) {
                minOf((height - navInset).coerceAtLeast(0), stripTop)
            } else {
                (height - navInset).coerceAtLeast(0)
            }
            (
                safeEdge -
                    gap -
                    actionBarTopMarginPx.coerceAtLeast(0) -
                    actionBarHeightPx.coerceAtLeast(0)
                ).coerceAtLeast(contentTop + 1).coerceAtMost(height)
        }

        return RecentsChromeMetrics(
            infoBarTopPx = infoTop,
            infoBarHeightPx = infoHeight,
            infoBarBottomPx = infoBottom,
            searchBarTopPx = searchTop,
            searchBarHeightPx = searchHeight,
            searchBarBottomPx = searchBottom,
            contentTopPx = contentTop,
            contentBottomPx = contentBottom,
        )
    }

    /**
     * Adjusts one upstream task rect once for the active Recents chrome and
     * optional phone taskbar clearance. Applying this to an already adjusted
     * rect returns the same bounds, so callers never drift by adjusting twice.
     */
    @JvmStatic
    fun adjustTaskRect(
        leftPx: Int,
        topPx: Int,
        rightPx: Int,
        bottomPx: Int,
        displayHeightPx: Int,
        statusBarInsetPx: Int,
        navBarInsetPx: Int,
        density: Float,
        taskbarClearancePx: Int = 0,
        showInfoBar: Boolean = false,
        infoBarStyle: RecentsInfoBarStyle = RecentsInfoBarStyle.MINIMAL,
        showSearchBar: Boolean = false,
        showIconStrip: Boolean = false,
        actionBarTopMarginPx: Int = 0,
        actionBarHeightPx: Int = 0,
    ): RecentsTaskFit {
        val shift = RecentsActionBarLayoutPolicy.taskShiftPx(
            displayHeightPx = displayHeightPx,
            taskBottomPx = bottomPx,
            actionsTopMarginPx = actionBarTopMarginPx,
            actionsHeightPx = actionBarHeightPx,
            taskbarClearancePx = taskbarClearancePx,
        )
        val bottomInset = max(navBarInsetPx.coerceAtLeast(0), taskbarClearancePx.coerceAtLeast(0))
        val metrics = chromeMetrics(
            statusBarInsetPx = statusBarInsetPx,
            navBarInsetPx = bottomInset,
            displayHeightPx = displayHeightPx,
            density = density,
            showInfoBar = showInfoBar,
            infoBarStyle = infoBarStyle,
            showSearchBar = showSearchBar,
            showIconStrip = showIconStrip,
            actionBarTopMarginPx = actionBarTopMarginPx,
            actionBarHeightPx = actionBarHeightPx,
        )
        return fitTaskRect(
            leftPx = leftPx,
            topPx = topPx - shift,
            rightPx = rightPx,
            bottomPx = bottomPx - shift,
            contentTopPx = metrics.contentTopPx,
            contentBottomPx = metrics.contentBottomPx,
        )
    }

    /**
     * Scales (only when the card is taller than the safe area) and translates
     * one task card so its final bounds stay strictly between [contentTopPx]
     * and [contentBottomPx]. Cards that already fit are left at scale 1 with
     * zero translation.
     */
    @JvmStatic
    fun fitTaskRect(
        leftPx: Int,
        topPx: Int,
        rightPx: Int,
        bottomPx: Int,
        contentTopPx: Int,
        contentBottomPx: Int,
        pivotYPx: Float = (topPx + bottomPx) / 2f,
    ): RecentsTaskFit {
        val width = (rightPx - leftPx).coerceAtLeast(1)
        val height = (bottomPx - topPx).coerceAtLeast(1)
        val topBound = contentTopPx
        val bottomBound = contentBottomPx.coerceAtLeast(topBound + 1)
        val available = (bottomBound - topBound).coerceAtLeast(1)

        val scale = if (height > available) available.toFloat() / height.toFloat() else 1f
        val pivot = pivotYPx
        val scaledTop = pivot + (topPx - pivot) * scale
        val scaledBottom = pivot + (bottomPx - pivot) * scale
        val scaledHeight = scaledBottom - scaledTop

        var translation = when {
            scaledHeight >= available - 0.5f -> topBound - scaledTop
            scaledTop < topBound -> topBound - scaledTop
            scaledBottom > bottomBound -> bottomBound - scaledBottom
            else -> 0f
        }
        var finalTop = (scaledTop + translation).roundToInt()
        var finalBottom = finalTop + (height * scale).roundToInt().coerceAtMost(available)
        if (finalTop < topBound) {
            val delta = topBound - finalTop
            finalTop += delta
            finalBottom += delta
        }
        if (finalBottom > bottomBound) {
            val delta = finalBottom - bottomBound
            finalTop -= delta
            finalBottom -= delta
        }
        if (finalTop < topBound) {
            translation += (topBound - finalTop).toFloat()
            finalTop = topBound
            finalBottom = minOf(finalBottom, bottomBound)
        }

        val centerX = (leftPx + rightPx) / 2f
        val halfWidth = (width * scale) / 2f
        val finalLeft = (centerX - halfWidth).roundToInt()
        val finalRight = (centerX + halfWidth).roundToInt()
        return RecentsTaskFit(
            scale = scale,
            translationYPx = translation,
            finalLeftPx = finalLeft,
            finalTopPx = finalTop,
            finalRightPx = finalRight,
            finalBottomPx = finalBottom,
        )
    }
}
