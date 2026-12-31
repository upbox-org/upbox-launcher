package app.upbox.screenshot

import android.animation.AnimatorSet
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Region
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.test.core.app.ApplicationProvider
import app.lawnchair.icons.shape.IconShape
import app.upbox.style.StyleHooks
import app.upbox.style.StyleRepository
import app.upbox.style.model.FolderOpenShape
import app.upbox.style.model.FolderPreviewStyle
import app.upbox.style.model.FolderStyleConfig
import app.upbox.style.model.StyleConfig
import com.android.launcher3.BubbleTextView
import com.android.launcher3.LauncherSettings
import com.android.launcher3.R
import com.android.launcher3.dragndrop.DragController
import com.android.launcher3.folder.Folder
import com.android.launcher3.folder.FolderAnimationCreator
import com.android.launcher3.folder.FolderGridOrganizer
import com.android.launcher3.folder.FolderIcon
import com.android.launcher3.folder.FolderPagedView
import com.android.launcher3.graphics.PathWrapper
import com.android.launcher3.icons.BitmapInfo
import com.android.launcher3.model.ModelWriter
import com.android.launcher3.model.data.FolderInfo
import com.android.launcher3.views.BaseDragLayer
import java.time.Duration
import kotlin.math.hypot
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer

private fun backgroundPath(folder: Folder): Path {
    val outline = StyleHooks.folderClip(folder).outline?.path
    assertNotNull("no revealed background outline", outline)
    return Path(outline!!)
}

private fun contains(path: Path, x: Float, y: Float): Boolean {
    val region = Region()
    region.setPath(path, Region(-10000, -10000, 10000, 10000))
    return region.contains(x.toInt(), y.toInt())
}

private fun contains(rect: android.graphics.RectF, x: Float, y: Float): Boolean {
    val cx = rect.centerX()
    val cy = rect.centerY()
    val nx = (x - cx) / (rect.width() / 2f)
    val ny = (y - cy) / (rect.height() / 2f)
    return nx * nx + ny * ny <= 1.02f
}

/**
 * Real folder animations in the legacy (non-spring) path, where animators can be set to an exact
 * progress. The geometry is the one that also reaches the spring animations through
 * FolderAnimationData and ClipRevealData.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp-420dpi")
class FolderOpenFitAnimationTest {

    @Before
    fun stepThroughFrames() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(FRAME_MS))
    }

    @After
    fun resetStyle() {
        StyleRepository.reset(ApplicationProvider.getApplicationContext())
    }

    @Test
    fun `circle and oval folders keep animation coordinates and content clip aligned`() {
        for (shape in listOf(FolderOpenShape.CIRCLE, FolderOpenShape.OVAL)) {
            for (apps in listOf(9, 12)) {
                val label = "$shape apps=$apps"
                val scene = Scene(apps, shape)
                val previewCenters = scene.closedPreviewCenters()
                val animator = scene.startOpening()

                scene.seekToProgress(animator, 0f)
                val background = backgroundPath(scene.folder)
                val firstPageIcons = scene.previewIcons()
                for ((index, view) in firstPageIcons.withIndex()) {
                    val icon = view as BubbleTextView
                    val actual = scene.iconCenterInDragLayer(icon)
                    val expected = previewCenters[index]
                    val distance = hypot(actual[0] - expected[0], actual[1] - expected[1])
                    assertTrue(
                        "$label: preview icon $index is ${"%.1f".format(distance)} px away " +
                            "from the closed preview at progress 0 (actual ${actual[0]},${actual[1]} " +
                            "expected ${expected[0]},${expected[1]})",
                        distance <= PREVIEW_TOLERANCE_PX,
                    )
                    val inFolder = scene.toFolder(
                        icon,
                        scene.iconBounds(icon).exactCenterX(),
                        scene.iconBounds(icon).exactCenterY(),
                    )
                    assertTrue(
                        "$label: preview icon $index centre $inFolder is outside the revealed " +
                            "background at progress 0",
                        contains(background, inFolder.first, inFolder.second),
                    )
                }

                for (progress in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
                    scene.seekToProgress(animator, progress)
                    val clipped = scene.firstPageIconClippedByContentReveal()
                    assertTrue(
                        "$label: progress $progress clips first-page content inside background: $clipped",
                        clipped == null,
                    )
                    val visibleOtherPage = scene.otherPageVisible(label, progress)
                    assertTrue(
                        "$label: progress $progress shows another page: $visibleOtherPage",
                        visibleOtherPage == null,
                    )
                }
                assertEquals("$label: Folder paddingLeft", 0, scene.folder.paddingLeft)
                assertEquals("$label: Folder paddingTop", 0, scene.folder.paddingTop)
                assertEquals("$label: Folder paddingRight", 0, scene.folder.paddingRight)

                animator.cancel()
            }
        }
    }

    @Test
    fun `first opening of a multi-page ellipse keeps the centred name centred`() {
        for (shape in listOf(FolderOpenShape.CIRCLE, FolderOpenShape.OVAL)) {
            val label = "$shape 12 apps"
            val scene = Scene(12, shape, title = "System")
            val animator = scene.startOpening()
            assertFalse(
                "$label: folder already has the multi-page animation flag",
                scene.folder.info.hasOption(com.android.launcher3.model.data.FolderInfo.FLAG_MULTI_PAGE_ANIMATION),
            )
            for (progress in listOf(0.1f, 0.25f, 0.5f, 0.75f, 0.9f)) {
                scene.seekToProgress(animator, progress)
                val name = scene.folder.getUpboxFolderName()
                assertEquals("$label: name shift at $progress", 0f, name.translationX, 0.01f)
            }
            animator.end()
            scene.run(SETTLE_MS)
            val name = scene.folder.getUpboxFolderName()
            val center = scene.toFolder(name, name.width / 2f, name.height / 2f)
            assertEquals(
                "$label: name not centred",
                scene.folder.width / 2f,
                center.first,
                1.5f,
            )
        }
    }

    @Test
    fun `renaming an open ellipse keeps the longer name readable and fitted`() {
        for (shape in listOf(FolderOpenShape.CIRCLE, FolderOpenShape.OVAL)) {
            val label = "$shape rename"
            val scene = Scene(9, shape)
            val animator = scene.startOpening()
            animator.end()
            scene.run(SETTLE_MS)
            assertTrue("$label: folder is not open", scene.folder.isOpen)
            val name = scene.folder.getUpboxFolderName()
            val longer = "A much longer folder name"
            name.setText(longer)
            scene.run(FRAME_MS * 6L)

            assertEquals("$label: title text", longer, name.text.toString())
            assertTrue("$label: text cut while editing", !scene.textCut(name, longer))
            val sizeWhileEditing = name.width
            assertTrue("$label: name stayed at old width", sizeWhileEditing > 0)

            (name as com.android.launcher3.ExtendedEditText).dispatchBackKey()
            scene.run(FRAME_MS * 6L)
            assertTrue("$label: rename closed the folder", scene.folder.isOpen)
            assertNotNull("$label: folder was removed", scene.folder.parent)
            assertFalse("$label: confirmed name is cut", scene.textCut(name, longer))
            val titleCenter = scene.toFolder(name, name.width / 2f, name.height / 2f)
            val shapeBounds = StyleHooks.openFolderRevealBounds(
                scene.folder,
                shape,
                Rect(0, 0, scene.folder.width, scene.folder.height),
            )
            assertNotNull("$label: no ellipse geometry after rename", shapeBounds)
            val titleWidth = name.paint.measureText(longer)
            for ((x, y) in listOf(
                name.width / 2f - titleWidth / 2f to name.height / 2f,
                name.width / 2f + titleWidth / 2f to name.height / 2f,
            )) {
                val point = scene.toFolder(name, x, y)
                assertTrue(
                    "$label: confirmed title at $point lies outside $shapeBounds",
                    contains(shapeBounds!!, point.first, point.second),
                )
            }
            assertEquals("$label: title not centred", scene.folder.width / 2f, titleCenter.first, 2f)
        }
    }

    private class Scene(
        private val apps: Int,
        val shape: FolderOpenShape,
        private val title: String = "Folder",
    ) {
        private val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        private val context = HostContext(activity)
        val dragLayer = TestDragLayer(context).also { context.layer = it }
        private val icon: FolderIcon
        val folder: Folder get() = icon.folder

        init {
            StyleRepository.write(
                context,
                StyleConfig(
                    folder = FolderStyleConfig(
                        iconShape = IconShape.Circle.toString(),
                        previewStyle = FolderPreviewStyle.GRID,
                        openBackgroundColor = Color.rgb(240, 220, 230),
                        openShape = shape,
                    ),
                ),
            )
            icon = FolderIcon.inflateFolderAndIcon(
                R.layout.folder_icon,
                context,
                null,
                folderInfo(apps, title),
            )
            val profile = context.deviceProfile
            val width = activity.resources.displayMetrics.widthPixels
            val height = activity.resources.displayMetrics.heightPixels
            dragLayer.addView(
                icon,
                BaseDragLayer.LayoutParams(width / 4, profile.iconSizePx * 2).apply {
                    customPosition = true
                    y = height - profile.iconSizePx * 3
                },
            )
            activity.setContentView(dragLayer, FrameLayout.LayoutParams(width, height))
            run(100)
            icon.previewItemManager.recomputePreviewDrawingParams()
        }

        fun run(millis: Long) {
            val looper = Shadows.shadowOf(Looper.getMainLooper())
            repeat((millis / FRAME_MS).toInt()) { looper.idleFor(Duration.ofMillis(FRAME_MS)) }
        }

        fun previewIcons(): List<View> =
            FolderGridOrganizer.createFolderGridOrganizer(context.deviceProfile)
                .setFolderInfo(folder.info)
                .previewItemsForPage(0, folder.iconsInReadingOrder)

        fun startOpening(): AnimatorSet {
            folder.animateOpen()
            run(FRAME_MS)
            val field = Folder::class.java.getDeclaredField("mCurrentAnimator")
            field.isAccessible = true
            val animator = field.get(folder) as? AnimatorSet
            if (animator != null) {
                animator.pause()
                return animator
            }
            val managerMethod = Folder::class.java.getDeclaredMethod("getFolderAnimationManager")
            managerMethod.isAccessible = true
            val manager = managerMethod.invoke(folder) as FolderAnimationCreator
            return manager.createAnimatorSet(true)
        }

        fun seekToProgress(animator: AnimatorSet, target: Float) {
            val duration = animator.totalDuration
            if (target <= 0f) {
                animator.currentPlayTime = 0L
                return
            }
            if (target >= 1f) {
                animator.currentPlayTime = duration
                return
            }
            var low = 0L
            var high = duration
            repeat(24) {
                val mid = (low + high) / 2
                animator.currentPlayTime = mid
                val progress = StyleHooks.folderClip(folder).progress
                if (progress < target) low = mid else high = mid
            }
            animator.currentPlayTime = high
        }

        fun closedPreviewCenters(): List<FloatArray> {
            icon.previewItemManager.recomputePreviewDrawingParams()
            val bg = icon.folderBackground
            val scale = draggedScale(icon)
            val position = Rect()
            dragLayer.getDescendantRectRelativeToSelf(icon, position)
            val radius = bg.radius.toFloat()
            val baseOffsetX = bgBoundsCenterX() - radius
            val baseOffsetY = bgBoundsCenterY() - radius
            val rule = icon.layoutRule
            val count = minOf(4, apps)
            val paramsClass = Class.forName("com.android.launcher3.folder.PreviewItemDrawingParams")
            val ctor = paramsClass.getDeclaredConstructor(
                Float::class.javaPrimitiveType,
                Float::class.javaPrimitiveType,
                Float::class.javaPrimitiveType,
            )
            ctor.isAccessible = true
            val method = rule.javaClass.getMethod(
                "computePreviewItemDrawingParams",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                paramsClass,
            )
            val transX = paramsClass.getDeclaredField("transX").apply { isAccessible = true }
            val transY = paramsClass.getDeclaredField("transY").apply { isAccessible = true }
            val itemScale = paramsClass.getDeclaredField("scale").apply { isAccessible = true }
            val halfIcon = rule.iconSize * 0.5f
            return (0 until count).map { index ->
                val params = ctor.newInstance(0f, 0f, 0f)
                method.invoke(rule, index, count, params)
                val pScale = itemScale.getFloat(params)
                FloatArray(2).also {
                    it[0] = position.left + (baseOffsetX + transX.getFloat(params) + halfIcon * pScale) * scale
                    it[1] = position.top + (baseOffsetY + transY.getFloat(params) + halfIcon * pScale) * scale
                }
            }
        }

        private fun bgBoundsCenterX(): Float {
            val bounds = Rect()
            icon.getPreviewBounds(bounds)
            return bounds.exactCenterX()
        }

        private fun bgBoundsCenterY(): Float {
            val bounds = Rect()
            icon.getPreviewBounds(bounds)
            return bounds.exactCenterY()
        }

        private fun draggedScale(view: View): Float {
            val rect = Rect()
            return dragLayer.getDescendantRectRelativeToSelf(view, rect)
        }

        fun iconBounds(icon: BubbleTextView): Rect {
            val bounds = Rect()
            icon.getIconBounds(bounds)
            return bounds
        }

        fun iconCenterInDragLayer(icon: BubbleTextView): FloatArray {
            val bounds = iconBounds(icon)
            val point = floatArrayOf(bounds.exactCenterX(), bounds.exactCenterY())
            dragLayer.getDescendantCoordRelativeToSelf(icon, point)
            return point
        }

        fun textCut(name: android.widget.TextView, text: String): Boolean {
            val layout = name.layout ?: return true
            if (layout.getEllipsisCount(0) > 0) return true
            if (layout.getLineWidth(0) < name.paint.measureText(text) - 1f) return true
            return false
        }

        fun firstPageIconClippedByContentReveal(): String? {
            val clip = contentClipPath() ?: return null
            val background = backgroundPath(folder)
            val clipBounds = RectF().also { clip.computeBounds(it, true) }
            val backgroundBounds = RectF().also { background.computeBounds(it, true) }
            val content = folder.content
            val page = content.getPageAt(0) ?: return "no first page"
            val container = page.shortcutsAndWidgets
            for (i in 0 until container.childCount) {
                val child = container.getChildAt(i) as? BubbleTextView ?: continue
                for ((x, y) in visualSamples(child)) {
                    val folderPoint = toFolder(child, x, y)
                    if (!contains(background, folderPoint.first, folderPoint.second)) continue
                    val contentPoint = toContent(child, x, y)
                    if (!contains(clip, contentPoint.first, contentPoint.second)) {
                        return "${child.text} at local ($x,$y) folder $folderPoint content $contentPoint " +
                            "clip $clipBounds background $backgroundBounds " +
                            "contentSize=${content.width}x${content.height} " +
                            "contentScale=${content.scaleX} " +
                            "scroll=${content.scrollX} pageLeft=${page.left}"
                    }
                }
            }
            return null
        }

        fun otherPageVisible(label: String, progress: Float): String? {
            val content = folder.content
            if (content.pageCount < 2) return null
            val background = backgroundPath(folder)
            val clip = contentClipPath()
            val page = content.getPageAt(1) ?: return null
            val container = page.shortcutsAndWidgets
            for (i in 0 until container.childCount) {
                val child = container.getChildAt(i) as? BubbleTextView ?: continue
                if (child.visibility != View.VISIBLE) continue
                for ((x, y) in visualSamples(child)) {
                    val folderPoint = toFolder(child, x, y)
                    if (contains(background, folderPoint.first, folderPoint.second)) {
                        return "${child.text} at folder $folderPoint inside background"
                    }
                    if (clip != null) {
                        val contentPoint = toContent(child, x, y)
                        if (contains(clip, contentPoint.first, contentPoint.second)) {
                            return "${child.text} at content $contentPoint inside content clip"
                        }
                    }
                }
            }
            return null
        }

        private fun visualSamples(child: BubbleTextView): List<Pair<Float, Float>> {
            val result = ArrayList<Pair<Float, Float>>()
            val icon = Rect()
            child.getIconBounds(icon)
            fun addRect(rect: Rect) {
                val stepX = maxOf(2, rect.width() / 8)
                val stepY = maxOf(2, rect.height() / 8)
                var x = rect.left
                while (x <= rect.right) {
                    var y = rect.top
                    while (y <= rect.bottom) {
                        result.add(x.toFloat() to y.toFloat())
                        y += stepY
                    }
                    if (rect.right - x < stepX) {
                        result.add(rect.right.toFloat() to rect.top.toFloat())
                        result.add(rect.right.toFloat() to rect.bottom.toFloat())
                    }
                    x += stepX
                }
                for ((cx, cy) in listOf(
                    rect.left to rect.top,
                    rect.right to rect.top,
                    rect.left to rect.bottom,
                    rect.right to rect.bottom,
                )) result.add(cx.toFloat() to cy.toFloat())
            }
            addRect(icon)
            val paint = child.paint
            val text = child.text?.toString().orEmpty()
            if (text.isNotEmpty()) {
                val available = (child.width - child.paddingLeft - child.paddingRight).coerceAtLeast(0)
                val textWidth = minOf(paint.measureText(text), available.toFloat())
                val fm = paint.fontMetrics
                val textLeft = ((child.width - textWidth) / 2f).toInt()
                val textTop = icon.bottom + child.compoundDrawablePadding
                val textBottom = (textTop + fm.bottom - fm.top).toInt().coerceAtMost(child.height)
                addRect(Rect(textLeft, textTop, (textLeft + textWidth).toInt(), textBottom))
            }
            return result
        }

        private fun contentClipPath(): Path? {
            val field = FolderPagedView::class.java.getDeclaredField("mClipPath")
            field.isAccessible = true
            val wrapper = field.get(folder.content) as? PathWrapper ?: return null
            val path = wrapper.path
            return if (path.isEmpty) null else Path(path)
        }

        fun toFolder(view: View, x: Float, y: Float): Pair<Float, Float> =
            toAncestor(view, folder, x, y)

        private fun toContent(view: View, x: Float, y: Float): Pair<Float, Float> =
            toAncestor(view, folder.content, x, y)

        private fun toAncestor(view: View, ancestor: View, x: Float, y: Float): Pair<Float, Float> {
            var vx = x
            var vy = y
            var current: View = view
            val pts = FloatArray(2)
            while (current !== ancestor) {
                pts[0] = vx
                pts[1] = vy
                current.matrix.mapPoints(pts)
                vx = pts[0] + current.left
                vy = pts[1] + current.top
                current = current.parent as? View ?: break
            }
            return vx to vy
        }
    }

    private class HostContext(base: Context) : FolderTestContext(base, night = false) {
        lateinit var layer: TestDragLayer
        private val drags: DragController<*> = Mockito.mock(DragController::class.java)
        private val modelWriter: ModelWriter = Mockito.mock(ModelWriter::class.java)

        override fun getDragLayer(): BaseDragLayer<*> = layer

        override fun getModelWriter(): ModelWriter = modelWriter

        override fun getItemOnClickListener() = View.OnClickListener { view ->
            if (view is FolderIcon && !view.folder.isOpen) view.folder.animateOpen()
        }

        @Suppress("UNCHECKED_CAST")
        override fun <T : DragController<*>> getDragController(): T = drags as T
    }

    private class TestDragLayer(context: HostContext) :
        BaseDragLayer<HostContext>(context, null, 1) {
        init {
            mControllers = emptyArray()
        }
    }

    private companion object {
        const val FRAME_MS = 16L
        const val SETTLE_MS = 3000L
        const val PREVIEW_TOLERANCE_PX = 8f

        fun folderInfo(apps: Int, title: String) = FolderInfo().apply {
            id = 7
            this.title = title
            container = LauncherSettings.Favorites.CONTAINER_DESKTOP
            repeat(apps) { index ->
                val color = Color.HSVToColor(floatArrayOf(index * 31f % 360f, 0.8f, 0.8f))
                val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(color)
                add(
                    TestWorkspaceItemInfo().apply {
                        id = 100 + index
                        this.title = "App $index"
                        rank = index
                        intent = Intent()
                        this.bitmap = BitmapInfo(bitmap, color)
                    },
                )
            }
        }
    }
}
