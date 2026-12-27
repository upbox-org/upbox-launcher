package app.upbox.recents

import android.app.Activity
import android.content.ComponentCallbacks
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.Size
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import app.upbox.recents.model.RecentsSearchHost
import app.upbox.recents.model.RecentsSearchWindowFlagState
import app.upbox.recents.model.RecentsSearchWindowPolicy

private fun findActivityWindow(context: Context?): Window? {
    var current = context
    while (current is ContextWrapper) {
        if (current is Activity) return current.window
        current = current.baseContext
    }
    return null
}

/**
 * Small application-overlay window that hosts the Recents search bar.
 *
 * On Android 16 an Overview opened by swiping up from a running app lives in
 * the transiently launched Launcher activity. WindowManager excludes
 * transient-launch windows from IME targeting, so the Launcher window cannot
 * receive an InputConnection for the search EditText while the live Recents
 * animation is active. This overlay window has no ActivityRecord, becomes
 * focusable only while search is active, and restores its exact original
 * flags afterwards.
 */
internal class RecentsSearchWindow(
    private val hostContext: Context,
    private val searchBar: View,
    private val callbacks: Callbacks,
) {
    interface Callbacks {
        fun onSearchWindowFocusChanged(hasFocus: Boolean)

        /** The keyboard is gone, for example after Back. Not reported on Android 10. */
        fun onSearchKeyboardClosed()
        fun onSearchWindowFallback()
        fun onDisplayConfigurationChanged()
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val hostWindow: Window? = runCatching { findActivityWindow(hostContext) }.getOrNull()
    private val windowContext: Context = createOverlayContext(hostContext)
    private val windowManager: WindowManager =
        windowContext.getSystemService(WindowManager::class.java)
    private val root = object : FrameLayout(hostContext) {
        override fun onWindowFocusChanged(hasFocus: Boolean) {
            super.onWindowFocusChanged(hasFocus)
            callbacks.onSearchWindowFocusChanged(hasFocus)
        }

        override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val wasVisible = imeVisible
                imeVisible = insets.isVisible(WindowInsets.Type.ime())
                if (wasVisible && !imeVisible) {
                    mainHandler.post { if (!imeVisible) callbacks.onSearchKeyboardClosed() }
                }
            }
            return super.onApplyWindowInsets(insets)
        }
    }

    private var layoutParams: WindowManager.LayoutParams? = null
    private var geometry = Rect()
    private var flagState = RecentsSearchWindowFlagState()
    private var added = false
    private var shown = false
    private var imeVisible = false
    private var bound = false
    private var generation = 0
    private var host = RecentsSearchHost.OVERLAY_WINDOW
    private var addFailureLogged = false

    init {
        root.setBackgroundColor(Color.TRANSPARENT)
        root.clipChildren = false
        root.clipToPadding = false
        root.visibility = View.GONE
        root.addView(
            searchBar,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
    }

    val usesOverlayWindow: Boolean
        get() = host == RecentsSearchHost.OVERLAY_WINDOW

    /** Follows the display, which can turn while the launcher window stays unchanged. */
    private val displayCallbacks = object : ComponentCallbacks {
        override fun onConfigurationChanged(newConfig: Configuration) {
            mainHandler.post { if (bound) callbacks.onDisplayConfigurationChanged() }
        }

        @Deprecated("Deprecated in Java")
        override fun onLowMemory() = Unit
    }

    /** Current display size, or an empty size when it is unknown. */
    fun displaySize(): Size = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        runCatching {
            val bounds = windowManager.maximumWindowMetrics.bounds
            Size(bounds.width(), bounds.height())
        }.getOrDefault(Size(0, 0))
    } else {
        Size(0, 0)
    }

    fun bind() {
        if (!bound) windowContext.registerComponentCallbacks(displayCallbacks)
        bound = true
        generation++
    }

    fun updateGeometry(x: Int, y: Int, width: Int, height: Int) {
        val nextWidth = width.coerceAtLeast(1)
        val nextHeight = height.coerceAtLeast(1)
        if (geometry.left == x && geometry.top == y &&
            geometry.width() == nextWidth && geometry.height() == nextHeight
        ) {
            return
        }
        geometry.set(x, y, x + nextWidth, y + nextHeight)
        val params = layoutParams ?: return
        params.x = x
        params.y = y
        params.width = nextWidth
        params.height = nextHeight
        if (added) {
            runCatching { windowManager.updateViewLayout(root, params) }
        }
    }

    fun setShown(visible: Boolean, alpha: Float) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { setShown(visible, alpha) }
            return
        }
        if (!visible) {
            restoreFocus()
            if (added && root.visibility != View.GONE) {
                root.visibility = View.GONE
            }
            searchBar.alpha = 0f
            searchBar.visibility = View.GONE
            shown = false
            imeVisible = false
            return
        }
        shown = true
        if (usesOverlayWindow) {
            ensureAdded()
        }
        if (usesOverlayWindow && !added) return
        if (usesOverlayWindow && root.visibility != View.VISIBLE) {
            root.visibility = View.VISIBLE
        }
        searchBar.visibility = View.VISIBLE
        searchBar.alpha = alpha
    }

    fun isFocusActive(): Boolean = flagState.isActive

    fun activateFocus(): Boolean {
        if (!usesOverlayWindow) {
            val window = hostWindow ?: return false
            val currentFlags = window.attributes.flags
            val (nextFlags, nextState) =
                RecentsSearchWindowPolicy.activate(currentFlags, flagState)
            flagState = nextState
            if (currentFlags != nextFlags) {
                runCatching {
                    val attrs = window.attributes
                    attrs.flags = nextFlags
                    window.setAttributes(attrs)
                }
            }
            return true
        }
        if (!added) return false
        val params = layoutParams ?: return false
        val (nextFlags, nextState) =
            RecentsSearchWindowPolicy.activate(params.flags, flagState)
        flagState = nextState
        if (params.flags != nextFlags) {
            params.flags = nextFlags
            runCatching { windowManager.updateViewLayout(root, params) }
        }
        return true
    }

    fun restoreFocus() {
        val saved = RecentsSearchWindowPolicy.restore(flagState)
        flagState = RecentsSearchWindowFlagState()
        if (saved == null) return
        if (!usesOverlayWindow) {
            val window = hostWindow ?: return
            runCatching {
                val attrs = window.attributes
                val restored = (attrs.flags and
                    RecentsSearchWindowPolicy.FOCUS_BLOCKING_MASK.inv()) or
                    (saved and RecentsSearchWindowPolicy.FOCUS_BLOCKING_MASK)
                if (attrs.flags != restored) {
                    attrs.flags = restored
                    window.setAttributes(attrs)
                }
            }
            return
        }
        val params = layoutParams ?: return
        if (params.flags != saved) {
            params.flags = saved
            if (added) {
                runCatching { windowManager.updateViewLayout(root, params) }
            }
        }
    }

    fun requestIme(target: View) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val controller = if (usesOverlayWindow) {
                    target.windowInsetsController
                } else {
                    hostWindow?.insetsController ?: target.windowInsetsController
                }
                controller?.show(WindowInsets.Type.ime())
            }
        }
        runCatching {
            val imm = hostContext.getSystemService(Context.INPUT_METHOD_SERVICE)
                as? InputMethodManager
            imm?.showSoftInput(target, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    fun hideIme(target: View) {
        runCatching {
            val imm = hostContext.getSystemService(Context.INPUT_METHOD_SERVICE)
                as? InputMethodManager
            imm?.hideSoftInputFromWindow(target.windowToken, 0)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                target.windowInsetsController?.hide(WindowInsets.Type.ime())
            }
        }
    }

    fun unbind() {
        if (bound) windowContext.unregisterComponentCallbacks(displayCallbacks)
        bound = false
        restoreFocus()
        val token = ++generation
        mainHandler.post {
            if (bound || token != generation) return@post
            setShown(false, 0f)
            if (added) {
                runCatching { windowManager.removeView(root) }
                added = false
                layoutParams = null
            }
        }
    }

    private fun ensureAdded() {
        if (added || !usesOverlayWindow) return
        if (geometry.isEmpty) {
            val metrics = hostContext.resources.displayMetrics
            val height = (44f * metrics.density + 0.5f).toInt().coerceAtLeast(1)
            geometry.set(0, 0, metrics.widthPixels.coerceAtLeast(1), height)
        }
        val params = buildLayoutParams()
        layoutParams = params
        if (shown) root.visibility = View.VISIBLE
        val result = runCatching {
            windowManager.addView(root, params)
        }
        if (result.isSuccess) {
            added = true
            host = RecentsSearchWindowPolicy.hostForAddResult(addSucceeded = true)
            return
        }
        if (!addFailureLogged) {
            addFailureLogged = true
            Log.w(
                TAG,
                "Recents search overlay window unavailable; falling back to in-overlay field",
                result.exceptionOrNull(),
            )
        }
        host = RecentsSearchWindowPolicy.hostForAddResult(addSucceeded = false)
        root.visibility = View.GONE
        layoutParams = null
        if (searchBar.parent === root) {
            root.removeView(searchBar)
        }
        callbacks.onSearchWindowFallback()
    }

    private fun buildLayoutParams(): WindowManager.LayoutParams {
        val initialFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        check(initialFlags == RecentsSearchWindowPolicy.INITIAL_OVERLAY_FLAGS)
        val params = WindowManager.LayoutParams(
            geometry.width(),
            geometry.height(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            initialFlags,
            PixelFormat.TRANSLUCENT,
        )
        params.gravity = Gravity.TOP or Gravity.LEFT
        params.x = geometry.left
        params.y = geometry.top
        params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        params.title = "UpboxRecentsSearch"
        params.windowAnimations = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            params.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            params.fitInsetsTypes = 0
        }
        return params
    }

    private fun createOverlayContext(host: Context): Context =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            host.createWindowContext(
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                null,
            )
        } else {
            host.applicationContext
        }

    companion object {
        private const val TAG = "RecentsSearchWindow"
    }
}
