package app.upbox.screenshot

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.test.core.app.ApplicationProvider
import app.upbox.style.StyleRepository
import app.upbox.style.model.FolderOpenShape
import app.upbox.style.model.FolderPreviewStyle
import app.upbox.style.model.FolderStyleConfig
import app.upbox.style.model.StyleConfig
import com.android.launcher3.BubbleTextView
import com.android.launcher3.Flags
import com.android.launcher3.LauncherSettings
import com.android.launcher3.R
import com.android.launcher3.dragndrop.DragController
import com.android.launcher3.folder.Folder
import com.android.launcher3.folder.FolderIcon
import com.android.launcher3.icons.BitmapInfo
import com.android.launcher3.model.data.FolderInfo
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.views.BaseDragLayer
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.model.FrameworkMethod
import org.mockito.Mockito
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.internal.bytecode.InstrumentationConfiguration
import org.robolectric.shadows.ShadowChoreographer

/**
 * The Android jar of Robolectric holds an old copy of the launcher flags and wins over the app. This
 * runner takes the flags of the app, so that folders move with springs as on a device.
 */
open class LauncherFlagsRunner(testClass: Class<*>) : RobolectricTestRunner(testClass) {
    override fun createClassLoaderConfig(method: FrameworkMethod): InstrumentationConfiguration =
        InstrumentationConfiguration.Builder(super.createClassLoaderConfig(method))
            .doNotAcquireClass("com.android.launcher3.Flags")
            .doNotAcquireClass("com.android.launcher3.FeatureFlags")
            .doNotAcquireClass("com.android.launcher3.FeatureFlagsImpl")
            .doNotAcquireClass("com.android.launcher3.CustomFeatureFlags")
            .build()
}

/**
 * Opens and closes a real folder of nine apps in a drag layer. The folder icon is at the bottom, so
 * that the folder still moves when its outline has come to rest.
 */
@RunWith(LauncherFlagsRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp-420dpi")
class FolderClosingTest {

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
    fun `a closing folder never grows`() {
        assertTrue(Flags.enableExpressiveFolderExpansion() && Flags.enableLauncherIconShapes())
        for (preview in FolderPreviewStyle.entries) {
            for (shape in FolderOpenShape.entries) {
                val scene = Scene(preview, shape)
                scene.open()
                var last = scene.paintedPixels()
                assertTrue("$preview $shape: the open folder is not drawn", last > 0)
                scene.folder.close(true)
                val areas = mutableListOf<Int>()
                while (scene.folder.parent != null) {
                    val painted = scene.paintedPixels()
                    areas += painted
                    // The springs swing by a few pixels around the closed icon.
                    assertTrue(
                        "$preview $shape: the folder grows from $last to $painted, frames $areas",
                        painted <= last * 1.1f,
                    )
                    last = painted
                    scene.run(FRAME_MS)
                }
                assertTrue("$preview $shape: only ${areas.size} frames", areas.size > 10)
                assertEquals("$preview $shape", 0f, scene.folder.translationZ, 0f)
                assertNotNull("$preview $shape: lost shadow", scene.folder.outlineProvider)
            }
        }
    }

    @Test
    fun `taps on a closing folder start no app`() {
        for (preview in FolderPreviewStyle.entries) {
            for (delay in listOf(0L, 48L, 160L, 320L)) {
                val scene = Scene(preview)
                scene.open()
                val target = scene.center(scene.icons()[4])
                scene.folder.close(true)
                scene.run(delay)
                val state = "$preview after $delay ms"
                assertNotNull("$state: the folder is already gone", scene.folder.parent)
                scene.touch(MotionEvent.ACTION_DOWN, target)
                scene.run(32)
                assertFalse("$state: an icon is pressed", scene.icons().any { it.isPressed })
                scene.touch(MotionEvent.ACTION_UP, target)
                scene.run(SETTLE_MS)
                assertEquals("$state: started", emptyList<CharSequence>(), scene.started)
                assertNull("$state: the folder did not close", scene.folder.parent)
                scene.open()
                scene.assertResting(state)
            }
        }
    }

    @Test
    fun `a tap on the folder icon opens a closing folder again`() {
        for (preview in FolderPreviewStyle.entries) {
            for (delay in listOf(0L, 48L, 160L, 320L)) {
                val scene = Scene(preview)
                scene.open()
                scene.folder.close(true)
                scene.run(delay)
                scene.open()
                scene.assertResting("$preview after $delay ms")
                scene.folder.close(true)
                scene.run(SETTLE_MS)
                assertNull("$preview after $delay ms: did not close again", scene.folder.parent)
            }
        }
    }

    @Test
    fun `a finger that rests on an icon lets go when the folder closes`() {
        for (preview in FolderPreviewStyle.entries) {
            for (animate in listOf(true, false)) {
                val state = "$preview animated $animate"
                val scene = Scene(preview)
                scene.open()
                val icon = scene.icons()[4]
                val target = scene.center(icon)
                scene.touch(MotionEvent.ACTION_DOWN, target)
                scene.run(200)
                assertTrue("$state: the icon is not pressed", icon.isPressed)
                scene.folder.close(animate)
                assertFalse("$state: the icon stays pressed", icon.isPressed)
                scene.run(SETTLE_MS)
                scene.touch(MotionEvent.ACTION_UP, target)
                scene.run(SETTLE_MS)
                assertEquals("$state: started", emptyList<CharSequence>(), scene.started)
                scene.open()
                scene.assertResting(state)
            }
        }
    }

    @Test
    fun `a finger beside the folder may lift after the folder has closed`() {
        val scene = Scene(FolderPreviewStyle.GRID)
        scene.open()
        val beside = floatArrayOf(scene.dragLayer.width / 2f, 60f)
        scene.touch(MotionEvent.ACTION_DOWN, beside)
        scene.folder.close(false)
        scene.touch(MotionEvent.ACTION_UP, beside)
        scene.run(SETTLE_MS)
        assertFalse(scene.folder.isOpen)
        assertNull(scene.folder.parent)
    }

    private class Scene(preview: FolderPreviewStyle, shape: FolderOpenShape? = null) {
        val started = mutableListOf<CharSequence?>()
        private val activity =
            Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        private val context = HostContext(activity, ::click)
        val dragLayer = TestDragLayer(context).also { context.layer = it }
        private val icon: FolderIcon
        val folder: Folder get() = icon.folder

        init {
            val style = FolderStyleConfig(previewStyle = preview)
            StyleRepository.write(
                context,
                StyleConfig(folder = if (shape == null) style else style.copy(openShape = shape)),
            )
            icon = FolderIcon.inflateFolderAndIcon(R.layout.folder_icon, context, null, folderInfo())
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

        private fun click(view: View) {
            if (view is FolderIcon) {
                // As ItemClickHandler does it.
                if (!view.folder.isOpen) view.folder.animateOpen()
            } else {
                started += (view.tag as ItemInfo).title
            }
        }

        /** Lets time pass, with one drawn frame per step. */
        fun run(millis: Long) {
            val looper = Shadows.shadowOf(Looper.getMainLooper())
            repeat((millis / FRAME_MS).toInt()) { looper.idleFor(Duration.ofMillis(FRAME_MS)) }
        }

        /** Taps the middle of the folder icon and waits until the folder is open. */
        fun open() {
            val bounds = Rect()
            icon.getPreviewBounds(bounds)
            val origin = IntArray(2)
            dragLayer.getLocationInDragLayer(icon, origin)
            val target = floatArrayOf(origin[0] + bounds.exactCenterX(), origin[1] + bounds.exactCenterY())
            touch(MotionEvent.ACTION_DOWN, target)
            touch(MotionEvent.ACTION_UP, target)
            run(SETTLE_MS)
            assertTrue("the folder is not open", folder.isOpen)
            assertNotNull("the open folder is not shown", folder.parent)
        }

        fun icons(): List<BubbleTextView> =
            folder.iconsInReadingOrder.map { it as BubbleTextView }

        fun center(view: View): FloatArray {
            val point = floatArrayOf(view.width / 2f, view.height / 2f)
            dragLayer.getDescendantCoordRelativeToSelf(view, point)
            return point
        }

        fun touch(action: Int, at: FloatArray) {
            val now = SystemClock.uptimeMillis()
            val event = MotionEvent.obtain(now, now, action, at[0], at[1], 0)
            dragLayer.dispatchTouchEvent(event)
            event.recycle()
        }

        fun paintedPixels(): Int {
            val scale = 8
            val bitmap = Bitmap.createBitmap(
                dragLayer.width / scale, dragLayer.height / scale, Bitmap.Config.ARGB_8888,
            )
            Canvas(bitmap).run {
                scale(1f / scale, 1f / scale)
                dragLayer.draw(this)
            }
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            bitmap.recycle()
            return pixels.count { Color.alpha(it) > 8 }
        }

        fun assertResting(state: String) {
            assertEquals("$state: icons", ICONS, icons().size)
            for (view in icons()) {
                assertFalse("$state: ${view.text} is pressed", view.isPressed)
                assertEquals("$state: ${view.text}", 1f, view.icon.getAnimatedScale(), 0f)
                assertEquals("$state: ${view.text}", 1f, view.scaleX, 0f)
                assertEquals("$state: ${view.text}", 1f, view.alpha, 0f)
            }
        }
    }

    private class HostContext(base: Context, private val click: (View) -> Unit) :
        FolderTestContext(base, night = false) {
        lateinit var layer: TestDragLayer
        private val drags: DragController<*> = Mockito.mock(DragController::class.java)

        override fun getDragLayer(): BaseDragLayer<*> = layer
        override fun getItemOnClickListener() = View.OnClickListener { click(it) }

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
        const val ICONS = 9
        const val FRAME_MS = 16L
        const val SETTLE_MS = 960L

        fun folderInfo() = FolderInfo().apply {
            id = 7
            title = "Folder"
            container = LauncherSettings.Favorites.CONTAINER_DESKTOP
            repeat(ICONS) { index ->
                val color = Color.HSVToColor(floatArrayOf(index * 40f, 0.8f, 0.8f))
                val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(color)
                add(
                    TestWorkspaceItemInfo().apply {
                        id = 100 + index
                        title = "App ${index + 1}"
                        rank = index
                        intent = Intent()
                        this.bitmap = BitmapInfo(bitmap, color)
                    },
                )
            }
        }
    }
}
