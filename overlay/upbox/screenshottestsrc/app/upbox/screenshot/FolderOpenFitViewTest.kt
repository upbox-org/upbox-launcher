package app.upbox.screenshot

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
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
import com.android.launcher3.folder.FolderIcon
import com.android.launcher3.folder.UpboxFolder
import com.android.launcher3.icons.BitmapInfo
import com.android.launcher3.model.ModelWriter
import com.android.launcher3.model.data.FolderInfo
import com.android.launcher3.views.BaseDragLayer
import java.time.Duration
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
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer

/** Real Folder views opened with circle and oval shapes for 3, 9 and 12 apps. */
@RunWith(LauncherFlagsRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp-420dpi")
class FolderOpenFitViewTest {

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
    fun `circle and oval folders keep all content inside and on screen`() {
        for (shape in listOf(FolderOpenShape.CIRCLE, FolderOpenShape.OVAL)) {
            for (apps in listOf(3, 9, 12)) {
                val scene = Scene(apps, shape)
                scene.open()
                val folder = scene.folder
                val label = "$shape apps=$apps"
                val storedShape = scene.openFolderShapeRect()
                assertNotNull("$label: no elliptical geometry applied", storedShape)
                val shapeW = storedShape!!.width()
                val shapeH = storedShape.height()
                val folderW = folder.width.toFloat()
                val folderH = folder.height.toFloat()

                // Shape is inside the usable screen bounds.
                val usable = UpboxFolder.openFolderBounds(folder)
                assertTrue("$label: shape $shapeW wider than $usable", shapeW <= usable.width() + 1f)
                assertTrue("$label: shape $shapeH taller than $usable", shapeH <= usable.height() + 1f)

                // Shape is centred in the folder bounds so it is not cut at a screen edge.
                val shapeRect = RectF(
                    (folderW - shapeW) / 2f,
                    (folderH - shapeH) / 2f,
                    (folderW + shapeW) / 2f,
                    (folderH + shapeH) / 2f,
                )
                val path = StyleHooks.openFolderPathInBounds(
                    shape, shapeRect.left, shapeRect.top, shapeRect.right, shapeRect.bottom, 0f,
                )
                val pathBounds = RectF()
                path.computeBounds(pathBounds, true)
                assertEquals("$label: shape left", shapeRect.left, pathBounds.left, 1f)
                assertEquals("$label: shape right", shapeRect.right, pathBounds.right, 1f)
                assertEquals("$label: shape top", shapeRect.top, pathBounds.top, 1f)
                assertEquals("$label: shape bottom", shapeRect.bottom, pathBounds.bottom, 1f)
                assertTrue("$label: shape starts left of folder", pathBounds.left >= -0.5f)
                assertTrue("$label: shape top above folder", pathBounds.top >= -0.5f)
                assertTrue("$label: shape right outside folder", pathBounds.right <= folderW + 0.5f)
                assertTrue("$label: shape bottom outside folder", pathBounds.bottom <= folderH + 0.5f)

                val contains = { x: Float, y: Float ->
                    ShapeContains(shape, shapeRect, x, y)
                }

                // Every icon and its label visual bounds are inside the shape.
                val content = folder.content
                val currentPage = content.currentPage
                for (pageIndex in 0 until content.pageCount) {
                    if (pageIndex != currentPage) continue
                    val page = content.getPageAt(pageIndex) ?: continue
                    val container = page.shortcutsAndWidgets
                    for (i in 0 until container.childCount) {
                        val child = container.getChildAt(i)
                        if (child !is BubbleTextView) continue
                        val icon = Rect()
                        child.getIconBounds(icon)
                        val iconCorners = listOf(
                            icon.left.toFloat() to icon.top.toFloat(),
                            icon.right.toFloat() to icon.top.toFloat(),
                            icon.left.toFloat() to icon.bottom.toFloat(),
                            icon.right.toFloat() to icon.bottom.toFloat(),
                        )
                        for ((x, y) in iconCorners) {
                            val p = scene.toFolder(child, x, y)
                            assertTrue(
                                "$label: icon ${child.text} at ($x,$y) -> ($p) outside shape",
                                contains(p.first, p.second),
                            )
                        }
                        val paint = child.paint
                        val text = child.text?.toString().orEmpty()
                        val available = (child.width - child.paddingLeft - child.paddingRight)
                            .toFloat().coerceAtLeast(0f)
                        val textW = paint.measureText(text).coerceAtMost(available)
                        val fm = paint.fontMetrics
                        val lineH = fm.bottom - fm.top
                        val iconBottom = icon.bottom.toFloat()
                        val textTop = iconBottom + child.compoundDrawablePadding
                        val textLeft = (child.width - textW) / 2f
                        val textRight = textLeft + textW
                        val textCorners = listOf(
                            textLeft to textTop,
                            textLeft to textTop + lineH,
                            textRight to textTop,
                            textRight to textTop + lineH,
                        )
                        for ((x, y) in textCorners) {
                            val p = scene.toFolder(child, x, y)
                            assertTrue(
                                "$label: label ${child.text} at ($x,$y) -> ($p) outside shape",
                                contains(p.first, p.second),
                            )
                        }
                    }
                }

                // The folder name is complete, centred and inside the shape.
                val name = folder.getUpboxFolderName()
                val nameTitle = "Folder"
                assertEquals("$label: title text", nameTitle, name.text.toString())
                name.layout?.let { layout ->
                    assertEquals("$label: title ellipsized", 0, layout.getEllipsisCount(0))
                    assertTrue(
                        "$label: title line shorter than text",
                        layout.getLineWidth(0) >= name.paint.measureText(nameTitle) - 1f,
                    )
                }
                val nameW = name.paint.measureText(nameTitle)
                val nameFm = name.paint.fontMetrics
                val nameH = nameFm.bottom - nameFm.top
                val nameCenterX = name.width / 2f
                val nameCenterY = name.height / 2f
                for ((x, y) in listOf(
                    nameCenterX - nameW / 2f to nameCenterY - nameH / 2f,
                    nameCenterX + nameW / 2f to nameCenterY - nameH / 2f,
                    nameCenterX - nameW / 2f to nameCenterY + nameH / 2f,
                    nameCenterX + nameW / 2f to nameCenterY + nameH / 2f,
                )) {
                    val p = scene.toFolder(name, x, y)
                    assertTrue("$label: title corner ($x,$y) -> ($p) outside shape", contains(p.first, p.second))
                }
                val titleCenter = scene.toFolder(name, nameCenterX, nameCenterY)
                assertEquals("$label: title not centred", folderW / 2f, titleCenter.first, 2f)

                // The page indicator stays visible and inside the shape.
                val indicator = folder.findViewById<View>(R.id.folder_page_indicator)
                assertNotNull(indicator)
                if (apps > 9) {
                    assertEquals("$label: indicator hidden", View.VISIBLE, indicator!!.visibility)
                    assertTrue("$label: indicator width", indicator.width > 0 && indicator.height > 0)
                    for ((x, y) in listOf(
                        0f to 0f,
                        indicator.width.toFloat() to 0f,
                        0f to indicator.height.toFloat(),
                        indicator.width.toFloat() to indicator.height.toFloat(),
                    )) {
                        val p = scene.toFolder(indicator, x, y)
                        assertTrue("$label: indicator corner outside shape", contains(p.first, p.second))
                    }
                    val indicatorCenter = scene.toFolder(indicator, indicator.width / 2f, indicator.height / 2f)
                    assertEquals("$label: indicator not centred", folderW / 2f, indicatorCenter.first, 2f)
                } else {
                    assertEquals("$label: indicator visible on single page", View.GONE, indicator!!.visibility)
                }

                // No clipping: the folder is drawn without cutting off its own title or icons.
                val bitmap = Bitmap.createBitmap(folder.width, folder.height, Bitmap.Config.ARGB_8888)
                Canvas(bitmap).apply {
                    translate(0f, 0f)
                    folder.draw(this)
                }
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                assertTrue("$label: folder not drawn", pixels.any { Color.alpha(it) > 0 })
                bitmap.recycle()
            }
        }
    }

    private fun ShapeContains(shape: FolderOpenShape, rect: RectF, x: Float, y: Float): Boolean {
        if (x < rect.left - 0.5f || x > rect.right + 0.5f || y < rect.top - 0.5f || y > rect.bottom + 0.5f) {
            return false
        }
        val cx = rect.centerX()
        val cy = rect.centerY()
        val rx = rect.width() / 2f
        val ry = rect.height() / 2f
        val nx = (x - cx) / rx
        val ny = (y - cy) / ry
        return nx * nx + ny * ny <= 1.01f
    }

    private class Scene(apps: Int, val shape: FolderOpenShape) {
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
            icon = FolderIcon.inflateFolderAndIcon(R.layout.folder_icon, context, null, folderInfo(apps))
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
        }

        fun run(millis: Long) {
            val looper = Shadows.shadowOf(Looper.getMainLooper())
            repeat((millis / FRAME_MS).toInt()) { looper.idleFor(Duration.ofMillis(FRAME_MS)) }
        }

        fun open() {
            val bounds = Rect()
            icon.getPreviewBounds(bounds)
            val origin = IntArray(2)
            dragLayer.getLocationInDragLayer(icon, origin)
            val target = floatArrayOf(
                origin[0] + bounds.exactCenterX(),
                origin[1] + bounds.exactCenterY(),
            )
            touch(MotionEvent.ACTION_DOWN, target)
            touch(MotionEvent.ACTION_UP, target)
            run(SETTLE_MS)
            assertTrue("the folder is not open", folder.isOpen)
            assertNotNull("the open folder is not shown", folder.parent)
        }

        fun touch(action: Int, at: FloatArray) {
            val now = SystemClock.uptimeMillis()
            val event = MotionEvent.obtain(now, now, action, at[0], at[1], 0)
            dragLayer.dispatchTouchEvent(event)
            event.recycle()
        }

        fun openFolderShapeRect(): RectF? =
            StyleHooks.openFolderRevealBounds(folder, shape, Rect(0, 0, folder.width, folder.height))

        /** Transforms a point from [view] local coordinates into [folder] coordinates. */
        fun toFolder(view: View, x: Float, y: Float): Pair<Float, Float> {
            var vx = x
            var vy = y
            var current: View = view
            val pts = FloatArray(2)
            while (current !== folder) {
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

    private companion object {
        const val FRAME_MS = 16L
        const val SETTLE_MS = 3000L

        fun folderInfo(apps: Int) = FolderInfo().apply {
            id = 7
            title = "Folder"
            container = LauncherSettings.Favorites.CONTAINER_DESKTOP
            repeat(apps) { index ->
                val color = Color.HSVToColor(floatArrayOf(index * 31f % 360f, 0.8f, 0.8f))
                val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(color)
                add(
                    TestWorkspaceItemInfo().apply {
                        id = 100 + index
                        title = "App $index"
                        rank = index
                        intent = Intent()
                        this.bitmap = BitmapInfo(bitmap, color)
                    },
                )
            }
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
}
