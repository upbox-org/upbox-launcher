package app.upbox.style.model

/** One alpha keyframe in animation fraction space (0 = start, 1 = end). */
data class FolderAlphaKeyframe(
    val fraction: Float,
    val alpha: Float,
)

/** Alpha keyframes for a folder content icon during open or close. */
data class FolderAlphaAnimation(
    val keyframes: List<FolderAlphaKeyframe>,
)

/**
 * Exact geometry of an animated folder content icon at its final preview frame, in folder
 * content coordinates and in drag layer coordinates.
 */
data class FolderFinalIconGeometry(
    val xDistance: Float,
    val yDistance: Float,
    val iconScale: Float,
    val targetLeft: Float,
    val targetTop: Float,
    val targetSize: Float,
) {
    val targetRight: Float get() = targetLeft + targetSize
    val targetBottom: Float get() = targetTop + targetSize
}

/**
 * upbox: close and open animation policy for the custom folder preview styles.
 *
 * The static closed folder draws preview items in [FolderPreviewLayout] placements with index 0
 * on top (drawn last). The folder content animates real icon views instead, so this model defines
 * the matching alpha fades, backdrop fades, z-order and final-frame geometry shared by both
 * Android animation paths and their JVM tests.
 */
object FolderCloseAnimation {
    /** Hidden items finish fading out by this fraction of the close animation. */
    const val FADE_OUT_END_FRACTION = 0.35f

    /** Hidden items stay invisible until this fraction of the open animation. */
    const val FADE_IN_START_FRACTION = 0.55f

    /** Stack backdrops fade out early while opening and fade in smoothly while closing. */
    const val BACKDROP_FADE_OUT_END_FRACTION = 0.35f
    const val BACKDROP_FADE_IN_END_FRACTION = 0.65f

    /**
     * Number of items from [FolderPreviewLayout] that are actually drawn for [style].
     * Grid delegates to the stock layout and returns [count]; callers leave Grid untouched.
     */
    fun visiblePreviewCount(style: FolderPreviewStyle, count: Int): Int {
        if (count <= 0) return 0
        return when (style) {
            FolderPreviewStyle.GRID -> count
            FolderPreviewStyle.FIRST_APP -> minOf(count, 1)
            FolderPreviewStyle.STACK -> minOf(count, 3)
        }
    }

    /** True when [index] is a stock preview item that the custom style hides in the closed icon. */
    fun isHiddenPreviewItem(style: FolderPreviewStyle, index: Int, count: Int): Boolean =
        style != FolderPreviewStyle.GRID &&
            (index < 0 || index >= visiblePreviewCount(style, count))

    /**
     * Alpha keyframes for a custom style item, or null when the item stays fully opaque
     * (visible preview items and every Grid item).
     */
    fun alphaAnimation(
        style: FolderPreviewStyle,
        index: Int,
        count: Int,
        isOpening: Boolean,
    ): FolderAlphaAnimation? {
        if (style == FolderPreviewStyle.GRID || !isHiddenPreviewItem(style, index, count)) {
            return null
        }
        return if (isOpening) {
            FolderAlphaAnimation(
                listOf(
                    FolderAlphaKeyframe(0f, 0f),
                    FolderAlphaKeyframe(FADE_IN_START_FRACTION, 0f),
                    FolderAlphaKeyframe(1f, 1f),
                ),
            )
        } else {
            FolderAlphaAnimation(
                listOf(
                    FolderAlphaKeyframe(0f, 1f),
                    FolderAlphaKeyframe(FADE_OUT_END_FRACTION, 0f),
                    FolderAlphaKeyframe(1f, 0f),
                ),
            )
        }
    }

    /** Initial alpha applied before the animation starts. */
    fun initialAlpha(
        style: FolderPreviewStyle,
        index: Int,
        count: Int,
        isOpening: Boolean,
    ): Float = alphaAnimation(style, index, count, isOpening)?.keyframes?.first()?.alpha ?: 1f

    /** True when the Stack backdrop circle is drawn behind [index]. */
    fun drawsBackdrop(style: FolderPreviewStyle, index: Int, count: Int): Boolean =
        style == FolderPreviewStyle.STACK &&
            index >= 0 &&
            index < visiblePreviewCount(style, count)

    /**
     * Backdrop alpha keyframes for Stack preview items. First-app-only and Grid stay null.
     */
    fun backdropAnimation(
        style: FolderPreviewStyle,
        index: Int,
        count: Int,
        isOpening: Boolean,
    ): FolderAlphaAnimation? {
        if (!drawsBackdrop(style, index, count)) return null
        return if (isOpening) {
            FolderAlphaAnimation(
                listOf(
                    FolderAlphaKeyframe(0f, 1f),
                    FolderAlphaKeyframe(BACKDROP_FADE_OUT_END_FRACTION, 0f),
                    FolderAlphaKeyframe(1f, 0f),
                ),
            )
        } else {
            FolderAlphaAnimation(
                listOf(
                    FolderAlphaKeyframe(0f, 0f),
                    FolderAlphaKeyframe(BACKDROP_FADE_IN_END_FRACTION, 1f),
                    FolderAlphaKeyframe(1f, 1f),
                ),
            )
        }
    }

    /**
     * Draw priority for an item during a custom style animation. Higher draws later (in front).
     * Visible preview items are ordered front-to-back with index 0 in front, matching the
     * static preview; hidden items have priority 0 and are drawn behind them. Null means the
     * stock Grid drawing order.
     */
    fun drawPriority(style: FolderPreviewStyle, index: Int, count: Int): Int? {
        if (style == FolderPreviewStyle.GRID) return null
        val visible = visiblePreviewCount(style, count)
        if (index < 0 || index >= count) return 0
        return if (index < visible) visible - index else 0
    }

    /**
     * Child indices sorted from first drawn (back) to last drawn (front), or null for Grid.
     * Ties keep the original child order.
     */
    fun drawingOrder(style: FolderPreviewStyle, count: Int, indexes: List<Int>): List<Int>? {
        if (style == FolderPreviewStyle.GRID) return null
        return indexes.sortedWith(
            compareBy<Int> { drawPriority(style, it, count) ?: 0 }.thenBy { it },
        )
    }

    /**
     * Computes the view translation and scale that make an animated folder content icon cover
     * exactly the static [PreviewItemDrawingParams] rectangle described by [placement] on its
     * final frame.
     */
    fun finalIconTransform(
        placement: PreviewPlacement,
        basePreviewOffsetX: Float,
        basePreviewOffsetY: Float,
        intrinsicIconSize: Float,
        folderIconLeft: Float,
        folderIconTop: Float,
        scaleRelativeToDragLayer: Float,
        contentOriginDragLeft: Float,
        contentOriginDragTop: Float,
        contentScale: Float,
        viewLeftInContent: Float,
        viewTopInContent: Float,
        viewWidth: Float,
        viewPivotX: Float,
        viewPivotY: Float,
        iconPaddingTop: Float,
        iconSize: Float,
    ): FolderFinalIconGeometry {
        require(contentScale > 0f) { "contentScale must be positive" }
        require(iconSize > 0f) { "iconSize must be positive" }
        val targetLeft =
            folderIconLeft + scaleRelativeToDragLayer * (basePreviewOffsetX + placement.transX)
        val targetTop =
            folderIconTop + scaleRelativeToDragLayer * (basePreviewOffsetY + placement.transY)
        val targetSize = scaleRelativeToDragLayer * intrinsicIconSize * placement.scale
        val iconScale = targetSize / (iconSize * contentScale)
        val iconLeftLocal = (viewWidth - iconSize) / 2f
        val iconTopLocal = iconPaddingTop
        val renderedOffsetX = viewPivotX + (iconLeftLocal - viewPivotX) * iconScale
        val renderedOffsetY = viewPivotY + (iconTopLocal - viewPivotY) * iconScale
        val xDistance = (targetLeft - contentOriginDragLeft) / contentScale -
            viewLeftInContent - renderedOffsetX
        val yDistance = (targetTop - contentOriginDragTop) / contentScale -
            viewTopInContent - renderedOffsetY
        return FolderFinalIconGeometry(
            xDistance = xDistance,
            yDistance = yDistance,
            iconScale = iconScale,
            targetLeft = targetLeft,
            targetTop = targetTop,
            targetSize = targetSize,
        )
    }

    /** Style-based overload used by tests: computes [placement] with the same layout rule. */
    fun finalIconTransform(
        style: FolderPreviewStyle,
        index: Int,
        count: Int,
        availableSpace: Float,
        rtl: Boolean,
        basePreviewOffsetX: Float,
        basePreviewOffsetY: Float,
        intrinsicIconSize: Float,
        folderIconLeft: Float,
        folderIconTop: Float,
        scaleRelativeToDragLayer: Float,
        contentOriginDragLeft: Float,
        contentOriginDragTop: Float,
        contentScale: Float,
        viewLeftInContent: Float,
        viewTopInContent: Float,
        viewWidth: Float,
        viewPivotX: Float,
        viewPivotY: Float,
        iconPaddingTop: Float,
        iconSize: Float,
    ): FolderFinalIconGeometry? {
        val placement = FolderPreviewLayout.placement(
            style = style,
            index = index,
            count = count,
            availableSpace = availableSpace,
            intrinsicIconSize = intrinsicIconSize,
            rtl = rtl,
        ) ?: return null
        return finalIconTransform(
            placement = placement,
            basePreviewOffsetX = basePreviewOffsetX,
            basePreviewOffsetY = basePreviewOffsetY,
            intrinsicIconSize = intrinsicIconSize,
            folderIconLeft = folderIconLeft,
            folderIconTop = folderIconTop,
            scaleRelativeToDragLayer = scaleRelativeToDragLayer,
            contentOriginDragLeft = contentOriginDragLeft,
            contentOriginDragTop = contentOriginDragTop,
            contentScale = contentScale,
            viewLeftInContent = viewLeftInContent,
            viewTopInContent = viewTopInContent,
            viewWidth = viewWidth,
            viewPivotX = viewPivotX,
            viewPivotY = viewPivotY,
            iconPaddingTop = iconPaddingTop,
            iconSize = iconSize,
        )
    }
}
