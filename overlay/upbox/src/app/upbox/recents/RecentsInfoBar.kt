package app.upbox.recents

import android.app.ActivityManager
import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import app.lawnchair.util.TaskUtilLockState
import app.upbox.recents.model.RecentsInfoBarPolicy
import com.android.launcher3.R
import com.android.quickstep.views.RecentsView
import com.android.quickstep.views.RecentsViewContainer
import java.util.Locale
import java.util.WeakHashMap

/**
 * Compact top-center pill showing free/total RAM and open/locked app counts.
 *
 * It is attached to the action bar parent (the drag layer, already inset below
 * the status bar), fades with the Overview content alpha and is hidden when the
 * option is off or outside Overview.
 */
object RecentsInfoBar {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val hosts = WeakHashMap<View, Boolean>()
    private val holders = WeakHashMap<View, Holder>()
    private val pills = WeakHashMap<View, TextView>()

    private class Holder(
        val pill: TextView,
        val prefs: RecentsPowerPrefs,
    ) {
        lateinit var listener: RecentsPowerListener
        var progress = 0f
        var showInfoBar = false
        var refreshPosted = false
        var refreshRunnable: Runnable? = null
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
                    // Defer adding the pill until the attached dispatch finishes so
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
                lp.topMargin = dp(context, 10)
                parent.addView(pill, lp)
            } else {
                parent.addView(pill, ViewGroup.LayoutParams(width, height))
            }
        }
        val prefs = RecentsPowerPrefs.get(context)
        val holder = Holder(pill, prefs)
        synchronized(holders) { holders[host] = holder }
        holder.listener = RecentsPowerListener { snapshot ->
            holder.showInfoBar = snapshot.showInfoBar
            updatePill(holder)
            if (snapshot.showInfoBar && holder.progress > 0f) refreshHolder(holder)
        }
        prefs.addListener(holder.listener)
        val view = findRecentsView(context)
        holder.progress = view?.contentAlpha?.coerceIn(0f, 1f) ?: 0f
        updatePill(holder)
        if (holder.showInfoBar && holder.progress > 0f) refreshHolder(holder)
    }

    private fun unbind(host: View) {
        val holder = synchronized(holders) { holders.remove(host) } ?: return
        holder.prefs.removeListener(holder.listener)
        holder.refreshRunnable?.let { mainHandler.removeCallbacks(it) }
        holder.refreshRunnable = null
        holder.refreshPosted = false
        // Keep the pill parented and only hide it: removing a child from its
        // ViewGroup during Activity relaunch can crash in dispatchDetachedFromWindow.
        holder.pill.visibility = View.GONE
        holder.pill.alpha = 0f
    }

    private fun createPill(context: Context): TextView =
        TextView(context).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(Color.WHITE)
            includeFontPadding = false
            maxLines = 1
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            val horizontal = dp(context, 10)
            val vertical = dp(context, 5)
            setPadding(horizontal, vertical, horizontal, vertical)
            elevation = dp(context, 1).toFloat()
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(context, 14).toFloat()
                setColor(Color.argb(176, 24, 24, 24))
            }
            visibility = View.GONE
            alpha = 0f
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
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
        if (clamped > 0f && wasHidden && holder.showInfoBar) {
            refreshHolder(holder)
        }
    }

    @JvmStatic
    fun refresh(host: View?) {
        val holder = findHolder(host ?: return) ?: return
        holder.prefs.snapshot().let { snapshot ->
            holder.showInfoBar = snapshot.showInfoBar
        }
        updatePill(holder)
        if (holder.showInfoBar) refreshHolder(holder)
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
            if (current === holder && holder.showInfoBar) refreshHolder(holder)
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

    /** Bounds of the visible memory/info pill relative to [reference], if shown. */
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

    private fun updatePill(holder: Holder) {
        val attached = holder.pill.isAttachedToWindow
        val alpha = if (attached) {
            RecentsInfoBarPolicy.fadeAlpha(holder.showInfoBar, holder.progress)
        } else {
            0f
        }
        holder.pill.alpha = alpha
        holder.pill.visibility = if (alpha > 0f) View.VISIBLE else View.GONE
    }

    private fun refreshHolder(holder: Holder) {
        val context = holder.pill.context
        val prefs = RecentsPowerPrefs.get(context)
        val snapshot = prefs.snapshot()
        holder.showInfoBar = snapshot.showInfoBar
        if (!snapshot.showInfoBar) {
            updatePill(holder)
            return
        }
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return
        val memory = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(memory)
        val ram = RecentsInfoBarPolicy.formatFreeAndTotal(
            memory.availMem,
            memory.totalMem,
            Locale.getDefault(),
        )
        val (open, locked) = taskCounts(context)
        val openText = if (open == 1) {
            context.getString(R.string.upbox_recents_info_apps_one)
        } else {
            context.getString(R.string.upbox_recents_info_apps, open)
        }
        val lockedText = if (locked > 0) {
            context.getString(R.string.upbox_recents_info_locked, locked)
        } else {
            ""
        }
        val text = context.getString(
            R.string.upbox_recents_info_bar,
            ram.first,
            ram.second,
            openText + lockedText,
        )
        holder.pill.text = text
        holder.pill.contentDescription = text
        updatePill(holder)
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
