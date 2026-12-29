package app.upbox.style.model

import java.lang.management.ManagementFactory
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FolderMotionTest {

    private val customStyles = listOf(FolderPreviewStyle.STACK, FolderPreviewStyle.FIRST_APP)

    /** A folder icon on the home screen and the folder that opens over it, in drag layer pixels. */
    private class Scene(
        val count: Int,
        val previewLeft: Float = 330f,
        val previewTop: Float = 700f,
        val folderTop: Float = 340f,
        val rtl: Boolean = false,
        val pageShift: Float = 0f,
        /** Items that take part; the preview ones only, if the folder opens on an empty page. */
        val moving: Int = count,
    ) {
        val previewSize = 157f
        val iconSize = 148f
        val closedScale = 0.467f
        val columns = ceil(sqrt(count.toFloat())).toInt().coerceIn(2, 5)
        val rows = ceil(count / columns.toFloat()).toInt()
        // Large grids get smaller cells, so that the folder fits on a 1080 x 2400 screen.
        val cellWidth = min(219f, 960f / columns)
        val cellHeight = min(249f, 1700f / rows)
        val folderLeft = 40f
        val folderWidth = columns * cellWidth + 2 * PADDING
        val folderHeight = rows * cellHeight + 2 * PADDING + FOOTER
        val previewCount = count.coerceAtMost(4)

        fun cellX(index: Int): Float {
            val column = index % columns
            val visualColumn = if (rtl) columns - 1 - column else column
            return folderLeft + PADDING + (visualColumn + 0.5f) * cellWidth
        }

        fun cellY(index: Int): Float =
            folderTop + PADDING + (index / columns) * cellHeight + 18f + iconSize / 2f

        fun motion(
            style: FolderPreviewStyle,
            opening: Boolean,
            easing: FolderMotionEasing = FolderSpringEasing,
        ): FolderMotion {
            val motion = assertNotNull(
                FolderMotion.create(style, moving, previewCount, rtl, opening, easing),
            )
            motion.setPreview(previewLeft, previewTop, previewSize)
            motion.setFolder(folderLeft, folderTop, folderWidth, folderHeight)
            for (i in 0 until moving) {
                val shift = if (i < motion.visible) pageShift else 0f
                motion.setCell(i, cellX(i) + shift, cellY(i), iconSize)
            }
            motion.arrange()
            return motion
        }

        /** Progress of the folder box itself, which starts at once and comes to rest first. */
        fun folderProgress(elapsedMs: Float, opening: Boolean): Float {
            val moved = FolderSpringEasing.at((elapsedMs / FOLDER_MS).coerceIn(0f, 1f))
            return if (opening) moved else 1f - moved
        }

        fun step(motion: FolderMotion, elapsedMs: Float, opening: Boolean, durationMs: Float = DURATION_MS) {
            val folder = folderProgress(elapsedMs, opening)
            motion.update(elapsedMs, durationMs, folder, closedScale + (1f - closedScale) * folder)
        }

        /** Edges of the folder box for one point in time: left, top, right, bottom. */
        fun box(elapsedMs: Float, opening: Boolean): FloatArray {
            val open = folderProgress(elapsedMs, opening).coerceIn(0f, 1f)
            fun mix(from: Float, to: Float) = from + (to - from) * open
            return floatArrayOf(
                mix(previewLeft, folderLeft),
                mix(previewTop, folderTop),
                mix(previewLeft + previewSize, folderLeft + folderWidth),
                mix(previewTop + previewSize, folderTop + folderHeight),
            )
        }

        fun slot(style: FolderPreviewStyle, index: Int): PreviewPlacement = assertNotNull(
            FolderPreviewLayout.placement(style, index, previewCount, previewSize, 171f, rtl),
        )
    }

    private fun forEachScene(block: (FolderPreviewStyle, Scene) -> Unit) {
        for (style in customStyles) for (count in 1..40) block(style, Scene(count))
    }

    private fun assertAtPreview(style: FolderPreviewStyle, scene: Scene, motion: FolderMotion) {
        val message = "$style with ${scene.count} items"
        for (i in 0 until motion.visible) {
            val slot = scene.slot(style, i)
            val slotSize = slot.scale * 171f
            assertEquals(slotSize, motion.size[i], 0.01f, message)
            assertEquals(scene.previewLeft + slot.transX + slotSize / 2f, motion.centerX[i], 0.01f, message)
            assertEquals(scene.previewTop + slot.transY + slotSize / 2f, motion.centerY[i], 0.01f, message)
            assertEquals(1f, motion.alpha[i], message)
            assertEquals(0f, motion.detail(i), message)
        }
        val cover = motion.visible - 1
        val coverLayer = motion.drawOrder.indexOf(cover)
        for (i in motion.visible until scene.moving) {
            // Covered means: behind the cover, centered on it, not larger and not drawn at all.
            assertEquals(motion.centerX[cover], motion.centerX[i], 0.01f, message)
            assertEquals(motion.centerY[cover], motion.centerY[i], 0.01f, message)
            assertTrue(motion.size[i] <= motion.size[cover], message)
            assertTrue(motion.drawOrder.indexOf(i) < coverLayer, message)
            assertEquals(0f, motion.alpha[i], message)
        }
    }

    private fun assertAtCells(style: FolderPreviewStyle, scene: Scene, motion: FolderMotion) {
        val message = "$style with ${scene.count} items"
        for (i in 0 until scene.count) {
            assertEquals(scene.cellX(i), motion.centerX[i], 0.01f, message)
            assertEquals(scene.cellY(i), motion.centerY[i], 0.01f, message)
            assertEquals(scene.iconSize, motion.size[i], 0.01f, message)
            assertEquals(1f, motion.alpha[i], message)
            assertEquals(1f, motion.detail(i), message)
        }
    }

    @Test
    fun `grid keeps the stock animation`() {
        assertNull(FolderMotion.create(FolderPreviewStyle.GRID, 9, 4, false, true, FolderSpringEasing))
        assertEquals(4, FolderPreviewLayout.visibleCount(FolderPreviewStyle.GRID, 4))
    }

    @Test
    fun `opening starts on the static preview with all hidden items covered`() = forEachScene { style, scene ->
        val motion = scene.motion(style, opening = true)
        scene.step(motion, 0f, opening = true)
        assertAtPreview(style, scene, motion)
    }

    @Test
    fun `closing ends on the static preview with all hidden items covered`() = forEachScene { style, scene ->
        val motion = scene.motion(style, opening = false)
        scene.step(motion, DURATION_MS, opening = false)
        assertAtPreview(style, scene, motion)
    }

    @Test
    fun `open end state is the stock cell in both directions`() = forEachScene { style, scene ->
        val open = scene.motion(style, opening = true)
        scene.step(open, DURATION_MS, opening = true)
        assertAtCells(style, scene, open)

        val close = scene.motion(style, opening = false)
        scene.step(close, 0f, opening = false)
        assertAtCells(style, scene, close)
    }

    @Test
    fun `preview items travel alone if the open page is empty`() {
        for (style in customStyles) for (opening in listOf(true, false)) {
            val visible = FolderPreviewLayout.visibleCount(style, 4)
            val scene = Scene(9, pageShift = -900f, moving = visible)
            val motion = scene.motion(style, opening)
            scene.step(motion, if (opening) 0f else DURATION_MS, opening)
            assertAtPreview(style, scene, motion)
            scene.step(motion, if (opening) DURATION_MS else 0f, opening)
            for (i in 0 until visible) {
                assertEquals(scene.cellX(i) - 900f, motion.centerX[i], 0.01f, "$style item $i")
                assertEquals(scene.cellY(i), motion.centerY[i], 0.01f, "$style item $i")
            }
        }
    }

    @Test
    fun `stagger has a fixed cap for every number of items`() = forEachScene { style, scene ->
        for (opening in listOf(true, false)) {
            val motion = scene.motion(style, opening)
            val delays = (0 until scene.count).map(motion::delay)
            assertTrue(delays.all { it in 0f..FolderMotion.MAX_STAGGER_MS + 0.01f }, "$style $delays")
            assertEquals(0f, delays.min(), 0.01f, "$style starts at once")
        }
        val expected = (StackMotion.STEP_MS * (scene.count - 1)).coerceAtMost(FolderMotion.MAX_STAGGER_MS)
        if (style == FolderPreviewStyle.STACK) assertEquals(expected, scene.motion(style, true).stagger, 0.01f)
    }

    @Test
    fun `short folder durations shorten the stagger`() = forEachScene { style, scene ->
        val duration = 100f
        for (opening in listOf(true, false)) {
            val motion = scene.motion(style, opening)
            val waitEnd = duration * FolderMotion.MAX_STAGGER_SHARE + 1f
            motion.update(waitEnd, duration, 0.5f, 0.7f)
            // Every item is on its way after the longest allowed wait and arrives in time.
            val message = "$style ${scene.count} opening=$opening"
            assertTrue(motion.progress.all { if (opening) it > 0f else it < 1f }, message)
            motion.update(duration, duration, 0f, 1f)
            assertTrue(motion.progress.all { it == if (opening) 1f else 0f }, message)
        }
    }

    @Test
    fun `stack is dealt from front to back`() {
        for (count in 1..40) {
            val motion = Scene(count).motion(FolderPreviewStyle.STACK, opening = true)
            val delays = (0 until count).map(motion::delay)
            assertEquals(delays.sorted(), delays)
            assertEquals(count, delays.distinct().size)
            // Item 0 is on top, the last hidden card at the bottom.
            assertContentEquals(IntArray(count) { count - 1 - it }, motion.drawOrder)
        }
    }

    @Test
    fun `first app releases near cells first and stays on top`() {
        for (count in 1..40) {
            val scene = Scene(count)
            val motion = scene.motion(FolderPreviewStyle.FIRST_APP, opening = true)
            fun distance(i: Int) = hypot(scene.cellX(i) - scene.cellX(0), scene.cellY(i) - scene.cellY(0))
            assertEquals(0f, motion.delay(0))
            assertEquals(0, motion.drawOrder.last())
            assertEquals((0 until count).toList(), motion.drawOrder.sorted())
            for (a in 1 until count) for (b in 1 until count) {
                if (distance(a) < distance(b) - 0.01f) {
                    assertTrue(motion.delay(a) < motion.delay(b), "$count: $a before $b")
                    assertTrue(motion.drawOrder.indexOf(a) > motion.drawOrder.indexOf(b), "$count: $a over $b")
                }
            }
        }
    }

    @Test
    fun `items next to the first app are pushed in different directions`() {
        val scene = Scene(9)
        val motion = scene.motion(FolderPreviewStyle.FIRST_APP, opening = true)
        scene.step(motion, 150f, opening = true)
        val right = 1
        val below = scene.columns
        val diagonal = scene.columns + 1
        assertTrue(motion.centerX[right] - motion.centerX[0] > 40f)
        assertTrue(abs(motion.centerY[right] - motion.centerY[0]) < 25f)
        assertTrue(motion.centerY[below] - motion.centerY[0] > 40f)
        assertTrue(abs(motion.centerX[below] - motion.centerX[0]) < 25f)
        assertTrue(motion.centerX[diagonal] - motion.centerX[0] > 30f)
        assertTrue(motion.centerY[diagonal] - motion.centerY[0] > 30f)
    }

    @Test
    fun `closing mirrors opening`() = forEachScene { style, scene ->
        val open = scene.motion(style, opening = true)
        val close = scene.motion(style, opening = false)
        assertContentEquals(open.drawOrder, close.drawOrder)
        // The first app leads in both directions, everything else returns in reverse order.
        val mirrored = if (style == FolderPreviewStyle.FIRST_APP) 1 else 0
        for (i in mirrored until scene.count) {
            assertEquals(open.stagger, open.delay(i) + close.delay(i), 0.01f, "$style ${scene.count}")
        }
        // Equal item and folder progress puts an item on the same spot in both directions.
        val travel = DURATION_MS - open.stagger
        for (i in mirrored until scene.count) {
            for (share in listOf(0f, 0.1f, 0.25f)) {
                val moved = FolderSpringEasing.at(share)
                close.update(close.delay(i) + share * travel, DURATION_MS, 0.6f, 0.8f)
                assertEquals(1f - moved, close.progress[i], 0.001f)
                open.update(open.delay(i) + share * travel, DURATION_MS, 0.6f, 0.8f)
                assertEquals(moved, open.progress[i], 0.001f)
            }
        }
    }

    @Test
    fun `no item leaves the folder box`() {
        for (style in customStyles) for (count in 1..40) for (opening in listOf(true, false)) {
            for (previewLeft in listOf(60f, 330f)) {
                val scene = Scene(count, previewLeft = previewLeft)
                val motion = scene.motion(style, opening)
                var elapsed = 0f
                while (elapsed <= DURATION_MS) {
                    scene.step(motion, elapsed, opening)
                    val box = scene.box(elapsed, opening)
                    for (i in 0 until count) {
                        // Icon artwork fills 92 percent of the icon square.
                        val half = motion.size[i] * 0.46f
                        val message = "$style $count item $i opening=$opening at $elapsed ms"
                        assertTrue(motion.centerX[i] - half >= box[0] - 1f, message)
                        assertTrue(motion.centerY[i] - half >= box[1] - 1f, message)
                        assertTrue(motion.centerX[i] + half <= box[2] + 1f, message)
                        assertTrue(motion.centerY[i] + half <= box[3] + 1f, message)
                    }
                    elapsed += 8f
                }
            }
        }
    }

    @Test
    fun `waiting items follow the box of a folder that opens away from its dock icon`() {
        for (style in customStyles) for (opening in listOf(true, false)) {
            val scene = Scene(9, previewTop = 1900f)
            assertTrue(scene.previewTop > scene.folderTop + scene.folderHeight)
            val motion = scene.motion(style, opening)
            var elapsed = 0f
            while (elapsed <= DURATION_MS) {
                scene.step(motion, elapsed, opening)
                val box = scene.box(elapsed, opening)
                for (i in 0 until scene.count) {
                    val half = motion.size[i] * 0.46f
                    assertTrue(motion.centerY[i] + half <= box[3] + 1f, "$style item $i at $elapsed ms")
                    assertTrue(motion.centerY[i] - half >= box[1] - 1f, "$style item $i at $elapsed ms")
                }
                elapsed += 8f
            }
        }
    }

    @Test
    fun `motion has no jumps and alpha never flickers`() = forEachScene { style, scene ->
        for (opening in listOf(true, false)) {
            val motion = scene.motion(style, opening)
            scene.step(motion, 0f, opening)
            val x = motion.centerX.copyOf()
            val y = motion.centerY.copyOf()
            val size = motion.size.copyOf()
            val alpha = motion.alpha.copyOf()
            // The folder corner and an item on its own way never add up to more than this per ms.
            val longestStep = 0.02f * hypot(scene.folderWidth, scene.folderHeight)
            var elapsed = 1f
            while (elapsed <= DURATION_MS) {
                scene.step(motion, elapsed, opening)
                for (i in 0 until scene.count) {
                    val message = "$style ${scene.count} item $i opening=$opening at $elapsed ms"
                    val step = hypot(motion.centerX[i] - x[i], motion.centerY[i] - y[i])
                    assertTrue(step < longestStep, message)
                    assertTrue(abs(motion.size[i] - size[i]) < 2.5f, message)
                    if (opening) assertTrue(motion.alpha[i] >= alpha[i], message)
                    if (!opening) assertTrue(motion.alpha[i] <= alpha[i], message)
                }
                motion.centerX.copyInto(x)
                motion.centerY.copyInto(y)
                motion.size.copyInto(size)
                motion.alpha.copyInto(alpha)
                elapsed += 1f
            }
        }
    }

    @Test
    fun `items are opaque before they show up from behind their cover`() {
        for (style in customStyles) for (count in 4..40) for (opening in listOf(true, false)) {
            val scene = Scene(count)
            val motion = scene.motion(style, opening)
            var elapsed = 0f
            while (elapsed <= DURATION_MS) {
                scene.step(motion, elapsed, opening)
                for (i in motion.visible until count) {
                    if (motion.alpha[i] >= 1f) continue
                    val cover = if (style == FolderPreviewStyle.STACK) i - 1 else 0
                    val distance = hypot(
                        motion.centerX[i] - motion.centerX[cover],
                        motion.centerY[i] - motion.centerY[cover],
                    )
                    val visibleRim = distance + (motion.size[i] - motion.size[cover]) * 0.46f
                    // The fade is over before a third of the item can be seen.
                    assertTrue(visibleRim <= 0.3f * motion.size[i], "$style $count item $i $visibleRim px")
                }
                elapsed += 1f
            }
        }
    }

    @Test
    fun `items of the closed preview are not cut off by its shape`() = forEachScene { style, scene ->
        for (rtl in listOf(false, true)) {
            val mirrored = Scene(scene.count, rtl = rtl)
            val motion = mirrored.motion(style, opening = true)
            mirrored.step(motion, 0f, opening = true)
            val part = FloatArray(4)
            for (i in 0 until motion.visible) {
                val message = "$style ${scene.count} item $i rtl=$rtl"
                val half = motion.size[i] / 2f
                assertTrue(motion.uncutPart(i, part), message)
                assertEquals(motion.centerX[i] - half, part[0], 0.01f, message)
                assertEquals(motion.centerY[i] - half, part[1], 0.01f, message)
                assertEquals(motion.centerX[i] + half, part[2], 0.01f, message)
                assertEquals(motion.centerY[i] + half, part[3], 0.01f, message)
            }
        }
    }

    @Test
    fun `uncut items stay inside the folder box and end while it opens`() {
        val scenes = listOf(Scene(9), Scene(12, pageShift = -900f), Scene(12, pageShift = 900f), Scene(9, previewTop = 1900f))
        val part = FloatArray(4)
        for (style in customStyles) for (scene in scenes) for (opening in listOf(true, false)) {
            val motion = scene.motion(style, opening)
            var elapsed = 0f
            while (elapsed <= DURATION_MS) {
                scene.step(motion, elapsed, opening)
                val box = scene.box(elapsed, opening)
                for (i in 0 until motion.visible) {
                    if (!motion.uncutPart(i, part)) continue
                    val message = "$style item $i opening=$opening at $elapsed ms"
                    assertTrue(scene.folderProgress(elapsed, opening) < FolderMotion.UNCUT_END, message)
                    assertTrue(part[0] >= box[0] - 0.01f && part[1] >= box[1] - 0.01f, message)
                    assertTrue(part[2] <= box[2] + 0.01f && part[3] <= box[3] + 0.01f, message)
                }
                elapsed += 4f
            }
        }
    }

    @Test
    fun `stack disc belongs to the closed preview only`() {
        val scene = Scene(9)
        val motion = scene.motion(FolderPreviewStyle.STACK, opening = true)
        scene.step(motion, 0f, opening = true)
        assertEquals(listOf(1f, 1f, 1f, 0f), (0..3).map(motion::backdrop))
        scene.step(motion, DURATION_MS, opening = true)
        assertTrue((0 until 9).all { motion.backdrop(it) == 0f })

        val first = scene.motion(FolderPreviewStyle.FIRST_APP, opening = true)
        scene.step(first, 0f, opening = true)
        assertTrue((0 until 9).all { first.backdrop(it) == 0f })
    }

    @Test
    fun `right to left layouts mirror the motion`() {
        for (style in customStyles) for (count in listOf(3, 9, 20)) {
            val ltr = Scene(count)
            val center = ltr.folderLeft + ltr.folderWidth / 2f
            val mirroredPreview = 2f * center - ltr.previewLeft - ltr.previewSize
            val rtl = Scene(count, previewLeft = mirroredPreview, rtl = true)
            val a = ltr.motion(style, opening = true)
            val b = rtl.motion(style, opening = true)
            for (elapsed in listOf(0f, 60f, 140f, DURATION_MS)) {
                ltr.step(a, elapsed, opening = true)
                rtl.step(b, elapsed, opening = true)
                for (i in 0 until count) {
                    assertEquals(2f * center - a.centerX[i], b.centerX[i], 0.05f, "$style $count item $i")
                    assertEquals(a.centerY[i], b.centerY[i], 0.05f, "$style $count item $i")
                }
            }
        }
    }

    @Test
    fun `closing from a later page still ends on the static preview`() {
        for (style in customStyles) {
            val scene = Scene(12, pageShift = -900f)
            val motion = scene.motion(style, opening = false)
            scene.step(motion, 0f, opening = false)
            // The preview items start on their own page next to the folder.
            assertTrue(motion.centerX[0] < scene.folderLeft)
            scene.step(motion, DURATION_MS, opening = false)
            assertAtPreview(style, scene, motion)
        }
    }

    @Test
    fun `items of a later page never follow the first app out of the folder box`() {
        for (style in customStyles) for (opening in listOf(true, false)) {
            val scene = Scene(12, pageShift = -900f)
            val motion = scene.motion(style, opening)
            var elapsed = 0f
            while (elapsed <= DURATION_MS) {
                scene.step(motion, elapsed, opening)
                val box = scene.box(elapsed, opening)
                for (i in motion.visible until scene.count) {
                    val half = motion.size[i] * 0.46f
                    val message = "$style item $i opening=$opening at $elapsed ms"
                    assertTrue(motion.centerX[i] - half >= box[0] - 1f, message)
                    assertTrue(motion.centerX[i] + half <= box[2] + 1f, message)
                }
                elapsed += 8f
            }
        }
    }

    @Test
    fun `spring starts at rest and ends exactly at the target`() {
        assertEquals(0f, FolderSpringEasing.at(0f))
        assertEquals(1f, FolderSpringEasing.at(1f), 0.000001f)
        val samples = (0..1000).map { FolderSpringEasing.at(it / 1000f) }
        assertTrue(samples.max() in 1.005f..1.02f)
        assertTrue(samples.min() >= 0f)
    }

    @Test
    fun `placing all items allocates nothing`() {
        val threads = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
        val thread = Thread.currentThread().id
        for (style in customStyles) {
            val scene = Scene(40)
            val motion = scene.motion(style, opening = true)
            fun run(times: Int) {
                for (n in 0 until times) motion.update(n % DURATION_MS, DURATION_MS, 0.5f, 0.7f)
            }
            run(20_000)
            val before = threads.getThreadAllocatedBytes(thread)
            run(10_000)
            val allocated = threads.getThreadAllocatedBytes(thread) - before
            assertTrue(allocated < 10_000, "$style allocated $allocated bytes in 10000 frames")
        }
    }

    @Test
    fun `view transform reproduces the static preview rectangle`() {
        // Static preview: icon with 171 px intrinsic size, content view with a 148 px icon.
        val contentScale = 157f * 0.44f / 148f
        val origin = -10f
        val viewLeft = 30f
        val viewWidth = 219f
        val iconSize = 148f
        for (style in customStyles) for (index in 0 until FolderPreviewLayout.visibleCount(style, 4)) {
            for (pivot in listOf(0f, viewWidth / 2f, 125f)) {
                val scene = Scene(4)
                val motion = scene.motion(style, opening = true)
                scene.step(motion, 0f, opening = true)
                val arm = viewWidth / 2f - pivot
                val scale = FolderIconTransform.scale(motion.size[index], iconSize, contentScale)
                val translation = FolderIconTransform.translation(
                    motion.centerX[index], origin, contentScale, viewLeft + pivot, arm, scale,
                )
                // Rebuild the rendered icon from the view properties.
                val left = origin + contentScale *
                    (viewLeft + translation + pivot + (arm - iconSize / 2f) * scale)
                val slot = scene.slot(style, index)
                assertEquals(scene.previewLeft + slot.transX, left, 0.01f)
                assertEquals(slot.scale * 171f, contentScale * iconSize * scale, 0.01f)
            }
        }
    }

    @Test
    fun `view transform is neutral in the open cell`() {
        val scale = FolderIconTransform.scale(148f, 148f, 1f)
        assertEquals(1f, scale)
        val center = 61f + 219f + 109.5f
        assertEquals(0f, FolderIconTransform.translation(center, 61f, 1f, 219f + 0f, 109.5f, scale), 0.0001f)
    }

    private companion object {
        const val PADDING = 21f
        const val FOOTER = 147f
        const val DURATION_MS = 420f
        const val FOLDER_MS = 400f
    }
}
