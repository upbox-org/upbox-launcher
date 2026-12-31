package app.upbox.style

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.view.View
import android.view.ViewOutlineProvider
import app.upbox.style.model.FolderOpenShape
import com.android.launcher3.Flags
import com.android.launcher3.folder.ClippedFolderIconLayoutRule
import com.android.launcher3.folder.Folder
import com.android.launcher3.folder.FolderPagedView
import com.android.launcher3.folder.UpboxFolder
import com.android.launcher3.graphics.PathWrapper
import com.android.launcher3.graphics.ShapeDelegate
import com.android.launcher3.views.ClipPathView
import kotlin.math.min

/**
 * upbox: outline of a folder that opens or closes.
 *
 * The outline between the closed icon and the open folder always comes from the reveal animation of
 * the closed shape, so it looks as in stock Lawnchair. That animation only knows open folders with
 * rounded corners. A square is one without a radius. A circle or an oval is a square with the largest
 * possible radius, fitted into the open folder.
 */
object OpenFolderReveal {

    fun createAnimator(
        target: View,
        shapeDelegate: ShapeDelegate,
        startRect: Rect,
        endRect: Rect,
        openShape: FolderOpenShape,
        cornerRadius: Float,
        isReversed: Boolean,
    ): ValueAnimator {
        // Stock path shapes expect an open folder at the origin; later pages of the content are not.
        val start = Rect(startRect).apply { offset(-endRect.left, -endRect.top) }
        val size = min(endRect.width(), endRect.height())
        val isRound = openShape == FolderOpenShape.CIRCLE || openShape == FolderOpenShape.OVAL
        val end = if (isRound) Rect(0, 0, size, size) else Rect(0, 0, endRect.width(), endRect.height())
        val storedBounds = if (target is Folder) {
            StyleHooks.openFolderRevealBounds(target, openShape, endRect)
        } else {
            null
        }
        val fitted = storedBounds ?: RectF(endRect)
        if (storedBounds == null && openShape == FolderOpenShape.CIRCLE) {
            fitted.inset((endRect.width() - size) / 2f, (endRect.height() - size) / 2f)
        }
        val openOutline = if (storedBounds != null) {
            StyleHooks.openFolderPathInBounds(
                shape = openShape,
                left = storedBounds.left,
                top = storedBounds.top,
                right = storedBounds.right,
                bottom = storedBounds.bottom,
                cornerRadius = cornerRadius,
            )
        } else {
            StyleHooks.openFolderPathInBounds(
                shape = openShape,
                left = endRect.left.toFloat(),
                top = endRect.top.toFloat(),
                right = endRect.right.toFloat(),
                bottom = endRect.bottom.toFloat(),
                cornerRadius = cornerRadius,
            )
        }
        val contentFolder = if (target is FolderPagedView && isRound) {
            target.parent as? Folder
        } else {
            null
        }
        val relay = OutlineRelay(
            target.context, target, RectF(start), RectF(end), RectF(startRect), fitted, openOutline,
            contentFolder,
        )
        return shapeDelegate
            .createRevealAnimator(relay, start, end, if (isRound) size / 2f else cornerRadius, isReversed)
            .also { it.addListener(RevealListener(target, isReversed)) }
    }

    /**
     * Stands in for the folder in a stock reveal animation and hands every outline on to [target],
     * moved from the bounds of the stock reveal to the bounds in the folder.
     */
    internal class OutlineRelay(
        context: Context,
        private val target: View,
        private val stockStart: RectF,
        private val stockEnd: RectF,
        private val start: RectF,
        private val end: RectF,
        private val openOutline: Path,
        private val contentFolder: Folder? = null,
    ) : View(context), ClipPathView {
        private val outline = PathWrapper()
        private val stockBounds = RectF()
        private val bounds = RectF()
        private val fit = Matrix()
        private var stockOutline: PathWrapper? = null

        override fun setClipPath(clipPath: PathWrapper?) {
            stockOutline = clipPath
        }

        /** Called right after each [setClipPath] with the progress that the outline belongs to. */
        fun show(progress: Float) {
            if (contentFolder != null) {
                if (showContentOutline(progress)) return
            }
            val stock = stockOutline ?: return
            stockBounds.setBetween(stockStart, stockEnd, progress)
            bounds.setBetween(start, end, progress)
            // Corners of stock shapes are curves that miss a perfect circle by a tenth of a pixel. The
            // last frame has the exact outline that the open folder keeps.
            outline.path.set(if (progress >= 1f) openOutline else stock.path)
            if (progress < 1f && stockBounds != bounds &&
                fit.setRectToRect(stockBounds, bounds, Matrix.ScaleToFit.FILL)
            ) {
                outline.path.transform(fit)
            }
            outline.estimateBoundsFromPath()
            (target as ClipPathView).setClipPath(outline)
            StyleHooks.setFolderClip(target, progress, outline)
        }

        /**
         * Clips the content to the revealed folder outline in content coordinates. The stock
         * content reveal runs in unscaled content coordinates, so the content scale and folder
         * padding can leave it smaller than the background outline. A small outward margin keeps
         * the preview icons inside the closed shape and every icon inside the open shape.
         */
        private fun showContentOutline(progress: Float): Boolean {
            val folder = contentFolder ?: return false
            val background = StyleHooks.folderClip(folder).outline?.path ?: return false
            val content = folder.content
            val scale = content.scaleX
            if (scale <= 0.001f) return false
            val mapped = Path(background)
            val toFolder = Matrix(content.matrix)
            toFolder.preTranslate(-content.scrollX.toFloat(), -content.scrollY.toFloat())
            toFolder.postTranslate(content.left.toFloat(), content.top.toFloat())
            val toContent = Matrix()
            if (!toFolder.invert(toContent)) return false
            mapped.transform(toContent)
            val bounds = RectF()
            mapped.computeBounds(bounds, true)
            if (bounds.width() <= 0.01f || bounds.height() <= 0.01f) return false
            val previewPadding = ClippedFolderIconLayoutRule.ICON_OVERLAP_FACTOR - 1f
            val margin = 1.5f + (1f - progress.coerceIn(0f, 1f)) *
                UpboxFolder.deviceProfile(folder).folderIconSizePx * previewPadding
            val localMargin = margin / scale
            val growX = (bounds.width() + 2f * localMargin) / bounds.width()
            val growY = (bounds.height() + 2f * localMargin) / bounds.height()
            val expanded = Path(mapped).apply {
                transform(
                    Matrix().apply {
                        setScale(growX, growY, bounds.centerX(), bounds.centerY())
                    },
                )
            }
            val combined = Path()
            if (!combined.op(mapped, expanded, Path.Op.UNION)) combined.set(expanded)
            outline.path.set(combined)
            outline.estimateBoundsFromPath()
            (target as ClipPathView).setClipPath(outline)
            return true
        }

        private fun RectF.setBetween(from: RectF, to: RectF, progress: Float) = set(
            from.left + (to.left - from.left) * progress,
            from.top + (to.top - from.top) * progress,
            from.right + (to.right - from.right) * progress,
            from.bottom + (to.bottom - from.bottom) * progress,
        )
    }

    /** Takes the shadow away from the moving folder, as the stock reveal does. */
    private class RevealListener(
        private val target: View,
        private val isReversed: Boolean,
    ) : AnimatorListenerAdapter() {
        private var oldOutlineProvider: ViewOutlineProvider? = null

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
            val useSpring = Flags.enableLauncherIconShapes() && Flags.enableExpressiveFolderExpansion()
            if (!useSpring) (target as ClipPathView).setClipPath(null)
            if (!useSpring || !isReversed || target !is Folder) target.translationZ = 0f
        }
    }
}
