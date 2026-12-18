package app.upbox.recents

import android.animation.ValueAnimator
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import app.upbox.recents.model.RecentsBackgroundConfig
import app.upbox.recents.model.RecentsBackgroundLifecycle
import app.upbox.recents.model.RecentsBackgroundPolicy
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherState
import com.android.launcher3.R
import com.android.launcher3.statemanager.StateManager
import com.android.launcher3.views.ScrimView
import com.android.quickstep.RecentsActivity
import com.android.quickstep.fallback.RecentsState
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Renders the optional custom Recents background image in an ImageView
 * inserted directly behind the activity's ScrimView. The ScrimView's own
 * background color is drawn over the image, so Background opacity keeps
 * tinting and dimming the image. The layer fades with overview progress and
 * applies a matching blur RenderEffect on Android 12+ (API 31+).
 */
internal class RecentsBackgroundLayer(
    private val scrimView: ScrimView,
) : View.OnAttachStateChangeListener, RecentsBackgroundListener {
    private val prefs: RecentsBackgroundPrefs = RecentsBackgroundPrefs.get(scrimView.context)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lifecycle = RecentsBackgroundLifecycle()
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
    private var depthDriven = false
    private var progress = 0f
    private var progressAnimator: ValueAnimator? = null
    private var loadJob: Job? = null
    private var decodedKey: String? = null
    private var loadedBitmap: Bitmap? = null
    private var imageAvailable = false
    private var lastWindowBlurPx = -1

    private val launcherStateListener = object : StateManager.StateListener<LauncherState> {
        override fun onStateTransitionStart(toState: LauncherState) {
            if (!depthDriven) {
                animateProgress(if (RecentsBackgroundHooks.isOverviewState(toState)) 1f else 0f)
            }
        }

        override fun onStateTransitionComplete(finalState: LauncherState) {
            if (!depthDriven) {
                setProgress(if (RecentsBackgroundHooks.isOverviewState(finalState)) 1f else 0f)
            }
        }
    }

    private val recentsStateListener = object : StateManager.StateListener<RecentsState> {
        override fun onStateTransitionStart(toState: RecentsState) {
            animateProgress(if (toState.isRecentsViewVisible) 1f else 0f)
        }

        override fun onStateTransitionComplete(finalState: RecentsState) {
            setProgress(if (finalState.isRecentsViewVisible) 1f else 0f)
        }
    }

    override fun onViewAttachedToWindow(v: View) {
        if (!lifecycle.onAttach()) return
        RecentsBackgroundHooks.register(scrimView, this)
        bindHost()
        prefs.addListener(this)
        scrimView.post { attachImageView() }
        render()
    }

    override fun onViewDetachedFromWindow(v: View) {
        if (!lifecycle.onDetach()) return
        prefs.removeListener(this)
        unbindHost()
        RecentsBackgroundHooks.unregister(scrimView, this)
        mainHandler.removeCallbacksAndMessages(null)
        progressAnimator?.cancel()
        progressAnimator = null
        loadJob?.cancel()
        loadJob = null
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
        loadedBitmap?.takeIf { !it.isRecycled }?.recycle()
        loadedBitmap = null
        decodedKey = null
        imageAvailable = false
    }

    override fun onRecentsBackgroundChanged(config: RecentsBackgroundConfig) {
        postRender()
    }

    /** Updated from DepthController while the launcher overview is active. */
    fun setOverviewProgress(newProgress: Float) {
        depthDriven = true
        runOnMain {
            progressAnimator?.cancel()
            progressAnimator = null
            progress = newProgress.coerceIn(0f, 1f)
            render()
        }
    }

    private fun bindHost() {
        var current: Context? = scrimView.context
        while (current != null) {
            val host = current
            when (host) {
                is Launcher -> {
                    launcher = host
                    host.stateManager.addStateListener(launcherStateListener)
                    if (!depthDriven) {
                        progress = if (
                            RecentsBackgroundHooks.isOverviewState(host.stateManager.state)
                        ) {
                            1f
                        } else {
                            0f
                        }
                    }
                    return
                }
                is RecentsActivity -> {
                    recentsActivity = host
                    host.stateManager.addStateListener(recentsStateListener)
                    progress = if (host.stateManager.state.isRecentsViewVisible) 1f else 0f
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
        lastWindowBlurPx = -1
    }

    private fun attachImageView() {
        if (!lifecycle.attached) return
        val parent = scrimView.parent as? ViewGroup ?: return
        if (imageView.parent === parent) {
            lifecycle.onImageViewAttached()
            render()
            return
        }
        if (imageView.parent != null) return
        val index = parent.indexOfChild(scrimView).takeIf { it >= 0 } ?: parent.childCount
        val params = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        parent.addView(imageView, index, params)
        lifecycle.onImageViewAttached()
        render()
    }

    private fun animateProgress(target: Float) {
        if (!attached) {
            progress = target
            return
        }
        progressAnimator?.cancel()
        val clamped = target.coerceIn(0f, 1f)
        if (progress == clamped) {
            render()
            return
        }
        progressAnimator = ValueAnimator.ofFloat(progress, clamped).apply {
            duration = 250L
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                progress = (it.animatedValue as Float).coerceIn(0f, 1f)
                render()
            }
            start()
        }
    }

    private fun setProgress(target: Float) {
        progressAnimator?.cancel()
        progressAnimator = null
        progress = target.coerceIn(0f, 1f)
        render()
    }

    private fun postRender() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            render()
        } else {
            mainHandler.post { render() }
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun render() {
        if (!attached) return
        val config = prefs.snapshot()
        val file = prefs.imageFile()
        val fileExists = file.isFile && file.length() > 0L
        val shouldDecode = config.customBackgroundImageEnabled && fileExists
        if (!fileExists) {
            clearImage()
        } else if (shouldDecode) {
            ensureImageLoaded(config, file)
        }
        val alpha = RecentsBackgroundPolicy.imageLayerAlpha(
            customBackgroundImageEnabled = config.customBackgroundImageEnabled,
            imageAvailable = imageAvailable,
            overviewProgress = progress,
        )
        imageView.alpha = alpha
        imageView.visibility = if (alpha > 0f) View.VISIBLE else View.INVISIBLE

        val hostIsLauncher = launcher != null
        val blurRadius = RecentsBackgroundPolicy.imageBlurRadiusPx(
            maxBlurRadiusPx = maxBlurRadiusPx,
            overviewProgress = progress,
            customBlurEnabled = config.customBlurEnabled,
            blurStrengthPercent = config.blurStrength,
            keepStockBlurWhenDisabled = hostIsLauncher,
        )
        applyImageBlur(blurRadius)
        updateRecentsWindowBlur(config, alpha > 0f)
    }

    private fun clearImage() {
        loadJob?.cancel()
        loadJob = null
        decodedKey = null
        imageAvailable = false
        if (imageView.drawable != null) imageView.setImageDrawable(null)
        loadedBitmap?.takeIf { !it.isRecycled }?.recycle()
        loadedBitmap = null
    }

    private fun ensureImageLoaded(config: RecentsBackgroundConfig, file: java.io.File) {
        val key = "${config.imageVersion}:${file.lastModified()}:${file.length()}"
        if (key == decodedKey) return
        decodedKey = key
        imageAvailable = false
        loadJob?.cancel()
        val loadGeneration = lifecycle.attachGeneration
        loadJob = scope.launch {
            val bitmap = runCatching {
                BitmapFactory.decodeFile(file.absolutePath)
            }.getOrNull()?.takeIf { it.width > 0 && it.height > 0 }
            runOnMain {
                if (lifecycle.isStaleLoad(loadGeneration) || decodedKey != key) {
                    bitmap?.takeIf { !it.isRecycled }?.recycle()
                    return@runOnMain
                }
                val previous = loadedBitmap
                loadedBitmap = bitmap
                imageAvailable = bitmap != null
                if (bitmap != null) {
                    imageView.setImageBitmap(bitmap)
                    imageView.scaleType = ImageView.ScaleType.CENTER_CROP
                } else {
                    imageView.setImageDrawable(null)
                }
                if (previous !== bitmap) {
                    previous?.takeIf { !it.isRecycled }?.recycle()
                }
                render()
            }
        }
    }

    private fun applyImageBlur(radiusPx: Float) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val effect = if (radiusPx > 0.5f) {
            RenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP)
        } else {
            null
        }
        imageView.setRenderEffect(effect)
    }

    private fun updateRecentsWindowBlur(config: RecentsBackgroundConfig, imageVisible: Boolean) {
        val activity = recentsActivity ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val radiusPx = if (imageVisible) {
            0f
        } else {
            RecentsBackgroundPolicy.imageBlurRadiusPx(
                maxBlurRadiusPx = maxBlurRadiusPx,
                overviewProgress = progress,
                customBlurEnabled = config.customBlurEnabled,
                blurStrengthPercent = config.blurStrength,
                keepStockBlurWhenDisabled = false,
            )
        }.roundToInt()
        if (radiusPx == lastWindowBlurPx) return
        lastWindowBlurPx = radiusPx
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
