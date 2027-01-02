package app.upbox.recents

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.DrawableRes
import app.lawnchair.util.TaskUtilLockState
import app.upbox.recents.model.RecentsCardPhase
import app.upbox.recents.model.RecentsChromeGeometry
import app.upbox.recents.model.RecentsIconStripPolicy
import app.upbox.recents.model.RecentsOverlayActivationPolicy
import app.upbox.recents.model.RecentsPresentation
import app.upbox.recents.model.RecentsQueryItem
import app.upbox.recents.model.RecentsQueryPolicy
import app.upbox.recents.model.RecentsRotatedChromePolicy
import app.upbox.recents.model.RecentsSession
import app.upbox.recents.model.RecentsSortOrder
import app.upbox.recents.model.RecentsViewConfig
import app.upbox.recents.model.RecentsViewMode
import com.android.launcher3.InsettableFrameLayout
import com.android.launcher3.R
import com.android.launcher3.statemanager.StateManager
import com.android.quickstep.GestureState.GestureEndTarget
import com.android.quickstep.util.GroupTask
import com.android.quickstep.util.TaskCornerRadius
import com.android.quickstep.views.AddDesktopButton
import com.android.quickstep.views.ClearAllButton
import com.android.quickstep.views.OverviewActionsView
import com.android.quickstep.views.RecentsView
import com.android.quickstep.views.TaskContainer
import com.android.quickstep.views.TaskView
import com.android.quickstep.views.UpboxRecentsViewHooks
import java.lang.ref.WeakReference
import java.util.IdentityHashMap
import java.util.WeakHashMap

/**
 * Switchable Recents overlay layer: Vertical stack and Miniature grid modes,
 * plus the search results of the horizontal modes. It also owns the sort order
 * of a visit, which the stock cards follow through [RecentsCardOrder].
 *
 * Attached from RecentsView.init and driven by minimal visibility, progress,
 * layout and task change hooks. It owns a RecyclerView sibling above the
 * stock task cards and below the action bar, info pill, search bar and icon
 * strip, leaving the stock RecentsView and its AOSP gestures untouched.
 */
object RecentsAltModeOverlay {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val controllers = WeakHashMap<RecentsView<*, *>, Controller>()

    @JvmStatic
    fun attach(view: RecentsView<*, *>, actionsView: OverviewActionsView<*>) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { attach(view, actionsView) }
            return
        }
        RecentsActionButtons.attach(view, actionsView)
        RecentsHorizontalStyles.attach(view)
        RecentsChromeLayout.attach(view, actionsView)
        synchronized(controllers) {
            if (controllers.containsKey(view)) return
            controllers[view] = Controller(view, actionsView)
        }
    }

    @JvmStatic
    fun onVisibility(view: RecentsView<*, *>, visible: Boolean) {
        controllerFor(view)?.onVisibility(visible)
        RecentsHorizontalStyles.onVisibility(view, visible)
        RecentsChromeLayout.onVisibility(view, visible)
    }

    @JvmStatic
    fun onOverviewProgress(view: RecentsView<*, *>, progress: Float) {
        controllerFor(view)?.onProgress(progress)
        RecentsHorizontalStyles.onProgress(view, progress)
        RecentsChromeLayout.onOverviewProgress(view, progress)
    }

    @JvmStatic
    fun onLayout(view: RecentsView<*, *>) {
        controllerFor(view)?.onLayout()
        RecentsHorizontalStyles.onLayout(view)
        RecentsChromeLayout.onLayout(view)
    }

    @JvmStatic
    fun onScroll(view: RecentsView<*, *>) {
        RecentsActionButtons.follow(view)
        RecentsHorizontalStyles.onScroll(view)
        RecentsChromeLayout.onTasksChanged(view)
    }

    /** Orders a new task list, whose last entry becomes the first card. */
    @JvmStatic
    fun sortTaskList(view: RecentsView<*, *>, groups: List<GroupTask>): List<GroupTask> =
        controllerFor(view)?.sortTaskList(groups) ?: groups

    /**
     * Follows a swipe from an app. Runs before the other cards slide in, so
     * that they appear in the order of the visit already.
     */
    @JvmStatic
    fun onSwipe(
        view: RecentsView<*, *>,
        target: GestureEndTarget?,
        paused: Boolean,
        neighboursSeen: Boolean,
    ) {
        controllerFor(view)?.onSwipe(target, paused, neighboursSeen)
    }

    /** The app used before the running one, or null while that is the next card anyway. */
    @JvmStatic
    fun previousApp(view: RecentsView<*, *>): TaskView? = controllerFor(view)?.previousApp()

    @JvmStatic
    fun onTasksChanged(view: RecentsView<*, *>) {
        controllerFor(view)?.onTasksChanged()
        RecentsChromeLayout.onTasksChanged(view)
    }

    @JvmStatic
    fun refreshAll() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { refreshAll() }
            return
        }
        val current = synchronized(controllers) { controllers.values.toList() }
        current.forEach { it.onLockStateChanged() }
        RecentsChromeLayout.refreshAll()
    }

    @JvmStatic
    fun beforeLaunch(view: RecentsView<*, *>?) {
        if (view == null) return
        RecentsHorizontalStyles.resetForLaunch(view)
        RecentsChromeLayout.reset(view)
        controllerFor(view)?.beforeLaunch()
    }

    private fun controllerFor(view: RecentsView<*, *>): Controller? =
        synchronized(controllers) { controllers[view] }

    private class Controller(
        view: RecentsView<*, *>,
        actionsView: OverviewActionsView<*>,
    ) {
        private val viewRef = WeakReference(view)
        private val actionsRef = WeakReference(actionsView)
        private val appContext = view.context.applicationContext
        private val hostContext = view.context
        private val density = view.resources.displayMetrics.density
        private val prefs = RecentsViewPrefs.get(appContext)
        private val powerPrefs = RecentsPowerPrefs.get(appContext)
        private val previewBlurPrefs = RecentsPreviewBlurPrefs.get(appContext)
        private val mainHandler = Handler(Looper.getMainLooper())
        private val cardOrder = RecentsCardOrder(hostContext)
        private val sortMenu = RecentsSortMenu(hostContext, ::chooseOrder)

        private val overlayHost = RecentsAltModeHost(hostContext).apply {
            visibility = View.GONE
            alpha = 0f
            clipChildren = true
            clipToPadding = true
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            setBackgroundColor(Color.TRANSPARENT)
        }
        private val overlayRecycler = RecentsAltModeRecyclerView(hostContext)
        private val emptyView = TextView(hostContext).apply {
            setText(R.string.upbox_recents_overlay_empty)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            visibility = View.GONE
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        private val searchBar = LinearLayout(hostContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6f), dp(5f), dp(6f), dp(5f))
            background = roundedDrawable(Color.argb(230, 28, 28, 32), dp(22f).toFloat(), 0x24FFFFFF)
            elevation = dp(4f).toFloat()
            visibility = View.GONE
            alpha = 0f
            isClickable = true
        }
        private val searchInput = EditText(hostContext).apply {
            hint = hostContext.getString(R.string.upbox_recents_search_hint)
            setHintTextColor(Color.argb(180, 255, 255, 255))
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            includeFontPadding = false
            isSingleLine = true
            maxLines = 1
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            gravity = Gravity.CENTER_VERTICAL
            isFocusable = true
            isFocusableInTouchMode = true
            setPadding(dp(12f), 0, dp(10f), 0)
            background = roundedDrawable(Color.argb(46, 255, 255, 255), dp(17f).toFloat(), 0)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        }
        private val sortChip = createChip(RecentsSortOrder.RECENT.chipIconRes)
        private val gridChip = createChip(R.drawable.pixelart_grid_2x2_2)
        private val searchWindow = RecentsSearchWindow(
            hostContext = hostContext,
            searchBar = searchBar,
            callbacks = object : RecentsSearchWindow.Callbacks {
                override fun onSearchWindowFocusChanged(hasFocus: Boolean) {
                    handleSearchWindowFocus(hasFocus)
                }

                override fun onSearchKeyboardClosed() {
                    // A field that keeps the focus would swallow the next Back.
                    if (!sortMenu.isShowing) clearSearchFocus()
                }

                override fun onSearchWindowFallback() {
                    scheduleRefresh(rebuildEntries = false, geometry = true)
                }

                override fun onDisplayConfigurationChanged() {
                    scheduleRefresh(rebuildEntries = false, geometry = true)
                }
            },
        )

        private var bound = false
        private var windowVisible = view.windowVisibility == View.VISIBLE
        private var progress = view.contentAlpha.coerceIn(0f, 1f)
        private var config: RecentsViewConfig = prefs.snapshot()
        private var session = RecentsSession().withConfig(config)
        private var shownChips: Pair<RecentsSortOrder, Boolean>? = null
        private var screenshotRequested = false
        private var lastRotation = -1
        private var lastNonGridMode: RecentsViewMode =
            if (config.viewMode == RecentsViewMode.MINI_GRID) {
                RecentsViewMode.STANDARD
            } else {
                config.viewMode
            }
        private var launching = false
        private var entries: List<RecentsAltEntry> = emptyList()
        private var showOverlay = false
        private var showSearchBar = false
        private var liveTargetsHidden = false
        private var refreshPosted = false
        private var pendingEntries = true
        private var pendingGeometry = true
        private var updatingQuery = false
        private var hiddenStock = IdentityHashMap<View, Int>()

        private val prefsListener = RecentsViewListener { next ->
            applyConfig(next)
            scheduleRefresh(rebuildEntries = true, geometry = true)
        }

        /**
         * Runs before the first frame of a state change, so opening Recents from Home fades in the
         * cards in the order of the visit. A swipe from Home only tells here where it ends.
         */
        private val stateListener = object : StateManager.StateListener<Any> {
            override fun onStateTransitionStart(toState: Any) {
                val view = viewRef.get() ?: return
                if (UpboxRecentsViewHooks.isOverview(toState)) {
                    followVisit(view, visible = windowVisible && !launching, rebuild = false)
                    RecentsActionButtons.follow(view)
                } else if (session.isOpen && progress <= HIDDEN_PROGRESS) {
                    resetSession()
                }
                scheduleRefresh(rebuildEntries = true, geometry = false)
            }
        }

        private val powerListener = RecentsPowerListener {
            scheduleRefresh(rebuildEntries = false, geometry = true)
        }

        private val previewBlurListener = RecentsPreviewBlurListener {
            scheduleRefresh(rebuildEntries = true, geometry = false)
        }

        private val queryWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (updatingQuery) return
                val next = s?.toString().orEmpty()
                if (next == session.query) return
                session = session.withQuery(next)
                overlayRecycler.returnToStart()
                scheduleRefresh(rebuildEntries = true, geometry = false)
            }
        }

        private val callbacks = object : RecentsAltCallbacks {
            override fun onTaskClick(entry: RecentsAltEntry) {
                launchEntry(entry)
            }

            override fun onTaskLongClick(entry: RecentsAltEntry, anchor: View) {
                RecentsCardQuickActions.show(entry.taskView, anchor, entry.container)
            }

            override fun onTaskSwiped(entry: RecentsAltEntry, position: Int) {
                handleSwipeDismiss(entry, position)
            }
        }

        private val refreshRunnable = Runnable {
            refreshPosted = false
            val rebuild = pendingEntries
            val geometry = pendingGeometry
            pendingEntries = false
            pendingGeometry = false
            refreshNow(rebuild, geometry)
        }

        private val launchTimeoutRunnable = Runnable {
            if (!launching) return@Runnable
            launching = false
            scheduleRefresh(rebuildEntries = true, geometry = true)
        }

        private val attachListener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                // Defer parent insertion until the attached dispatch finishes so
                // Launcher's DragLayer child loop is not shifted mid-attach.
                v.post { if (v.isAttachedToWindow) bind() }
            }

            override fun onViewDetachedFromWindow(v: View) {
                unbind()
            }
        }

        init {
            setupSearchBar()
            overlayRecycler.callbacks = callbacks
            overlayHost.addView(
                overlayRecycler,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                ),
            )
            overlayHost.addView(
                emptyView,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER,
                ),
            )
            view.addOnAttachStateChangeListener(attachListener)
            if (view.isAttachedToWindow) {
                view.post { if (view.isAttachedToWindow) bind() }
            }
        }

        private fun createChip(@DrawableRes icon: Int): TextView = TextView(hostContext).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            includeFontPadding = false
            isSingleLine = true
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(10f), 0, dp(10f), 0)
            compoundDrawablePadding = dp(5f)
            setChipIcon(this, icon)
            isClickable = true
            isFocusable = true
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
            styleChip(this, active = false)
        }

        private fun setChipIcon(chip: TextView, @DrawableRes icon: Int) {
            val glyph = hostContext.getDrawable(icon)?.mutate()
            glyph?.setBounds(0, 0, dp(CHIP_ICON_DP), dp(CHIP_ICON_DP))
            chip.setCompoundDrawablesRelative(glyph, null, null, null)
        }

        private fun styleChip(chip: TextView, active: Boolean) {
            val content = if (active) Color.rgb(14, 22, 40) else Color.WHITE
            chip.setTextColor(content)
            chip.compoundDrawableTintList = ColorStateList.valueOf(content)
            chip.background = roundedDrawable(
                if (active) Color.rgb(140, 180, 255) else Color.argb(60, 255, 255, 255),
                dp(17f).toFloat(),
                if (active) 0 else 0x24FFFFFF,
            )
        }

        private fun setupSearchBar() {
            searchInput.addTextChangedListener(queryWatcher)
            searchInput.setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH ||
                    actionId == EditorInfo.IME_ACTION_DONE
                ) {
                    hideKeyboard()
                    true
                } else {
                    false
                }
            }
            searchInput.setOnFocusChangeListener { _, hasFocus ->
                if (hasFocus) clearFocusableWindowFlags() else restoreFocusableWindowFlags()
            }
            searchInput.setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        searchInput.parent?.requestDisallowInterceptTouchEvent(true)
                        focusSearchInput()
                    }
                    MotionEvent.ACTION_UP -> {
                        searchInput.parent?.requestDisallowInterceptTouchEvent(false)
                        focusSearchInput()
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        searchInput.parent?.requestDisallowInterceptTouchEvent(false)
                    }
                }
                false
            }
            searchBar.setOnClickListener { focusSearchInput() }
            searchBar.addView(
                searchInput,
                LinearLayout.LayoutParams(0, dp(34f), 1f),
            )
            sortChip.setOnClickListener { sortMenu.show(sortChip, session.shownOrder) }
            gridChip.setOnClickListener {
                if (config.viewMode == RecentsViewMode.MINI_GRID) {
                    prefs.setViewMode(lastNonGridMode)
                } else {
                    lastNonGridMode = config.viewMode
                    prefs.setViewMode(RecentsViewMode.MINI_GRID)
                }
            }
            searchBar.addView(
                sortChip,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    dp(34f),
                ).apply { marginStart = dp(6f) },
            )
            searchBar.addView(
                gridChip,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    dp(34f),
                ).apply { marginStart = dp(6f) },
            )
        }

        private fun bind() {
            if (bound) return
            bound = true
            val actions = actionsRef.get()
            if (actions != null) {
                attachToParent(actions)
                updateChips()
                refreshNow(rebuild = true, geometry = true)
            }
            searchWindow.bind()
            viewRef.get()?.let { UpboxRecentsViewHooks.addStateListener(it, stateListener) }
            prefs.addListener(prefsListener)
            powerPrefs.addListener(powerListener)
            previewBlurPrefs.addListener(previewBlurListener)
            scheduleRefresh(rebuildEntries = true, geometry = true)
        }

        private fun unbind() {
            if (!bound) return
            bound = false
            viewRef.get()?.let { UpboxRecentsViewHooks.removeStateListener(it, stateListener) }
            prefs.removeListener(prefsListener)
            powerPrefs.removeListener(powerListener)
            previewBlurPrefs.removeListener(previewBlurListener)
            mainHandler.removeCallbacks(refreshRunnable)
            mainHandler.removeCallbacks(launchTimeoutRunnable)
            refreshPosted = false
            launching = false
            sortMenu.dismiss()
            updateSession(session.closed())
            screenshotRequested = false
            restoreStockCards(forceVisible = true)
            overlayRecycler.cancelRequests()
            entries = emptyList()
            showOverlay = false
            showSearchBar = false
            clearSearchFocus()
            // Keep both views parented and hide them: removing children during
            // Activity relaunch can crash in dispatchDetachedFromWindow.
            overlayHost.visibility = View.GONE
            overlayHost.alpha = 0f
            searchBar.visibility = View.GONE
            searchBar.alpha = 0f
            searchWindow.setShown(false, 0f)
            searchWindow.unbind()
            viewRef.get()?.let { RecentsHorizontalStyles.reset(it) }
        }

        private fun attachToParent(actions: OverviewActionsView<*>) {
            val parent = actions.parent as? ViewGroup ?: return
            if (!actions.isAttachedToWindow) {
                parent.post { if (bound && actions.isAttachedToWindow) attachToParent(actions) }
                return
            }
            if (overlayHost.parent == null) {
                val lp = RecentsDragLayerLayout.create(
                    parent = parent,
                    width = ViewGroup.LayoutParams.MATCH_PARENT,
                    height = ViewGroup.LayoutParams.MATCH_PARENT,
                )
                val index = parent.indexOfChild(actions)
                parent.addView(overlayHost, if (index >= 0) index else -1, lp)
            }
            if (!searchWindow.usesOverlayWindow && searchBar.parent == null) {
                val lp = RecentsDragLayerLayout.create(
                    parent = parent,
                    width = ViewGroup.LayoutParams.MATCH_PARENT,
                    height = dp(44f),
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL,
                )
                parent.addView(searchBar, lp)
            }
        }

        fun onVisibility(visible: Boolean) {
            windowVisible = visible
            if (!visible) {
                launching = false
                mainHandler.removeCallbacks(launchTimeoutRunnable)
                resetSession()
            } else {
                scheduleRefresh(rebuildEntries = true, geometry = true)
            }
        }

        fun onProgress(value: Float) {
            val clamped = RecentsOverlayActivationPolicy.clampProgress(value)
            val previous = progress
            val wasHidden = previous <= HIDDEN_PROGRESS
            val wasVisible = !wasHidden
            val wasNearSettled = RecentsOverlayActivationPolicy.isNearSettled(previous)
            val nearSettled = RecentsOverlayActivationPolicy.isNearSettled(clamped)
            progress = clamped
            if (clamped <= HIDDEN_PROGRESS) {
                screenshotRequested = false
                if (wasVisible || launching || session != session.closed() ||
                    showOverlay || showSearchBar || hiddenStock.isNotEmpty()
                ) {
                    launching = false
                    mainHandler.removeCallbacks(launchTimeoutRunnable)
                    resetSession()
                }
                updateFade()
            } else if (wasHidden) {
                scheduleRefresh(rebuildEntries = true, geometry = true)
                updateFade()
            } else {
                if (nearSettled != wasNearSettled) {
                    scheduleRefresh(
                        rebuildEntries = nearSettled,
                        geometry = nearSettled,
                    )
                }
                if (!nearSettled && showOverlay) {
                    showOverlay = false
                    restoreStockCards()
                    scheduleRefresh(rebuildEntries = false, geometry = false)
                }
                val view = viewRef.get()
                if (view != null && showOverlay) {
                    if (RecentsOverlayActivationPolicy.shouldHideStockCards(clamped)) {
                        hideStockCards(view)
                    } else if (hiddenStock.isNotEmpty()) {
                        restoreStockCards()
                    }
                }
                updateFade()
            }
        }

        fun onLayout() {
            viewRef.get()?.let(cardOrder::onLayout)
            scheduleRefresh(rebuildEntries = false, geometry = true)
        }

        fun onTasksChanged() {
            scheduleRefresh(rebuildEntries = true, geometry = true)
        }

        fun onLockStateChanged() {
            scheduleRefresh(rebuildEntries = true, geometry = false)
        }

        fun sortTaskList(groups: List<GroupTask>): List<GroupTask> {
            val view = viewRef.get() ?: return groups
            return cardOrder.sortTaskList(view, groups, session.cardOrder)
        }

        fun previousApp(): TaskView? = viewRef.get()?.let(cardOrder::previousApp)

        fun onSwipe(target: GestureEndTarget?, paused: Boolean, neighboursSeen: Boolean) {
            val fingerDown = target == null
            val next = when {
                target == GestureEndTarget.RECENTS || (fingerDown && paused) ->
                    session.opened(neighboursSeen)
                fingerDown -> session.swiping()
                else -> return
            }
            if (next == session) return
            val view = viewRef.get() ?: return
            // Only a new swipe gets here with a launch still pending, which is over by now.
            launching = false
            updateSession(next)
            // The end of a swipe can come from a layout pass or a page scroll callback, where no
            // card may move. The cards are in order by then, or else the refresh sorts them.
            if (fingerDown) arrangeCards(view, RecentsCardOrder.Focus.CURRENT_MID_SWIPE)
            scheduleRefresh(rebuildEntries = true, geometry = false)
        }

        /** The user picked or reversed [order] in the sort menu. The layout stays what it is. */
        private fun chooseOrder(order: RecentsSortOrder) {
            val view = viewRef.get() ?: return
            updateSession(session.withOrder(order))
            arrangeCards(view, RecentsCardOrder.Focus.RUNNING_OR_START)
            overlayRecycler.returnToStart()
            scheduleRefresh(rebuildEntries = true, geometry = true)
        }

        /** Starts the visit once its cards are [visible] and keeps them in its order. */
        private fun followVisit(view: RecentsView<*, *>, visible: Boolean, rebuild: Boolean) {
            val before = session
            if (visible) {
                updateSession(session.visible(UpboxRecentsViewHooks.isQuickSwitching(view)))
            }
            if (!rebuild && session == before) return
            // Opened from Home, and at rest, Recents stands at the start of its order.
            val resting = before.phase == RecentsCardPhase.CLOSED && view.runningTaskView == null
            arrangeCards(
                view,
                if (resting) {
                    RecentsCardOrder.Focus.RUNNING_OR_START
                } else {
                    RecentsCardOrder.Focus.CURRENT
                },
            )
        }

        /** Brings the stock cards into the order of the visit, after a running layout pass. */
        private fun arrangeCards(view: RecentsView<*, *>, focus: RecentsCardOrder.Focus) {
            if (launching || view.isSplitSelectionActive) return
            if (view.isInLayout) {
                scheduleRefresh(rebuildEntries = true, geometry = false)
                return
            }
            // isBeingDraggedForDismissal is no help here: it stays set after any touch of a card.
            if (view.taskViews.any { it.isBeingDismissed }) {
                // The next swipe sorts a closed row anyway.
                if (session.isOpen) refreshAfterDismiss()
                return
            }
            cardOrder.arrange(view, session.cardOrder, focus)
        }

        private fun refreshAfterDismiss() {
            mainHandler.postDelayed(
                { scheduleRefresh(rebuildEntries = true, geometry = true) },
                DISMISS_REFRESH_DELAY_MS,
            )
        }

        private fun applyConfig(next: RecentsViewConfig) {
            config = next
            if (next.viewMode != RecentsViewMode.MINI_GRID) lastNonGridMode = next.viewMode
            updateSession(session.withConfig(next))
            updateChips()
        }

        /** Takes over [next] and shows it in the search field and on the chips. */
        private fun updateSession(next: RecentsSession) {
            if (next == session) return
            session = next
            syncQueryText()
            updateChips()
        }

        fun beforeLaunch() {
            launching = true
            sortMenu.dismiss()
            screenshotRequested = false
            mainHandler.removeCallbacks(launchTimeoutRunnable)
            mainHandler.postDelayed(launchTimeoutRunnable, LAUNCH_RESET_DELAY_MS)
            restoreStockCards(forceVisible = true)
            clearSearchFocus()
            showOverlay = false
            showSearchBar = false
            overlayHost.visibility = View.GONE
            overlayHost.alpha = 0f
            searchBar.visibility = View.GONE
            searchBar.alpha = 0f
            searchWindow.setShown(false, 0f)
            viewRef.get()?.let { RecentsHorizontalStyles.resetForLaunch(it) }
        }

        private fun scheduleRefresh(rebuildEntries: Boolean, geometry: Boolean) {
            if (!bound) return
            if (rebuildEntries) pendingEntries = true
            if (geometry) pendingGeometry = true
            if (refreshPosted) return
            refreshPosted = true
            mainHandler.post(refreshRunnable)
        }

        private fun refreshNow(rebuild: Boolean, geometry: Boolean) {
            val view = viewRef.get() ?: return
            val actions = actionsRef.get() ?: return
            if (!bound) return
            if (overlayHost.parent == null ||
                (!searchWindow.usesOverlayWindow && searchBar.parent == null)
            ) {
                attachToParent(actions)
            }

            val latest = prefs.snapshot()
            if (latest != config) applyConfig(latest)
            val active = windowVisible && progress > HIDDEN_PROGRESS && !launching
            followVisit(view, visible = active, rebuild = rebuild)
            val rotation = RecentsChromeLayout.rotationOf(view.pagedOrientationHandler)
            val searchVisible = active && RecentsRotatedChromePolicy.showSearchBar(
                enabled = config.showSearchAndSort,
                rotation = rotation,
                windowMatchesDisplay = windowMatchesDisplay(),
            )
            if (active && rotation.isRotated) {
                // Without its bar a search could not be undone.
                updateSession(session.withQuery(""))
            }
            val overlayActive = active &&
                RecentsOverlayActivationPolicy.shouldShowOverlay(progress, session.presentation)
            if (overlayActive && !screenshotRequested) {
                screenshotRequested = true
                runCatching { view.switchToScreenshot {} }
            }
            val wasSearchVisible = showSearchBar
            val wasOverlayVisible = showOverlay
            showSearchBar = searchVisible
            showOverlay = overlayActive

            if (overlayActive) {
                if (RecentsOverlayActivationPolicy.shouldHideStockCards(progress)) {
                    hideStockCards(view)
                } else if (hiddenStock.isNotEmpty()) {
                    restoreStockCards()
                }
                if (rebuild || wasOverlayVisible != overlayActive) {
                    if (!wasOverlayVisible) overlayRecycler.returnToStart()
                    entries = buildEntries(view)
                    overlayRecycler.submit(
                        entries,
                        startsAtEnd = session.shownOrder == RecentsSortOrder.OLDEST_FIRST,
                    )
                    updateEmptyState()
                }
            } else {
                restoreStockCards()
                if (entries.isNotEmpty() || wasOverlayVisible) {
                    entries = emptyList()
                    overlayRecycler.clearEntries()
                }
                updateEmptyState()
                if (active && screenshotRequested && session.showsLiveApp) {
                    // A cleared search leaves nothing behind, not even a still image.
                    screenshotRequested = false
                    UpboxRecentsViewHooks.resumeLiveTile(view)
                }
            }

            val overlayMode = if (session.presentation == RecentsPresentation.VERTICAL_STACK) {
                RecentsViewMode.VERTICAL_STACK
            } else {
                RecentsViewMode.MINI_GRID
            }
            val radius = runCatching { TaskCornerRadius.get(appContext) }.getOrDefault(18f * density)
            val clearanceScale = RecentsIconStripPolicy.cardClearanceScale(
                powerPrefs.snapshot().showIconStrip,
                progress,
            )
            overlayRecycler.layoutConfig = RecentsAltLayoutConfig(
                mode = overlayMode,
                gridColumns = config.miniGridColumns,
                gridRows = config.miniGridRows,
                gridScalePct = config.miniGridCardScalePct,
                cornerRadiusPx = radius,
                density = density,
                clearanceScale = clearanceScale,
            )
            updateGeometry(view, actions, overlayActive)
            updateChips()
            syncQueryText()
            if (overlayActive) {
                RecentsHorizontalStyles.reset(view)
            } else {
                RecentsHorizontalStyles.applyNow(view)
            }
            updateFade()
            if (wasSearchVisible && !showSearchBar) {
                sortMenu.dismiss()
                clearSearchFocus()
            }
            if (geometry) {
                overlayHost.requestLayout()
                searchBar.requestLayout()
            }
        }

        private fun windowMatchesDisplay(): Boolean {
            val parent = overlayHost.parent as? View ?: return true
            val display = searchWindow.displaySize()
            return RecentsRotatedChromePolicy.windowMatchesDisplay(
                windowWidthPx = parent.width,
                windowHeightPx = parent.height,
                displayWidthPx = display.width,
                displayHeightPx = display.height,
            )
        }

        private fun updateFade() {
            val overlayAlpha = if (showOverlay) {
                RecentsOverlayActivationPolicy.crossfadeAlpha(progress)
            } else {
                0f
            }
            overlayHost.alpha = overlayAlpha
            overlayHost.visibility = if (showOverlay && overlayAlpha > 0f) {
                View.VISIBLE
            } else {
                View.GONE
            }
            overlayHost.importantForAccessibility = if (showOverlay) {
                View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
            } else {
                View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            }
            overlayRecycler.isEnabled = showOverlay
            overlayRecycler.importantForAccessibility = if (showOverlay) {
                View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
            } else {
                View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            }
            val searchShown = showSearchBar && progress > 0f
            searchBar.alpha = if (showSearchBar) progress else 0f
            searchBar.visibility = if (searchShown) View.VISIBLE else View.GONE
            searchBar.importantForAccessibility = if (showSearchBar) {
                View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
            } else {
                View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            }
            searchWindow.setShown(searchShown, if (showSearchBar) progress else 0f)
        }

        private fun updateEmptyState() {
            // The stock RecentsView draws its own empty message when no tasks exist.
            val hasTasks = runCatching {
                viewRef.get()?.taskViews?.any() == true
            }.getOrDefault(false)
            val empty = showOverlay && entries.isEmpty() && hasTasks
            emptyView.visibility = if (empty) View.VISIBLE else View.GONE
            overlayRecycler.visibility = if (entries.isEmpty()) View.GONE else View.VISIBLE
        }

        private fun resetSession() {
            launching = false
            screenshotRequested = false
            mainHandler.removeCallbacks(launchTimeoutRunnable)
            sortMenu.dismiss()
            updateSession(session.closed())
            if (cardOrder.applied != RecentsSortOrder.RECENT) {
                // The next swipe starts with the stock order again.
                scheduleRefresh(rebuildEntries = true, geometry = false)
            }
            restoreStockCards(forceVisible = true)
            showOverlay = false
            showSearchBar = false
            entries = emptyList()
            overlayRecycler.cancelRequests()
            overlayHost.visibility = View.GONE
            overlayHost.alpha = 0f
            searchBar.visibility = View.GONE
            searchBar.alpha = 0f
            searchWindow.setShown(false, 0f)
            emptyView.visibility = View.GONE
            clearSearchFocus()
            viewRef.get()?.let { RecentsHorizontalStyles.reset(it) }
        }

        private fun syncQueryText() {
            val current = searchInput.text?.toString().orEmpty()
            if (current == session.query) return
            updatingQuery = true
            searchInput.setText(session.query)
            searchInput.setSelection(searchInput.text?.length ?: 0)
            updatingQuery = false
        }

        private fun updateChips() {
            val order = session.shownOrder
            val gridActive = config.viewMode == RecentsViewMode.MINI_GRID
            if (shownChips == order to gridActive) return
            shownChips = order to gridActive
            sortChip.setText(order.shortNameRes)
            setChipIcon(sortChip, order.chipIconRes)
            sortChip.contentDescription = hostContext.getString(
                R.string.upbox_recents_sort_chip_description,
                hostContext.getString(order.nameRes),
            )
            gridChip.setText(R.string.upbox_recents_grid_chip)
            gridChip.isSelected = gridActive
            styleChip(gridChip, gridActive)
            gridChip.contentDescription = hostContext.getString(
                if (gridActive) {
                    R.string.upbox_recents_grid_chip_description_on
                } else {
                    R.string.upbox_recents_grid_chip_description_off
                },
            )
        }

        private fun updateGeometry(
            view: RecentsView<*, *>,
            actions: OverviewActionsView<*>,
            overlayActive: Boolean,
        ) {
            val parent = overlayHost.parent as? View ?: return
            val rotation = runCatching { viewRef.get()?.display?.rotation }.getOrNull()
            if (rotation != null) {
                if (lastRotation >= 0 && rotation != lastRotation) {
                    sortMenu.dismiss()
                    clearSearchFocus()
                    restoreFocusableWindowFlags()
                }
                lastRotation = rotation
            }
            val metricsWidth = parent.width.takeIf { it > 0 }
                ?: hostContext.resources.displayMetrics.widthPixels
            val height = parent.height.takeIf { it > 0 } ?: hostContext.resources.displayMetrics.heightPixels
            val insets = runCatching { RecentsIconStrip.insetRect(parent) }.getOrDefault(Rect())
            val metrics = RecentsChromeLayout.metricsFor(hostContext, actions, parent)
            RecentsInfoBar.updatePlacement(actions, insets.top, view)
            val searchTop = metrics.searchBarTopPx
            val searchHeight = RecentsChromeGeometry.searchBarHeightPx(density)
            val left = RecentsChromeGeometry.searchBarLeftPx(insets.left, density)
            val right = RecentsChromeGeometry.searchBarRightMarginPx(insets.right, density)
            if (searchWindow.usesOverlayWindow) {
                val parentLocation = IntArray(2)
                parent.getLocationOnScreen(parentLocation)
                searchWindow.updateGeometry(
                    parentLocation[0] + left,
                    parentLocation[1] + searchTop,
                    (metricsWidth - left - right).coerceAtLeast(1),
                    searchHeight,
                )
            } else {
                val searchLp = searchBar.layoutParams as? InsettableFrameLayout.LayoutParams
                if (searchLp != null) {
                    val top = searchTop
                    if (searchLp.leftMargin != left ||
                        searchLp.rightMargin != right ||
                        searchLp.topMargin != top ||
                        searchLp.height != searchHeight
                    ) {
                        searchLp.leftMargin = left
                        searchLp.rightMargin = right
                        searchLp.topMargin = top
                        searchLp.height = searchHeight
                        searchBar.layoutParams = searchLp
                    }
                }
            }
            val rotated = RecentsChromeLayout.rotatedChromeFor(view, metricsWidth)
            val padLeft = rotated?.contentLeftPx ?: (insets.left + dp(12f))
            val padTop = if (rotated != null) insets.top + dp(12f) else metrics.contentTopPx
            val padRight = if (rotated != null) {
                metricsWidth - rotated.contentRightPx
            } else {
                insets.right + dp(12f)
            }
            val padBottom = if (rotated != null) {
                insets.bottom + dp(12f)
            } else {
                (height - metrics.contentBottomPx).coerceAtLeast(0)
            }
            if (overlayHost.paddingLeft != padLeft ||
                overlayHost.paddingTop != padTop ||
                overlayHost.paddingRight != padRight ||
                overlayHost.paddingBottom != padBottom
            ) {
                overlayHost.setPadding(padLeft, padTop, padRight, padBottom)
            }
            if (overlayActive) {
                overlayRecycler.requestLayout()
            }
        }

        private fun buildEntries(view: RecentsView<*, *>): List<RecentsAltEntry> {
            val sources = ArrayList<RecentsAltEntry>()
            val taskViews = runCatching { view.taskViews.toList() }.getOrDefault(emptyList())
            for (taskView in taskViews) {
                val containers = runCatching { taskView.taskContainers }.getOrNull() ?: continue
                for (container in containers) {
                    val task = container.task
                    val packageName = RecentsAppLabels.packageNameOf(task) ?: continue
                    val label = RecentsAppLabels.of(appContext, task)
                    val locked = runCatching {
                        TaskUtilLockState.isTaskLocked(appContext, task)
                    }.getOrDefault(task.isLocked)
                    sources += RecentsAltEntry(
                        taskId = task.key.id,
                        taskView = taskView,
                        container = container,
                        label = label,
                        packageName = packageName,
                        isLocked = locked,
                        recencyRank = cardOrder.rankOf(task.key.id),
                        accentColor = task.colorPrimary,
                    )
                }
            }
            if (sources.isEmpty()) return emptyList()
            val byId = HashMap<Int, RecentsAltEntry>(sources.size)
            for (source in sources) byId[source.taskId] = source
            val queryItems = sources.map { entry ->
                RecentsQueryItem(
                    taskId = entry.taskId,
                    label = entry.label,
                    packageName = entry.packageName,
                    isLocked = entry.isLocked,
                    recencyRank = entry.recencyRank,
                )
            }
            return RecentsQueryPolicy.query(queryItems, session.query, session.shownOrder)
                .mapNotNull { byId[it.taskId] }
        }

        private fun launchEntry(entry: RecentsAltEntry) {
            val view = viewRef.get() ?: return
            if (view.isSplitSelectionActive) return
            beforeLaunch()
            val launched = runCatching { entry.taskView.launchWithAnimation() }.getOrNull()
            if (launched == null) {
                val request = runCatching {
                    entry.taskView.launchWithoutAnimation { success ->
                        if (!success) {
                            launching = false
                            mainHandler.removeCallbacks(launchTimeoutRunnable)
                            scheduleRefresh(rebuildEntries = true, geometry = true)
                        }
                    }
                }
                if (request.isFailure) {
                    launching = false
                    mainHandler.removeCallbacks(launchTimeoutRunnable)
                    scheduleRefresh(rebuildEntries = true, geometry = true)
                }
            }
        }

        private fun handleSwipeDismiss(entry: RecentsAltEntry, position: Int) {
            val view = viewRef.get() ?: return
            val task = entry.container.task
            val locked = runCatching {
                TaskUtilLockState.isTaskLocked(appContext, task)
            }.getOrDefault(entry.isLocked)
            if (locked) {
                toast(hostContext.getString(R.string.upbox_recents_overlay_locked, entry.label))
                overlayRecycler.snapBack(position)
                return
            }
            overlayRecycler.removeEntryAt(position)
            entries = overlayRecycler.entries()
            updateEmptyState()
            val dismissed = runCatching {
                view.dismissTaskView(entry.taskView, true, true)
            }.isSuccess
            if (!dismissed) {
                scheduleRefresh(rebuildEntries = true, geometry = true)
            } else {
                refreshAfterDismiss()
            }
        }

        private fun hideStockCards(view: RecentsView<*, *>) {
            for (index in 0 until view.childCount) {
                val child = view.getChildAt(index)
                if (child !is TaskView && child !is ClearAllButton && child !is AddDesktopButton) {
                    continue
                }
                if (!hiddenStock.containsKey(child)) {
                    hiddenStock[child] = child.visibility
                }
                if (child.visibility != View.INVISIBLE) {
                    child.visibility = View.INVISIBLE
                }
            }
            // A swipe draws the running app itself until it ends, over anything set here before.
            if (!liveTargetsHidden && view.enableDrawingLiveTile) {
                liveTargetsHidden = true
                updateLiveTargetsAlpha(view, 0f)
            }
        }

        /**
         * The running task live surface stays behind the Launcher window while
         * the Recents animation controller is alive, so hiding only the stock
         * TaskViews would reveal it through the transparent overlay gaps. Hide
         * the remote target leashes with the stock cards and restore them when
         * the stock cards return (including before a launch animation).
         */
        private fun updateLiveTargetsAlpha(view: RecentsView<*, *>, alpha: Float) {
            val handles = runCatching { view.remoteTargetHandles }.getOrNull() ?: return
            var changed = false
            for (handle in handles) {
                val params = runCatching { handle.transformParams }.getOrNull() ?: continue
                if (runCatching { params.targetSet }.getOrNull() == null) continue
                params.targetAlpha = alpha
                changed = true
            }
            if (changed) {
                runCatching {
                    view.redrawLiveTile()
                    view.postInvalidateOnAnimation()
                }
            }
        }

        private fun restoreStockCards(forceVisible: Boolean = false) {
            val view = viewRef.get()
            if (view == null) {
                hiddenStock.clear()
                liveTargetsHidden = false
                return
            }
            if (liveTargetsHidden) {
                liveTargetsHidden = false
                updateLiveTargetsAlpha(view, 1f)
            }
            val cached = hiddenStock.entries.toList()
            if (forceVisible) {
                val candidates = ArrayList<View>()
                for (index in 0 until view.childCount) {
                    val child = view.getChildAt(index)
                    if (child is TaskView || child is ClearAllButton ||
                        child is AddDesktopButton
                    ) {
                        candidates.add(child)
                    }
                }
                for (taskView in runCatching { view.taskViews.toList() }
                    .getOrDefault(emptyList())
                ) {
                    if (taskView !in candidates) candidates.add(taskView)
                }
                for ((child, _) in cached) {
                    if (child.parent === view && child !in candidates) {
                        candidates.add(child)
                    }
                }
                for (child in candidates) {
                    if (child.visibility != View.VISIBLE) child.visibility = View.VISIBLE
                    if (child is TaskView) RecentsHorizontalStyles.resetTask(child)
                }
            } else {
                for ((child, original) in cached) {
                    if (child.parent !== view) continue
                    if (child.visibility == View.INVISIBLE || child.visibility == View.GONE) {
                        child.visibility = original
                    }
                    if (child is TaskView) RecentsHorizontalStyles.resetTask(child)
                }
            }
            hiddenStock.clear()
        }

        private fun focusSearchInput() {
            searchInput.isFocusable = true
            searchInput.isFocusableInTouchMode = true
            clearFocusableWindowFlags()
            if (!searchInput.hasFocus()) searchInput.requestFocus()
            showSoftKeyboard()
        }

        private fun showSoftKeyboard() {
            val target = searchInput
            clearFocusableWindowFlags()
            target.post {
                if (!bound || !showSearchBar || !target.isAttachedToWindow) return@post
                clearFocusableWindowFlags()
                if (!target.hasFocus()) target.requestFocus()
                searchWindow.requestIme(target)
                target.postDelayed(
                    {
                        if (bound && showSearchBar && target.hasFocus() &&
                            searchWindow.isFocusActive()
                        ) {
                            searchWindow.requestIme(target)
                        }
                    },
                    IME_FALLBACK_DELAY_MS,
                )
            }
        }

        private fun handleSearchWindowFocus(hasFocus: Boolean) {
            if (!hasFocus) {
                // The sort menu only borrows the focus, so typing goes on afterwards.
                if (searchWindow.isFocusActive() && !sortMenu.isShowing) clearSearchFocus()
                return
            }
            if (!bound || !showSearchBar || !searchWindow.isFocusActive()) return
            searchInput.post {
                if (bound && showSearchBar && searchInput.hasFocus() &&
                    searchWindow.isFocusActive()
                ) {
                    searchWindow.requestIme(searchInput)
                }
            }
        }

        private fun clearFocusableWindowFlags() {
            searchWindow.activateFocus()
        }

        private fun restoreFocusableWindowFlags() {
            searchWindow.restoreFocus()
        }

        private fun hideKeyboard() {
            searchWindow.hideIme(searchInput)
        }

        private fun clearSearchFocus() {
            hideKeyboard()
            runCatching {
                if (searchInput.hasFocus()) searchInput.clearFocus()
            }
            restoreFocusableWindowFlags()
        }

        private fun toast(text: String) {
            Toast.makeText(appContext, text, Toast.LENGTH_SHORT).show()
        }

        private fun roundedDrawable(color: Int, radius: Float, strokeColor: Int): GradientDrawable =
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(color)
                cornerRadius = radius
                if (strokeColor != 0) {
                    setStroke(dp(1f).coerceAtLeast(1), strokeColor)
                }
            }

        private fun dp(value: Float): Int = (value * density + 0.5f).toInt().coerceAtLeast(1)

        companion object {
            private const val HIDDEN_PROGRESS = 0.001f
            private const val LAUNCH_RESET_DELAY_MS = 900L
            private const val DISMISS_REFRESH_DELAY_MS = 700L
            private const val IME_FALLBACK_DELAY_MS = 120L
            private const val CHIP_ICON_DP = 16f
        }
    }
}
