package app.upbox.style

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.Rect
import android.graphics.RectF
import android.util.FloatProperty
import android.view.View
import android.view.ViewOutlineProvider
import androidx.dynamicanimation.animation.DynamicAnimation.MIN_VISIBLE_CHANGE_SCALE
import app.upbox.style.model.FolderOpenShape
import com.android.launcher3.Flags
import com.android.launcher3.anim.SpringAnimationBuilder
import com.android.launcher3.folder.Folder
import com.android.launcher3.graphics.PathWrapper
import com.android.launcher3.graphics.ShapeDelegate
import com.android.launcher3.views.ClipPathView
import kotlin.math.max

/**
 * upbox: folder reveal clip morphing.
 *
 * The stock ShapeDelegate reveal only knows how to morph into a rounded rectangle. Opened
 * folders also support square, oval and circle shapes, so this animator samples both the closed
 * icon outline and the configured opened shape and linearly morphs between the aligned point
 * rings. The first and last frames use the exact source and target paths, which keeps the
 * handoff to StyleHooks.clipOpenFolder snap-free.
 */
object OpenFolderReveal {
    private const val SAMPLES = 128
    private const val SPRING_STIFFNESS = 380f
    private const val SPRING_DAMPING = 0.8f

    fun createAnimator(
        target: View,
        shapeDelegate: ShapeDelegate,
        startRect: Rect,
        endRect: Rect,
        openShape: FolderOpenShape,
        cornerRadius: Float,
        isReversed: Boolean,
    ): ValueAnimator {
        val clipTarget = target as ClipPathView
        val startPath = closedShapePath(shapeDelegate, startRect)
        val targetPath = StyleHooks.openFolderPathInBounds(
            shape = openShape,
            left = endRect.left.toFloat(),
            top = endRect.top.toFloat(),
            right = endRect.right.toFloat(),
            bottom = endRect.bottom.toFloat(),
            cornerRadius = cornerRadius,
        )
        val startSamples = samplePath(startPath)
        val targetSamples = alignSamples(startSamples, samplePath(targetPath))
        val wrapper = PathWrapper()

        fun applyProgress(progress: Float) {
            buildPath(progress, wrapper, startPath, targetPath, startSamples, targetSamples)
            clipTarget.setClipPath(wrapper)
            StyleHooks.setFolderClip(target, progress, wrapper)
        }

        return PathAnimator(target, isReversed, ::applyProgress).build()
    }

    private fun closedShapePath(shapeDelegate: ShapeDelegate, rect: Rect): Path {
        val path = Path()
        val width = rect.width().toFloat()
        val height = rect.height().toFloat()
        val size = max(width, height)
        if (size <= 0f) return path
        shapeDelegate.addToPath(path, 0f, 0f, size / 2f)
        if (width != size || height != size) {
            val matrix = Matrix()
            matrix.setRectToRect(
                RectF(0f, 0f, size, size),
                RectF(rect),
                Matrix.ScaleToFit.FILL,
            )
            path.transform(matrix)
        } else if (rect.left != 0 || rect.top != 0) {
            path.offset(rect.left.toFloat(), rect.top.toFloat())
        }
        return path
    }

    private fun samplePath(path: Path): FloatArray {
        val measure = PathMeasure(path, false)
        var length = measure.length
        if (length <= 0f) {
            measure.setPath(path, true)
            length = measure.length
        }
        val points = FloatArray(SAMPLES * 2)
        if (length <= 0f) return points
        val position = FloatArray(2)
        for (i in 0 until SAMPLES) {
            val distance = length * i.toFloat() / SAMPLES.toFloat()
            measure.getPosTan(distance, position, null)
            points[i * 2] = position[0]
            points[i * 2 + 1] = position[1]
        }
        return alignToTop(points)
    }

    private fun alignToTop(points: FloatArray): FloatArray {
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        for (i in 0 until SAMPLES) {
            val x = points[i * 2]
            val y = points[i * 2 + 1]
            if (x < minX) minX = x
            if (x > maxX) maxX = x
            if (y < minY) minY = y
        }
        val centerX = (minX + maxX) / 2f
        var bestIndex = 0
        var bestDistance = Float.POSITIVE_INFINITY
        for (i in 0 until SAMPLES) {
            val dx = points[i * 2] - centerX
            val dy = points[i * 2 + 1] - minY
            val distance = dx * dx + dy * dy
            if (distance < bestDistance) {
                bestDistance = distance
                bestIndex = i
            }
        }
        if (bestIndex == 0) return points
        val rotated = FloatArray(points.size)
        for (i in 0 until SAMPLES) {
            val source = (i + bestIndex) % SAMPLES
            rotated[i * 2] = points[source * 2]
            rotated[i * 2 + 1] = points[source * 2 + 1]
        }
        return rotated
    }

    private fun signedArea(points: FloatArray): Float {
        var sum = 0f
        for (i in 0 until SAMPLES) {
            val next = (i + 1) % SAMPLES
            val x0 = points[i * 2]
            val y0 = points[i * 2 + 1]
            val x1 = points[next * 2]
            val y1 = points[next * 2 + 1]
            sum += x0 * y1 - x1 * y0
        }
        return sum
    }

    private fun reverseFromStart(points: FloatArray): FloatArray {
        val reversed = FloatArray(points.size)
        reversed[0] = points[0]
        reversed[1] = points[1]
        for (i in 1 until SAMPLES) {
            val source = SAMPLES - i
            reversed[i * 2] = points[source * 2]
            reversed[i * 2 + 1] = points[source * 2 + 1]
        }
        return reversed
    }

    private fun alignSamples(reference: FloatArray, target: FloatArray): FloatArray {
        val referenceArea = signedArea(reference)
        val targetArea = signedArea(target)
        return if (referenceArea * targetArea < 0f) reverseFromStart(target) else target
    }

    private fun buildPath(
        progress: Float,
        wrapper: PathWrapper,
        startPath: Path,
        targetPath: Path,
        startSamples: FloatArray,
        targetSamples: FloatArray,
    ) {
        wrapper.reset()
        val clamped = progress.coerceIn(0f, 1f)
        when {
            clamped <= 0f -> wrapper.path.set(startPath)
            clamped >= 1f -> wrapper.path.set(targetPath)
            else -> {
                val path = wrapper.path
                for (i in 0 until SAMPLES) {
                    val x = startSamples[i * 2] +
                        (targetSamples[i * 2] - startSamples[i * 2]) * clamped
                    val y = startSamples[i * 2 + 1] +
                        (targetSamples[i * 2 + 1] - startSamples[i * 2 + 1]) * clamped
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
            }
        }
        wrapper.estimateBoundsFromPath()
    }

    private class PathAnimator(
        private val target: View,
        private val isReversed: Boolean,
        private val applyProgress: (Float) -> Unit,
    ) : AnimatorListenerAdapter() {
        private val useSpring =
            Flags.enableLauncherIconShapes() && Flags.enableExpressiveFolderExpansion()
        private var oldOutlineProvider: ViewOutlineProvider? = null

        private val progressProperty = object : FloatProperty<PathAnimator>("progress") {
            override fun setValue(obj: PathAnimator, value: Float) {
                obj.applyProgress(value.coerceIn(0f, 1f))
            }

            override fun get(obj: PathAnimator): Float = 0f
        }

        override fun onAnimationStart(animation: Animator) {
            oldOutlineProvider = target.outlineProvider
            target.outlineProvider = null
            target.translationZ = -target.elevation
        }

        override fun onAnimationEnd(animation: Animator) {
            target.outlineProvider = oldOutlineProvider
            // The outline comes to rest before the spring that moves the folder. Without its clip,
            // a closing folder would flash up in full size, and without the lowered elevation the
            // shadow of the full size would. FolderOpenCloseAnimationListener resets both when the
            // last spring rests. Without springs everything ends at once.
            if (!useSpring) (target as ClipPathView).setClipPath(null)
            if (!useSpring || !isReversed || target !is Folder) target.translationZ = 0f
        }

        fun build(): ValueAnimator {
            val startValue = if (isReversed) 1f else 0f
            val endValue = if (isReversed) 0f else 1f
            applyProgress(startValue)
            if (useSpring) {
                val animator = SpringAnimationBuilder(target.context)
                    .setStiffness(SPRING_STIFFNESS)
                    .setDampingRatio(SPRING_DAMPING)
                    .setStartValue(startValue)
                    .setEndValue(endValue)
                    .setMinimumVisibleChange(MIN_VISIBLE_CHANGE_SCALE)
                    .build(this, progressProperty)
                animator.addListener(this)
                return animator
            }
            return ValueAnimator.ofFloat(startValue, endValue).also { animator ->
                animator.addListener(this)
                animator.addUpdateListener { update ->
                    applyProgress(update.animatedValue as Float)
                }
            }
        }
    }
}
