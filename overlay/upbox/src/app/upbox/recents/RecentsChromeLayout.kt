package app.upbox.recents

import android.content.Context
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import app.upbox.recents.model.RecentsChromeGeometry
import app.upbox.recents.model.RecentsChromeMetrics
import app.upbox.recents.model.RecentsContentRotation
import app.upbox.recents.model.RecentsRotatedChrome
import app.upbox.recents.model.RecentsRotatedChromePolicy
import com.android.launcher3.DeviceProfile
import com.android.launcher3.R
import com.android.launcher3.util.DisplayController
import com.android.quickstep.orientation.RecentsPagedOrientationHandler
import com.android.quickstep.views.RecentsView
import com.android.quickstep.views.RecentsViewContainer
import java.lang.ref.WeakReference
import java.util.WeakHashMap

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
     * Fits the task rect below the status bar, info bar and search bar and
     * above the action buttons and optional icon strip, then applies optional
     * phone taskbar clearance. BaseContainerInterface.calculateTaskSize calls
     * this once for every consumer, so the RecentsView layout, TaskViewSimulator
     * live tile, swipe lengths and shelf tracking all share the same rect.
     *
     * Content that is rotated for a landscape app has no search bar and carries
     * the other bars along the long display edges, so only that axis is fitted.
     */
    @JvmStatic
    fun adjustTaskRect(
        context: Context,
        dp: DeviceProfile,
        outRect: Rect,
        orientationHandler: RecentsPagedOrientationHandler,
    ) {
        if (rotationOf(orientationHandler).isRotated) {
            val rotated = RecentsRotatedChromePolicy.fitTaskRect(
                leftPx = outRect.left,
                topPx = outRect.top,
                rightPx = outRect.right,
                bottomPx = outRect.bottom,
                chrome = rotatedChrome(
                    context,
                    dp,
                    orientationHandler,
                    dp.deviceProperties.widthPx,
                ),
            )
            outRect.set(
                rotated.finalLeftPx,
                rotated.finalTopPx,
                rotated.finalRightPx,
                rotated.finalBottomPx,
            )
            return
        }
        val appContext = context.applicationContext
        val config = RecentsViewPrefs.get(appContext).snapshot()
        val power = RecentsPowerPrefs.get(appContext).snapshot()
        val fit = RecentsChromeGeometry.adjustTaskRect(
            leftPx = outRect.left,
            topPx = outRect.top,
            rightPx = outRect.right,
            bottomPx = outRect.bottom,
            displayHeightPx = dp.deviceProperties.heightPx,
            statusBarInsetPx = dp.insets.top,
            navBarInsetPx = dp.insets.bottom,
            density = context.resources.displayMetrics.density,
            taskbarClearancePx = RecentsActionBarLayout.phoneTaskbarClearancePx(dp),
            showInfoBar = power.showInfoBar,
            infoBarStyle = power.infoBarStyle,
            showSearchBar = config.showSearchAndSort,
            showIconStrip = power.showIconStrip,
            actionBarTopMarginPx = dp.overviewProfile.actionsTopMarginPx,
            actionBarHeightPx = dp.overviewProfile.actionsHeight,
        )
        outRect.set(
            fit.finalLeftPx,
            fit.finalTopPx,
            fit.finalRightPx,
            fit.finalBottomPx,
        )
    }

    @JvmStatic
    fun rotationOf(orientationHandler: RecentsPagedOrientationHandler?): RecentsContentRotation =
        if (orientationHandler == null) {
            RecentsContentRotation.NATURAL
        } else {
            RecentsRotatedChromePolicy.rotationFor(
                orientationHandler.isLayoutNaturalToLauncher,
                orientationHandler.degreesRotated,
            )
        }

    /** Bar positions for the current content of [view], or null while it is upright. */
    @JvmStatic
    fun rotatedChromeFor(view: RecentsView<*, *>, launcherWidthPx: Int): RecentsRotatedChrome? {
        val handler = view.pagedOrientationHandler ?: return null
        if (!rotationOf(handler).isRotated || launcherWidthPx <= 0) return null
        val dp = runCatching {
            val c: RecentsViewContainer = RecentsViewContainer.containerFromContext(view.context)
            c.deviceProfile
        }.getOrNull()
        return rotatedChrome(view.context, dp, handler, launcherWidthPx)
    }

    private fun rotatedChrome(
        context: Context,
        dp: DeviceProfile?,
        orientationHandler: RecentsPagedOrientationHandler,
        launcherWidthPx: Int,
    ): RecentsRotatedChrome {
        val rotation = rotationOf(orientationHandler)
        val power = RecentsPowerPrefs.get(context.applicationContext).snapshot()
        val density = context.resources.displayMetrics.density
        // System bar insets of the rotated display, seen from the launcher layout.
        val insets = Rect()
        runCatching {
            DisplayController.INSTANCE.get(context).info.currentBounds
                ?.getOrNull(orientationHandler.rotation)
                ?.let { orientationHandler.rotateInsets(it.insets, insets) }
        }
        val topIsLeft = rotation == RecentsContentRotation.SEASCAPE
        val taskbarClearance = dp?.let { RecentsActionBarLayout.phoneTaskbarClearancePx(it) } ?: 0
        return RecentsRotatedChromePolicy.layout(
            rotation = rotation,
            launcherWidthPx = launcherWidthPx,
            displayTopInsetPx = if (topIsLeft) insets.left else insets.right,
            displayBottomInsetPx = maxOf(
                if (topIsLeft) insets.right else insets.left,
                taskbarClearance,
            ),
            density = density,
            showInfoBar = power.showInfoBar,
            infoBarHeightPx = RecentsChromeGeometry.infoBarHeightPx(power.infoBarStyle, density),
            showIconStrip = power.showIconStrip,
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
            RecentsInfoBar.updatePlacement(actions, insets.top, view)
            if (layoutRefreshNeeded) {
                layoutRefreshNeeded = false
                setInsetsFromCurrentProfile()
            }
            refreshActionBarPosition(view, container)
        }

        /**
         * RecentsView hands the task size to the action bar only with new insets.
         * When those arrive while the content is rotated, the bar would keep the
         * rotated task bottom and cover the card once the content is upright.
         */
        private fun refreshActionBarPosition(
            view: RecentsView<*, *>,
            container: RecentsViewContainer?,
        ) {
            val actions = container?.actionsView ?: return
            val dp = container.deviceProfile
            val taskSize = view.lastComputedTaskSize
            val current = actions.findViewById<View>(R.id.action_buttons)
                ?.layoutParams as? ViewGroup.MarginLayoutParams ?: return
            val stale = RecentsRotatedChromePolicy.isActionBarStale(
                rotation = rotationOf(view.pagedOrientationHandler),
                isTablet = dp.deviceProperties.isTablet,
                taskSizeKnown = !taskSize.isEmpty,
                currentBottomMarginPx = current.bottomMargin,
                expectedBottomMarginPx =
                    RecentsActionBarLayout.bottomMarginPxForTask(dp, taskSize.bottom),
            )
            if (stale) actions.updateDimension(dp, taskSize)
        }
    }
}
