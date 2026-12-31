package app.upbox.recents

import app.upbox.recents.model.RecentsIconStripPolicy
import app.upbox.recents.model.RecentsIconStripTask
import app.upbox.recents.model.RecentsOneHandedMode
import app.upbox.recents.model.RecentsOneHandedPolicy
import app.upbox.recents.model.RecentsStackLayoutPolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecentsIconStripPolicyTest {

    @Test
    fun `mapTasks preserves Recents order and maps focus and lock state`() {
        val tasks = listOf(
            RecentsIconStripTask(10, "com.example.alpha", "Alpha", isLocked = false),
            RecentsIconStripTask(20, "com.example.beta", "Beta", isLocked = true),
            RecentsIconStripTask(30, "com.example.gamma", "Gamma", isLocked = false),
        )
        val items = RecentsIconStripPolicy.mapTasks(tasks, focusedTaskId = 20)

        assertEquals(3, items.size)
        assertEquals(listOf(10, 20, 30), items.map { it.taskId })
        assertEquals(
            listOf("com.example.alpha", "com.example.beta", "com.example.gamma"),
            items.map { it.packageName },
        )
        assertEquals(listOf("Alpha", "Beta", "Gamma"), items.map { it.contentDescription })
        assertEquals(listOf(false, true, false), items.map { it.isFocused })
        assertEquals(listOf(false, true, false), items.map { it.isLocked })
    }

    @Test
    fun `mapTasks marks no item focused when the focused task is missing`() {
        val tasks = listOf(
            RecentsIconStripTask(1, "pkg.one", "One", isLocked = false),
            RecentsIconStripTask(2, "pkg.two", "Two", isLocked = true),
        )
        assertTrue(RecentsIconStripPolicy.mapTasks(tasks, null).none { it.isFocused })
        assertTrue(RecentsIconStripPolicy.mapTasks(tasks, 99).none { it.isFocused })
        assertTrue(RecentsIconStripPolicy.mapTasks(emptyList(), 1).isEmpty())
    }

    @Test
    fun `strip height margins and action bar lift follow density`() {
        val density = 2f
        assertEquals(96, RecentsIconStripPolicy.heightPx(density))
        assertEquals(80, RecentsIconStripPolicy.itemSizePx(density))
        assertEquals(12, RecentsIconStripPolicy.bottomMarginPx(density, 0))
        assertEquals(72, RecentsIconStripPolicy.bottomMarginPx(density, 60))
        assertEquals(0, RecentsIconStripPolicy.bottomMarginPx(density, -30) - 12)
        assertEquals(0, RecentsIconStripPolicy.actionBarLiftPx(false, density))
        assertEquals(108, RecentsIconStripPolicy.actionBarLiftPx(true, density))
        assertEquals(
            2000 - 72 - 96,
            RecentsIconStripPolicy.stripTopPx(2000, density, navBarInsetPx = 60),
        )
    }

    @Test
    fun `task card clearance stays above lifted action bar and strip`() {
        val density = 2f
        val displayHeight = 2400
        val navInset = 40
        val taskBottom = 1600
        val actionsTopMargin = 48
        val baseActionBarTop = taskBottom + actionsTopMargin
        val enabled = true
        val lift = RecentsIconStripPolicy.actionBarLiftPx(enabled, density)
        val liftedActionBarTop = RecentsIconStripPolicy.liftedActionBarTopPx(
            baseActionBarTop,
            enabled,
            density,
        )
        val stripTop = RecentsIconStripPolicy.stripTopPx(displayHeight, density, navInset)
        val cardGap = 16
        val safeCardBottom = RecentsIconStripPolicy.safeCardBottomPx(
            displayHeightPx = displayHeight,
            density = density,
            navBarInsetPx = navInset,
            liftedActionBarTopPx = liftedActionBarTop,
            enabled = enabled,
            gapPx = cardGap,
        )
        val shift = RecentsIconStripPolicy.taskShiftPx(enabled, density)
        val shiftedTaskBottom = taskBottom - shift

        assertEquals(108, lift)
        assertEquals(shift, lift)
        assertEquals(baseActionBarTop - lift, liftedActionBarTop)
        assertTrue(shiftedTaskBottom <= safeCardBottom)
        assertTrue(safeCardBottom <= liftedActionBarTop - cardGap)
        assertTrue(safeCardBottom < stripTop)
        assertTrue(shiftedTaskBottom < stripTop)
        // Disabling the strip restores the stock geometry.
        assertEquals(0, RecentsIconStripPolicy.taskShiftPx(false, density))
        assertEquals(
            baseActionBarTop - cardGap,
            RecentsIconStripPolicy.safeCardBottomPx(
                displayHeightPx = displayHeight,
                density = density,
                navBarInsetPx = navInset,
                liftedActionBarTopPx = baseActionBarTop,
                enabled = false,
                gapPx = cardGap,
            ),
        )
    }

    @Test
    fun `safe card bottom respects strip top when the action bar is lower`() {
        val safeBottom = RecentsIconStripPolicy.safeCardBottomPx(
            displayHeightPx = 1000,
            density = 2f,
            navBarInsetPx = 0,
            liftedActionBarTopPx = 950,
            enabled = true,
            gapPx = 8,
        )
        val stripTop = RecentsIconStripPolicy.stripTopPx(1000, 2f, 0)
        assertEquals(stripTop - 8, safeBottom)
        assertTrue(safeBottom < stripTop)
    }

    @Test
    fun `one handed headroom clears both lifted action bar and strip`() {
        val density = 2f
        val displayHeight = 2400
        val navInset = 40
        val taskBottom = 1600
        val liftedActionBarTop = 1540
        val headroom = RecentsIconStripPolicy.oneHandedHeadroomPx(
            enabled = true,
            density = density,
            displayHeightPx = displayHeight,
            navBarInsetPx = navInset,
            baseTaskBottomPx = taskBottom,
            liftedActionBarTopPx = liftedActionBarTop,
            gapPx = 8,
        )
        val liftedStripTop = RecentsIconStripPolicy.stripTopPx(displayHeight, density, navInset)
        val effectiveBottom = taskBottom - RecentsIconStripPolicy.taskShiftPx(true, density)

        assertEquals((liftedActionBarTop - 8 - effectiveBottom).toFloat(), headroom)
        assertTrue(effectiveBottom + headroom <= liftedActionBarTop - 8)
        assertTrue(effectiveBottom + headroom <= liftedStripTop - 8)
    }

    @Test
    fun `RecentsOneHandedPolicy reserves strip bottom clearance`() {
        val withoutClearance = RecentsOneHandedPolicy.resolveTranslationY(
            mode = RecentsOneHandedMode.ALWAYS,
            systemOneHandedActive = false,
            offsetDp = 100,
            density = 2f,
            taskBottomPx = 1000,
            actionBarTopPx = 1200,
            safeBottomPx = 1400,
        )
        val withClearance = RecentsOneHandedPolicy.resolveTranslationY(
            mode = RecentsOneHandedMode.ALWAYS,
            systemOneHandedActive = false,
            offsetDp = 100,
            density = 2f,
            taskBottomPx = 1000,
            actionBarTopPx = 1200,
            safeBottomPx = 1400,
            bottomClearancePx = 150,
        )
        assertEquals(200f, withoutClearance)
        assertEquals(50f, withClearance)
        assertEquals(
            50f,
            RecentsOneHandedPolicy.maxAllowedOffsetPx(
                taskBottomPx = 1000,
                actionBarTopPx = 1200,
                safeBottomPx = 1400,
                bottomClearancePx = 150,
            ),
        )
        assertEquals(
            200f,
            RecentsOneHandedPolicy.maxAllowedOffsetPx(
                taskBottomPx = 1000,
                actionBarTopPx = 1200,
                safeBottomPx = 1400,
                bottomClearancePx = -50,
            ),
        )
        assertEquals(
            0f,
            RecentsOneHandedPolicy.resolveTranslationY(
                mode = RecentsOneHandedMode.OFF,
                systemOneHandedActive = true,
                offsetDp = 100,
                density = 2f,
                taskBottomPx = 1000,
                actionBarTopPx = 1200,
                safeBottomPx = 1400,
                bottomClearancePx = 150,
            ),
        )
    }

    @Test
    fun `strip width grows with items and scrolls to center focus`() {
        val density = 2f
        assertEquals(0, RecentsIconStripPolicy.stripContentWidthPx(0, density))
        val content3 = RecentsIconStripPolicy.stripContentWidthPx(3, density)
        assertEquals(32 + 3 * 80 + 2 * 8, content3)
        assertEquals(content3, RecentsIconStripPolicy.stripWidthPx(3, density, 1000))
        assertEquals(136, RecentsIconStripPolicy.stripWidthPx(3, density, 200))
        assertEquals(
            0,
            RecentsIconStripPolicy.centerScrollX(0, 3, stripWidthPx = 1000, density = density),
        )
        assertEquals(76, RecentsIconStripPolicy.centerScrollX(1, 3, 136, density))
        assertEquals(152, RecentsIconStripPolicy.centerScrollX(2, 3, 136, density))
        assertEquals(0, RecentsIconStripPolicy.centerScrollX(-1, 3, 136, density))
        assertEquals(0, RecentsIconStripPolicy.centerScrollX(0, 0, 136, density))
    }

    @Test
    fun `card clearance scale and overlay clearance stay subtle`() {
        assertEquals(1f, RecentsIconStripPolicy.cardClearanceScale(false, 1f))
        assertEquals(1f, RecentsIconStripPolicy.cardClearanceScale(true, 0f))
        assertEquals(
            1f - RecentsIconStripPolicy.CARD_CLEARANCE_SCALE_REDUCTION,
            RecentsIconStripPolicy.cardClearanceScale(true, 1f),
            0.0001f,
        )
        assertEquals(0, RecentsIconStripPolicy.overlayCardClearancePx(false, 2f))
        assertEquals(8, RecentsIconStripPolicy.overlayCardClearancePx(true, 2f))
    }

    @Test
    fun `vertical stack keeps portrait aspect and visible overlap`() {
        val metrics = RecentsStackLayoutPolicy.layout(
            availableWidthPx = 1080,
            availableHeightPx = 1800,
            density = 2.625f,
        )
        assertTrue(metrics.cardWidthPx <= 1080)
        assertTrue(metrics.cardHeightPx > metrics.cardWidthPx)
        assertEquals(
            RecentsStackLayoutPolicy.CARD_ASPECT_RATIO,
            metrics.cardWidthPx.toFloat() / metrics.cardHeightPx.toFloat(),
            0.02f,
        )
        assertTrue(metrics.rowHeightPx < metrics.cardHeightPx)
        assertTrue(metrics.rowHeightPx > metrics.cardHeightPx / 2)
        val narrow = RecentsStackLayoutPolicy.layout(300, 1800, 2f)
        assertTrue(narrow.cardWidthPx <= 300)
        assertTrue(narrow.cardHeightPx > narrow.cardWidthPx)
        assertTrue(
            RecentsStackLayoutPolicy.elevationForDistance(0f, 2f) >
                RecentsStackLayoutPolicy.elevationForDistance(1f, 2f),
        )
    }

    @Test
    fun `fade alpha only shows in Overview when enabled with tasks`() {
        assertEquals(1f, RecentsIconStripPolicy.fadeAlpha(true, true, true, 1f))
        assertEquals(0.4f, RecentsIconStripPolicy.fadeAlpha(true, true, true, 0.4f))
        assertEquals(1f, RecentsIconStripPolicy.fadeAlpha(true, true, true, 2f))
        assertEquals(0f, RecentsIconStripPolicy.fadeAlpha(false, true, true, 1f))
        assertEquals(0f, RecentsIconStripPolicy.fadeAlpha(true, false, true, 1f))
        assertEquals(0f, RecentsIconStripPolicy.fadeAlpha(true, true, false, 1f))
        assertEquals(0f, RecentsIconStripPolicy.fadeAlpha(true, true, true, 0f))
        assertFalse(RecentsIconStripPolicy.fadeAlpha(true, true, true, 0f) > 0f)
    }
    @Test
    fun `strip order follows the cards from screen left to right`() {
        val cards = listOf(
            RecentsIconStripPolicy.Card(listOf(10)),
            RecentsIconStripPolicy.Card(listOf(20)),
            RecentsIconStripPolicy.Card(listOf(30)),
        )
        // LTR system: page 0 (newest) is the rightmost card, older cards sit to its left.
        assertEquals(
            listOf(30, 20, 10),
            RecentsIconStripPolicy.orderForStrip(cards, cardsRightToLeft = true, readingOrder = false),
        )
        // RTL system: page 0 is the leftmost card.
        assertEquals(
            listOf(10, 20, 30),
            RecentsIconStripPolicy.orderForStrip(cards, cardsRightToLeft = false, readingOrder = false),
        )
        // Vertical stack and miniature grid keep their first-to-last reading order.
        assertEquals(
            listOf(10, 20, 30),
            RecentsIconStripPolicy.orderForStrip(cards, cardsRightToLeft = true, readingOrder = true),
        )
    }

    @Test
    fun `neighbours of the focused item match the neighbour cards in both directions`() {
        val cards = listOf(
            RecentsIconStripPolicy.Card(listOf(1)),
            RecentsIconStripPolicy.Card(listOf(2)),
            RecentsIconStripPolicy.Card(listOf(3)),
        )
        val ltr = RecentsIconStripPolicy.orderForStrip(cards, true, false)
        assertEquals(listOf(3, 2, 1), ltr)
        // Card 2 is focused: card 3 is to its left, card 1 to its right on screen.
        val ltrFocus = ltr.indexOf(2)
        assertEquals(3, ltr[ltrFocus - 1])
        assertEquals(1, ltr[ltrFocus + 1])

        val rtl = RecentsIconStripPolicy.orderForStrip(cards, false, false)
        assertEquals(listOf(1, 2, 3), rtl)
        val rtlFocus = rtl.indexOf(2)
        assertEquals(1, rtl[rtlFocus - 1])
        assertEquals(3, rtl[rtlFocus + 1])
    }

    @Test
    fun `split-screen pair keeps its apps next to each other in screen order`() {
        val card = RecentsIconStripPolicy.Card(
            RecentsIconStripPolicy.withinCard(listOf("topLeft", "bottomRight"), cardLayoutRtl = false),
        )
        val other = RecentsIconStripPolicy.Card(
            RecentsIconStripPolicy.withinCard(listOf("pairA", "pairB"), cardLayoutRtl = true),
        )
        assertEquals(
            listOf("topLeft", "bottomRight", "pairB", "pairA"),
            RecentsIconStripPolicy.orderForStrip(listOf(card, other), false, readingOrder = false),
        )
        // Cards reversed on screen also reverse the outer pair order, never the pair itself.
        assertEquals(
            listOf("pairB", "pairA", "topLeft", "bottomRight"),
            RecentsIconStripPolicy.orderForStrip(listOf(card, other), true, readingOrder = false),
        )
    }

    @Test
    fun `centering stays inside the scroll range for the first and last of many items`() {
        val density = 3f
        val stripWidth = RecentsIconStripPolicy.stripWidthPx(20, density, 900)
        val contentWidth = RecentsIconStripPolicy.stripContentWidthPx(20, density)
        val maxScroll = contentWidth - stripWidth
        assertEquals(
            0,
            RecentsIconStripPolicy.centerScrollX(0, 20, stripWidth, density),
        )
        assertEquals(
            maxScroll,
            RecentsIconStripPolicy.centerScrollX(19, 20, stripWidth, density),
        )
        val focused = 10
        val center = RecentsIconStripPolicy.centerScrollX(focused, 20, stripWidth, density)
        assertTrue(center in 1 until maxScroll)
        // Item center lies inside the centered viewport after scrolling.
        val itemCenter = RecentsIconStripPolicy.horizontalPaddingPx(density) +
            focused * (RecentsIconStripPolicy.itemSizePx(density) + RecentsIconStripPolicy.itemGapPx(density)) +
            RecentsIconStripPolicy.itemSizePx(density) / 2
        assertEquals(stripWidth / 2, itemCenter - center)
    }

    @Test
    fun `center item offset matches clamped scroll position for first middle and last item`() {
        val density = 2.625f
        val stripWidth = RecentsIconStripPolicy.stripWidthPx(20, density, 900)
        for (index in listOf(0, 10, 19)) {
            val target = RecentsIconStripPolicy.centerScrollX(index, 20, stripWidth, density)
            val offset = RecentsIconStripPolicy.centerItemOffset(index, 20, stripWidth, density)
            val itemStart = index *
                (RecentsIconStripPolicy.itemSizePx(density) + RecentsIconStripPolicy.itemGapPx(density))
            assertEquals(target, itemStart - offset)
        }
    }

}
