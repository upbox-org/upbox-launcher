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
    fun `padlock stays at the bottom left in LTR and RTL and inside the pill`() {
        for (density in densities) {
            val item = RecentsIconStripPolicy.itemSizePx(density).toFloat()
            val icon = RecentsIconStripPolicy.itemIconPx(density).toFloat()
            val radius = RecentsIconStripBadgePolicy.safeRadiusPx(item, density)
            val pill = RecentsStripPillGeometry.pillFor(3, density)
            val ltr = RecentsIconStripBadgePolicy.lockRectPx(item, icon, density, rtl = false)
            val rtl = RecentsIconStripBadgePolicy.lockRectPx(item, icon, density, rtl = true)
            assertTrue(ltr == rtl, "padlock does not mirror in RTL at $density")
            for (lock in listOf(ltr, rtl)) {
                assertTrue(lock.left >= 0f && lock.top >= 0f, "padlock inside item at $density")
                assertTrue(lock.right <= item && lock.bottom <= item, "padlock inside item bounds")
                assertTrue(lock.insideCircle(item / 2f, item / 2f, radius), "padlock inside circle")
                assertTrue(lock.centerX < item / 2f, "padlock at bottom left")
                assertTrue(lock.centerY > item / 2f, "padlock at bottom")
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
                                assertTrue(badge.centerX > item / 2f, "notification badge at top right")
                                assertTrue(badge.centerY < item / 2f, "badge at top")
                                val lock = layout.lock
                                assertNotNull(lock)
                                assertTrue(lock.insideCircle(item / 2f, item / 2f, radius))
                                assertTrue(lock.centerX < item / 2f, "padlock at bottom left")
                                assertFalse(
                                    badge.intersects(lock),
                                    "badge must not overlap padlock: $size $shape $count $mode $rtl",
                                )
                                if (mode == RecentsStripBadgeMode.NUMBER) {
                                    assertTrue(
                                        lock.top > badge.bottom,
                                        "badge must leave a gap above padlock: $size $shape $count $rtl",
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `padlock clears the real profile badge and notification badge for all sizes and texts`() {
        for (density in densities) {
            val item = RecentsIconStripPolicy.itemSizePx(density).toFloat()
            val iconPx = RecentsIconStripPolicy.itemIconPx(density)
            val icon = iconPx.toFloat()
            val profile = RecentsIconStripBadgePolicy.profileBadgeRectPx(item, icon)
            val expectedProfileSize = (RecentsIconStripBadgePolicy.PROFILE_BADGE_SCALE * iconPx).toInt()
            assertTrue(profile.width == expectedProfileSize.toFloat(), "real launcher badge size")
            assertTrue(profile.height == expectedProfileSize.toFloat())
            assertTrue(profile.left >= 0f && profile.right <= item)
            assertTrue(profile.top >= 0f && profile.bottom <= item)
            assertTrue(profile.centerX > item / 2f && profile.centerY > item / 2f, "profile at bottom right")
            for (size in RecentsStripBadgeSize.entries) {
                for (count in listOf(1, 12, 120)) {
                    for (shape in BadgeShape.entries) {
                        for (mode in listOf(RecentsStripBadgeMode.DOT, RecentsStripBadgeMode.NUMBER)) {
                            for (rtl in listOf(false, true)) {
                                for (focused in listOf(false, true)) {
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
                                    val lock = layout.lock
                                    val badge = layout.badge
                                    assertNotNull(lock)
                                    assertNotNull(badge)
                                    assertFalse(
                                        lock.intersects(profile),
                                        "padlock touches profile badge: d=$density $size $count $mode $rtl $focused",
                                    )
                                    assertTrue(lock.right < profile.left, "padlock left of profile badge")
                                    assertFalse(
                                        badge.intersects(profile),
                                        "notification badge touches profile badge: d=$density $size $count $shape $mode $rtl $focused",
                                    )
                                    assertTrue(badge.bottom < profile.top, "notification above profile badge")
                                    assertFalse(
                                        lock.intersects(badge),
                                        "padlock touches notification badge: d=$density $size $count $shape $mode $rtl $focused",
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `badge content and size are independent from the home badge content`() {
        val density = 2f
        val off = RecentsIconStripBadgePolicy.badgeMetrics(
            density, RecentsStripBadgeMode.OFF, RecentsStripBadgeSize.SMALL, 5, BadgeShape.CIRCLE,
        )
        assertNull(off)
        val none = RecentsIconStripBadgePolicy.badgeMetrics(
            density, RecentsStripBadgeMode.NUMBER, RecentsStripBadgeSize.SMALL, 0, BadgeShape.CIRCLE,
        )
        assertNull(none)
        val small = RecentsIconStripBadgePolicy.badgeMetrics(
            density, RecentsStripBadgeMode.NUMBER, RecentsStripBadgeSize.SMALL, 12, BadgeShape.CIRCLE,
        )!!
        val large = RecentsIconStripBadgePolicy.badgeMetrics(
            density, RecentsStripBadgeMode.NUMBER, RecentsStripBadgeSize.LARGE, 12, BadgeShape.CIRCLE,
        )!!
        assertTrue(large.heightPx > small.heightPx)
        assertEqualsText("12", small.text)
        val big = RecentsIconStripBadgePolicy.badgeMetrics(
            density, RecentsStripBadgeMode.NUMBER, RecentsStripBadgeSize.MEDIUM, 120, BadgeShape.CIRCLE,
        )!!
        assertEqualsText("99+", big.text)
        val dot = RecentsIconStripBadgePolicy.badgeMetrics(
            density, RecentsStripBadgeMode.DOT, RecentsStripBadgeSize.MEDIUM, 12, BadgeShape.CIRCLE,
        )!!
        assertFalse(dot.showNumber)
        assertEqualsText("", dot.text)
    }

    @Test
    fun `badge heights are 11, 13 and 15 dp for numbers and 7, 9 and 11 dp for dots`() {
        val density = 2.625f
        val expectedNumbers = listOf(11f, 13f, 15f)
        val expectedDots = listOf(7f, 9f, 11f)
        for ((index, size) in RecentsStripBadgeSize.entries.withIndex()) {
            val number = RecentsIconStripBadgePolicy.badgeMetrics(
                density, RecentsStripBadgeMode.NUMBER, size, 12, BadgeShape.CIRCLE,
            )!!
            assertEqualsClose(expectedNumbers[index] * density, number.heightPx)
            val dot = RecentsIconStripBadgePolicy.badgeMetrics(
                density, RecentsStripBadgeMode.DOT, size, 12, BadgeShape.CIRCLE,
            )!!
            assertEqualsClose(expectedDots[index] * density, dot.heightPx)
        }
    }

    @Test
    fun `large 99 plus pill keeps its text height and stays inside the circle`() {
        for (density in densities) {
            val item = RecentsIconStripPolicy.itemSizePx(density).toFloat()
            val icon = RecentsIconStripPolicy.itemIconPx(density).toFloat()
            val radius = RecentsIconStripBadgePolicy.safeRadiusPx(item, density)
            for (shape in listOf(BadgeShape.PILL, BadgeShape.CIRCLE)) {
                val small = RecentsIconStripBadgePolicy.badgeMetrics(
                    density, RecentsStripBadgeMode.NUMBER, RecentsStripBadgeSize.SMALL, 120, shape,
                )!!
                val large = RecentsIconStripBadgePolicy.badgeMetrics(
                    density, RecentsStripBadgeMode.NUMBER, RecentsStripBadgeSize.LARGE, 120, shape,
                )!!
                assertTrue(
                    large.textSizePx >= small.textSizePx,
                    "99+ text must not get smaller at Large: shape=$shape density=$density",
                )
                val layout = RecentsIconStripBadgePolicy.layout(
                    itemSizePx = item,
                    iconSizePx = icon,
                    density = density,
                    rtl = false,
                    mode = RecentsStripBadgeMode.NUMBER,
                    size = RecentsStripBadgeSize.LARGE,
                    count = 120,
                    shape = shape,
                )
                val badge = layout.badge!!
                assertTrue(badge.insideCircle(item / 2f, item / 2f, radius))
                assertNotNull(layout.lock)
                assertFalse(badge.intersects(layout.lock))
                assertTrue(layout.lock.top > badge.bottom, "99+ must stay clear of padlock")
            }
            val pill = RecentsIconStripBadgePolicy.badgeMetrics(
                density, RecentsStripBadgeMode.NUMBER, RecentsStripBadgeSize.LARGE, 120, BadgeShape.PILL,
            )!!
            val rect = RecentsIconStripBadgePolicy.badgeRectPx(
                item, density, rtl = false, widthPx = pill.widthPx, heightPx = pill.heightPx,
            )
            assertTrue(rect.insideCircle(item / 2f, item / 2f, radius))
            // A wide pill reaches left over the icon instead of shrinking.
            assertTrue(rect.left < item / 2f)
        }
    }

    private fun assertEqualsClose(expected: Float, actual: Float) {
        assertTrue(kotlin.math.abs(expected - actual) <= 0.01f, "expected $expected, got $actual")
    }

    private fun assertEqualsText(expected: String, actual: String) {
        assertTrue(expected == actual, "expected '$expected', got '$actual'")
    }
}

class RecentsStripNotificationsTest {
    @Test
    fun `counts are kept per app and profile`() {
        val state = app.upbox.recents.model.RecentsStripNotifications()
        state.post(app.upbox.recents.model.RecentsStripNotification("com.example.app", 0, "n1", 2))
        state.post(app.upbox.recents.model.RecentsStripNotification("com.example.app", 10, "n1", 5))
        state.post(app.upbox.recents.model.RecentsStripNotification("com.example.app", 0, "n2", 1))
        state.post(app.upbox.recents.model.RecentsStripNotification("com.other.app", 0, "n3", 4))
        kotlin.test.assertEquals(3, state.count("com.example.app", 0))
        kotlin.test.assertEquals(5, state.count("com.example.app", 10))
        kotlin.test.assertEquals(4, state.count("com.other.app", 0))
        kotlin.test.assertEquals(0, state.count("com.example.app", 11))

        state.remove("com.example.app", 0, "n1")
        kotlin.test.assertEquals(1, state.count("com.example.app", 0))
        kotlin.test.assertEquals(5, state.count("com.example.app", 10))
    }

    @Test
    fun `live updates and full refresh replace counts`() {
        val state = app.upbox.recents.model.RecentsStripNotifications()
        state.replaceAll(
            listOf(
                app.upbox.recents.model.RecentsStripNotification("a", 0, "n1", 99),
                app.upbox.recents.model.RecentsStripNotification("a", 10, "n2", 12),
            ),
        )
        kotlin.test.assertEquals(99, state.count("a", 0))
        kotlin.test.assertEquals(12, state.count("a", 10))
        state.post(app.upbox.recents.model.RecentsStripNotification("a", 10, "n2", 120))
        kotlin.test.assertEquals(120, state.count("a", 10))
        state.replaceAll(
            listOf(app.upbox.recents.model.RecentsStripNotification("a", 0, "n1", 1)),
        )
        kotlin.test.assertEquals(1, state.count("a", 0))
        kotlin.test.assertEquals(0, state.count("a", 10))
        state.post(app.upbox.recents.model.RecentsStripNotification("big", 0, "n1", 999))
        state.post(app.upbox.recents.model.RecentsStripNotification("big", 0, "n2", 5))
        kotlin.test.assertEquals(999, state.count("big", 0))
    }
}

class RecentsStripBadgeColorsTest {
    @Test
    fun `icon colour is used until launcher colour arrives and then wins`() {
        val colors = app.upbox.recents.model.RecentsStripBadgeColors()
        kotlin.test.assertEquals(0, colors.colorFor(7))
        kotlin.test.assertTrue(colors.updateIcon(7, 0xFF112233.toInt()))
        kotlin.test.assertEquals(0xFF112233.toInt(), colors.colorFor(7))
        kotlin.test.assertFalse(colors.updateIcon(7, 0xFF112233.toInt()))
        kotlin.test.assertTrue(colors.updateLauncher(7, 0xFF445566.toInt()))
        kotlin.test.assertEquals(0xFF445566.toInt(), colors.colorFor(7))
        kotlin.test.assertFalse(colors.updateLauncher(7, 0xFF445566.toInt()))
        // A zero launcher colour keeps the loaded icon colour as fallback.
        kotlin.test.assertFalse(colors.updateLauncher(8, 0))
        kotlin.test.assertTrue(colors.updateIcon(8, 0xFF778899.toInt()))
        kotlin.test.assertEquals(0xFF778899.toInt(), colors.colorFor(8))
    }

    @Test
    fun `launcher lookup is requested once per task and stale tasks are dropped`() {
        val colors = app.upbox.recents.model.RecentsStripBadgeColors()
        kotlin.test.assertTrue(colors.beginLauncherLookup(1))
        kotlin.test.assertFalse(colors.beginLauncherLookup(1))
        colors.updateIcon(1, 0xFF111111.toInt())
        colors.updateIcon(2, 0xFF222222.toInt())
        colors.updateLauncher(2, 0xFF333333.toInt())
        colors.retain(setOf(2))
        kotlin.test.assertEquals(0, colors.colorFor(1))
        kotlin.test.assertEquals(0xFF333333.toInt(), colors.colorFor(2))
        kotlin.test.assertTrue(colors.beginLauncherLookup(1))
        colors.clear()
        kotlin.test.assertEquals(0, colors.colorFor(2))
    }
}
