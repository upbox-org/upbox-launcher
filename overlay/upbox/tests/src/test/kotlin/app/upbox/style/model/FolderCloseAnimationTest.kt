package app.upbox.style.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FolderCloseAnimationTest {

    @Test
    fun `first app only fades hidden items out early on close and in late on open`() {
        val style = FolderPreviewStyle.FIRST_APP
        val count = 4

        for (index in 0 until count) {
            val close = FolderCloseAnimation.alphaAnimation(style, index, count, isOpening = false)
            val open = FolderCloseAnimation.alphaAnimation(style, index, count, isOpening = true)
            if (index == 0) {
                assertNull(close)
                assertNull(open)
                assertEquals(1f, FolderCloseAnimation.initialAlpha(style, index, count, false))
                continue
            }
            assertFalse(FolderCloseAnimation.isHiddenPreviewItem(style, 0, count))
            assertTrue(FolderCloseAnimation.isHiddenPreviewItem(style, index, count))

            val closeSpec = assertNotNull(close)
            assertEquals(1f, closeSpec.keyframes.first().alpha)
            assertEquals(0f, closeSpec.keyframes.last().alpha)
            val closeEarly = closeSpec.keyframes.first { it.fraction == FolderCloseAnimation.FADE_OUT_END_FRACTION }
            assertEquals(0f, closeEarly.alpha)
            assertTrue(closeEarly.fraction <= 0.35f)
            assertEquals(1f, FolderCloseAnimation.initialAlpha(style, index, count, false))

            val openSpec = assertNotNull(open)
            assertEquals(0f, openSpec.keyframes.first().alpha)
            assertEquals(1f, openSpec.keyframes.last().alpha)
            val openStart = openSpec.keyframes.first { it.fraction == FolderCloseAnimation.FADE_IN_START_FRACTION }
            assertEquals(0f, openStart.alpha)
            assertEquals(0f, FolderCloseAnimation.initialAlpha(style, index, count, true))
        }
    }

    @Test
    fun `stack keeps the top three opaque and fades the rest early`() {
        val style = FolderPreviewStyle.STACK
        val count = 5

        for (index in 0 until count) {
            val hidden = index >= 3
            val close = FolderCloseAnimation.alphaAnimation(style, index, count, isOpening = false)
            val open = FolderCloseAnimation.alphaAnimation(style, index, count, isOpening = true)
            if (!hidden) {
                assertNull(close)
                assertNull(open)
                assertEquals(1f, FolderCloseAnimation.initialAlpha(style, index, count, false))
                assertEquals(1f, FolderCloseAnimation.initialAlpha(style, index, count, true))
            } else {
                assertTrue(FolderCloseAnimation.isHiddenPreviewItem(style, index, count))
                val closeSpec = assertNotNull(close)
                assertEquals(1f, closeSpec.keyframes.first().alpha)
                assertEquals(0f, closeSpec.keyframes.first { it.fraction == FolderCloseAnimation.FADE_OUT_END_FRACTION }.alpha)
                assertEquals(0f, closeSpec.keyframes.last().alpha)
                val openSpec = assertNotNull(open)
                assertEquals(0f, openSpec.keyframes.first().alpha)
                
                assertEquals(1f, openSpec.keyframes.last().alpha)
            }
        }
    }

    @Test
    fun `stack backdrops fade smoothly only for visible stack items`() {
        val style = FolderPreviewStyle.STACK
        val count = 4
        for (index in 0 until count) {
            val close = FolderCloseAnimation.backdropAnimation(style, index, count, isOpening = false)
            val open = FolderCloseAnimation.backdropAnimation(style, index, count, isOpening = true)
            if (index < 3) {
                assertTrue(FolderCloseAnimation.drawsBackdrop(style, index, count))
                val closeSpec = assertNotNull(close)
                assertEquals(0f, closeSpec.keyframes.first().alpha)
                assertEquals(1f, closeSpec.keyframes.last().alpha)
                assertTrue(closeSpec.keyframes.first { it.fraction == FolderCloseAnimation.BACKDROP_FADE_IN_END_FRACTION }.alpha == 1f)
                val openSpec = assertNotNull(open)
                assertEquals(1f, openSpec.keyframes.first().alpha)
                assertEquals(0f, openSpec.keyframes.last().alpha)
            } else {
                assertFalse(FolderCloseAnimation.drawsBackdrop(style, index, count))
                assertNull(close)
                assertNull(open)
            }
        }
        assertFalse(FolderCloseAnimation.drawsBackdrop(FolderPreviewStyle.FIRST_APP, 0, 4))
        assertNull(FolderCloseAnimation.backdropAnimation(FolderPreviewStyle.FIRST_APP, 0, 4, false))
        assertFalse(FolderCloseAnimation.drawsBackdrop(FolderPreviewStyle.GRID, 0, 4))
        assertNull(FolderCloseAnimation.backdropAnimation(FolderPreviewStyle.GRID, 0, 4, false))
    }

    @Test
    fun `preview z-order puts index zero in front and hidden items behind`() {
        val stack = FolderPreviewStyle.STACK
        val stackOrder = assertNotNull(FolderCloseAnimation.drawingOrder(stack, 5, listOf(0, 1, 2, 3, 4)))
        assertEquals(listOf(3, 4, 2, 1, 0), stackOrder)
        assertEquals(0, stackOrder.last())
        assertTrue(FolderCloseAnimation.drawPriority(stack, 0, 5)!! > FolderCloseAnimation.drawPriority(stack, 1, 5)!!)
        assertTrue(FolderCloseAnimation.drawPriority(stack, 1, 5)!! > FolderCloseAnimation.drawPriority(stack, 2, 5)!!)
        assertTrue(FolderCloseAnimation.drawPriority(stack, 2, 5)!! > FolderCloseAnimation.drawPriority(stack, 3, 5)!!)

        val firstApp = FolderPreviewStyle.FIRST_APP
        val firstOrder = assertNotNull(FolderCloseAnimation.drawingOrder(firstApp, 4, listOf(0, 1, 2, 3)))
        assertEquals(listOf(1, 2, 3, 0), firstOrder)
        assertEquals(0, firstOrder.last())
        assertTrue(FolderCloseAnimation.drawPriority(firstApp, 0, 4)!! > FolderCloseAnimation.drawPriority(firstApp, 1, 4)!!)

        assertNull(FolderCloseAnimation.drawingOrder(FolderPreviewStyle.GRID, 4, listOf(0, 1, 2, 3)))
        assertNull(FolderCloseAnimation.drawPriority(FolderPreviewStyle.GRID, 0, 4))
    }

    @Test
    fun `grid animation behavior stays stock`() {
        val style = FolderPreviewStyle.GRID
        for (index in 0 until 5) {
            assertNull(FolderCloseAnimation.alphaAnimation(style, index, 5, false))
            assertNull(FolderCloseAnimation.alphaAnimation(style, index, 5, true))
            assertNull(FolderCloseAnimation.backdropAnimation(style, index, 5, false))
            assertNull(FolderCloseAnimation.drawPriority(style, index, 5))
            assertFalse(FolderCloseAnimation.isHiddenPreviewItem(style, index, 5))
            assertEquals(1f, FolderCloseAnimation.initialAlpha(style, index, 5, false))
        }
        assertNull(
            FolderCloseAnimation.finalIconTransform(
                style = style,
                index = 0,
                count = 5,
                availableSpace = 200f,
                rtl = false,
                basePreviewOffsetX = 20f,
                basePreviewOffsetY = 30f,
                intrinsicIconSize = 100f,
                folderIconLeft = 40f,
                folderIconTop = 50f,
                scaleRelativeToDragLayer = 1f,
                contentOriginDragLeft = 10f,
                contentOriginDragTop = 20f,
                contentScale = 0.5f,
                viewLeftInContent = 30f,
                viewTopInContent = 40f,
                viewWidth = 120f,
                viewPivotX = 60f,
                viewPivotY = 80f,
                iconPaddingTop = 10f,
                iconSize = 80f,
            ),
        )
    }

    @Test
    fun `first app only final frame matches preview drawing params exactly`() {
        assertFinalFrameMatchesStaticPreview(FolderPreviewStyle.FIRST_APP, 0)
    }

    @Test
    fun `stack final frames match preview drawing params exactly for all three icons`() {
        for (index in 0 until 3) {
            assertFinalFrameMatchesStaticPreview(FolderPreviewStyle.STACK, index)
        }
    }

    private fun assertFinalFrameMatchesStaticPreview(style: FolderPreviewStyle, index: Int) {
        val count = 4
        val availableSpace = 200f
        val intrinsicIconSize = 100f
        val rtl = false
        val basePreviewOffsetX = 20f
        val basePreviewOffsetY = 30f
        val folderIconLeft = 40f
        val folderIconTop = 50f
        val scaleRelativeToDragLayer = 1f
        val contentOriginDragLeft = -10f
        val contentOriginDragTop = -20f
        val contentScale = 0.6f
        val viewLeftInContent = 30f
        val viewTopInContent = 40f
        val viewWidth = 120f
        val viewPivotX = 60f
        val viewPivotY = 80f
        val iconPaddingTop = 10f
        val iconSize = 80f

        val placement = assertNotNull(
            FolderPreviewLayout.placement(
                style = style,
                index = index,
                count = count,
                availableSpace = availableSpace,
                intrinsicIconSize = intrinsicIconSize,
                rtl = rtl,
            ),
        )
        val geometry = assertNotNull(
            FolderCloseAnimation.finalIconTransform(
                style = style,
                index = index,
                count = count,
                availableSpace = availableSpace,
                rtl = rtl,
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
            ),
        )

        // Static PreviewItemDrawingParams draws the icon at base offset + placement, scaled by
        // placement.scale * intrinsicIconSize, then scaled by the folder icon drag-layer scale.
        val expectedLeft =
            folderIconLeft + scaleRelativeToDragLayer * (basePreviewOffsetX + placement.transX)
        val expectedTop =
            folderIconTop + scaleRelativeToDragLayer * (basePreviewOffsetY + placement.transY)
        val expectedSize = scaleRelativeToDragLayer * intrinsicIconSize * placement.scale
        assertEquals(expectedLeft, geometry.targetLeft, 0.0001f)
        assertEquals(expectedTop, geometry.targetTop, 0.0001f)
        assertEquals(expectedSize, geometry.targetSize, 0.0001f)
        assertEquals(expectedLeft + expectedSize, geometry.targetRight, 0.0001f)
        assertEquals(expectedTop + expectedSize, geometry.targetBottom, 0.0001f)

        // Reconstruct the animated icon rectangle from the final view transform.
        val iconLeftLocal = (viewWidth - iconSize) / 2f
        val renderedIconX =
            contentOriginDragLeft + contentScale * (
                viewLeftInContent + geometry.xDistance + viewPivotX +
                    (iconLeftLocal - viewPivotX) * geometry.iconScale
                )
        val renderedIconY =
            contentOriginDragTop + contentScale * (
                viewTopInContent + geometry.yDistance + viewPivotY +
                    (iconPaddingTop - viewPivotY) * geometry.iconScale
                )
        val renderedSize = contentScale * iconSize * geometry.iconScale
        assertEquals(expectedLeft, renderedIconX, 0.0001f)
        assertEquals(expectedTop, renderedIconY, 0.0001f)
        assertEquals(expectedSize, renderedSize, 0.0001f)
    }
}
