package app.upbox.recents

import android.content.Context
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import app.upbox.recents.model.RecentsPreviewBlurPolicy
import com.android.launcher3.R
import com.android.quickstep.views.RecentsView
import com.android.quickstep.views.TaskContainer
import com.android.quickstep.views.TaskView
import java.util.WeakHashMap

/**
 * Applies per-app thumbnail blur to stock TaskView cards and the alternating
 * Recents overlay cards. Only the thumbnail view receives the RenderEffect or
 * older-API scrim; app icons, titles and lock badges stay untouched.
 */
object RecentsPreviewBlur {
    private const val BLUR_RADIUS_DP = 28f
    private const val MAX_BLUR_RADIUS_PX = 120f
    private const val FROSTED_TINT: Int = 0x5C16181E
    private const val FALLBACK_SCRIM: Int = 0xBA16181E.toInt()

    private val activeViews = WeakHashMap<TaskView, Boolean>()
    private val scrimStates = WeakHashMap<View, ScrimState>()
    private val blurredContainers = WeakHashMap<View, Boolean>()
    private val suppressedLiveTiles = WeakHashMap<View, Boolean>()
    private val frostedOverlays = WeakHashMap<View, View>()
    private val pendingOverlayAdds = WeakHashMap<View, Boolean>()
    private val pendingIndicatorAdds = WeakHashMap<TaskView, Boolean>()
    private val indicatorVisibility = WeakHashMap<TaskView, Boolean>()
    private val stateLock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var listenerRegistered = false

    private data class ScrimState(
        val drawable: Drawable,
        val previous: Drawable?,
    )

    private val prefsListener = RecentsPreviewBlurListener {
        refreshActiveViews()
    }

    @JvmStatic
    fun apply(taskView: TaskView) {
        RecentsCardPlate.onBind(taskView)
        ensurePrefsListener(taskView.context)
        synchronized(activeViews) {
            activeViews[taskView] = true
        }
        applyNow(taskView)
    }

    @JvmStatic
    fun clear(taskView: TaskView) {
        synchronized(activeViews) {
            activeViews.remove(taskView)
        }
        clearNow(taskView)
    }

    @JvmStatic
    fun applyAll(view: RecentsView<*, *>?) {
        val taskViews = runCatching { view?.taskViews?.toList() }.getOrNull() ?: return
        for (taskView in taskViews) {
            apply(taskView)
        }
    }

    @JvmStatic
    fun applyThumbnail(view: View, blurred: Boolean) {
        runCatching {
            if (blurred) {
                setRenderBlur(view, blurRadiusPx(view.resources.displayMetrics.density))
                val state = scrimStates[view]
                val current = if (state != null && view.foreground === state.drawable) {
                    state
                } else {
                    val previous = view.foreground
                    val drawable = ColorDrawable(scrimColor())
                    ScrimState(drawable, previous).also { scrimStates[view] = it }
                }
                view.foreground = current.drawable
            } else {
                setRenderBlur(view, 0f)
                val state = scrimStates.remove(view)
                if (state != null && view.foreground === state.drawable) {
                    view.foreground = state.previous
                }
            }
        }
    }

    /** LiveTileView hook: marked packages must not clear-punch a live surface hole. */
    @JvmStatic
    fun isLiveTileDrawSuppressed(view: View): Boolean =
        synchronized(stateLock) { suppressedLiveTiles.containsKey(view) }

    /** TaskThumbnailView hook: refresh the frost cover after LiveTile/snapshot state changes. */
    @JvmStatic
    fun onThumbnailStateChanged(thumbnailView: View) {
        RecentsCardPlate.update(thumbnailView)
        val blurred = synchronized(stateLock) {
            blurredContainers[thumbnailView]
        } ?: return
        val thumbnail = runCatching {
            thumbnailView.findViewById<View>(R.id.task_thumbnail)
        }.getOrNull()
        val liveTile = runCatching {
            thumbnailView.findViewById<View>(R.id.task_thumbnail_live_tile)
        }.getOrNull()
        setLiveTileSuppressed(liveTile, blurred)
        syncOverlay(thumbnailView, thumbnail, liveTile, blurred)
    }

    @JvmStatic
    fun createIndicator(context: Context): ImageView = ImageView(context).apply {
        id = R.id.upbox_recents_blur_indicator
        setImageResource(R.drawable.pixelart_eye_off)
        setColorFilter(Color.argb(232, 255, 255, 255))
        scaleType = ImageView.ScaleType.FIT_CENTER
        val pad = dp(context, 3f)
        setPadding(pad, pad, pad, pad)
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.argb(196, 18, 20, 26))
        }
        alpha = 0.94f
        visibility = View.GONE
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        isClickable = false
        isFocusable = false
        contentDescription = context.getString(R.string.upbox_recents_preview_blur_indicator)
    }

    @JvmStatic
    fun indicatorLayoutParams(context: Context): FrameLayout.LayoutParams {
        val size = dp(context, 26f)
        val margin = dp(context, 8f)
        return FrameLayout.LayoutParams(size, size, Gravity.BOTTOM or Gravity.END).apply {
            marginEnd = margin
            bottomMargin = margin
        }
    }

    private fun ensurePrefsListener(context: Context) {
        if (listenerRegistered) return
        synchronized(this) {
            if (listenerRegistered) return
            RecentsPreviewBlurPrefs.get(context.applicationContext).addListener(prefsListener)
            listenerRegistered = true
        }
    }

    private fun refreshActiveViews() {
        val update = Runnable {
            val targets = synchronized(activeViews) { activeViews.keys.toList() }
            for (taskView in targets) {
                applyNow(taskView)
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            update.run()
        } else {
            mainHandler.post(update)
        }
    }

    private fun applyNow(taskView: TaskView) {
        val containers = runCatching { taskView.taskContainers }.getOrNull()
        if (containers == null) {
            setTaskIndicator(taskView, false)
            return
        }
        val config = RecentsPreviewBlurPrefs.get(taskView.context).snapshot()
        var blurredAny = false
        for (container in containers) {
            val packageName = packageNameOf(container)
            val blurred = RecentsPreviewBlurPolicy.shouldBlur(
                config.blurPreviewsEnabled,
                packageName,
                config.blurredPackages,
            )
            if (blurred) blurredAny = true
            applyContainer(container, blurred)
        }
        setTaskIndicator(taskView, blurredAny)
    }

    private fun clearNow(taskView: TaskView) {
        val containers = runCatching { taskView.taskContainers }.getOrNull()
        containers?.forEach { container ->
            thumbnailTarget(container)?.let { applyThumbnail(it, false) }
            val snapshot = snapshotView(container)
            val liveTile = snapshot?.let {
                runCatching { it.findViewById<View>(R.id.task_thumbnail_live_tile) }.getOrNull()
            }
            setLiveTileSuppressed(liveTile, false)
            if (snapshot != null) {
                synchronized(stateLock) { blurredContainers.remove(snapshot) }
                hideOverlay(snapshot)
            }
        }
        setTaskIndicator(taskView, false)
    }

    private fun applyContainer(container: TaskContainer, blurred: Boolean) {
        val target = thumbnailTarget(container)
        if (target != null) applyThumbnail(target, blurred)
        val snapshot = snapshotView(container)
        val liveTile = snapshot?.let {
            runCatching { it.findViewById<View>(R.id.task_thumbnail_live_tile) }.getOrNull()
        }
        setLiveTileSuppressed(liveTile, blurred)
        if (snapshot == null) return
        synchronized(stateLock) {
            blurredContainers[snapshot] = blurred
        }
        syncOverlay(snapshot, target, liveTile, blurred)
    }

    private fun setLiveTileSuppressed(liveTile: View?, suppressed: Boolean) {
        if (liveTile == null) return
        val changed = synchronized(stateLock) {
            val wasSuppressed = suppressedLiveTiles.containsKey(liveTile)
            if (wasSuppressed == suppressed) {
                false
            } else {
                if (suppressed) {
                    suppressedLiveTiles[liveTile] = true
                } else {
                    suppressedLiveTiles.remove(liveTile)
                }
                true
            }
        }
        if (changed) liveTile.invalidate()
    }

    private fun syncOverlay(
        snapshot: View,
        thumbnail: View?,
        liveTile: View?,
        blurred: Boolean,
    ) {
        val container = snapshot as? ViewGroup ?: return
        val overlay = if (blurred) ensureOverlay(container) else frostedOverlays[container]
        if (overlay == null) return
        val liveTileVisible = liveTile?.visibility == View.VISIBLE
        val snapshotDrawn = thumbnail != null &&
            thumbnail.visibility == View.VISIBLE &&
            (thumbnail as? ImageView)?.drawable != null
        val show = RecentsPreviewBlurPolicy.needsFrostedOverlay(
            blurred,
            liveTileVisible,
            snapshotDrawn,
        )
        val target = if (show) View.VISIBLE else View.GONE
        if (overlay.visibility != target) overlay.visibility = target
        if (show) {
            overlay.setBackgroundColor(RecentsPreviewBlurPolicy.FROSTED_OVERLAY_COLOR)
        }
    }

    private fun ensureOverlay(container: ViewGroup): View {
        val existing = synchronized(stateLock) { frostedOverlays[container] }
        if (existing != null) {
            if (existing.parent === container) return existing
            if (existing.parent == null) {
                scheduleOverlayAdd(container, existing)
                return existing
            }
        }
        val overlay = View(container.context).apply {
            visibility = View.GONE
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        synchronized(stateLock) { frostedOverlays[container] = overlay }
        scheduleOverlayAdd(container, overlay)
        return overlay
    }

    /**
     * Adding a child to the thumbnail container while the TaskView attach callback
     * is dispatching can shift an active child loop. Defer insertion to the next
     * main-loop message and only add while the container is still attached.
     */
    private fun scheduleOverlayAdd(container: ViewGroup, overlay: View) {
        val post = synchronized(stateLock) {
            if (pendingOverlayAdds.containsKey(container)) {
                false
            } else {
                pendingOverlayAdds[container] = true
                true
            }
        }
        if (!post) return
        container.post {
            synchronized(stateLock) { pendingOverlayAdds.remove(container) }
            if (!container.isAttachedToWindow) return@post
            if (overlay.parent != null) return@post
            val anchor = container.findViewById<View>(R.id.task_thumbnail_scrim)
            val liveTile = container.findViewById<View>(R.id.task_thumbnail_live_tile)
            val index = when {
                anchor != null && anchor.parent === container ->
                    container.indexOfChild(anchor)
                liveTile != null && liveTile.parent === container ->
                    container.indexOfChild(liveTile) + 1
                else -> container.childCount
            }.coerceIn(0, container.childCount)
            container.addView(
                overlay,
                index,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                ),
            )
        }
    }

    private fun hideOverlay(snapshot: View) {
        synchronized(stateLock) { frostedOverlays[snapshot] }?.let {
            if (it.visibility != View.GONE) it.visibility = View.GONE
        }
    }

    private fun setTaskIndicator(taskView: TaskView, visible: Boolean) {
        synchronized(stateLock) { indicatorVisibility[taskView] = visible }
        val indicator = taskView.findViewById<ImageView>(R.id.upbox_recents_blur_indicator)
        if (indicator != null) {
            val target = if (visible) View.VISIBLE else View.GONE
            if (indicator.visibility != target) indicator.visibility = target
            return
        }
        if (!visible) return
        val post = synchronized(stateLock) {
            if (pendingIndicatorAdds.containsKey(taskView)) {
                false
            } else {
                pendingIndicatorAdds[taskView] = true
                true
            }
        }
        if (!post) return
        taskView.post {
            synchronized(stateLock) { pendingIndicatorAdds.remove(taskView) }
            if (!taskView.isAttachedToWindow) return@post
            if (taskView.findViewById<ImageView>(R.id.upbox_recents_blur_indicator) != null) {
                return@post
            }
            val desired = synchronized(stateLock) { indicatorVisibility[taskView] } ?: false
            if (!desired) return@post
            val created = createIndicator(taskView.context)
            created.visibility = View.VISIBLE
            taskView.addView(
                created,
                indicatorLayoutParams(taskView.context),
            )
        }
    }

    private fun snapshotView(container: TaskContainer): View? =
        runCatching { container.snapshotView }.getOrNull()

    private fun thumbnailTarget(container: TaskContainer): View? =
        runCatching {
            val snapshot = container.snapshotView
            snapshot.findViewById<View>(R.id.task_thumbnail) ?: snapshot
        }.getOrNull()

    private fun packageNameOf(container: TaskContainer): String? {
        val key = container.task.key
        return key.baseActivity?.packageName
            ?: key.component?.packageName
            ?: key.packageName
            ?: key.baseIntent.component?.packageName
    }

    private fun scrimColor(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) FROSTED_TINT else FALLBACK_SCRIM

    private fun blurRadiusPx(density: Float): Float =
        (BLUR_RADIUS_DP * density).coerceIn(12f, MAX_BLUR_RADIUS_PX)

    private fun setRenderBlur(view: View, radiusPx: Float) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val effect = if (radiusPx > 0.5f) {
            RenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP)
        } else {
            null
        }
        view.setRenderEffect(effect)
    }

    private fun dp(context: Context, value: Float): Int =
        (value * context.resources.displayMetrics.density + 0.5f).toInt().coerceAtLeast(1)
}
