package app.upbox.recents

import android.animation.ValueAnimator
import android.content.Context
import android.content.ContextWrapper
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.ImageView
import app.lawnchair.preferences.PreferenceManager
import app.upbox.recents.model.RecentsBackgroundConfig
import app.upbox.recents.model.RecentsBackgroundLifecycle
import app.upbox.recents.model.RecentsBackgroundRenderCache
import app.upbox.recents.model.RecentsBackgroundState
import app.upbox.recents.model.RecentsBackgroundStyle
import app.upbox.recents.model.RecentsBackgroundTransition
import app.upbox.recents.model.RecentsBackgroundTransitionPolicy
import app.upbox.recents.model.RecentsBackgroundTransitionResult
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherState
import com.android.launcher3.R
import com.android.launcher3.statemanager.StateManager
import com.android.launcher3.views.ScrimView
import com.android.quickstep.RecentsActivity
import com.android.quickstep.fallback.RecentsState
import kotlin.math.roundToInt

/**
 * Renders the optional custom Recents background image in an ImageView
 * inserted directly behind the activity's ScrimView. The ScrimView's own
 * background color is drawn over the image, so Background opacity keeps
 * tinting and dimming the image. The layer follows the Recents transition
 * policy from frame 1 and applies a matching blur RenderEffect on
 * Android 12+ (API 31+).
 */
internal class RecentsBackgroundLayer(
    private val scrimView: ScrimView,
) : View.OnAttachStateChangeListener, RecentsBackgroundListener {
    private val prefs: RecentsBackgroundPrefs = RecentsBackgroundPrefs.get(scrimView.context)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val lifecycle = RecentsBackgroundLifecycle()
    private val renderCache = RecentsBackgroundRenderCache()
    private val imageView = ImageView(scrimView.context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        adjustViewBounds = false
        visibility = View.INVISIBLE
        alpha = 0f
        isClickable = false
        isFocusable = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private val maxBlurRadiusPx: Float = resolveMaxBlurRadiusPx()
    private val attached: Boolean get() = lifecycle.attached
    private var launcher: Launcher? = null
    private var recentsActivity: RecentsActivity? = null
    private var lastRawScrimColor: Int? = runCatching { scrimView.backgroundColor }.getOrNull()
    private var overviewScrimRgb: Int? = null

    private var settledState = RecentsBackgroundState.OTHER
    private var transitionFrom = RecentsBackgroundState.OTHER
    private var transitionTo = RecentsBackgroundState.OTHER
    private var inStateTransition = false
    private var transitionProgress = 0f
    private var liveSwipeActive = false
    private var liveSwipeFromApp = false
    private var liveSwipeProgress = 0f
    private var progressAnimator: ValueAnimator? = null
    private var lastDepth: Float? = null
    private var imageLoadGeneration = 0L

    private val launcherStateListener = object : StateManager.StateListener<LauncherState> {
        override fun onStateTransitionStart(toState: LauncherState) {
            val host = launcher ?: return
            val from = RecentsBackgroundHooks.mapLauncherState(host.stateManager.currentStableState)
            RecentsBackgroundHooks.onStateTransitionStart(
                scrimView,
                from,
                RecentsBackgroundHooks.mapLauncherState(toState),
            )
        }

        override fun onStateTransitionComplete(finalState: LauncherState) {
            RecentsBackgroundHooks.onStateTransitionEnd(
                scrimView,
                RecentsBackgroundHooks.mapLauncherState(finalState),
            )
        }
    }

    private val recentsStateListener = object : StateManager.StateListener<RecentsState> {
        override fun onStateTransitionStart(toState: RecentsState) {
            val host = recentsActivity ?: return
            val from = RecentsBackgroundHooks.mapRecentsState(host.stateManager.currentStableState)
            RecentsBackgroundHooks.onStateTransitionStart(
                scrimView,
                from,
                RecentsBackgroundHooks.mapRecentsState(toState),
            )
        }

        override fun onStateTransitionComplete(finalState: RecentsState) {
            RecentsBackgroundHooks.onStateTransitionEnd(
                scrimView,
                RecentsBackgroundHooks.mapRecentsState(finalState),
            )
        }
    }

    override fun onViewAttachedToWindow(v: View) {
        if (!lifecycle.onAttach()) return
        RecentsBackgroundHooks.register(scrimView, this)
        bindHost()
        refreshImageState(prefs.snapshot())
        prefs.addListener(this)
        scrimView.post { if (scrimView.isAttachedToWindow) attachImageView() }
        render()
        refreshHostBlur()
    }

    override fun onViewDetachedFromWindow(v: View) {
        if (!lifecycle.onDetach()) return
        prefs.removeListener(this)
        unbindHost()
        RecentsBackgroundHooks.unregister(scrimView, this)
        mainHandler.removeCallbacksAndMessages(null)
        cancelProgressFallback()
        // Never remove imageView from its parent here: onViewDetachedFromWindow can run
        // while the parent ViewGroup is iterating its children during Activity teardown or
        // relaunch, and parent.removeView(imageView) then crashes with dispatchDetachedFromWindow
        // on a null child reference. Clear only this layer's own drawable/bitmap state.
        imageView.setImageDrawable(null)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            imageView.setRenderEffect(null)
        }
        imageView.alpha = 0f
        imageView.visibility = View.INVISIBLE
        // The bitmap is owned by the RecentsBackgroundImage cache and must not be recycled here.
        renderCache.reset()
        settledState = RecentsBackgroundState.OTHER
        inStateTransition = false
        transitionProgress = 0f
        liveSwipeActive = false
        liveSwipeProgress = 0f
        lastDepth = null
    }

    override fun onRecentsBackgroundChanged(config: RecentsBackgroundConfig) {
        if (lifecycle.attached && renderCache.needsImageRefresh(config)) {
            refreshImageState(config)
        }
        postRender()
    }

    internal fun onStateTransitionStart(
        from: RecentsBackgroundState,
        to: RecentsBackgroundState,
    ) {
        cancelProgressFallback()
        transitionFrom = from
        transitionTo = to
        inStateTransition = true
        val transition = RecentsBackgroundTransitionPolicy.transitionFor(from, to)
        transitionProgress = when (transition) {
            RecentsBackgroundTransition.HOME_TO_RECENTS -> 0f
            RecentsBackgroundTransition.RECENTS_TO_HOME,
            RecentsBackgroundTransition.APP_TO_RECENTS,
            RecentsBackgroundTransition.RECENTS,
            RecentsBackgroundTransition.RECENTS_TO_APP,
            -> 1f
            else -> 0f
        }
        when (transition) {
            RecentsBackgroundTransition.HOME_TO_RECENTS -> startProgressFallback(1f)
            RecentsBackgroundTransition.RECENTS_TO_HOME -> startProgressFallback(0f)
            else -> Unit
        }
        render()
        refreshHostBlur()
    }

    internal fun onStateTransitionEnd(finalState: RecentsBackgroundState) {
        cancelProgressFallback()
        inStateTransition = false
        settledState = finalState
        transitionProgress = if (finalState == RecentsBackgroundState.OVERVIEW) 1f else 0f
        liveSwipeActive = false
        liveSwipeProgress = 0f
        render()
        refreshHostBlur()
    }

    internal fun onSwipeUpProgress(
        fromApp: Boolean,
        goingHome: Boolean,
        progress: Float,
    ) {
        if (goingHome) {
            onSwipeUpEnded()
            return
        }
        // During an app-to-Recents swipe the live app leash can sit behind the Launcher
        // surface and show through the LiveTile clear hole. Mark content behind before
        // frame-1 blur/scrim updates so DepthController never marks Launcher opaque or
        // hides the live app surface behind it.
        if (fromApp) {
            runCatching {
                (launcher as? com.android.launcher3.uioverrides.QuickstepLauncher)
                    ?.depthController
                    ?.setHasContentBehindLauncher(true)
            }
        }
        val wasActive = liveSwipeActive
        val previousFromApp = liveSwipeFromApp
        val previousProgress = liveSwipeProgress
        val nextProgress = progress.coerceIn(0f, 1f)
        liveSwipeActive = true
        liveSwipeFromApp = fromApp
        liveSwipeProgress = nextProgress
        val changed = !wasActive ||
            previousFromApp != fromApp ||
            (!fromApp && previousProgress != nextProgress)
        if (changed) {
            render()
            if (!fromApp || !wasActive || previousFromApp != fromApp) {
                refreshHostBlur()
            }
        }
    }

    internal fun onSwipeUpEnded() {
        if (!liveSwipeActive) return
        liveSwipeActive = false
        liveSwipeProgress = 0f
        render()
        refreshHostBlur()
    }

    /** Updated from BaseDepthControllerImpl while the launcher depth changes. */
    internal fun onDepthUpdate(depth: Float, overviewDepth: Float) {
        val previous = lastDepth
        lastDepth = depth
        if (previous == null || previous == depth) return
        if (liveSwipeActive || !inStateTransition || overviewDepth <= 0f) return
        val transition = RecentsBackgroundTransitionPolicy.transitionFor(
            transitionFrom,
            transitionTo,
        )
        if (transition != RecentsBackgroundTransition.HOME_TO_RECENTS &&
            transition != RecentsBackgroundTransition.RECENTS_TO_HOME
        ) {
            return
        }
        val next = (depth / overviewDepth).coerceIn(0f, 1f)
        if (next != transitionProgress) {
            transitionProgress = next
            cancelProgressFallback()
            render()
        }
    }

    internal fun resolvePolicy(
        config: RecentsBackgroundConfig = prefs.snapshot(),
    ): RecentsBackgroundTransitionResult {
        val (opacityEnabled, customOpacity) = readCustomOpacity()
        val style = RecentsBackgroundStyle(
            customBackgroundImageEnabled = config.customBackgroundImageEnabled,
            imageAvailable = renderCache.hasImage,
            customBlurEnabled = config.customBlurEnabled,
            blurStrengthPercent = config.blurStrength,
            customOpacityEnabled = opacityEnabled,
            customOpacity = customOpacity,
        )
        val (transition, progress) = currentTransitionAndProgress()
        return RecentsBackgroundTransitionPolicy.resolve(transition, progress, style)
    }

    internal fun adjustScrimColor(color: Int): Int {
        lastRawScrimColor = color
        val adjusted = scrimColorFor(color, resolvePolicy(prefs.snapshot()))
        renderCache.shouldUpdateScrimColor(adjusted)
        return adjusted
    }

    private fun scrimColorFor(
        color: Int,
        result: RecentsBackgroundTransitionResult,
    ): Int {
        val opacityOverride = result.scrimOpacityOverride ?: return color
        val rgb = overviewScrimRgb() ?: (color and 0x00FFFFFF)
        val alpha = (opacityOverride.coerceIn(0f, 1f) * 255f).roundToInt()
        return (rgb and 0x00FFFFFF) or (alpha shl 24)
    }

    private fun currentTransitionAndProgress(): Pair<RecentsBackgroundTransition, Float> {
        if (liveSwipeActive) {
            return if (liveSwipeFromApp) {
                RecentsBackgroundTransition.LIVE_SWIPE_UP_FROM_APP to 1f
            } else {
                RecentsBackgroundTransition.LIVE_SWIPE_UP_FROM_HOME to liveSwipeProgress
            }
        }
        if (inStateTransition) {
            val transition = RecentsBackgroundTransitionPolicy.transitionFor(
                transitionFrom,
                transitionTo,
            )
            return transition to transitionProgress
        }
        return if (settledState == RecentsBackgroundState.OVERVIEW) {
            RecentsBackgroundTransition.RECENTS to 1f
        } else {
            RecentsBackgroundTransition.INACTIVE to 0f
        }
    }

    private fun readCustomOpacity(): Pair<Boolean, Float> = runCatching {
        val prefs = PreferenceManager.getInstance(scrimView.context)
        val enabled = prefs.recentsTranslucentBackground.get()
        val opacity = prefs.recentsTranslucentBackgroundAlpha.get()
        enabled to opacity
    }.getOrDefault(false to 0.5f)

    private fun overviewScrimRgb(): Int? {
        overviewScrimRgb?.let { return it }
        val color = when {
            launcher != null -> runCatching {
                LauncherState.OVERVIEW.getWorkspaceScrimColor(launcher!!).backgroundColor
            }.getOrNull()
            recentsActivity != null -> runCatching {
                RecentsState.DEFAULT.getScrimColor(recentsActivity!!).backgroundColor
            }.getOrNull()
            else -> null
        } ?: return null
        val rgb = color and 0x00FFFFFF
        overviewScrimRgb = rgb
        return rgb
    }

    private fun bindHost() {
        var current: Context? = scrimView.context
        while (current != null) {
            val host = current
            when (host) {
                is Launcher -> {
                    launcher = host
                    host.stateManager.addStateListener(launcherStateListener)
                    settledState = RecentsBackgroundHooks.mapLauncherState(host.stateManager.state)
                    inStateTransition = false
                    transitionProgress =
                        if (settledState == RecentsBackgroundState.OVERVIEW) 1f else 0f
                    lastDepth = null
                    overviewScrimRgb = null
                    return
                }
                is RecentsActivity -> {
                    recentsActivity = host
                    host.stateManager.addStateListener(recentsStateListener)
                    settledState = RecentsBackgroundHooks.mapRecentsState(host.stateManager.state)
                    inStateTransition = false
                    transitionProgress =
                        if (settledState == RecentsBackgroundState.OVERVIEW) 1f else 0f
                    overviewScrimRgb = null
                    return
                }
            }
            current = if (host is ContextWrapper) host.baseContext else null
        }
    }

    private fun unbindHost() {
        launcher?.stateManager?.removeStateListener(launcherStateListener)
        launcher = null
        recentsActivity?.stateManager?.removeStateListener(recentsStateListener)
        recentsActivity = null
        renderCache.resetScrimAndWindowBlur()
        overviewScrimRgb = null
    }

    private fun attachImageView() {
        if (!lifecycle.attached) return
        val parent = scrimView.parent as? ViewGroup ?: return
        if (!scrimView.isAttachedToWindow) {
            scrimView.post { attachImageView() }
            return
        }
        if (imageView.parent === parent) {
            lifecycle.onImageViewAttached()
            render()
            return
        }
        if (imageView.parent != null) return
        val index = parent.indexOfChild(scrimView).takeIf { it >= 0 } ?: parent.childCount
        // The drag layer adds the system bar insets as margins to every child that
        // does not ignore them, which leaves strips of the home wallpaper visible.
        val params = RecentsDragLayerLayout.create(
            parent = parent,
            width = ViewGroup.LayoutParams.MATCH_PARENT,
            height = ViewGroup.LayoutParams.MATCH_PARENT,
            gravity = Gravity.NO_GRAVITY,
            ignoreInsets = true,
        )
        parent.addView(imageView, index, params)
        lifecycle.onImageViewAttached()
        render()
    }

    private fun startProgressFallback(target: Float) {
        cancelProgressFallback()
        val animator = ValueAnimator.ofFloat(transitionProgress, target)
        animator.duration = 250L
        animator.interpolator = AccelerateDecelerateInterpolator()
        animator.addUpdateListener {
            transitionProgress = (it.animatedValue as Float).coerceIn(0f, 1f)
            render()
            refreshHostBlur()
        }
        progressAnimator = animator
        animator.start()
    }

    private fun cancelProgressFallback() {
        progressAnimator?.cancel()
        progressAnimator = null
    }

    private fun refreshHostBlur() {
        val host = launcher as? com.android.launcher3.uioverrides.QuickstepLauncher ?: return
        runCatching { host.depthController?.refreshDepthAndBlur() }
    }

    private fun postRender() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            render()
        } else {
            mainHandler.post { render() }
        }
    }

    private fun render() {
        if (!attached) return
        val config = prefs.snapshot()
        if (renderCache.needsImageRefresh(config)) {
            refreshImageState(config)
        }
        val result = resolvePolicy(config)
        imageView.alpha = result.imageAlpha
        imageView.visibility = if (result.imageAlpha > 0f) View.VISIBLE else View.INVISIBLE

        val hostIsLauncher = launcher != null
        val blurRadius = when {
            result.blurOverride != null -> maxBlurRadiusPx * result.blurOverride
            hostIsLauncher -> maxBlurRadiusPx * result.intensity
            else -> 0f
        }
        applyImageBlur(blurRadius, result.imageAlpha)
        refreshScrimColor(result)
        updateRecentsWindowBlur(result, result.imageAlpha > 0f)
    }

    private fun refreshScrimColor(result: RecentsBackgroundTransitionResult) {
        val raw = lastRawScrimColor ?: return
        val desired = scrimColorFor(raw, result)
        if (renderCache.shouldUpdateScrimColor(desired)) {
            scrimView.setBackgroundColor(raw)
        }
    }

    private fun refreshImageState(config: RecentsBackgroundConfig) {
        val file = prefs.imageFile()
        val generation = ++imageLoadGeneration
        if (!config.customBackgroundImageEnabled) {
            renderCache.updateImage(config, false)
            if (imageView.drawable != null) imageView.setImageDrawable(null)
            RecentsBackgroundImage.evict(file)
            return
        }
        // Claim the render cache key before the background decode so repeated
        // render passes do not queue duplicate image loads.
        val requestKey = renderCache.keyFor(config)
        renderCache.updateImage(config, false)
        if (imageView.drawable != null) imageView.setImageDrawable(null)
        val attachGeneration = lifecycle.attachGeneration
        RecentsBackgroundImage.loadBitmapAsync(file) { bitmap ->
            if (lifecycle.isStaleLoad(attachGeneration)) return@loadBitmapAsync
            if (generation != imageLoadGeneration) return@loadBitmapAsync
            val current = prefs.snapshot()
            if (renderCache.keyFor(current) != requestKey) return@loadBitmapAsync
            if (bitmap != null && bitmap.width > 0 && bitmap.height > 0) {
                renderCache.updateImage(current, true)
                imageView.setImageBitmap(bitmap)
                imageView.scaleType = ImageView.ScaleType.CENTER_CROP
            } else {
                renderCache.updateImage(current, false)
                if (imageView.drawable != null) imageView.setImageDrawable(null)
                RecentsBackgroundImage.evict(file)
            }
            render()
            refreshHostBlur()
        }
    }

    private fun applyImageBlur(radiusPx: Float, imageAlpha: Float) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val radius = renderCache.nextBlurRadiusPx(radiusPx, imageAlpha) ?: return
        val effect = if (radius > 0) {
            RenderEffect.createBlurEffect(radius.toFloat(), radius.toFloat(), Shader.TileMode.CLAMP)
        } else {
            null
        }
        imageView.setRenderEffect(effect)
    }

    private fun updateRecentsWindowBlur(
        result: RecentsBackgroundTransitionResult,
        imageVisible: Boolean,
    ) {
        val activity = recentsActivity ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val radiusPx = if (imageVisible) {
            0f
        } else {
            maxBlurRadiusPx * (result.blurOverride ?: 0f)
        }.roundToInt()
        if (!renderCache.shouldUpdateWindowBlur(radiusPx)) return
        if (activity.isDestroyed || activity.isFinishing) return
        runCatching { activity.window?.setBackgroundBlurRadius(radiusPx) }
    }

    private fun resolveMaxBlurRadiusPx(): Float {
        val resources = scrimView.resources
        val enhanced = runCatching {
            resources.getDimensionPixelSize(R.dimen.max_depth_blur_radius_enhanced).toFloat()
        }.getOrDefault(0f)
        if (enhanced > 0f) return enhanced
        return runCatching {
            resources.getInteger(R.integer.max_depth_blur_radius).toFloat()
        }.getOrDefault(0f)
    }
}
