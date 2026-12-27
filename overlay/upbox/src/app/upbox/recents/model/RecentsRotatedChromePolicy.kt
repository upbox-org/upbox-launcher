package app.upbox.recents.model

import kotlin.math.max

/** How the Recents content is turned relative to the launcher layout. */
enum class RecentsContentRotation(val degrees: Float) {
    /** Cards, launcher layout and display share one orientation. */
    NATURAL(0f),

    /** The app was in ROTATION_90: the display top is the right launcher edge. */
    LANDSCAPE(90f),

    /** The app was in ROTATION_270: the display top is the left launcher edge. */
    SEASCAPE(270f),
    ;

    val isRotated: Boolean get() = this != NATURAL
}

/**
 * Horizontal launcher coordinates of the Recents chrome while the content is
 * rotated. The bars run along the upper and lower long edge of the display,
 * so the card band between them never touches a bar, even while scrolling.
 */
data class RecentsRotatedChrome(
    val infoBarCenterXPx: Float,
    val iconStripCenterXPx: Float,
    val contentLeftPx: Int,
    val contentRightPx: Int,
)

/**
 * Pure rules for Recents opened from a landscape app while Launcher itself
 * stays in portrait. The launcher layout is then turned by 90 degrees on the
 * display, while the search bar lives in a separate window in display
 * coordinates, so the search bar has no valid place and is hidden.
 */
object RecentsRotatedChromePolicy {
    @JvmStatic
    fun rotationFor(layoutNaturalToLauncher: Boolean, degreesRotated: Float): RecentsContentRotation =
        when {
            layoutNaturalToLauncher -> RecentsContentRotation.NATURAL
            degreesRotated == RecentsContentRotation.SEASCAPE.degrees -> RecentsContentRotation.SEASCAPE
            else -> RecentsContentRotation.LANDSCAPE
        }

    /**
     * The launcher window and the display disagree about portrait and landscape,
     * for example while the display still turns back to the launcher orientation.
     */
    @JvmStatic
    fun windowMatchesDisplay(
        windowWidthPx: Int,
        windowHeightPx: Int,
        displayWidthPx: Int,
        displayHeightPx: Int,
    ): Boolean {
        if (windowWidthPx <= 0 || windowHeightPx <= 0) return true
        if (displayWidthPx <= 0 || displayHeightPx <= 0) return true
        return (windowWidthPx > windowHeightPx) == (displayWidthPx > displayHeightPx)
    }

    /** The search bar needs upright content in a window that matches the display. */
    @JvmStatic
    fun showSearchBar(
        enabled: Boolean,
        rotation: RecentsContentRotation,
        windowMatchesDisplay: Boolean = true,
    ): Boolean = enabled && !rotation.isRotated && windowMatchesDisplay

    /** One-handed reach moves cards down, an axis that only exists for upright content. */
    @JvmStatic
    fun allowsOneHandedOffset(rotation: RecentsContentRotation): Boolean = !rotation.isRotated

    /**
     * The action bar sits below upright cards only. It is hidden while rotated,
     * and tablets place it independently of the task size.
     */
    @JvmStatic
    fun isActionBarStale(
        rotation: RecentsContentRotation,
        isTablet: Boolean,
        taskSizeKnown: Boolean,
        currentBottomMarginPx: Int,
        expectedBottomMarginPx: Int,
    ): Boolean = !rotation.isRotated && !isTablet && taskSizeKnown &&
        currentBottomMarginPx != expectedBottomMarginPx

    /**
     * Side margins that center a bar between unequal side insets. FrameLayout
     * shifts a centered child by the full margin, so half of each inset is right.
     */
    @JvmStatic
    fun centeringMarginPx(sideInsetPx: Int): Int = sideInsetPx.coerceAtLeast(0) / 2

    /**
     * Places the bars for rotated content. [displayTopInsetPx] and
     * [displayBottomInsetPx] are the system bar insets as the user sees them,
     * [launcherWidthPx] is the short side of the display.
     */
    @JvmStatic
    fun layout(
        rotation: RecentsContentRotation,
        launcherWidthPx: Int,
        displayTopInsetPx: Int,
        displayBottomInsetPx: Int,
        density: Float,
        showInfoBar: Boolean,
        infoBarHeightPx: Int,
        showIconStrip: Boolean,
    ): RecentsRotatedChrome {
        val width = launcherWidthPx.coerceAtLeast(1)
        val infoTop = RecentsChromeGeometry.infoBarTopPx(displayTopInsetPx, density)
        val infoHeight = infoBarHeightPx.coerceAtLeast(0)
        val stripBottom = RecentsIconStripPolicy.bottomMarginPx(density, displayBottomInsetPx)
        val stripHeight = RecentsIconStripPolicy.heightPx(density)
        val topGap = RecentsChromeGeometry.dpToPx(RecentsChromeGeometry.CONTENT_TOP_GAP_DP, density)
        val bottomGap =
            RecentsChromeGeometry.dpToPx(RecentsChromeGeometry.CONTENT_BOTTOM_GAP_DP, density)

        // Distances from the display top and the display bottom.
        val contentTop = if (showInfoBar) infoTop + infoHeight + topGap else infoTop
        val contentBottom = if (showIconStrip) {
            stripBottom + stripHeight + bottomGap
        } else {
            displayBottomInsetPx.coerceAtLeast(0) + bottomGap
        }
        val infoCenter = infoTop + infoHeight / 2f
        val stripCenter = stripBottom + stripHeight / 2f

        val topIsLeft = rotation == RecentsContentRotation.SEASCAPE
        val left = if (topIsLeft) contentTop else contentBottom
        val right = width - if (topIsLeft) contentBottom else contentTop
        return RecentsRotatedChrome(
            infoBarCenterXPx = if (topIsLeft) infoCenter else width - infoCenter,
            iconStripCenterXPx = if (topIsLeft) width - stripCenter else stripCenter,
            contentLeftPx = left,
            contentRightPx = max(right, left + 1),
        )
    }

    /**
     * Fits one task rect between the bars of rotated content. The page axis is
     * vertical here, so only the horizontal axis is limited and the card keeps
     * its aspect ratio and its vertical center.
     */
    @JvmStatic
    fun fitTaskRect(
        leftPx: Int,
        topPx: Int,
        rightPx: Int,
        bottomPx: Int,
        chrome: RecentsRotatedChrome,
    ): RecentsTaskFit {
        val turned = RecentsChromeGeometry.fitTaskRect(
            leftPx = topPx,
            topPx = leftPx,
            rightPx = bottomPx,
            bottomPx = rightPx,
            contentTopPx = chrome.contentLeftPx,
            contentBottomPx = chrome.contentRightPx,
        )
        return turned.copy(
            translationYPx = 0f,
            finalLeftPx = turned.finalTopPx,
            finalTopPx = turned.finalLeftPx,
            finalRightPx = turned.finalBottomPx,
            finalBottomPx = turned.finalRightPx,
        )
    }
}
