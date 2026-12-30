package app.upbox.recents

import android.app.ActivityManager
import android.content.Context
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import app.lawnchair.util.TaskUtilLockState
import app.upbox.recents.model.CpuStatSample
import app.upbox.recents.model.RecentsChromeGeometry
import app.upbox.recents.model.RecentsContentRotation
import app.upbox.recents.model.RecentsInfoBarPolicy
import app.upbox.recents.model.RecentsLoadDisplay
import app.upbox.recents.model.RecentsLoadMetrics
import app.upbox.recents.model.RecentsLoadSample
import app.upbox.recents.model.RecentsLoadTracker
import com.android.quickstep.views.RecentsView
import com.android.quickstep.views.RecentsViewContainer
import java.util.WeakHashMap
import java.util.concurrent.Future

/**
 * Compact top-center bar showing free/total RAM and open/locked app counts,
 * with selectable visual styles and optional CPU/GPU load metrics.
 *
 * It is attached to the action bar parent (the drag layer), placed below the
 * status-bar inset via [RecentsChromeGeometry], fades with the Overview
 * content alpha and is hidden when the option is off or outside Overview.
 */
object RecentsInfoBar {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val hosts = WeakHashMap<View, Boolean>()
    private val holders = WeakHashMap<View, Holder>()
    private val pills = WeakHashMap<View, RecentsInfoBarView>()

    private class Holder(
        val pill: RecentsInfoBarView,
        val prefs: RecentsPowerPrefs,
    ) {
        lateinit var listener: RecentsPowerListener
        var progress = 0f
        var snapshot = RecentsPowerSnapshot()
        var showInfoBar = false
        var refreshPosted = false
        var refreshRunnable: Runnable? = null
        var hasContent = false
        var freeBytes = 0L
        var totalBytes = 0L
        var openCount = 0
        var lockedCount = 0
        val cpuTracker = RecentsLoadTracker()
        val gpuTracker = RecentsLoadTracker()
        var lastCpuSample: CpuStatSample? = null
        var sampling = false
        var samplingCpu = false
        var samplingGpu = false
        var sampleGeneration = 0
        var sampleInFlight = false
        var sampleFuture: Future<*>? = null
        val sampleRunnable = Runnable { RecentsInfoBar.sampleNext(this) }
    }

    @JvmStatic
    fun attach(host: View) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { attach(host) }
            return
        }
        if (hosts.containsKey(host)) {
            if (host.isAttachedToWindow) {
                host.post { if (host.isAttachedToWindow) bind(host) }
            }
            return
        }
        hosts[host] = true
        host.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    // Defer adding the bar until the attached dispatch finishes so
                    // Launcher's DragLayer child loop is not mutated mid-attach.
                    v.post { if (v.isAttachedToWindow) bind(v) }
                }

                override fun onViewDetachedFromWindow(v: View) {
                    unbind(v)
                }
            },
        )
        if (host.isAttachedToWindow) {
            host.post { if (host.isAttachedToWindow) bind(host) }
        }
    }

    private fun bind(host: View) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { bind(host) }
            return
        }
        if (synchronized(holders) { holders.containsKey(host) }) return
        val parent = host.parent as? ViewGroup ?: return
        if (!host.isAttachedToWindow) {
            host.post { if (host.isAttachedToWindow) bind(host) }
            return
        }
        val context = host.context
        val existingPill = synchronized(pills) { pills[host] }
        val pill = if (existingPill != null && existingPill.parent === parent) {
            existingPill
        } else {
            createPill(context).also { created ->
                synchronized(pills) { pills[host] = created }
            }
        }
        if (pill.parent == null) {
            val width = ViewGroup.LayoutParams.WRAP_CONTENT
            val height = ViewGroup.LayoutParams.WRAP_CONTENT
            if (parent is FrameLayout) {
                val lp = RecentsDragLayerLayout.create(
                    parent = parent,
                    width = width,
                    height = height,
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL,
                )
                val insets = RecentsIconStrip.insetRect(parent)
                lp.topMargin = RecentsChromeGeometry.infoBarTopPx(
                    insets.top,
                    context.resources.displayMetrics.density,
                )
                parent.addView(pill, lp)
            } else {
                parent.addView(pill, ViewGroup.LayoutParams(width, height))
            }
        }
        val prefs = RecentsPowerPrefs.get(context)
        val holder = Holder(pill, prefs)
        val initialSnapshot = prefs.snapshot()
        applySnapshot(holder, initialSnapshot)
        val view = findRecentsView(context)
        holder.progress = view?.contentAlpha?.coerceIn(0f, 1f) ?: 0f
        synchronized(holders) { holders[host] = holder }
        holder.listener = RecentsPowerListener { snapshot ->
            applySnapshot(holder, snapshot)
            if (snapshot.showInfoBar && holder.progress > 0.001f) {
                refreshHolder(holder)
            } else {
                syncSampler(holder)
                renderHolder(holder)
                updatePill(holder)
            }
        }
        prefs.addListener(holder.listener)
        updatePill(holder)
        if (initialSnapshot.showInfoBar && holder.progress > 0f && !holder.hasContent) {
            refreshHolder(holder)
        }
    }

    private fun unbind(host: View) {
        val holder = synchronized(holders) { holders.remove(host) } ?: return
        holder.prefs.removeListener(holder.listener)
        holder.refreshRunnable?.let { mainHandler.removeCallbacks(it) }
        holder.refreshRunnable = null
        holder.refreshPosted = false
        stopSamplingInternal(holder)
        // Keep the bar parented and only hide it: removing a child from its
        // ViewGroup during Activity relaunch can crash in dispatchDetachedFromWindow.
        holder.pill.visibility = View.GONE
        holder.pill.alpha = 0f
    }

    private fun createPill(context: Context): RecentsInfoBarView =
        RecentsInfoBarView(context).apply {
            elevation = dp(context, 1).toFloat()
            visibility = View.GONE
            alpha = 0f
        }

    @JvmStatic
    fun onOverviewProgress(host: View?, progress: Float) {
        val view = host ?: return
        var holder = findHolder(view)
        if (holder == null && progress > 0f) {
            attach(view)
            holder = findHolder(view)
        }
        holder ?: return
        val clamped = progress.coerceIn(0f, 1f)
        val wasHidden = holder.progress <= 0f
        holder.progress = clamped
        updatePill(holder)
        if (clamped <= 0f) {
            syncSampler(holder)
            return
        }
        if (wasHidden && holder.snapshot.showInfoBar) {
            refreshHolder(holder)
        } else {
            syncSampler(holder)
        }
    }

    @JvmStatic
    fun refresh(host: View?) {
        val holder = findHolder(host ?: return) ?: return
        val snapshot = holder.prefs.snapshot()
        applySnapshot(holder, snapshot)
        if (snapshot.showInfoBar) {
            refreshHolder(holder)
        } else {
            syncSampler(holder)
            renderHolder(holder)
            updatePill(holder)
        }
    }

    @JvmStatic
    fun scheduleRefresh(host: View?) {
        val view = host ?: return
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { scheduleRefresh(view) }
            return
        }
        val holder = findHolder(view) ?: return
        if (holder.refreshPosted) return
        holder.refreshPosted = true
        val runnable = Runnable {
            holder.refreshPosted = false
            holder.refreshRunnable = null
            val current = synchronized(holders) { holders[view] }
            if (current === holder) {
                val snapshot = holder.prefs.snapshot()
                applySnapshot(holder, snapshot)
                if (snapshot.showInfoBar) {
                    refreshHolder(holder)
                } else {
                    syncSampler(holder)
                    renderHolder(holder)
                    updatePill(holder)
                }
            }
        }
        holder.refreshRunnable = runnable
        mainHandler.post(runnable)
    }

    @JvmStatic
    fun refreshAll() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { refreshAll() }
            return
        }
        val snapshot = synchronized(holders) { holders.entries.map { it.key to it.value } }
        snapshot.forEach { (host, _) -> scheduleRefresh(host) }
    }

    /**
     * Updates the info bar position from the shared chrome geometry source. It
     * follows the content of [view] to the upper display edge while rotated.
     */
    @JvmStatic
    fun updatePlacement(host: View?, statusBarInsetPx: Int, view: RecentsView<*, *>) {
        val holder = findHolder(host ?: return) ?: return
        val pill = holder.pill
        val top = RecentsChromeGeometry.infoBarTopPx(
            statusBarInsetPx,
            pill.resources.displayMetrics.density,
        )
        val chrome = RecentsChromeLayout.rotatedChromeFor(view, (pill.parent as? View)?.width ?: 0)
        RecentsDragLayerLayout.placeBar(
            bar = pill,
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL,
            margins = Rect(0, top, 0, 0),
            rotation = if (chrome == null) {
                RecentsContentRotation.NATURAL
            } else {
                RecentsChromeLayout.rotationOf(view.pagedOrientationHandler)
            },
            centerXPx = chrome?.infoBarCenterXPx ?: 0f,
        )
    }

    /** Measured info bar height in pixels, or 0 before first layout. */
    @JvmStatic
    fun measuredHeightPx(host: View?): Int {
        val holder = findHolder(host ?: return 0) ?: return 0
        val pill = holder.pill
        return if (pill.height > 0) pill.height else 0
    }

    /** Bounds of the visible memory/info bar relative to [reference], if shown. */
    @JvmStatic
    fun visibleBounds(host: View?, reference: View, out: Rect): Boolean {
        val holder = findHolder(host ?: return false) ?: return false
        val pill = holder.pill
        if (pill.visibility != View.VISIBLE || pill.alpha <= 0.001f) return false
        val refLoc = IntArray(2)
        val pillLoc = IntArray(2)
        reference.getLocationInWindow(refLoc)
        pill.getLocationInWindow(pillLoc)
        out.set(
            pillLoc[0] - refLoc[0],
            pillLoc[1] - refLoc[1],
            pillLoc[0] - refLoc[0] + pill.width,
            pillLoc[1] - refLoc[1] + pill.height,
        )
        return pill.width > 0 && pill.height > 0
    }

    private fun findHolder(host: View): Holder? = synchronized(holders) { holders[host] }

    private fun applySnapshot(holder: Holder, snapshot: RecentsPowerSnapshot): Boolean {
        holder.snapshot = snapshot
        holder.showInfoBar = snapshot.showInfoBar
        var changed = false
        if (!snapshot.showCpuLoad) {
            if (holder.cpuTracker.display != RecentsLoadDisplay.Hidden ||
                holder.cpuTracker.isSupported || holder.cpuTracker.isUnsupported
            ) {
                changed = true
            }
            holder.cpuTracker.reset()
            holder.lastCpuSample = null
        }
        if (!snapshot.showGpuLoad) {
            if (holder.gpuTracker.display != RecentsLoadDisplay.Hidden ||
                holder.gpuTracker.isSupported || holder.gpuTracker.isUnsupported
            ) {
                changed = true
            }
            holder.gpuTracker.reset()
        }
        return changed
    }

    private fun updatePill(holder: Holder) {
        val attached = holder.pill.isAttachedToWindow
        val alpha = if (attached) {
            RecentsInfoBarPolicy.fadeAlpha(holder.snapshot.showInfoBar, holder.progress)
        } else {
            0f
        }
        holder.pill.alpha = alpha
        holder.pill.visibility = if (alpha > 0f) View.VISIBLE else View.GONE
    }

    private fun refreshHolder(holder: Holder) {
        val context = holder.pill.context
        val snapshot = holder.prefs.snapshot()
        applySnapshot(holder, snapshot)
        if (!snapshot.showInfoBar) {
            syncSampler(holder)
            renderHolder(holder)
            updatePill(holder)
            return
        }
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        if (manager != null) {
            val memory = ActivityManager.MemoryInfo()
            runCatching { manager.getMemoryInfo(memory) }.onSuccess {
                holder.freeBytes = memory.availMem
                holder.totalBytes = memory.totalMem
            }
        }
        val (open, locked) = taskCounts(context)
        holder.openCount = open
        holder.lockedCount = locked
        holder.hasContent = true
        syncSampler(holder)
        renderHolder(holder)
        updatePill(holder)
    }

    private fun renderHolder(holder: Holder) {
        val snapshot = holder.snapshot
        holder.pill.setContent(
            RecentsInfoBarView.Content(
                style = snapshot.infoBarStyle,
                freeBytes = holder.freeBytes,
                totalBytes = holder.totalBytes,
                openCount = holder.openCount,
                lockedCount = holder.lockedCount,
                cpuLoad = if (snapshot.showCpuLoad) {
                    holder.cpuTracker.display
                } else {
                    RecentsLoadDisplay.Hidden
                },
                gpuLoad = if (snapshot.showGpuLoad) {
                    holder.gpuTracker.display
                } else {
                    RecentsLoadDisplay.Hidden
                },
            ),
        )
    }

    private fun samplingActive(holder: Holder): Boolean =
        holder.pill.isAttachedToWindow &&
            holder.snapshot.showInfoBar &&
            holder.progress > 0.001f &&
            (holder.snapshot.showCpuLoad || holder.snapshot.showGpuLoad)

    private fun syncSampler(holder: Holder) {
        val wantCpu = holder.snapshot.showCpuLoad
        val wantGpu = holder.snapshot.showGpuLoad
        if (!samplingActive(holder)) {
            // Keep the last display so reopening Recents shows it at once.
            stopSamplingInternal(holder)
            return
        }
        if (holder.sampling && holder.samplingCpu == wantCpu && holder.samplingGpu == wantGpu) {
            return
        }
        stopSamplingInternal(holder)
        holder.sampling = true
        holder.samplingCpu = wantCpu
        holder.samplingGpu = wantGpu
        holder.sampleGeneration++
        sampleNext(holder)
    }

    private fun sampleNext(holder: Holder) {
        if (!holder.sampling || holder.sampleInFlight) return
        if (!samplingActive(holder)) {
            stopSamplingInternal(holder)
            return
        }
        val cpuEnabled = holder.snapshot.showCpuLoad
        val gpuEnabled = holder.snapshot.showGpuLoad
        if (!cpuEnabled && !gpuEnabled) {
            stopSamplingInternal(holder)
            return
        }
        val generation = holder.sampleGeneration
        val previous = holder.lastCpuSample
        holder.sampleInFlight = true
        val future = RecentsLoadMetrics.sample(cpuEnabled, gpuEnabled) { sample ->
            mainHandler.post {
                onSampleResult(
                    holder = holder,
                    generation = generation,
                    previous = previous,
                    cpuEnabled = cpuEnabled,
                    gpuEnabled = gpuEnabled,
                    sample = sample,
                )
            }
        }
        holder.sampleFuture = future
        if (future == null) {
            holder.sampleInFlight = false
            mainHandler.removeCallbacks(holder.sampleRunnable)
            mainHandler.postDelayed(holder.sampleRunnable, RecentsLoadMetrics.SAMPLE_INTERVAL_MS)
        }
    }

    private fun onSampleResult(
        holder: Holder,
        generation: Int,
        previous: CpuStatSample?,
        cpuEnabled: Boolean,
        gpuEnabled: Boolean,
        sample: RecentsLoadSample,
    ) {
        if (!holder.sampling || holder.sampleGeneration != generation) return
        holder.sampleInFlight = false
        holder.sampleFuture = null
        if (!samplingActive(holder)) {
            stopSamplingInternal(holder)
            return
        }
        val now = SystemClock.elapsedRealtime()
        val oldCpu = holder.cpuTracker.display
        val oldGpu = holder.gpuTracker.display
        if (cpuEnabled && holder.snapshot.showCpuLoad) {
            val nextSample = sample.cpuSample
            if (nextSample != null) {
                val percent = RecentsInfoBarPolicy.cpuLoadPercent(previous, nextSample)
                when {
                    percent != null -> holder.cpuTracker.onReadable(percent, now)
                    previous == null -> holder.cpuTracker.onReadable(null, now)
                    else -> holder.cpuTracker.onUnreadable(now)
                }
                holder.lastCpuSample = nextSample
            } else {
                holder.cpuTracker.onUnreadable(now)
            }
        }
        if (gpuEnabled && holder.snapshot.showGpuLoad) {
            val gpu = sample.gpuPercent
            if (gpu != null) {
                holder.gpuTracker.onReadable(gpu, now)
            } else {
                holder.gpuTracker.onUnreadable(now)
            }
        }
        if (holder.cpuTracker.display != oldCpu || holder.gpuTracker.display != oldGpu) {
            renderHolder(holder)
        }
        if (holder.sampling) {
            mainHandler.removeCallbacks(holder.sampleRunnable)
            mainHandler.postDelayed(holder.sampleRunnable, RecentsLoadMetrics.SAMPLE_INTERVAL_MS)
        }
    }

    private fun stopSamplingInternal(holder: Holder) {
        holder.sampleGeneration++
        mainHandler.removeCallbacks(holder.sampleRunnable)
        holder.sampleFuture?.cancel(true)
        holder.sampleFuture = null
        holder.sampleInFlight = false
        holder.sampling = false
        holder.samplingCpu = false
        holder.samplingGpu = false
    }

    private fun taskCounts(context: Context): Pair<Int, Int> {
        val view = findRecentsView(context) ?: return 0 to 0
        var open = 0
        var locked = 0
        for (taskView in view.taskViews) {
            val containers = runCatching { taskView.taskContainers }.getOrNull() ?: continue
            for (container in containers) {
                open++
                if (TaskUtilLockState.isTaskLocked(context, container.task)) locked++
            }
        }
        return RecentsInfoBarPolicy.clampedCounts(open, locked)
    }

    private fun findRecentsView(context: Context): RecentsView<*, *>? =
        runCatching {
            val container: RecentsViewContainer =
                RecentsViewContainer.containerFromContext(context)
            container.getOverviewPanel<RecentsView<*, *>>()
        }.getOrNull()

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density + 0.5f).toInt()
}
