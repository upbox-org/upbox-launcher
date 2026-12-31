package app.upbox.recents

import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import app.lawnchair.util.TaskUtilLockState
import app.upbox.recents.model.RecentsContentRotation
import app.upbox.recents.model.RecentsIconStripItem
import app.upbox.recents.model.RecentsIconStripPolicy
import app.upbox.recents.model.RecentsIconStripTask
import app.upbox.recents.model.RecentsStripBadgeMode
import app.upbox.recents.model.RecentsStripBadgeSize
import app.upbox.recents.model.RecentsStripNotification
import app.upbox.recents.model.RecentsStripNotifications
import app.upbox.recents.model.RecentsViewMode
import com.android.launcher3.notification.NotificationKeyData
import com.android.launcher3.notification.NotificationListener
import com.android.launcher3.util.PackageUserKey
import com.android.launcher3.InsettableFrameLayout
import com.android.launcher3.R
import com.android.quickstep.views.OverviewActionsView
import com.android.quickstep.views.RecentsView
import com.android.quickstep.views.TaskContainer
import com.android.systemui.shared.recents.model.Task
import android.service.notification.StatusBarNotification
import java.lang.ref.WeakReference
import java.util.WeakHashMap

/**
 * Recents-only controller for the slim scrollable App icon quick strip.
 *
 * Attached from [RecentsView.init] and refreshed from minimal RecentsView
 * visibility, progress, layout, page-switch and task-change hooks. The strip
 * lives in the drag layer bottom, never in the home screen, dock, QSB or app
 * drawer, and is hidden and non-interactive outside active Overview.
 */
object RecentsIconStrip {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val controllers = WeakHashMap<RecentsView<*, *>, Controller>()

    @JvmStatic
    fun attach(view: RecentsView<*, *>, actionsView: OverviewActionsView<*>) {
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
        controllerFor(view)?.onWindowVisibility(visible)
    }

    @JvmStatic
    fun onOverviewProgress(view: RecentsView<*, *>, progress: Float) {
        controllerFor(view)?.onOverviewProgress(progress)
    }

    @JvmStatic
    fun onPageChanged(view: RecentsView<*, *>) {
        controllerFor(view)?.scheduleRefresh(center = true)
    }

    @JvmStatic
    fun onLayout(view: RecentsView<*, *>) {
        controllerFor(view)?.onLayout()
    }

    @JvmStatic
    fun onTasksChanged(view: RecentsView<*, *>) {
        controllerFor(view)?.scheduleRefresh(center = false)
        RecentsOneHanded.onLayout(view)
        RecentsAltModeOverlay.onTasksChanged(view)
    }

    @JvmStatic
    fun refreshAll() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { refreshAll() }
            return
        }
        val current = synchronized(controllers) { controllers.values.toList() }
        current.forEach { it.scheduleRefresh(center = false) }
        RecentsAltModeOverlay.refreshAll()
    }

    @JvmStatic
    fun isEnabled(context: android.content.Context): Boolean =
        RecentsPowerPrefs.get(context).snapshot().showIconStrip

    /** Safe bottom system-bar inset of the drag layer hosting Recents. */
    @JvmStatic
    fun navBarInset(root: View): Int = insetRect(root).bottom

    @JvmStatic
    fun insetRect(view: View): Rect {
        val rect = Rect()
        if (view is InsettableFrameLayout) {
            rect.set(view.insets)
        }
        val rootInsets = runCatching {
            ViewCompat.getRootWindowInsets(view)?.getInsets(WindowInsetsCompat.Type.systemBars())
        }.getOrNull()
        if (rootInsets != null) {
            rect.left = maxOf(rect.left, rootInsets.left)
            rect.top = maxOf(rect.top, rootInsets.top)
            rect.right = maxOf(rect.right, rootInsets.right)
            rect.bottom = maxOf(rect.bottom, rootInsets.bottom)
        }
        return rect
    }

    private fun controllerFor(view: RecentsView<*, *>): Controller? =
        synchronized(controllers) { controllers[view] }

    private class Source(
        val container: TaskContainer,
        val stripTask: RecentsIconStripTask,
    )

    private class Controller(
        view: RecentsView<*, *>,
        actionsView: OverviewActionsView<*>,
    ) {
        private val viewRef = WeakReference(view)
        private val actionsRef = WeakReference(actionsView)
        private val appContext = view.context.applicationContext
        private val density = view.resources.displayMetrics.density
        private val prefs = RecentsPowerPrefs.get(appContext)
        private val viewPrefs = RecentsViewPrefs.get(appContext)
        private val stripView = RecentsIconStripView(view.context)
        private val viewMode: RecentsViewMode get() = viewPrefs.snapshot().viewMode
        private val labels = HashMap<String, String>()

        private val notifications = RecentsStripNotifications()
        private var bound = false
        private var showIconStrip = false
        private var badgeMode = RecentsStripBadgeMode.DEFAULT
        private var badgeSize = RecentsStripBadgeSize.DEFAULT
        private var windowVisible = view.windowVisibility == View.VISIBLE
        private var progress = view.contentAlpha.coerceIn(0f, 1f)
        private var entries: List<RecentsIconStripView.Entry> = emptyList()
        private var lastFocusedTaskId: Int? = null
        private var lastEntriesCount = -1
        private var lastWidthPx = -1
        private var refreshPosted = false
        private var pendingCenter = false
        private var firstCenter = true

        private val prefsListener = RecentsPowerListener { snapshot ->
            val stripChanged = showIconStrip != snapshot.showIconStrip
            val badgesChanged = badgeMode != snapshot.iconStripBadgeMode ||
                badgeSize != snapshot.iconStripBadgeSize
            showIconStrip = snapshot.showIconStrip
            badgeMode = snapshot.iconStripBadgeMode
            badgeSize = snapshot.iconStripBadgeSize
            if (stripChanged) {
                actionsRef.get()?.let { updateActionBarTranslation(it) }
                scheduleRefresh(center = false)
            } else if (badgesChanged) {
                scheduleRefresh(center = false)
            }
        }

        private val notificationListener =
            object : NotificationListener.NotificationsChangedListener {
                override fun onNotificationPosted(
                    postedPackageUserKey: PackageUserKey,
                    notificationKey: NotificationKeyData,
                ) {
                    val posted = toStripNotification(postedPackageUserKey, notificationKey) ?: return
                    notifications.post(posted)
                    scheduleRefresh(center = false)
                }

                override fun onNotificationRemoved(
                    removedPackageUserKey: PackageUserKey,
                    notificationKey: NotificationKeyData,
                ) {
                    val packageName = removedPackageUserKey.mPackageName ?: return
                    val userId = runCatching { removedPackageUserKey.mUser.identifier }.getOrNull()
                        ?: return
                    notifications.remove(packageName, userId, notificationKey.notificationKey)
                    scheduleRefresh(center = false)
                }

                override fun onNotificationFullRefresh(
                    activeNotifications: List<StatusBarNotification>,
                ) {
                    val active = ArrayList<RecentsStripNotification>(activeNotifications.size)
                    for (sbn in activeNotifications) {
                        val key = runCatching { PackageUserKey.fromNotification(sbn) }.getOrNull()
                        val data = runCatching { NotificationKeyData.fromNotification(sbn) }
                            .getOrNull()
                        toStripNotification(key, data)?.let(active::add)
                    }
                    notifications.replaceAll(active)
                    scheduleRefresh(center = false)
                }
            }

        private fun toStripNotification(
            key: PackageUserKey?,
            data: NotificationKeyData?,
        ): RecentsStripNotification? {
            val packageName = key?.mPackageName ?: return null
            val userId = runCatching { key.mUser.identifier }.getOrNull() ?: return null
            val dataKey = data?.notificationKey ?: return null
            return RecentsStripNotification(
                packageName = packageName,
                userId = userId,
                notificationKey = dataKey,
                count = data.count,
            )
        }

        private val viewPrefsListener = RecentsViewListener {
            scheduleRefresh(center = false)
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

        private val refreshRunnable = Runnable {
            refreshPosted = false
            val center = pendingCenter
            pendingCenter = false
            refreshNow(center)
        }

        init {
            stripView.onInsetsChanged = {
                updateStripWidth()
                scheduleRefresh(center = false)
            }
            view.addOnAttachStateChangeListener(attachListener)
            if (view.isAttachedToWindow) view.post { if (view.isAttachedToWindow) bind() }
        }

        private fun bind() {
            if (bound) return
            val view = viewRef.get() ?: return
            val actions = actionsRef.get() ?: return
            bound = true
            prefs.addListener(prefsListener)
            viewPrefs.addListener(viewPrefsListener)
            showIconStrip = prefs.snapshot().showIconStrip
            badgeMode = prefs.snapshot().iconStripBadgeMode
            badgeSize = prefs.snapshot().iconStripBadgeSize
            notifications.clear()
            NotificationListener.addNotificationsChangedListener(notificationListener)
            windowVisible = view.windowVisibility == View.VISIBLE
            progress = view.contentAlpha.coerceIn(0f, 1f)
            firstCenter = true
            lastFocusedTaskId = null
            lastEntriesCount = -1
            lastWidthPx = -1
            attachStripToHost(actions)
            updateActionBarTranslation(actions)
            scheduleRefresh(center = false)
        }

        private fun unbind() {
            if (!bound) return
            bound = false
            prefs.removeListener(prefsListener)
            viewPrefs.removeListener(viewPrefsListener)
            NotificationListener.removeNotificationsChangedListener(notificationListener)
            notifications.clear()
            mainHandler.removeCallbacks(refreshRunnable)
            refreshPosted = false
            pendingCenter = false
            // Keep the strip parented and hide/clear it: removing a child during
            // Activity relaunch can crash in dispatchDetachedFromWindow.
            stripView.clear()
            stripView.visibility = View.GONE
            stripView.alpha = 0f
            stripView.setInteractive(false)
            entries = emptyList()
        }

        private fun attachStripToHost(actions: OverviewActionsView<*>) {
            val parent = actions.parent as? ViewGroup ?: return
            if (stripView.parent === parent) return
            if (stripView.parent != null) return
            if (!actions.isAttachedToWindow) {
                parent.post { if (bound && actions.isAttachedToWindow) attachStripToHost(actions) }
                return
            }
            val height = RecentsIconStripPolicy.heightPx(density)
            val insets = insetRect(parent)
            val availableWidth = (parent.width - insets.left - insets.right)
                .takeIf { it > 0 }
            val initialWidth = if (availableWidth != null && entries.isNotEmpty()) {
                RecentsIconStripPolicy.stripWidthPx(
                    itemCount = entries.size,
                    density = density,
                    availableWidthPx = availableWidth,
                )
            } else {
                ViewGroup.LayoutParams.WRAP_CONTENT
            }
            val lp = RecentsDragLayerLayout.create(
                parent = parent,
                width = initialWidth,
                height = height,
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
            ).apply {
                leftMargin = insets.left
                rightMargin = insets.right
                bottomMargin = RecentsIconStripPolicy.bottomMarginPx(density, insets.bottom)
            }
            parent.addView(stripView, lp)
            stripView.setInsets(insets)
        }

        private fun updateActionBarTranslation(actions: OverviewActionsView<*>) {
            // The task rect and action bar layout already reserve space above
            // the strip; keep the action bar at its layout position so the
            // live task surface and the action bar stay aligned.
            if (actions.translationY != 0f) {
                actions.translationY = 0f
                viewRef.get()?.let { RecentsOneHanded.onLayout(it) }
            }
        }

        fun onWindowVisibility(visible: Boolean) {
            windowVisible = visible
            if (!visible) {
                updateVisibility()
            } else {
                scheduleRefresh(center = false)
            }
        }

        fun onOverviewProgress(value: Float) {
            val clamped = value.coerceIn(0f, 1f)
            val wasHidden = progress <= 0f
            progress = clamped
            actionsRef.get()?.let { updateActionBarTranslation(it) }
            if (clamped <= 0f) {
                updateVisibility()
                return
            }
            if (wasHidden) {
                scheduleRefresh(center = true)
            } else {
                updateVisibility()
            }
        }

        fun onLayout() {
            if (!bound) return
            updateStripWidth()
            scheduleRefresh(center = false)
        }

        fun scheduleRefresh(center: Boolean) {
            if (!bound) return
            pendingCenter = pendingCenter || center
            if (refreshPosted) return
            refreshPosted = true
            mainHandler.post(refreshRunnable)
        }

        private fun refreshNow(forceCenter: Boolean) {
            if (!bound) return
            val view = viewRef.get() ?: return
            val actions = actionsRef.get() ?: return
            if (stripView.parent == null) attachStripToHost(actions)
            val snapshot = prefs.snapshot()
            val enabled = snapshot.showIconStrip
            if (showIconStrip != enabled) showIconStrip = enabled
            badgeMode = snapshot.iconStripBadgeMode
            badgeSize = snapshot.iconStripBadgeSize
            stripView.setBadgeOptions(badgeMode, badgeSize)
            val newEntries = if (enabled) buildEntries(view) else emptyList()
            val changed = entriesDiffer(entries, newEntries)
            if (changed) {
                entries = newEntries
                stripView.submit(entries, ::onEntryClick, ::onEntryLongClick)
            }
            updateStripWidth()
            updateVisibility()

            val focusedIndex = entries.indexOfFirst { it.item.isFocused }
            val focusedId = entries.getOrNull(focusedIndex)?.item?.taskId
            val width = stripView.layoutParams?.width ?: 0
            val focusChanged = focusedId != lastFocusedTaskId
            val countChanged = entries.size != lastEntriesCount
            val widthChanged = width != lastWidthPx
            val visible = stripView.visibility == View.VISIBLE
            val shouldCenter = focusedIndex >= 0 && visible && (
                forceCenter || focusChanged || countChanged || widthChanged || firstCenter
                )
            if (shouldCenter) {
                stripView.centerOn(focusedIndex, smooth = !firstCenter)
                firstCenter = false
            } else if (entries.isEmpty()) {
                firstCenter = true
            }
            lastFocusedTaskId = focusedId
            lastEntriesCount = entries.size
            lastWidthPx = width
        }

        private fun entriesDiffer(
            old: List<RecentsIconStripView.Entry>,
            next: List<RecentsIconStripView.Entry>,
        ): Boolean {
            if (old.size != next.size) return true
            for (i in old.indices) {
                if (old[i].item != next[i].item || old[i].container !== next[i].container) {
                    return true
                }
            }
            return false
        }

        private fun updateContentRotation() {
            val view = viewRef.get() ?: return
            val parentWidth = (stripView.parent as? View)?.width ?: return
            val chrome = RecentsChromeLayout.rotatedChromeFor(view, parentWidth)
            if (chrome == null) {
                stripView.setContentRotation(RecentsContentRotation.NATURAL, 0f)
            } else {
                stripView.setContentRotation(
                    RecentsChromeLayout.rotationOf(view.pagedOrientationHandler),
                    chrome.iconStripCenterXPx,
                )
            }
        }

        private fun updateStripWidth() {
            if (stripView.parent == null) return
            updateContentRotation()
            val width = RecentsIconStripPolicy.stripWidthPx(
                itemCount = entries.size,
                density = density,
                availableWidthPx = stripView.availableWidthPx(),
            )
            val lp = stripView.layoutParams ?: return
            if (lp.width != width) {
                lp.width = width
                stripView.layoutParams = lp
            }
        }

        private fun updateVisibility() {
            val alpha = RecentsIconStripPolicy.fadeAlpha(
                enabled = prefs.snapshot().showIconStrip,
                visible = windowVisible,
                hasTasks = entries.isNotEmpty(),
                overviewProgress = progress,
            )
            stripView.alpha = alpha
            val visible = alpha > 0.001f
            stripView.visibility = if (visible) View.VISIBLE else View.GONE
            stripView.setInteractive(visible)
            actionsRef.get()?.let { updateActionBarTranslation(it) }
        }

        private fun buildEntries(view: RecentsView<*, *>): List<RecentsIconStripView.Entry> {
            val focusedView = view.currentPageTaskView ?: view.focusedTaskView
            val focusedTaskId = focusedView?.firstTaskContainer?.task?.key?.id
            val readingOrder = viewMode.isOverlayMode
            val cards = ArrayList<RecentsIconStripPolicy.Card<Source>>()
            val taskViews = runCatching { view.taskViews.toList() }.getOrDefault(emptyList())
            for (taskView in taskViews) {
                val containers = runCatching { taskView.taskContainers }.getOrNull() ?: continue
                val cardSources = ArrayList<Source>()
                for (container in containers) {
                    val task = container.task
                    val packageName = packageNameOf(task) ?: continue
                    val label = appLabel(packageName, task)
                    val locked = runCatching {
                        TaskUtilLockState.isTaskLocked(appContext, task)
                    }.getOrDefault(task.isLocked)
                    val count = if (badgeMode == RecentsStripBadgeMode.OFF) {
                        0
                    } else {
                        notifications.count(packageName, task.key.userId)
                    }
                    val contentDescription = when {
                        count > 0 -> appContext.resources.getQuantityString(
                            if (locked) {
                                R.plurals.upbox_recents_icon_strip_notifications_locked
                            } else {
                                R.plurals.upbox_recents_icon_strip_notifications
                            },
                            count,
                            label,
                            count,
                        )
                        locked -> appContext.getString(
                            R.string.upbox_recents_icon_strip_locked,
                            label,
                        )
                        else -> label
                    }
                    val source = Source(
                        container = container,
                        stripTask = RecentsIconStripTask(
                            taskId = task.key.id,
                            packageName = packageName,
                            contentDescription = contentDescription,
                            isLocked = locked,
                            notificationCount = count,
                        ),
                    )
                    cardSources += source
                }
                if (cardSources.isEmpty()) continue
                // The stock horizontal cards mirror their split-screen pair with their layout
                // direction; the vertical stack and miniature grid keep the container order.
                val orderedCard = if (readingOrder) {
                    cardSources
                } else {
                    RecentsIconStripPolicy.withinCard(
                        cardSources,
                        cardLayoutRtl = taskView.layoutDirection == View.LAYOUT_DIRECTION_RTL,
                    )
                }
                cards += RecentsIconStripPolicy.Card(orderedCard)
            }
            val orderedSources = RecentsIconStripPolicy.orderForStrip(
                cards = cards,
                cardsRightToLeft = view.isRtl,
                readingOrder = readingOrder,
            )
            val items = RecentsIconStripPolicy.mapTasks(
                tasks = orderedSources.map { it.stripTask },
                focusedTaskId = focusedTaskId,
            )
            return items.mapIndexed { index, item ->
                RecentsIconStripView.Entry(item, orderedSources[index].container)
            }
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

        private fun onEntryClick(entry: RecentsIconStripView.Entry) {
            val view = viewRef.get() ?: return
            if (view.isSplitSelectionActive) return
            val focusedView = view.currentPageTaskView ?: view.focusedTaskView
            if (entry.item.isFocused || entry.taskView === focusedView) {
                runCatching { entry.taskView.launchWithAnimation() }
                return
            }
            val index = view.indexOfChild(entry.taskView)
            if (index >= 0) {
                runCatching { view.snapToPage(index) }
            }
        }

        private fun onEntryLongClick(entry: RecentsIconStripView.Entry, anchor: View) {
            RecentsCardQuickActions.show(entry.taskView, anchor, entry.container)
        }
    }
}
