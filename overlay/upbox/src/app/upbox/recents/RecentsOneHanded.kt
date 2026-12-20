package app.upbox.recents

import android.content.Context
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.View
import com.android.launcher3.R
import com.android.launcher3.views.BaseDragLayer
import com.android.quickstep.views.RecentsView
import com.android.quickstep.views.RecentsViewContainer
import app.upbox.recents.model.RecentsErgonomicsConfig
import app.upbox.recents.model.RecentsIconStripPolicy
import app.upbox.recents.model.RecentsOneHandedMode
import app.upbox.recents.model.RecentsOneHandedPolicy
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import kotlin.math.roundToInt

/**
 * Applies the clamped One-handed reach offset to Overview task cards.
 *
 * Bound to a RecentsView through minimal hooks on window visibility, layout
 * and Overview content alpha. The offset fades with Overview progress and
 * resets to zero outside Overview. When [RecentsOneHandedMode.AUTO] is active
 * a ContentObserver follows Android's system One-Handed Mode setting.
 */
object RecentsOneHanded {
    private val controllers = WeakHashMap<RecentsView<*, *>, Controller>()

    @JvmStatic
    fun onVisibility(view: RecentsView<*, *>, visible: Boolean) {
        val controller = existingOrCreate(view)
        controller.onVisibility(visible)
    }

    @JvmStatic
    fun onOverviewProgress(view: RecentsView<*, *>, progress: Float) {
        val controller = existingOrCreate(view)
        controller.onProgress(progress)
    }

    @JvmStatic
    fun onLayout(view: RecentsView<*, *>) {
        val controller = synchronized(controllers) { controllers[view] } ?: return
        controller.onLayout()
    }

    private fun existingOrCreate(view: RecentsView<*, *>): Controller {
        synchronized(controllers) {
            controllers[view]?.let { return it }
            val controller = Controller(view)
            controllers[view] = controller
            return controller
        }
    }

    private fun remove(view: RecentsView<*, *>, controller: Controller) {
        synchronized(controllers) {
            if (controllers[view] === controller) controllers.remove(view)
        }
    }

    private class Controller(view: RecentsView<*, *>) {
        private val viewRef = WeakReference(view)
        private val context: Context = view.context.applicationContext
        private val prefs = RecentsErgonomicsPrefs.get(context)
        private val powerPrefs = RecentsPowerPrefs.get(context)
        private val mainHandler = Handler(Looper.getMainLooper())
        private val density = view.resources.displayMetrics.density

        private var bound = false
        private var visible = view.windowVisibility == View.VISIBLE
        private var progress = view.contentAlpha.coerceIn(0f, 1f)
        private var config = RecentsErgonomicsConfig()
        private var systemOneHandedActive = false
        private var observerRegistered = false
        private var refreshPending = false

        private val prefsListener = RecentsErgonomicsListener { next ->
            config = next
            updateObserver()
            if (config.oneHandedMode == RecentsOneHandedMode.AUTO) {
                refreshSystemSetting()
            }
            scheduleRefresh()
        }

        private val powerListener = RecentsPowerListener {
            scheduleRefresh()
        }

        private val contentObserver = object : android.database.ContentObserver(mainHandler) {
            override fun onChange(selfChange: Boolean) {
                if (!bound) return
                refreshSystemSetting()
                scheduleRefresh()
            }
        }

        private val refreshRunnable = Runnable {
            refreshPending = false
            refresh()
        }

        private val attachListener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                // Defer binding until after the attached dispatch finishes so
                // layout/offset updates stay out of the attach child loop.
                v.post { if (v.isAttachedToWindow) bind() }
            }

            override fun onViewDetachedFromWindow(v: View) {
                unbind()
            }
        }

        init {
            view.addOnAttachStateChangeListener(attachListener)
            if (view.isAttachedToWindow) {
                view.post { if (view.isAttachedToWindow) bind() }
            }
        }

        fun onVisibility(isVisible: Boolean) {
            if (visible == isVisible) return
            visible = isVisible
            if (isVisible) {
                scheduleRefresh()
            } else {
                applyOffset(0f)
            }
        }

        fun onProgress(contentAlpha: Float) {
            progress = contentAlpha.coerceIn(0f, 1f)
            refresh()
        }

        fun onLayout() {
            refresh()
        }

        private fun bind() {
            if (bound) return
            bound = true
            prefs.addListener(prefsListener)
            powerPrefs.addListener(powerListener)
            refreshSystemSetting()
            updateObserver()
            scheduleRefresh()
        }

        private fun unbind() {
            if (!bound) return
            bound = false
            applyOffset(0f)
            prefs.removeListener(prefsListener)
            powerPrefs.removeListener(powerListener)
            updateObserver()
            mainHandler.removeCallbacks(refreshRunnable)
            refreshPending = false
            viewRef.get()?.let { view -> RecentsOneHanded.remove(view, this) }
        }

        private fun updateObserver() {
            val shouldObserve = bound && config.oneHandedMode == RecentsOneHandedMode.AUTO
            if (shouldObserve && !observerRegistered) {
                observerRegistered = RecentsOneHandedSystem.registerObserver(context, contentObserver)
            } else if (!shouldObserve && observerRegistered) {
                RecentsOneHandedSystem.unregisterObserver(context, contentObserver)
                observerRegistered = false
            }
        }

        private fun refreshSystemSetting() {
            systemOneHandedActive = RecentsOneHandedSystem.isActive(context)
        }

        private fun scheduleRefresh() {
            if (!bound || refreshPending) return
            refreshPending = true
            mainHandler.post(refreshRunnable)
        }

        private fun refresh() {
            val view = viewRef.get() ?: return
            if (!bound) return
            val stripEnabled = powerPrefs.snapshot().showIconStrip
            val stripLift = RecentsIconStripPolicy.actionBarLiftPx(stripEnabled, density)
            val stripClearance = RecentsIconStripPolicy.overlayCardClearancePx(
                stripEnabled,
                density,
            )
            val baseOffset = -(stripLift + stripClearance).toFloat()
            if (!visible || progress <= 0f) {
                applyOffset(view, 0f)
                return
            }
            val oneHandedActive = RecentsOneHandedPolicy.isActive(
                config.oneHandedMode,
                systemOneHandedActive,
            )
            if (!oneHandedActive && !stripEnabled) {
                applyOffset(view, 0f)
                return
            }
            val container = runCatching {
                val c: RecentsViewContainer = RecentsViewContainer.containerFromContext(view.context)
                c
            }.getOrNull()
            val dragLayer = container?.dragLayer
            val actionsView = container?.getActionsView()
            val actionButtons = actionsView?.findViewById<View>(R.id.action_buttons) ?: actionsView
            if (dragLayer == null || actionButtons == null) {
                applyOffset(view, baseOffset)
                return
            }
            val actionRect = Rect()
            dragLayer.getDescendantRectRelativeToSelf(actionButtons, actionRect)
            if (actionRect.isEmpty || actionRect.top <= 0) {
                applyOffset(view, baseOffset)
                return
            }
            val taskBottom = maxTaskBottom(view, dragLayer)
            val safeBottom = dragLayer.height
            if (taskBottom <= 0 || safeBottom <= 0) {
                applyOffset(view, baseOffset)
                return
            }
            val effectiveTaskBottom = taskBottom - stripLift
            val stripTop = RecentsIconStripPolicy.stripTopPx(
                dragLayer.height,
                density,
                RecentsIconStrip.navBarInset(dragLayer),
            )
            val oneHandedTranslationY = if (oneHandedActive) {
                RecentsOneHandedPolicy.resolveTranslationY(
                    mode = config.oneHandedMode,
                    systemOneHandedActive = systemOneHandedActive,
                    offsetDp = config.oneHandedOffsetDp,
                    density = density,
                    taskBottomPx = effectiveTaskBottom,
                    actionBarTopPx = actionRect.top + stripLift,
                    safeBottomPx = if (stripEnabled) stripTop + stripLift else safeBottom,
                    gapPx = 0,
                    overviewProgress = progress,
                    bottomClearancePx = stripLift,
                )
            } else {
                0f
            }
            val scaleY = view.scaleY.let { if (it > 0.05f) it else 1f }
            applyOffset(view, (baseOffset + oneHandedTranslationY) / scaleY)
        }

        private fun maxTaskBottom(view: RecentsView<*, *>, dragLayer: BaseDragLayer<*>): Int {
            val scaleY = view.scaleY.let { if (it > 0.05f) it else 1f }
            var maxBottom = 0
            for (taskView in view.taskViews) {
                if (!view.isTaskViewVisible(taskView)) continue
                val bounds = Rect()
                taskView.getThumbnailBounds(bounds, true)
                if (bounds.isEmpty) continue
                val baseBottom = bounds.bottom -
                    (taskView.upboxOneHandedOffsetY * scaleY).roundToInt()
                if (baseBottom > maxBottom) maxBottom = baseBottom
            }
            if (maxBottom <= 0) {
                val fallback = view.getLastComputedTaskSize()
                if (!fallback.isEmpty) {
                    val loc = IntArray(2)
                    dragLayer.getLocationInWindow(loc)
                    maxBottom = fallback.bottom - loc[1]
                }
            }
            return maxBottom
        }

        private fun applyOffset(view: RecentsView<*, *>, offsetY: Float) {
            for (taskView in view.taskViews) {
                if (taskView.upboxOneHandedOffsetY != offsetY) {
                    taskView.upboxOneHandedOffsetY = offsetY
                }
            }
        }

        private fun applyOffset(offsetY: Float) {
            val view = viewRef.get() ?: return
            applyOffset(view, offsetY)
        }
    }
}
