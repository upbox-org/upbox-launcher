package app.upbox.recents

import app.upbox.recents.model.RecentsStripBadgeMode
import app.upbox.recents.model.RecentsIconStripBadgePolicy
import app.upbox.recents.model.RecentsStripBadgeSize
import app.upbox.recents.model.RecentsIconStripPolicy
import app.upbox.recents.model.RecentsStripPillGeometry
import app.upbox.style.model.BadgeShape
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecentsIconStripBadgePolicyTest {

    private val densities = listOf(1f, 1.5f, 2f, 2.625f, 3f)

    @Test
    fun `legacy lock dot was cut by the rounded item`() {
        for (density in densities) {
            val item = RecentsIconStripPolicy.itemSizePx(density).toFloat()
            val safe = RecentsIconStripBadgePolicy.safeRadiusPx(item, density)
            val size = 9f * density
            val oldLeft = item - 2f * density - size
            val oldTop = 2f * density
            val old = app.upbox.recents.model.StripRect(
                oldLeft,
                oldTop,
                oldLeft + size,
                oldTop + size,
            )
            assertFalse(
                old.insideCircle(item / 2f, item / 2f, safe),
                "the old TOP|END amber dot must be outside the visible circle at density $density",
            )
        }
    }

    @Test
    fun `padlock is fully visible in both directions and inside the pill`() {
        for (density in densities) {
            val item = RecentsIconStripPolicy.itemSizePx(density).toFloat()
            val icon = RecentsIconStripPolicy.itemIconPx(density).toFloat()
            val radius = RecentsIconStripBadgePolicy.safeRadiusPx(item, density)
            val pill = RecentsStripPillGeometry.pillFor(3, density)
            for (rtl in listOf(false, true)) {
                val lock = RecentsIconStripBadgePolicy.lockRectPx(item, icon, density, rtl)
                assertTrue(lock.left >= 0f && lock.top >= 0f, "padlock inside item at $density rtl=$rtl")
                assertTrue(lock.right <= item && lock.bottom <= item, "padlock inside item bounds")
                assertTrue(lock.insideCircle(item / 2f, item / 2f, radius), "padlock inside circle")
                if (!rtl) {
                    assertTrue(lock.centerX > item / 2f, "padlock at end (right) in LTR")
                    assertTrue(lock.centerY > item / 2f, "padlock at bottom")
                } else {
                    assertTrue(lock.centerX < item / 2f, "padlock at end (left) in RTL")
                }
                val centerX = RecentsStripPillGeometry.itemCenterX(0, density)
                val centerY = RecentsStripPillGeometry.itemCenterY(density)
                val shifted = lock.copy(
                    left = lock.left - item / 2f + centerX,
                    right = lock.right - item / 2f + centerX,
                    top = lock.top - item / 2f + centerY,
                    bottom = lock.bottom - item / 2f + centerY,
                )
                assertTrue(shifted.insideCircle(item / 2f + (centerX - item / 2f), centerY, radius))
                assertTrue(
                    pill.containsCircle(item / 2f + (centerX - item / 2f), centerY, radius),
                    "safe circle of first item is inside the pill at density $density",
                )
            }
        }
    }

    @Test
    fun `badge rectangle stays inside the safe circle and away from the padlock`() {
        for (density in densities) {
            val item = RecentsIconStripPolicy.itemSizePx(density).toFloat()
            val icon = RecentsIconStripPolicy.itemIconPx(density).toFloat()
            val radius = RecentsIconStripBadgePolicy.safeRadiusPx(item, density)
            for (size in RecentsStripBadgeSize.entries) {
                for (shape in BadgeShape.entries) {
                    for (count in listOf(1, 12, 99, 120)) {
                        for (mode in listOf(RecentsStripBadgeMode.DOT, RecentsStripBadgeMode.NUMBER)) {
                            for (rtl in listOf(false, true)) {
                                val layout = RecentsIconStripBadgePolicy.layout(
                                    itemSizePx = item,
                                    iconSizePx = icon,
                                    density = density,
                                    rtl = rtl,
                                    mode = mode,
                                    size = size,
                                    count = count,
                                    shape = shape,
                                )
                                val badge = layout.badge
                                assertNotNull(badge, "badge $mode $size $shape $count")
                                assertTrue(
                                    badge.insideCircle(item / 2f, item / 2f, radius),
                                    "badge inside safe circle: density=$density size=$size shape=$shape count=$count mode=$mode rtl=$rtl",
                                )
                                assertTrue(badge.left >= 0f && badge.right <= item)
                                assertTrue(badge.top >= 0f && badge.bottom <= item)
                                if (!rtl) {
                                    assertTrue(badge.centerX > item / 2f, "badge at end (right)")
                                } else {
                                    assertTrue(badge.centerX < item / 2f, "badge at end (left)")
                                }
                                assertTrue(badge.centerY < item / 2f, "badge at top")
                                val lock = layout.lock
                                assertNotNull(lock)
                                assertTrue(lock.insideCircle(item / 2f, item / 2f, radius))
                                assertFalse(
                                    badge.intersects(lock),
                                    "badge must not overlap padlock: $size $shape $count $mode $rtl",
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `badge content and size are independent from the home badge content`() {
        val icon = 32f
        val off = RecentsIconStripBadgePolicy.badgeMetrics(
            icon, RecentsStripBadgeMode.OFF, RecentsStripBadgeSize.SMALL, 5, BadgeShape.CIRCLE,
        )
        assertNull(off)
        val none = RecentsIconStripBadgePolicy.badgeMetrics(
            icon, RecentsStripBadgeMode.NUMBER, RecentsStripBadgeSize.SMALL, 0, BadgeShape.CIRCLE,
        )
        assertNull(none)
        val small = RecentsIconStripBadgePolicy.badgeMetrics(
            icon, RecentsStripBadgeMode.NUMBER, RecentsStripBadgeSize.SMALL, 12, BadgeShape.CIRCLE,
        )!!
        val large = RecentsIconStripBadgePolicy.badgeMetrics(
            icon, RecentsStripBadgeMode.NUMBER, RecentsStripBadgeSize.LARGE, 12, BadgeShape.CIRCLE,
        )!!
        assertTrue(large.heightPx > small.heightPx)
        assertEqualsText("12", small.text)
        val big = RecentsIconStripBadgePolicy.badgeMetrics(
            icon, RecentsStripBadgeMode.NUMBER, RecentsStripBadgeSize.MEDIUM, 120, BadgeShape.CIRCLE,
        )!!
        assertEqualsText("99+", big.text)
        val dot = RecentsIconStripBadgePolicy.badgeMetrics(
            icon, RecentsStripBadgeMode.DOT, RecentsStripBadgeSize.MEDIUM, 12, BadgeShape.CIRCLE,
        )!!
        assertFalse(dot.showNumber)
        assertEqualsText("", dot.text)
    }

    private fun assertEqualsText(expected: String, actual: String) {
        assertTrue(expected == actual, "expected '$expected', got '$actual'")
    }
}
