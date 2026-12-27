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
import app.lawnchair.util.TaskUtilLockState
import app.upbox.recents.model.RecentsChromeGeometry
import app.upbox.recents.model.RecentsIconStripPolicy
import app.upbox.recents.model.RecentsOverlayActivationPolicy
import app.upbox.recents.model.RecentsQueryItem
import app.upbox.recents.model.RecentsQueryPolicy
import app.upbox.recents.model.RecentsRotatedChromePolicy
import app.upbox.recents.model.RecentsSortOrder
import app.upbox.recents.model.RecentsViewConfig
import app.upbox.recents.model.RecentsViewMode
import com.android.launcher3.InsettableFrameLayout
import com.android.launcher3.R
import com.android.quickstep.util.TaskCornerRadius
import com.android.quickstep.views.AddDesktopButton
import com.android.quickstep.views.ClearAllButton
import com.android.quickstep.views.OverviewActionsView
import com.android.quickstep.views.RecentsView
import com.android.quickstep.views.TaskContainer
import com.android.quickstep.views.TaskView
import com.android.systemui.shared.recents.model.Task
import java.lang.ref.WeakReference
import java.util.IdentityHashMap
import java.util.WeakHashMap

/**
 * Switchable Recents overlay layer: Vertical stack and Miniature grid modes,
 * plus clean filtered/sorted task display for live Search & Sort across all
 * modes.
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
        RecentsHorizontalStyles.onScroll(view)
        RecentsChromeLayout.onTasksChanged(view)
    }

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
        private val labels = HashMap<String, String>()

        private val overlayHost = FrameLayout(hostContext).apply {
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
        private val sortChip = createChip()
        private val gridChip = createChip()
        private val searchWindow = RecentsSearchWindow(
            hostContext = hostContext,
            searchBar = searchBar,
            callbacks = object : RecentsSearchWindow.Callbacks {
                override fun onSearchWindowFocusChanged(hasFocus: Boolean) {
                    handleSearchWindowFocus(hasFocus)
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
        private var activeSort: RecentsSortOrder = config.defaultSortOrder
        private var sessionSortActive = false
        private var preserveStandardSession = false
        private var screenshotRequested = false
        private var lastRotation = -1
        private var query = ""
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
            val previousMode = config.viewMode
            val queryShouldClear = !next.showSearchAndSort && query.isNotEmpty()
            config = next
            if (!sessionSortActive) activeSort = next.defaultSortOrder
            if (next.viewMode != RecentsViewMode.MINI_GRID) {
                lastNonGridMode = next.viewMode
            }
            if (next.viewMode == RecentsViewMode.STANDARD &&
                previousMode != RecentsViewMode.STANDARD
            ) {
                if (preserveStandardSession) {
                    preserveStandardSession = false
                    updateChipLabels()
                    scheduleRefresh(rebuildEntries = true, geometry = true)
                    return@RecentsViewListener
                }
                sessionSortActive = false
                activeSort = next.defaultSortOrder
                if (query.isNotEmpty()) clearQueryField()
                updateChipLabels()
                applyStandardResetImmediate()
                scheduleRefresh(rebuildEntries = true, geometry = true)
                return@RecentsViewListener
            }
            preserveStandardSession = false
            if (queryShouldClear) {
                clearQueryField()
            }
            updateChipLabels()
            scheduleRefresh(rebuildEntries = true, geometry = true)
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
                if (next == query) return
                val hadQuery = query.isNotBlank()
                query = next
                if (hadQuery && next.isBlank()) {
                    sessionSortActive = false
                    activeSort = config.defaultSortOrder
                    updateChipLabels()
                }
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

        private fun createChip(): TextView = TextView(hostContext).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            includeFontPadding = false
            isSingleLine = true
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(10f), 0, dp(10f), 0)
            isClickable = true
            isFocusable = true
            background = chipBackground(false)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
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
            sortChip.setOnClickListener {
                val next = when (activeSort) {
                    RecentsSortOrder.RECENT -> RecentsSortOrder.ALPHA_ASC
                    RecentsSortOrder.ALPHA_ASC -> RecentsSortOrder.LOCKED_FIRST
                    RecentsSortOrder.LOCKED_FIRST -> RecentsSortOrder.RECENT
                }
                activeSort = next
                sessionSortActive = true
                updateChipLabels()
                scheduleRefresh(rebuildEntries = true, geometry = true)
            }
            gridChip.setOnClickListener {
                if (config.viewMode == RecentsViewMode.MINI_GRID) {
                    preserveStandardSession = true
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
                updateChipLabels()
                refreshNow(rebuild = true, geometry = true)
            }
            searchWindow.bind()
            prefs.addListener(prefsListener)
            powerPrefs.addListener(powerListener)
            previewBlurPrefs.addListener(previewBlurListener)
            scheduleRefresh(rebuildEntries = true, geometry = true)
        }

        private fun unbind() {
            if (!bound) return
            bound = false
            prefs.removeListener(prefsListener)
            powerPrefs.removeListener(powerListener)
            previewBlurPrefs.removeListener(previewBlurListener)
            mainHandler.removeCallbacks(refreshRunnable)
            mainHandler.removeCallbacks(launchTimeoutRunnable)
            refreshPosted = false
            launching = false
            sessionSortActive = false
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
            val wasHidden = previous <= 0.001f
            val wasVisible = !wasHidden
            val wasNearSettled = RecentsOverlayActivationPolicy.isNearSettled(previous)
            val nearSettled = RecentsOverlayActivationPolicy.isNearSettled(clamped)
            progress = clamped
            if (clamped <= 0.001f) {
                screenshotRequested = false
                if (wasVisible || launching || query.isNotEmpty() || sessionSortActive ||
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
            scheduleRefresh(rebuildEntries = false, geometry = true)
        }

        fun onTasksChanged() {
            scheduleRefresh(rebuildEntries = true, geometry = true)
        }

        fun onLockStateChanged() {
            scheduleRefresh(rebuildEntries = true, geometry = false)
        }

        fun beforeLaunch() {
            launching = true
            preserveStandardSession = false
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
            if (latest != config) config = latest
            val active = windowVisible && progress > 0.001f && !launching
            val rotation = RecentsChromeLayout.rotationOf(view.pagedOrientationHandler)
            val searchVisible = active && RecentsRotatedChromePolicy.showSearchBar(
                enabled = config.showSearchAndSort,
                rotation = rotation,
                windowMatchesDisplay = windowMatchesDisplay(),
            )
            if (active && rotation.isRotated && (query.isNotEmpty() || sessionSortActive)) {
                // Without its bar a query or sort order could not be undone.
                sessionSortActive = false
                activeSort = config.defaultSortOrder
                clearQueryField()
            }
            val overlayActive = active && RecentsOverlayActivationPolicy.shouldShowOverlay(
                progress = progress,
                viewMode = config.viewMode,
                query = query,
                sessionSortToggled = sessionSortActive,
            )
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
                    entries = buildEntries(view)
                    overlayRecycler.submit(entries)
                    updateEmptyState()
                }
            } else {
                restoreStockCards()
                if (entries.isNotEmpty() || wasOverlayVisible) {
                    entries = emptyList()
                    overlayRecycler.clearEntries()
                }
                updateEmptyState()
            }

            val effectiveMode = if (config.viewMode == RecentsViewMode.MINI_GRID) {
                RecentsViewMode.MINI_GRID
            } else {
                RecentsViewMode.VERTICAL_STACK
            }
            val radius = runCatching { TaskCornerRadius.get(appContext) }.getOrDefault(18f * density)
            val clearanceScale = RecentsIconStripPolicy.cardClearanceScale(
                powerPrefs.snapshot().showIconStrip,
                progress,
            )
            overlayRecycler.layoutConfig = RecentsAltLayoutConfig(
                mode = effectiveMode,
                gridColumns = config.miniGridColumns,
                gridRows = config.miniGridRows,
                gridScalePct = config.miniGridCardScalePct,
                cornerRadiusPx = radius,
                density = density,
                clearanceScale = clearanceScale,
            )
            updateGeometry(view, actions, overlayActive)
            updateChipLabels()
            syncQueryText()
            if (overlayActive) {
                RecentsHorizontalStyles.reset(view)
            } else {
                RecentsHorizontalStyles.applyNow(view)
            }
            updateFade()
            if (wasSearchVisible && !showSearchBar) {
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
            sessionSortActive = false
            preserveStandardSession = false
            screenshotRequested = false
            mainHandler.removeCallbacks(launchTimeoutRunnable)
            if (query.isNotEmpty()) clearQueryField()
            activeSort = config.defaultSortOrder
            updateChipLabels()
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

        private fun applyStandardResetImmediate() {
            screenshotRequested = false
            restoreStockCards(forceVisible = true)
            showOverlay = false
            showSearchBar = false
            entries = emptyList()
            overlayRecycler.cancelRequests()
            overlayHost.visibility = View.GONE
            overlayHost.alpha = 0f
            emptyView.visibility = View.GONE
            searchBar.visibility = View.GONE
            searchBar.alpha = 0f
            searchWindow.setShown(false, 0f)
            clearSearchFocus()
            viewRef.get()?.let { RecentsHorizontalStyles.reset(it) }
        }

        private fun clearQueryField() {
            query = ""
            updatingQuery = true
            searchInput.setText("")
            updatingQuery = false
        }

        private fun syncQueryText() {
            val current = searchInput.text?.toString().orEmpty()
            if (current == query) return
            updatingQuery = true
            searchInput.setText(query)
            searchInput.setSelection(searchInput.text?.length ?: 0)
            updatingQuery = false
        }

        private fun updateChipLabels() {
            sortChip.text = hostContext.getString(sortLabelRes(activeSort))
            sortChip.contentDescription = hostContext.getString(
                R.string.upbox_recents_sort_chip_description,
                sortChip.text,
            )
            gridChip.text = hostContext.getString(R.string.upbox_recents_grid_chip)
            val gridActive = config.viewMode == RecentsViewMode.MINI_GRID
            gridChip.isSelected = gridActive
            gridChip.background = chipBackground(gridActive)
            gridChip.contentDescription = hostContext.getString(
                if (gridActive) {
                    R.string.upbox_recents_grid_chip_description_on
                } else {
                    R.string.upbox_recents_grid_chip_description_off
                },
            )
        }

        private fun sortLabelRes(order: RecentsSortOrder): Int = when (order) {
            RecentsSortOrder.RECENT -> R.string.upbox_recents_sort_recent
            RecentsSortOrder.ALPHA_ASC -> R.string.upbox_recents_sort_alpha
            RecentsSortOrder.LOCKED_FIRST -> R.string.upbox_recents_sort_locked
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
            var rank = 0
            for (taskView in taskViews) {
                val containers = runCatching { taskView.taskContainers }.getOrNull() ?: continue
                for (container in containers) {
                    val task = container.task
                    val packageName = packageNameOf(task) ?: continue
                    val label = appLabel(packageName, task)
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
                        recencyRank = rank,
                        accentColor = task.colorPrimary,
                    )
                    rank++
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
            return RecentsQueryPolicy.query(queryItems, query, activeSort)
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
                overlayRecycler.refreshPosition(position)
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
                mainHandler.postDelayed(
                    { scheduleRefresh(rebuildEntries = true, geometry = true) },
                    DISMISS_REFRESH_DELAY_MS,
                )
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
            if (!liveTargetsHidden) {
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

        private fun packageNameOf(task: Task): String? =
            task.key.baseActivity?.packageName
                ?: task.key.component?.packageName
                ?: task.key.packageName
                ?: task.key.baseIntent.component?.packageName

        private fun appLabel(packageName: String, task: Task): String {
            task.title?.takeIf { it.isNotBlank() }?.let { return it }
            labels[packageName]?.let { return it }
            val label = runCatching {
                val manager = appContext.packageManager
                manager.getApplicationLabel(manager.getApplicationInfo(packageName, 0)).toString()
            }.getOrDefault(packageName)
            labels[packageName] = label
            return label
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
                if (searchWindow.isFocusActive()) clearSearchFocus()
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

        private fun chipBackground(active: Boolean): GradientDrawable =
            roundedDrawable(
                if (active) Color.rgb(84, 140, 255) else Color.argb(60, 255, 255, 255),
                dp(17f).toFloat(),
                if (active) 0 else 0x24FFFFFF,
            )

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
            private const val LAUNCH_RESET_DELAY_MS = 900L
            private const val DISMISS_REFRESH_DELAY_MS = 700L
            private const val IME_FALLBACK_DELAY_MS = 120L
        }
    }
}
