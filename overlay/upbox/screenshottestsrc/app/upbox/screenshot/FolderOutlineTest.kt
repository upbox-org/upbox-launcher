package app.upbox.screenshot

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.Rect
import android.graphics.RectF
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.test.core.app.ApplicationProvider
import app.lawnchair.icons.shape.IconShape
import app.lawnchair.icons.shape.PathShapeDelegate
import app.upbox.style.OpenFolderReveal
import app.upbox.style.StyleHooks
import app.upbox.style.model.FolderOpenShape
import com.android.launcher3.graphics.PathWrapper
import com.android.launcher3.graphics.ShapeDelegate
import com.android.launcher3.views.ClipPathView
import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Compares the outline of a moving folder with the one of stock Lawnchair. The flags of this runner
 * turn the springs off, so that the animators can be set to an exact progress. The outline is the same.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp-420dpi")
class FolderOutlineTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val closed = Rect(24, 40, 180, 196)
    private val open = Rect(0, 0, 700, 960)
    private val steps = (1..9).map { it / 10f }

    private val shapes = mapOf(
        "stock circle" to ShapeDelegate.Circle(),
        "stock rounded square" to ShapeDelegate.RoundedSquare(0.5f),
        "stock path" to ShapeDelegate.GenericPathShape("M50,0 L100,38 L81,100 L19,100 L0,38 Z"),
        "circle" to PathShapeDelegate(IconShape.Circle),
        "squircle" to PathShapeDelegate(IconShape.Squircle),
        "hexagon" to PathShapeDelegate(IconShape.Hexagon),
        "teardrop" to PathShapeDelegate(IconShape.Teardrop),
        "flower" to PathShapeDelegate(IconShape.Flower),
        "arch" to PathShapeDelegate(IconShape.Arch),
    )

    @Test
    fun `the outline of a moving folder is the stock one`() {
        for ((name, shape) in shapes) {
            val stock = Probe(context)
            val stockAnimator = shape.createRevealAnimator(stock, closed, open, RADIUS, false)
            val folder = Probe(context)
            val animator = reveal(folder, shape, FolderOpenShape.DEFAULT)
            for (progress in steps) {
                stockAnimator.seek(progress)
                animator.seek(progress)
                val differing = differingPixels(stock.outline, folder.outline)
                assertEquals("$name at $progress: differing pixels", 0, differing)
            }
        }
    }

    @Test
    fun `an open square keeps straight edges while it moves`() {
        for (ratio in listOf(0.5f, 1f)) {
            val folder = Probe(context)
            val animator = reveal(folder, ShapeDelegate.RoundedSquare(ratio), FolderOpenShape.SQUARE)
            for (progress in steps) {
                animator.seek(progress)
                val bounds = boundsAt(progress, RectF(open))
                val radius = closed.width() / 2f * ratio * (1 - progress)
                val expected = Path().apply { addRoundRect(bounds, radius, radius, Path.Direction.CW) }
                assertEquals("$ratio at $progress", 0, differingPixels(expected, folder.outline))
            }
        }
    }

    @Test
    fun `an open circle or oval grows evenly in all directions`() {
        for ((shape, end) in mapOf(
            FolderOpenShape.OVAL to RectF(0f, 0f, 700f, 960f),
            FolderOpenShape.CIRCLE to RectF(0f, 130f, 700f, 830f),
        )) {
            for (closedShape in listOf("stock circle", "circle")) {
                val folder = Probe(context)
                val animator = reveal(folder, shapes.getValue(closedShape), shape)
                for (progress in steps) {
                    animator.seek(progress)
                    // Between two round shapes the outline stays round. The stock curves miss a perfect
                    // circle by a tenth of a pixel.
                    val distance = distanceToOval(folder.outline, boundsAt(progress, end))
                    assertTrue("$shape from $closedShape at $progress: $distance px", distance < 0.5f)
                }
            }
        }
    }

    @Test
    fun `a folder starts as its icon and ends as the open folder`() {
        val report = StringBuilder()
        for ((name, shape) in shapes) for (openShape in FolderOpenShape.entries) {
            val folder = Probe(context)
            val animator = reveal(folder, shape, openShape)
            animator.seek(0f)
            val icon = Path().apply {
                shape.addToPath(this, closed.left.toFloat(), closed.top.toFloat(), closed.width() / 2f)
            }
            val first = differingPixels(icon, folder.outline)
            animator.seek(1f)
            val target = StyleHooks.openFolderPathInBounds(openShape, 0f, 0f, 700f, 960f, RADIUS)
            val last = differingPixels(target, folder.outline)
            if (first >= MAX_EDGE_PIXELS || last > 0) {
                report.append("\n$name to $openShape: first frame $first, last frame $last")
            }
        }
        assertEquals("differing pixels", "", report.toString())
    }

    @Test
    fun `a later page of the content is clipped at its own place`() {
        val offset = 1400
        for ((name, shape) in shapes) for (openShape in FolderOpenShape.entries) {
            val first = Probe(context)
            val later = Probe(context)
            val animator = reveal(first, shape, openShape)
            val laterAnimator = OpenFolderReveal.createAnimator(
                later, shape, Rect(closed).apply { offset(offset, 0) }, Rect(open).apply { offset(offset, 0) },
                openShape, radius(openShape), false,
            )
            for (progress in steps) {
                animator.seek(progress)
                laterAnimator.seek(progress)
                val moved = Path(later.outline).apply { transform(Matrix().apply { setTranslate(-offset.toFloat(), 0f) }) }
                val differing = differingPixels(first.outline, moved)
                assertTrue("$name to $openShape at $progress: $differing", differing < MAX_EDGE_PIXELS)
            }
        }
    }

    private fun radius(shape: FolderOpenShape) = if (shape == FolderOpenShape.ROUNDED_SQUARE) RADIUS else 0f

    private fun reveal(target: Probe, shape: ShapeDelegate, openShape: FolderOpenShape) =
        OpenFolderReveal.createAnimator(target, shape, closed, open, openShape, radius(openShape), false)

    private fun ValueAnimator.seek(progress: Float) {
        interpolator = LinearInterpolator()
        setCurrentFraction(progress)
        assertEquals("progress", progress, animatedValue as Float, 1e-5f)
    }

    private fun boundsAt(progress: Float, end: RectF) = RectF(
        closed.left + (end.left - closed.left) * progress,
        closed.top + (end.top - closed.top) * progress,
        closed.right + (end.right - closed.right) * progress,
        closed.bottom + (end.bottom - closed.bottom) * progress,
    )

    /** Largest distance in pixels between [path] and the oval in [bounds]. */
    private fun distanceToOval(path: Path, bounds: RectF): Float {
        val pathBounds = RectF().also { path.computeBounds(it, true) }
        var distance = maxOf(
            maxOf(abs(pathBounds.left - bounds.left), abs(pathBounds.top - bounds.top)),
            maxOf(abs(pathBounds.right - bounds.right), abs(pathBounds.bottom - bounds.bottom)),
        )
        val measure = PathMeasure(path, true)
        val point = FloatArray(2)
        for (i in 0 until 1000) {
            measure.getPosTan(measure.length * i / 1000, point, null)
            val x = (point[0] - bounds.centerX()) / (bounds.width() / 2)
            val y = (point[1] - bounds.centerY()) / (bounds.height() / 2)
            distance = maxOf(distance, abs(hypot(x, y) - 1) * maxOf(bounds.width(), bounds.height()) / 2)
        }
        return distance
    }

    /** Pixels whose coverage differs by more than a rounding error. */
    private fun differingPixels(a: Path, b: Path): Int {
        val first = coverage(a)
        val second = coverage(b)
        return first.indices.count { abs((first[it] ushr 24) - (second[it] ushr 24)) > 16 }
    }

    private fun coverage(path: Path): IntArray {
        val bitmap = Bitmap.createBitmap(open.width(), open.height(), Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG))
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        bitmap.recycle()
        return pixels
    }

    private class Probe(context: Context) : View(context), ClipPathView {
        val outline = Path()

        override fun setClipPath(clipPath: PathWrapper?) {
            clipPath?.let { outline.set(it.path) }
        }
    }

    private companion object {
        const val RADIUS = 68f

        /** Curves of different kinds meet the same line, but not every pixel of its soft edge. */
        const val MAX_EDGE_PIXELS = 250
    }
}
