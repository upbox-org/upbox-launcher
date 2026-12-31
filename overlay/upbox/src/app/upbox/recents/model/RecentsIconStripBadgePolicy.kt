package app.upbox.recents.model

import app.upbox.style.model.BadgeGeometry
import app.upbox.style.model.BadgeShape
import kotlin.math.sqrt

/** Badge content shown on the quick strip icons. */
enum class RecentsStripBadgeMode(val storageKey: String) {
    OFF("off"),
    DOT("dot"),
    NUMBER("number"),
    ;

    companion object {
        val DEFAULT = OFF

        @JvmStatic
        fun fromStorageKey(value: String?): RecentsStripBadgeMode =
            entries.firstOrNull { it.storageKey == value } ?: DEFAULT
    }
}

/** Badge size on the quick strip icons; independent of the small strip icons. */
enum class RecentsStripBadgeSize(val storageKey: String, val scale: Float) {
    SMALL("small", 0.85f),
    MEDIUM("medium", 1.0f),
    LARGE("large", 1.15f),
    ;

    companion object {
        val DEFAULT = SMALL

        @JvmStatic
        fun fromStorageKey(value: String?): RecentsStripBadgeSize =
            entries.firstOrNull { it.storageKey == value } ?: DEFAULT
    }
}

/** Axis-aligned rectangle in item coordinates, in pixels. */
data class StripRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f

    fun cornerDistanceFrom(cx: Float, cy: Float): Float {
        val dx = maxOf(kotlin.math.abs(left - cx), kotlin.math.abs(right - cx))
        val dy = maxOf(kotlin.math.abs(top - cy), kotlin.math.abs(bottom - cy))
        return sqrt(dx * dx + dy * dy)
    }

    fun insideCircle(cx: Float, cy: Float, radius: Float): Boolean {
        val dxLeft = left - cx
        val dxRight = right - cx
        val dyTop = top - cy
        val dyBottom = bottom - cy
        val largest = maxOf(dxLeft * dxLeft, dxRight * dxRight) +
            maxOf(dyTop * dyTop, dyBottom * dyBottom)
        return sqrt(largest) <= radius + 0.01f
    }

    fun intersects(other: StripRect): Boolean =
        left < other.right && other.left < right && top < other.bottom && other.top < bottom
}

data class StripBadgeMetrics(
    val showNumber: Boolean,
    val text: String,
    val widthPx: Float,
    val heightPx: Float,
)

/**
 * Geometry for the lock mark and optional notification badge on one quick strip item.
 *
 * The item is a circle clipped by the strip pill. Every mark sits completely inside the safe
 * circle just inside the focus ring, so the item clip, strip pill and neighbour spacing never cut
 * it. Badges follow the home style geometry and the end edge mirrors in RTL.
 */
object RecentsIconStripBadgePolicy {
    const val LOCK_MARK_DP = 12f
    const val LOCK_INSIDE_ICON_DP = 3f
    const val SAFE_INSET_DP = 1.5f

    @JvmStatic
    fun safeRadiusPx(itemSizePx: Float, density: Float): Float =
        (itemSizePx / 2f - SAFE_INSET_DP * density).coerceAtLeast(0f)

    @JvmStatic
    fun maxSidePx(itemSizePx: Float, density: Float): Float =
        safeRadiusPx(itemSizePx, density) * sqrt(2f)

    @JvmStatic
    fun lockRectPx(
        itemSizePx: Float,
        iconSizePx: Float,
        density: Float,
        rtl: Boolean,
    ): StripRect {
        val size = LOCK_MARK_DP * density
        val margin = (itemSizePx - iconSizePx) / 2f + LOCK_INSIDE_ICON_DP * density
        val left = if (rtl) margin else itemSizePx - margin - size
        val top = itemSizePx - margin - size
        return StripRect(left, top, left + size, top + size)
    }

    @JvmStatic
    fun badgeMetrics(
        iconSizePx: Float,
        mode: RecentsStripBadgeMode,
        size: RecentsStripBadgeSize,
        count: Int,
        shape: BadgeShape,
        measuredTextWidthPx: Float? = null,
        maxSidePx: Float = Float.MAX_VALUE,
    ): StripBadgeMetrics? {
        if (mode == RecentsStripBadgeMode.OFF || count <= 0) return null
        val showNumber = mode == RecentsStripBadgeMode.NUMBER
        var height = iconSizePx *
            BadgeGeometry.heightFactor(showNumber) *
            size.scale
        height = maxOf(height, 1f)
        val text = if (showNumber) BadgeGeometry.displayText(count) else ""
        val textWidth = if (showNumber) {
            measuredTextWidthPx
                ?: BadgeGeometry.estimatedTextWidth(text, BadgeGeometry.textSize(height))
        } else {
            0f
        }
        var width = BadgeGeometry.width(shape, height, textWidth)
        if (maxSidePx > 0f) {
            val fit = minOf(1f, maxSidePx / width, maxSidePx / height)
            if (fit < 1f) {
                width *= fit
                height *= fit
            }
        }
        return StripBadgeMetrics(showNumber, text, width, height)
    }

    /**
     * Places the badge with its top and end corner on the safe circle's diagonal. That is the
     * outermost top-end point that still keeps the whole badge inside the circle.
     */
    @JvmStatic
    fun badgeRectPx(
        itemSizePx: Float,
        density: Float,
        rtl: Boolean,
        widthPx: Float,
        heightPx: Float,
    ): StripRect {
        val center = itemSizePx / 2f
        val radius = safeRadiusPx(itemSizePx, density)
        val offset = radius / sqrt(2f)
        val top = center - offset
        val end = if (rtl) center - offset else center + offset
        val left = if (rtl) end else end - widthPx
        val right = if (rtl) end + widthPx else end
        return StripRect(left, top, right, top + heightPx)
    }

    /** Both marks of one item; null badge when the badge is off or there is nothing to show. */
    @JvmStatic
    fun layout(
        itemSizePx: Float,
        iconSizePx: Float,
        density: Float,
        rtl: Boolean,
        mode: RecentsStripBadgeMode,
        size: RecentsStripBadgeSize,
        count: Int,
        shape: BadgeShape,
        measuredTextWidthPx: Float? = null,
        showLock: Boolean = true,
    ): StripLayout {
        val lock = if (showLock) lockRectPx(itemSizePx, iconSizePx, density, rtl) else null
        val metrics = badgeMetrics(
            iconSizePx = iconSizePx,
            mode = mode,
            size = size,
            count = count,
            shape = shape,
            measuredTextWidthPx = measuredTextWidthPx,
            maxSidePx = maxSidePx(itemSizePx, density),
        )
        val badge = metrics?.let {
            badgeRectPx(itemSizePx, density, rtl, it.widthPx, it.heightPx)
        }
        return StripLayout(lock, badge, metrics)
    }

    data class StripLayout(
        val lock: StripRect?,
        val badge: StripRect?,
        val metrics: StripBadgeMetrics?,
    )
}
