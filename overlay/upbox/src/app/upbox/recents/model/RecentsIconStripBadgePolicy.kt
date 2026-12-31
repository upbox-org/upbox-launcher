package app.upbox.recents.model

import app.upbox.style.model.BadgeGeometry
import app.upbox.style.model.BadgeShape
import kotlin.math.min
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
enum class RecentsStripBadgeSize(
    val storageKey: String,
    val numberHeightDp: Float,
    val dotHeightDp: Float,
) {
    SMALL("small", 11f, 7f),
    MEDIUM("medium", 13f, 9f),
    LARGE("large", 15f, 11f),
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
    val textSizePx: Float,
)

/**
 * Geometry for the lock mark and optional notification badge on one quick strip item.
 *
 * The item is a circle clipped by the strip pill. Every mark sits completely inside the safe
 * circle just inside the focus ring, so the item clip, strip pill and neighbour spacing never cut
 * it. The padlock is always at the bottom left and the notification badge at the top right,
 * also in RTL, because the launcher work-profile badge stays at the bottom right in RTL too.
 */
object RecentsIconStripBadgePolicy {
    const val LOCK_MARK_DP = 12f
    const val LOCK_INSIDE_ICON_DP = 3f
    const val SAFE_INSET_DP = 1.5f
    const val LOCK_CLEARANCE_DP = 0.25f
    /** Matches BaseIconFactory.getBadgeSizeForIconSize: ICON_BADGE_SCALE * icon size. */
    const val PROFILE_BADGE_SCALE = 0.444f

    @JvmStatic
    fun safeRadiusPx(itemSizePx: Float, density: Float): Float =
        (itemSizePx / 2f - SAFE_INSET_DP * density).coerceAtLeast(0f)

    /** Real launcher work-profile badge bounds at the bottom right of the strip icon. */
    @JvmStatic
    fun profileBadgeRectPx(itemSizePx: Float, iconSizePx: Float): StripRect {
        val icon = iconSizePx.toInt().toFloat()
        val badge = (PROFILE_BADGE_SCALE * iconSizePx.toInt()).toInt().toFloat()
        val left = (itemSizePx - icon) / 2f
        val top = left
        val right = left + icon
        val bottom = top + icon
        return StripRect(right - badge, bottom - badge, right, bottom)
    }

    @JvmStatic
    fun badgeHeightPx(
        mode: RecentsStripBadgeMode,
        size: RecentsStripBadgeSize,
        density: Float,
    ): Float {
        val heightDp = if (mode == RecentsStripBadgeMode.NUMBER) {
            size.numberHeightDp
        } else {
            size.dotHeightDp
        }
        return heightDp * density
    }

    @JvmStatic
    fun lockRectPx(
        itemSizePx: Float,
        iconSizePx: Float,
        density: Float,
        rtl: Boolean,
    ): StripRect {
        val size = LOCK_MARK_DP * density
        val margin = (itemSizePx - iconSizePx) / 2f + LOCK_INSIDE_ICON_DP * density
        // Android draws the profile badge at the bottom right even in RTL, so the padlock
        // always takes the free bottom left corner.
        val left = margin
        val top = itemSizePx - margin - size
        return StripRect(left, top, left + size, top + size)
    }

    @JvmStatic
    fun badgeMetrics(
        density: Float,
        mode: RecentsStripBadgeMode,
        size: RecentsStripBadgeSize,
        count: Int,
        shape: BadgeShape,
        measuredTextWidthPx: Float? = null,
    ): StripBadgeMetrics? {
        if (mode == RecentsStripBadgeMode.OFF || count <= 0) return null
        val showNumber = mode == RecentsStripBadgeMode.NUMBER
        val height = maxOf(badgeHeightPx(mode, size, density), 1f)
        val text = if (showNumber) BadgeGeometry.displayText(count) else ""
        val textSize = BadgeGeometry.textSize(height)
        val textWidth = if (showNumber) {
            measuredTextWidthPx ?: BadgeGeometry.estimatedTextWidth(text, textSize)
        } else {
            0f
        }
        val width = BadgeGeometry.width(shape, height, textWidth)
        return StripBadgeMetrics(showNumber, text, width, height, textSize)
    }

    /**
     * Places the badge at the top-end corner of the safe circle. A wide pill that no longer fits
     * with its top-right (or top-left) corner on the 45 degree point moves down slightly and
     * reaches further over the icon instead of shrinking its text.
     */
    @JvmStatic
    fun badgeRectPx(
        itemSizePx: Float,
        density: Float,
        rtl: Boolean,
        widthPx: Float,
        heightPx: Float,
        bottomLimitPx: Float = Float.MAX_VALUE,
    ): StripRect {
        val center = itemSizePx / 2f
        val radius = safeRadiusPx(itemSizePx, density)
        if (radius <= 0f) return StripRect(center, center, center, center)
        fun limit(distance: Float): Float =
            sqrt((radius * radius - distance * distance).coerceAtLeast(0f))
        val maxHalf = limit(widthPx / 2f)
        val neededForFit = heightPx / 2f
        val neededForBottom = if (bottomLimitPx < Float.MAX_VALUE / 2f) {
            center + heightPx - bottomLimitPx
        } else {
            0f
        }
        val neededY = maxOf(neededForFit, neededForBottom)
        // The widest possible y room is at the horizontal centre. Keep the badge as far to
        // the end as possible while still meeting the vertical requirement.
        val maxEndAtNeeded = if (neededY <= radius) {
            sqrt((radius * radius - neededY * neededY).coerceAtLeast(0f))
        } else {
            widthPx / 2f
        }
        val preferredEnd = radius / sqrt(2f)
        val lowerBound = (widthPx - radius).coerceAtLeast(0f)
        var endDistance = min(preferredEnd, maxEndAtNeeded).coerceAtLeast(lowerBound)
        // If the requested vertical room cannot be met at the end anchor, centre horizontally
        // (the largest y limit a rectangle of this width can have inside the circle).
        if (minOf(limit(endDistance), limit(widthPx - endDistance)) < neededY) {
            endDistance = (widthPx / 2f).coerceIn(lowerBound, radius)
        }
        val yLimit = minOf(limit(endDistance), limit(widthPx - endDistance)).coerceAtLeast(0f)
        val top = center - yLimit
        // The profile badge sits at bottom right even in RTL; the notification badge stays
        // at top right in both directions.
        val left = center + endDistance - widthPx
        return StripRect(left, top, left + widthPx, top + heightPx)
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
            density = density,
            mode = mode,
            size = size,
            count = count,
            shape = shape,
            measuredTextWidthPx = measuredTextWidthPx,
        )
        val badge = metrics?.let {
            badgeRectPx(
                itemSizePx = itemSizePx,
                density = density,
                rtl = rtl,
                widthPx = it.widthPx,
                heightPx = it.heightPx,
                bottomLimitPx = lock?.let { it.top - LOCK_CLEARANCE_DP * density }
                    ?: Float.MAX_VALUE,
            )
        }
        return StripLayout(lock, badge, metrics)
    }

    data class StripLayout(
        val lock: StripRect?,
        val badge: StripRect?,
        val metrics: StripBadgeMetrics?,
    )
}
