package app.upbox.recents

import android.content.Context
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import app.upbox.recents.model.RecentsChromeGeometry
import app.upbox.recents.model.RecentsChromeMetrics
import com.android.launcher3.DeviceProfile
import com.android.launcher3.R
import com.android.quickstep.views.RecentsView
import com.android.quickstep.views.RecentsViewContainer
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import kotlin.math.max

/**
 * Shared Recents chrome geometry bridge.
 *
 * Computes the placement metrics from the pure [RecentsChromeGeometry] model
 * using the live drag layer, action bar and optional info bar, fits the task
 * layout rect so stock cards and horizontal styles cannot overlap the info
 * bar, search bar, icon strip or action buttons, and refreshes the layout
 * when the relevant Recents preferences change.
 */
object RecentsChromeLayout {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val controllers = WeakHashMap<RecentsView<*, *>, Controller>()

    @JvmStatic
    fun attach(view: RecentsView<*, *>, actionsView: View) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { attach(view, actionsView) }
            return
        }
        synchronized(controllers) {
            if (controllers.containsKey(view)) return
            controllers[view] = Controller(view, actionsView)
        }
    }

    @JvmStatic
    fun onVisibility(view: RecentsView<*, *>, visible: Boolean) {
        controllerFor(view)?.onVisibility(visible)
    }

    @JvmStatic
    fun onOverviewProgress(view: RecentsView<*, *>, progress: Float) {
        controllerFor(view)?.onProgress(progress)
    }

    @JvmStatic
    fun onLayout(view: RecentsView<*, *>) {
        controllerFor(view)?.onLayout()
    }

    @JvmStatic
    fun onTasksChanged(view: RecentsView<*, *>) {
        controllerFor(view)?.scheduleSync()
    }

    @JvmStatic
    fun refreshAll() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { refreshAll() }
            return
        }
        val current = synchronized(controllers) { controllers.values.toList() }
        current.forEach { it.scheduleSync() }
    }

    @JvmStatic
    fun reset(view: RecentsView<*, *>?) {
        // Layout follows preferences and insets directly; nothing to reset.
    }

    /**
     * Fits the layout task rect below the status bar, info bar and search bar
     * and above the action buttons and optional icon strip. The app's live
     * tile follows this layout rect, so no view-only transform is needed.
     */
    @JvmStatic
    fun adjustTaskRect(context: Context, dp: DeviceProfile, outRect: Rect) {
        val shift = RecentsActionBarLayout.taskShiftPx(dp, outRect)
        if (shift != 0) outRect.offset(0, -shift)
        val appContext = context.applicationContext
        val config = RecentsViewPrefs.get(appContext).snapshot()
        val power = RecentsPowerPrefs.get(appContext).snapshot()
        val density = context.resources.displayMetrics.density
        val clearance = RecentsActionBarLayout.phoneTaskbarClearancePx(dp)
        val bottomInset = max(dp.insets.bottom, clearance)
        val metrics = RecentsChromeGeometry.chromeMetrics(
            statusBarInsetPx = dp.insets.top,
            navBarInsetPx = bottomInset,
            displayHeightPx = dp.deviceProperties.heightPx,
            density = density,
            showInfoBar = power.showInfoBar,
            infoBarStyle = power.infoBarStyle,
            showSearchBar = config.showSearchAndSort,
            showIconStrip = power.showIconStrip,
            actionBarTopMarginPx = dp.overviewProfile.actionsTopMarginPx,
            actionBarHeightPx = dp.overviewProfile.actionsHeight,
        )
        val fit = RecentsChromeGeometry.fitTaskRect(
            leftPx = outRect.left,
            topPx = outRect.top,
            rightPx = outRect.right,
            bottomPx = outRect.bottom,
            contentTopPx = metrics.contentTopPx,
            contentBottomPx = metrics.contentBottomPx,
        )
        outRect.set(
            fit.finalLeftPx,
            fit.finalTopPx,
            fit.finalRightPx,
            fit.finalBottomPx,
        )
    }

    @JvmStatic
    fun metricsFor(
        context: Context,
        actions: View?,
        parent: View,
    ): RecentsChromeMetrics {
        val appContext = context.applicationContext
        val config = RecentsViewPrefs.get(appContext).snapshot()
        val power = RecentsPowerPrefs.get(appContext).snapshot()
        val density = parent.resources.displayMetrics.density
        val insets = RecentsIconStrip.insetRect(parent)
        val height = parent.height.takeIf { it > 0 }
            ?: parent.resources.displayMetrics.heightPixels
        val container = runCatching {
            val c: RecentsViewContainer = RecentsViewContainer.containerFromContext(context)
            c
        }.getOrNull()
        val dp = container?.deviceProfile
        val actionTop = actionBarTopPx(
            actions = actions,
            parent = parent,
            height = height,
        )
        val infoBounds = Rect()
        val infoVisible = RecentsInfoBar.visibleBounds(actions, parent, infoBounds)
        val infoHeight = if (infoVisible && infoBounds.height() > 0) {
            infoBounds.height()
        } else {
            RecentsInfoBar.measuredHeightPx(actions)
        }
        return RecentsChromeGeometry.chromeMetrics(
            statusBarInsetPx = insets.top,
            navBarInsetPx = insets.bottom,
            displayHeightPx = height,
            density = density,
            showInfoBar = power.showInfoBar,
            infoBarStyle = power.infoBarStyle,
            infoBarMeasuredHeightPx = infoHeight,
            showSearchBar = config.showSearchAndSort,
            showIconStrip = power.showIconStrip,
            actionBarTopPx = actionTop,
            actionBarTopMarginPx = dp?.overviewProfile?.actionsTopMarginPx ?: 0,
            actionBarHeightPx = dp?.overviewProfile?.actionsHeight ?: 0,
        )
    }

    private fun actionBarTopPx(
        actions: View?,
        parent: View,
        height: Int,
    ): Int {
        val actionButtons = actions?.findViewById<View>(R.id.action_buttons) ?: actions
        var top = 0
        if (actionButtons != null) {
            val actionLoc = IntArray(2)
            val parentLoc = IntArray(2)
            actionButtons.getLocationInWindow(actionLoc)
            parent.getLocationInWindow(parentLoc)
            top = actionLoc[1] - parentLoc[1]
        }
        return if (top > 0 && top < height) top else 0
    }

    private fun controllerFor(view: RecentsView<*, *>): Controller? =
        synchronized(controllers) { controllers[view] }

    private class Controller(
        view: RecentsView<*, *>,
        actionsView: View,
    ) {
        private val viewRef = WeakReference(view)
        private val actionsRef = WeakReference(actionsView)
        private val appContext = view.context.applicationContext
        private val prefs = RecentsPowerPrefs.get(appContext)
        private val viewPrefs = RecentsViewPrefs.get(appContext)

        private var bound = false
        private var lastPower: RecentsPowerSnapshot? = null
        private var lastConfig: app.upbox.recents.model.RecentsViewConfig? = null
        private var layoutRefreshNeeded = false
        private var syncPosted = false

        private val powerListener = RecentsPowerListener { onPrefsChanged() }

        private val viewListener = RecentsViewListener { onPrefsChanged() }

        private val attachListener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                v.post { if (v.isAttachedToWindow) bind() }
            }

            override fun onViewDetachedFromWindow(v: View) {
                unbind()
            }
        }

        private val syncRunnable = Runnable {
            syncPosted = false
            syncNow()
        }

        init {
            view.addOnAttachStateChangeListener(attachListener)
            if (view.isAttachedToWindow) view.post { if (view.isAttachedToWindow) bind() }
        }

        private fun bind() {
            if (bound) return
            bound = true
            lastPower = prefs.snapshot()
            lastConfig = viewPrefs.snapshot()
            prefs.addListener(powerListener)
            viewPrefs.addListener(viewListener)
            scheduleSync()
        }

        private fun unbind() {
            if (!bound) return
            bound = false
            prefs.removeListener(powerListener)
            viewPrefs.removeListener(viewListener)
            mainHandler.removeCallbacks(syncRunnable)
            syncPosted = false
            layoutRefreshNeeded = false
        }

        private fun onPrefsChanged() {
            val power = prefs.snapshot()
            val config = viewPrefs.snapshot()
            if (power != lastPower || config != lastConfig) {
                lastPower = power
                lastConfig = config
                layoutRefreshNeeded = true
                scheduleSync()
            }
        }

        private fun container(): RecentsViewContainer? {
            val view = viewRef.get() ?: return null
            return runCatching {
                val c: RecentsViewContainer = RecentsViewContainer.containerFromContext(view.context)
                c
            }.getOrNull()
        }

        fun setInsetsFromCurrentProfile() {
            val view = viewRef.get() ?: return
            val dp = container()?.deviceProfile ?: return
            view.setInsets(Rect(dp.insets))
        }

        fun scheduleSync() {
            if (!bound || syncPosted) return
            syncPosted = true
            mainHandler.post(syncRunnable)
        }

        fun onVisibility(visible: Boolean) {
            if (visible) scheduleSync()
        }

        fun onProgress(value: Float) {
            // Task layout is fixed for the current prefs; nothing per frame.
        }

        fun onLayout() {
            scheduleSync()
        }

        private fun syncNow() {
            val view = viewRef.get() ?: return
            if (!bound) return
            val container = container()
            val actions = actionsRef.get() ?: container?.actionsView
            val parent = actions?.parent as? ViewGroup ?: container?.dragLayer ?: return
            val insets = RecentsIconStrip.insetRect(parent)
            RecentsInfoBar.updatePlacement(actions, insets.top)
            if (layoutRefreshNeeded) {
                layoutRefreshNeeded = false
                setInsetsFromCurrentProfile()
            }
        }
    }
}
