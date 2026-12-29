package app.upbox.style.model

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Covered share (0 to 1) of an item's way after a share (0 to 1) of its travel time. */
fun interface FolderMotionEasing {
    fun at(share: Float): Float
}

/** The spring of the stock folder animation (stiffness 380, damping 0.8), ending exactly at 1. */
object FolderSpringEasing : FolderMotionEasing {
    const val STIFFNESS = 380f
    const val DAMPING_RATIO = 0.8f

    /** Time in which the stock spring comes to rest. */
    private const val SETTLE_SECONDS = 0.45f

    private val decay = DAMPING_RATIO * sqrt(STIFFNESS)
    private val frequency = sqrt(STIFFNESS * (1 - DAMPING_RATIO * DAMPING_RATIO))
    private val remainder = 1f - spring(1f)

    override fun at(share: Float): Float = spring(share) + remainder * share

    private fun spring(share: Float): Float {
        val time = share * SETTLE_SECONDS
        val swing = cos(frequency * time) + decay / frequency * sin(frequency * time)
        return 1 - exp(-decay * time) * swing
    }
}

/**
 * Turns the icon center and size that [FolderMotion] computes in drag layer pixels into scale and
 * translation of the icon view, which lives in the scaled folder content and scales around its
 * own pivot. Both axes work the same way.
 */
object FolderIconTransform {
    @JvmStatic
    fun scale(size: Float, iconSize: Float, contentScale: Float): Float =
        size / (iconSize * contentScale)

    /**
     * @param center wanted icon center in the drag layer
     * @param origin drag layer position of the content origin
     * @param pivot resting position of the view pivot in the content
     * @param arm distance from the pivot to the icon center inside the unscaled view
     * @param scale result of [scale]
     */
    @JvmStatic
    fun translation(
        center: Float,
        origin: Float,
        contentScale: Float,
        pivot: Float,
        arm: Float,
        scale: Float,
    ): Float = (center - origin) / contentScale - pivot - arm * scale
}

/**
 * upbox: how folder items travel between the closed preview and the open grid for the custom
 * preview styles. The stock Grid keeps its own animation.
 *
 * Items are numbered in deck order: first the [visible] items of the closed preview, front item 0,
 * then the items it hides. Every item has its own [progress] from 0 (closed preview) to 1 (open
 * cell). The cells travel with the folder box while it grows or shrinks, so an item that still
 * waits for its turn never leaves the folder. Hidden items share one waiting place behind a
 * visible item. Closing runs the same way back with mirrored delays.
 *
 * Coordinates are drag layer pixels and describe icon centers. All arrays are allocated once per
 * animation; [update] only writes into them.
 */
sealed class FolderMotion(
    style: FolderPreviewStyle,
    val count: Int,
    previewCount: Int,
    rtl: Boolean,
    private val opening: Boolean,
    private val easing: FolderMotionEasing,
) {
    /** Number of items that the closed preview draws. */
    val visible: Int = min(count, FolderPreviewLayout.visibleCount(style, previewCount))

    val centerX = FloatArray(count)
    val centerY = FloatArray(count)
    val size = FloatArray(count)
    val alpha = FloatArray(count)

    /** 0 in the closed preview, 1 in the open cell, slightly more while the spring overshoots. */
    val progress = FloatArray(count)

    /** Item numbers from back to front. It stays the same for the whole animation. */
    val drawOrder = IntArray(count)

    /** Waiting time of every item when the folder opens, in milliseconds. */
    protected val openDelays = FloatArray(count)

    /** Waiting time of the last item, in milliseconds. */
    var stagger = 0f
        protected set

    /** Icon centers of the open cells. */
    protected val cellX = FloatArray(count)
    protected val cellY = FloatArray(count)
    private val iconSizes = FloatArray(count)

    // Preview slots as shares of the preview box.
    private val slotX = FloatArray(visible)
    private val slotY = FloatArray(visible)
    private val slotSize = FloatArray(visible)

    protected var previewSize = 0f
        private set
    private var previewLeft = 0f
    private var previewTop = 0f
    private var folderLeft = 0f
    private var folderTop = 0f
    private var folderWidth = 0f
    private var folderHeight = 0f

    // Folder box on its way between the closed icon and the open folder.
    private var open = 0f
    private var boxLeft = 0f
    private var boxTop = 0f
    private var boxWidth = 0f
    private var boxHeight = 0f

    // Waiting place of the item that is being placed.
    protected var waitX = 0f
    protected var waitY = 0f
    protected var waitSize = 0f

    init {
        for (i in 0 until visible) {
            val slot = FolderPreviewLayout.placement(style, i, previewCount, 1f, 1f, rtl) ?: continue
            slotX[i] = slot.transX + slot.scale / 2f
            slotY[i] = slot.transY + slot.scale / 2f
            slotSize[i] = slot.scale
        }
    }

    /** Sets the box in which the closed folder icon draws its preview. */
    fun setPreview(left: Float, top: Float, size: Float) {
        previewLeft = left
        previewTop = top
        previewSize = size
    }

    /** Sets the bounds of the open folder. */
    fun setFolder(left: Float, top: Float, width: Float, height: Float) {
        folderLeft = left
        folderTop = top
        folderWidth = width
        folderHeight = height
    }

    /** Sets where the icon of [index] is centered in the open folder. */
    fun setCell(index: Int, centerX: Float, centerY: Float, iconSize: Float) {
        cellX[index] = centerX
        cellY[index] = centerY
        iconSizes[index] = iconSize
    }

    /** Computes delays and drawing order; call it after the cells were set. */
    abstract fun arrange()

    /** Waiting time of [index] in milliseconds for the current direction. */
    open fun delay(index: Int): Float =
        if (opening) openDelays[index] else stagger - openDelays[index]

    /** Moves the shared waiting place of the hidden items; all visible items are placed already. */
    protected abstract fun updateHiddenPlace()

    /** Progress of the item whose departure uncovers hidden item [index]. */
    protected abstract fun uncovered(index: Int): Float

    /**
     * Places all items for one point in time.
     *
     * @param folderProgress 0 when the folder box is the closed icon, 1 when it is fully open
     * @param contentScale current scale of the folder content
     */
    fun update(elapsedMs: Float, durationMs: Float, folderProgress: Float, contentScale: Float) {
        // Very short folder animations get a shorter stagger, so that every item can still travel.
        val squeeze = if (stagger > 0f) min(1f, durationMs * MAX_STAGGER_SHARE / stagger) else 1f
        val travelMs = max(1f, durationMs - stagger * squeeze)
        for (i in 0 until count) {
            val share = ((elapsedMs - delay(i) * squeeze) / travelMs).coerceIn(0f, 1f)
            val moved = easing.at(share)
            val own = if (opening) moved else 1f - moved
            // A hidden item must not swing past the item that covers it.
            progress[i] = if (i < visible) own else max(0f, own)
        }

        open = folderProgress.coerceIn(0f, 1f)
        boxLeft = mix(previewLeft, folderLeft, open)
        boxTop = mix(previewTop, folderTop, open)
        boxWidth = mix(previewSize, folderWidth, open)
        boxHeight = mix(previewSize, folderHeight, open)
        for (i in 0 until count) {
            if (i < visible) {
                waitSize = previewSize * slotSize[i]
                waitX = previewLeft + previewSize * slotX[i]
                waitY = previewTop + previewSize * slotY[i]
                alpha[i] = 1f
            } else {
                if (i == visible) updateHiddenPlace()
                alpha[i] = ramp(uncovered(i), 0f, UNCOVER_END)
            }
            // The dock and screen edges can move the folder box away from the closed icon, and the
            // first app can still be on its way from another page. The waiting place then travels
            // with the box edge, so that no item is cut off there.
            waitX = inside(waitX, boxLeft, boxWidth, waitSize)
            waitY = inside(waitY, boxTop, boxHeight, waitSize)
            val x = boxLeft + (cellX[i] - folderLeft) / folderWidth * boxWidth
            val y = boxTop + (cellY[i] - folderTop) / folderHeight * boxHeight
            centerX[i] = mix(waitX, x, progress[i])
            centerY[i] = mix(waitY, y, progress[i])
            size[i] = mix(waitSize, iconSizes[i] * contentScale, progress[i])
        }
    }

    /**
     * Part of the visible item [index] that the folder outline must not cut off. The closed preview
     * is not clipped to the shape of its icon, and a heart or a diamond leaves much of an item
     * outside. So the item stays whole until the folder has grown around it, but it never shows up
     * beside the folder box.
     *
     * @param bounds receives left, top, right and bottom
     * @return false if the outline alone clips the item
     */
    fun uncutPart(index: Int, bounds: FloatArray): Boolean {
        val half = size[index] / 2f * (1f - ramp(open, UNCUT_UNTIL, UNCUT_END))
        bounds[0] = max(boxLeft, centerX[index] - half)
        bounds[1] = max(boxTop, centerY[index] - half)
        bounds[2] = min(boxLeft + boxWidth, centerX[index] + half)
        bounds[3] = min(boxTop + boxHeight, centerY[index] + half)
        return bounds[0] < bounds[2] && bounds[1] < bounds[3]
    }

    /** Opacity of the label and scale of the app badge, which the closed preview does not have. */
    fun detail(index: Int): Float = ramp(progress[index], DETAIL_START, DETAIL_END)

    /** Opacity of the disc that the closed preview draws behind [index]. */
    open fun backdrop(index: Int): Float = 0f

    protected fun ramp(value: Float, start: Float, end: Float): Float =
        ((value - start) / (end - start)).coerceIn(0f, 1f)

    private fun mix(from: Float, to: Float, share: Float): Float = from + (to - from) * share

    private fun inside(center: Float, start: Float, length: Float, size: Float): Float =
        max(start + size / 2f, min(center, start + length - size / 2f))

    companion object {
        /** Longest wait between the first and the last item, no matter how many items there are. */
        const val MAX_STAGGER_MS = 80f

        /** Largest share of the folder animation that may be spent on waiting. */
        const val MAX_STAGGER_SHARE = 0.35f

        /** Hidden items are fully opaque once their cover made this share of its way. */
        const val UNCOVER_END = 0.04f

        // Folder progress from which on the outline clips the items of the closed preview.
        private const val UNCUT_UNTIL = 0.3f
        const val UNCUT_END = 0.6f

        private const val DETAIL_START = 0.7f
        private const val DETAIL_END = 1f

        /**
         * @param count number of items that take part, visible preview items first
         * @param previewCount number of stock preview items, which selects the preview layout
         * @return null for the stock Grid
         */
        @JvmStatic
        fun create(
            style: FolderPreviewStyle,
            count: Int,
            previewCount: Int,
            rtl: Boolean,
            opening: Boolean,
            easing: FolderMotionEasing,
        ): FolderMotion? = when (style) {
            FolderPreviewStyle.GRID -> null
            FolderPreviewStyle.STACK -> StackMotion(count, previewCount, rtl, opening, easing)
            FolderPreviewStyle.FIRST_APP -> FirstAppMotion(count, previewCount, rtl, opening, easing)
        }
    }
}

/**
 * A deck of cards that is dealt from front to back. The hidden cards lie under the rearmost visible
 * card and leave one after the other. Closing collects the deck from the last card to the first.
 */
class StackMotion(
    count: Int,
    previewCount: Int,
    rtl: Boolean,
    opening: Boolean,
    easing: FolderMotionEasing,
) : FolderMotion(FolderPreviewStyle.STACK, count, previewCount, rtl, opening, easing) {

    override fun arrange() {
        val steps = count - 1
        stagger = min(STEP_MS * steps, MAX_STAGGER_MS)
        for (i in 0 until count) {
            openDelays[i] = if (steps > 0) stagger * i / steps else 0f
            drawOrder[i] = steps - i
        }
    }

    /** Position of the rear card, which was placed last; slightly smaller to stay covered. */
    override fun updateHiddenPlace() {
        waitSize = previewSize * HIDDEN_CARD_SIZE
    }

    override fun uncovered(index: Int): Float = progress[index - 1]

    override fun backdrop(index: Int): Float =
        if (index < visible) 1f - ramp(progress[index], 0f, BACKDROP_END) else 0f

    companion object {
        /** Wait between two cards as long as the deck is small. */
        const val STEP_MS = 20f

        /** Size of the hidden cards as a share of the preview box; the rear card has 0.56. */
        const val HIDDEN_CARD_SIZE = 0.5f

        private const val BACKDROP_END = 0.35f
    }
}

/**
 * The first app travels alone between its large preview and its cell. All other items ride along
 * behind it, come out from there and push apart, items next to the first app first. Closing pulls
 * them back behind it.
 */
class FirstAppMotion(
    count: Int,
    previewCount: Int,
    rtl: Boolean,
    opening: Boolean,
    easing: FolderMotionEasing,
) : FolderMotion(FolderPreviewStyle.FIRST_APP, count, previewCount, rtl, opening, easing) {

    override fun arrange() {
        val distances = FloatArray(count) { hypot(cellX[it] - cellX[0], cellY[it] - cellY[0]) }
        val others = (1 until count).sortedBy { distances[it] }
        val nearest = if (others.isEmpty()) 0f else distances[others.first()]
        val farthest = if (others.isEmpty()) 0f else distances[others.last()]
        stagger = 0f
        openDelays[0] = 0f
        for (i in others) {
            openDelays[i] =
                if (farthest > 0f) MAX_STAGGER_MS * (distances[i] - nearest) / farthest else 0f
            stagger = max(stagger, openDelays[i])
        }
        // Near items pass over far ones and the first app stays on top of all.
        for (position in others.indices) {
            drawOrder[position] = others[others.lastIndex - position]
        }
        drawOrder[count - 1] = 0
    }

    /** The first app leads in both directions; the others follow it. */
    override fun delay(index: Int): Float = if (index == 0) 0f else super.delay(index)

    override fun updateHiddenPlace() {
        waitX = centerX[0]
        waitY = centerY[0]
        waitSize = size[0] * HIDDEN_SIZE
    }

    override fun uncovered(index: Int): Float = progress[index]

    companion object {
        /** Size of an item behind the first app as a share of the first app. */
        const val HIDDEN_SIZE = 0.6f
    }
}
