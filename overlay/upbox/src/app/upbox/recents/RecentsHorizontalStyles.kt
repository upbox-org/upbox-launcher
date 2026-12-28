package app.upbox.recents

import android.os.Handler
import android.os.Looper
import android.view.View
import app.upbox.recents.model.RecentsCardTransform
import app.upbox.recents.model.RecentsCardTransformPolicy
import app.upbox.recents.model.RecentsOverlayActivationPolicy
import app.upbox.recents.model.RecentsViewConfig
import app.upbox.recents.model.RecentsViewMode
import com.android.quickstep.views.RecentsView
import com.android.quickstep.views.TaskView
import com.android.quickstep.views.UpboxRecentsViewHooks
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import kotlin.math.abs

/**
 * Applies lightweight horizontal card transforms (Carousel, Card fan and
 * Compact stack) to the stock RecentsView task cards.
 *
 * Driven by minimal RecentsView layout/scroll/progress hooks. Every transform
 * is weighted smoothly by Overview progress so swiping up from an app never
 * snaps mid-gesture. Transforms are reset strictly to identity for STANDARD,
 * on launch and when leaving Overview.
 */
object RecentsHorizontalStyles {
    private val controllers = WeakHashMap<RecentsView<*, *>, Controller>()

    @JvmStatic
    fun attach(view: RecentsView<*, *>) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            Handler(Looper.getMainLooper()).post { attach(view) }
            return
        }
        synchronized(controllers) {
            if (controllers.containsKey(view)) return
            controllers[view] = Controller(view)
        }
    }

    @JvmStatic
    fun onLayout(view: RecentsView<*, *>) {
        controllerFor(view)?.applyStyles()
    }

    @JvmStatic
    fun onScroll(view: RecentsView<*, *>) {
        controllerFor(view)?.applyStyles()
    }

    @JvmStatic
    fun onProgress(view: RecentsView<*, *>, progress: Float) {
        val controller = controllerFor(view) ?: return
        controller.onProgress(progress)
    }

    @JvmStatic
    fun onVisibility(view: RecentsView<*, *>, visible: Boolean) {
        val controller = controllerFor(view)
        if (!visible) {
            controller?.resetSession()
            reset(view)
        } else {
            controller?.applyStyles()
        }
    }

    @JvmStatic
    fun resetForLaunch(view: RecentsView<*, *>?) {
        if (view == null) return
        controllerFor(view)?.resetSession()
        reset(view)
    }

    /** Applies the style again after RecentsView may have reset its cards. */
    @JvmStatic
    fun applyNow(view: RecentsView<*, *>) {
        controllerFor(view)?.run {
            keepStillImage()
            applyStyles()
        }
    }

    @JvmStatic
    fun reset(view: RecentsView<*, *>) {
        for (taskView in runCatching { view.taskViews.toList() }.getOrDefault(emptyList())) {
            resetTask(taskView)
        }
    }

    @JvmStatic
    fun resetTask(taskView: TaskView) {
        if (taskView.upboxStyleScale != 1f) taskView.upboxStyleScale = 1f
        if (taskView.upboxStyleAlpha != 1f) taskView.upboxStyleAlpha = 1f
        if (taskView.upboxStyleTranslationX != 0f) taskView.upboxStyleTranslationX = 0f
        if (taskView.upboxStyleTranslationY != 0f) taskView.upboxStyleTranslationY = 0f
        if (taskView.rotation != 0f) taskView.rotation = 0f
        if (taskView.rotationY != 0f) taskView.rotationY = 0f
    }

    private fun controllerFor(view: RecentsView<*, *>): Controller? =
        synchronized(controllers) { controllers[view] }

    private class Controller(view: RecentsView<*, *>) {
        private val viewRef = WeakReference(view)
        private val prefs = RecentsViewPrefs.get(view.context.applicationContext)
        private val mainHandler = Handler(Looper.getMainLooper())
        private var config: RecentsViewConfig = prefs.snapshot()
        private var bound = false
        private var lastProgress = RecentsCardTransformPolicy.clampProgress(view.contentAlpha)
        private var screenshotRequested = false
        private var applyPosted = false

        private val prefsListener = RecentsViewListener { next ->
            config = next
            if (!next.viewMode.isHorizontalStyle ||
                next.viewMode == RecentsViewMode.STANDARD
            ) {
                screenshotRequested = false
            }
            scheduleApply()
        }

        private val attachListener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                // Defer binding until after the attached dispatch finishes so
                // style/screenshot callbacks cannot mutate the view tree mid-attach.
                v.post { if (v.isAttachedToWindow) bind() }
            }

            override fun onViewDetachedFromWindow(v: View) {
                unbind()
            }
        }

        private val applyRunnable = Runnable {
            applyPosted = false
            applyStyles()
        }

        init {
            view.addOnAttachStateChangeListener(attachListener)
            if (view.isAttachedToWindow) view.post { if (view.isAttachedToWindow) bind() }
        }

        private fun bind() {
            if (bound) return
            bound = true
            config = prefs.snapshot()
            prefs.addListener(prefsListener)
            applyStyles()
        }

        private fun unbind() {
            if (!bound) return
            bound = false
            prefs.removeListener(prefsListener)
            mainHandler.removeCallbacks(applyRunnable)
            applyPosted = false
            screenshotRequested = false
            viewRef.get()?.let { reset(it) }
        }

        fun resetSession() {
            screenshotRequested = false
        }

        /** RecentsView goes back to the live app with every reset, but that never tilts with its card. */
        fun keepStillImage() {
            if (screenshotRequested) viewRef.get()?.let(UpboxRecentsViewHooks::keepStillImage)
        }

        fun onProgress(progress: Float) {
            val clamped = RecentsCardTransformPolicy.clampProgress(progress)
            if (clamped == lastProgress) return
            lastProgress = clamped
            if (clamped <= 0.001f) {
                screenshotRequested = false
                val view = viewRef.get() ?: return
                reset(view)
                return
            }
            applyStyles()
        }

        private fun scheduleApply() {
            if (applyPosted) return
            applyPosted = true
            if (Looper.myLooper() == Looper.getMainLooper()) {
                applyStyles()
                applyPosted = false
            } else {
                mainHandler.post(applyRunnable)
            }
        }

        fun applyStyles() {
            val view = viewRef.get() ?: return
            val mode = config.viewMode
            if (mode == RecentsViewMode.STANDARD || !mode.isHorizontalStyle) {
                screenshotRequested = false
                reset(view)
                return
            }
            val progress = RecentsCardTransformPolicy.clampProgress(lastProgress)
            if (progress <= 0.001f) {
                reset(view)
                return
            }
            if (RecentsOverlayActivationPolicy.isNearSettled(progress) &&
                !screenshotRequested
            ) {
                screenshotRequested = true
                runCatching { view.switchToScreenshot {} }
            }
            val taskViews = runCatching { view.taskViews.toList() }.getOrDefault(emptyList())
            if (taskViews.isEmpty()) return
            val childCount = view.childCount
            if (childCount <= 0) return
            val scrolls = IntArray(childCount) { index ->
                runCatching { view.getScrollForPage(index) }.getOrDefault(0)
            }
            var strideSum = 0f
            var strideSamples = 0
            for (index in 0 until childCount - 1) {
                val delta = abs(scrolls[index + 1] - scrolls[index])
                if (delta > 0) {
                    strideSum += delta
                    strideSamples++
                }
            }
            val stride = when {
                strideSamples > 0 -> strideSum / strideSamples
                view.width > 0 -> view.width.toFloat()
                else -> 1f
            }.coerceAtLeast(1f)
            val fallbackScroll = runCatching { view.scrollX }.getOrDefault(0)
            val center = runCatching {
                view.pagedOrientationHandler.getPrimaryScroll(view)
            }.getOrDefault(fallbackScroll)
            for (taskView in taskViews) {
                val index = view.indexOfChild(taskView)
                if (index < 0) continue
                val pageScroll = scrolls.getOrNull(index) ?: continue
                val normalized = ((pageScroll - center).toFloat() / stride).coerceIn(-1f, 1f)
                applyTransform(
                    taskView,
                    RecentsCardTransformPolicy.transform(mode, normalized, progress),
                )
            }
        }

        private fun applyTransform(taskView: TaskView, transform: RecentsCardTransform) {
            if (taskView.upboxStyleScale != transform.scale) {
                taskView.upboxStyleScale = transform.scale
            }
            if (taskView.upboxStyleAlpha != transform.alpha) {
                taskView.upboxStyleAlpha = transform.alpha
            }
            val translationX = RecentsCardTransformPolicy.pixelTranslationX(
                transform,
                taskView.width.toFloat(),
            )
            if (taskView.upboxStyleTranslationX != translationX) {
                taskView.upboxStyleTranslationX = translationX
            }
            val translationY = RecentsCardTransformPolicy.pixelTranslationY(
                transform,
                taskView.height.toFloat(),
            )
            if (taskView.upboxStyleTranslationY != translationY) {
                taskView.upboxStyleTranslationY = translationY
            }
            val cameraDistance = RecentsCardTransformPolicy.cameraDistancePx(
                taskView.resources.displayMetrics.density,
            )
            if (taskView.cameraDistance != cameraDistance) {
                taskView.cameraDistance = cameraDistance
            }
            if (taskView.rotation != transform.rotation) taskView.rotation = transform.rotation
            if (taskView.rotationY != transform.rotationY) taskView.rotationY = transform.rotationY
        }
    }
}
