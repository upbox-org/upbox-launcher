package app.upbox.screenshot

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.test.core.app.ApplicationProvider
import app.lawnchair.icons.shape.IconShape
import app.upbox.style.OpenFolderReveal
import app.upbox.style.StyleHooks
import app.upbox.style.StyleRepository
import app.upbox.style.model.FolderOpenShape
import app.upbox.style.model.FolderPreviewStyle
import app.upbox.style.model.FolderStyleConfig
import app.upbox.style.model.StyleConfig
import com.android.launcher3.LauncherSettings
import com.android.launcher3.R
import com.android.launcher3.dragndrop.DragController
import com.android.launcher3.folder.Folder
import com.android.launcher3.folder.FolderIcon
import com.android.launcher3.graphics.ShapeDelegate
import com.android.launcher3.icons.BitmapInfo
import com.android.launcher3.model.data.FolderInfo
import com.android.launcher3.views.BaseDragLayer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Draws the real Folder, including its background and every clip, instead of only checking a path. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp-420dpi")
class FolderVisibleOutlineTest {

    @After
    fun resetStyle() {
        StyleRepository.reset(ApplicationProvider.getApplicationContext())
    }

    @Test
    fun `every open shape paints the whole visible outline`() {
        val closedShapes = listOf(
            "circle" to ShapeDelegate.Circle(),
            "rounded square" to ShapeDelegate.RoundedSquare(0.5f),
            "path" to ShapeDelegate.GenericPathShape("M50,0 L100,38 L81,100 L19,100 L0,38 Z"),
        )
        for (openShape in FolderOpenShape.entries) {
            for ((closedName, closedShape) in closedShapes) {
                for (reversed in listOf(false, true)) {
                    for (rightEdge in listOf(false, true)) {
                        val scene = Scene(openShape)
                        val start = if (rightEdge) {
                            Rect(OPEN_SIZE - ICON_SIZE, 0, OPEN_SIZE, ICON_SIZE)
                        } else {
                            Rect(0, 0, ICON_SIZE, ICON_SIZE)
                        }
                        val animator = OpenFolderReveal.createAnimator(
                            scene.folder,
                            closedShape,
                            start,
                            Rect(0, 0, OPEN_SIZE, OPEN_SIZE),
                            openShape,
                            CORNER_RADIUS,
                            reversed,
                        )
                        animator.interpolator = LinearInterpolator()
                        for (step in 0..10) {
                            val fraction = step / 10f
                            animator.setCurrentFraction(fraction)
                            val state = "$openShape from $closedName reversed=$reversed " +
                                "right=$rightEdge fraction=$fraction"
                            val outlineProgress = animator.animatedValue as Float
                            scene.assertPosition(state, start, outlineProgress)
                            scene.assertWholeOutlineIsPainted(state)
                        }
                    }
                }
            }
        }
    }

    private class Scene(openShape: FolderOpenShape) {
        private val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        private val context = HostContext(activity)
        private val dragLayer = TestDragLayer(context)
        val folder: Folder

        init {
            StyleRepository.write(
                context,
                StyleConfig(
                    folder = FolderStyleConfig(
                        iconShape = IconShape.Circle.toString(),
                        previewStyle = FolderPreviewStyle.GRID,
                        openBackgroundColor = Color.rgb(240, 220, 230),
                        openShape = openShape,
                    ),
                ),
            )
            val icon = FolderIcon.inflateFolderAndIcon(R.layout.folder_icon, context, null, folderInfo())
            folder = icon.folder
            folder.visibility = View.VISIBLE
            folder.alpha = 1f
            dragLayer.addView(folder, FrameLayout.LayoutParams(OPEN_SIZE, OPEN_SIZE))
            activity.setContentView(dragLayer, FrameLayout.LayoutParams(OPEN_SIZE * 2, OPEN_SIZE * 2))
            folder.measure(
                View.MeasureSpec.makeMeasureSpec(OPEN_SIZE, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(OPEN_SIZE, View.MeasureSpec.EXACTLY),
            )
            folder.layout(0, 0, OPEN_SIZE, OPEN_SIZE)
            folder.visibility = View.VISIBLE
            folder.alpha = 1f
            folder.scaleX = 1f
            folder.scaleY = 1f
            (folder.background as GradientDrawable).setColor(Color.rgb(240, 220, 230))
            folder.background.alpha = 255
            folder.background.setBounds(0, 0, OPEN_SIZE, OPEN_SIZE)
            folder.invalidate()
        }

        fun assertPosition(state: String, start: Rect, progress: Float) {
            val outline = StyleHooks.folderClip(folder).outline?.path
            assertNotNull("$state: no outline", outline)
            val actual = RectF()
            outline!!.computeBounds(actual, true)
            val expected = when (progress) {
                0f -> RectF(start)
                1f -> RectF(0f, 0f, OPEN_SIZE.toFloat(), OPEN_SIZE.toFloat())
                else -> return
            }
            assertEquals("$state: left", expected.left, actual.left, 1f)
            assertEquals("$state: top", expected.top, actual.top, 1f)
            assertEquals("$state: right", expected.right, actual.right, 1f)
            assertEquals("$state: bottom", expected.bottom, actual.bottom, 1f)
        }

        fun assertWholeOutlineIsPainted(state: String) {
            val outline = StyleHooks.folderClip(folder).outline?.path
            assertNotNull("$state: no visible outline", outline)
            val scale = 4
            val size = OPEN_SIZE / scale
            val actual = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val expected = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            Canvas(actual).run {
                scale(1f / scale, 1f / scale)
                dragLayer.draw(this)
            }
            Canvas(expected).run {
                scale(1f / scale, 1f / scale)
                drawPath(outline!!, Paint(Paint.ANTI_ALIAS_FLAG))
            }
            val actualPixels = IntArray(size * size)
            val expectedPixels = IntArray(size * size)
            actual.getPixels(actualPixels, 0, size, 0, 0, size, size)
            expected.getPixels(expectedPixels, 0, size, 0, 0, size, size)
            fun opaqueInterior(index: Int): Boolean {
                val x = index % size
                val y = index / size
                if (x < 2 || y < 2 || x >= size - 2 || y >= size - 2) return false
                for (dy in -2..2) for (dx in -2..2) {
                    if (Color.alpha(expectedPixels[index + dy * size + dx]) != 255) return false
                }
                return true
            }
            val missing = actualPixels.indices.count { index ->
                opaqueInterior(index) && Color.alpha(actualPixels[index]) < 16
            }
            actual.recycle()
            expected.recycle()
            assertEquals("$state: pixels cut out of the real folder", 0, missing)
        }
    }

    private class HostContext(base: Context) : FolderTestContext(base, night = false) {
        private val drags: DragController<*> = Mockito.mock(DragController::class.java)

        @Suppress("UNCHECKED_CAST")
        override fun <T : DragController<*>> getDragController(): T = drags as T
    }

    private class TestDragLayer(context: HostContext) : BaseDragLayer<HostContext>(context, null, 1) {
        init {
            mControllers = emptyArray()
        }
    }

    private companion object {
        const val OPEN_SIZE = 600
        const val ICON_SIZE = 120
        const val CORNER_RADIUS = 68f

        fun folderInfo() = FolderInfo().apply {
            id = 7
            title = "Folder"
            container = LauncherSettings.Favorites.CONTAINER_DESKTOP
            repeat(9) { index ->
                val color = Color.HSVToColor(floatArrayOf(index * 40f, 0.8f, 0.8f))
                val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(color)
                add(
                    TestWorkspaceItemInfo().apply {
                        id = 100 + index
                        title = "App ${index + 1}"
                        rank = index
                        intent = android.content.Intent()
                        this.bitmap = BitmapInfo(bitmap, color)
                    },
                )
            }
        }
    }
}
