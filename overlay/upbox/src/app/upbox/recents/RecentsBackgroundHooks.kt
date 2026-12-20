package app.upbox.recents

import app.upbox.recents.model.RecentsBackgroundState
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherState
import com.android.launcher3.views.ScrimView
import com.android.quickstep.fallback.RecentsState
import java.util.WeakHashMap

/** Entry points called from minimal upbox: hooks in upstream files. */
object RecentsBackgroundHooks {
    private val layers = WeakHashMap<ScrimView, RecentsBackgroundLayer>()

    @JvmStatic
    fun bindScrimView(scrimView: ScrimView) {
        val existing = synchronized(layers) { layers[scrimView] }
        if (existing != null) return
        val layer = RecentsBackgroundLayer(scrimView)
        register(scrimView, layer)
        scrimView.addOnAttachStateChangeListener(layer)
        if (scrimView.isAttachedToWindow) {
            scrimView.post { if (scrimView.isAttachedToWindow) layer.onViewAttachedToWindow(scrimView) }
        }
    }

    internal fun register(scrimView: ScrimView, layer: RecentsBackgroundLayer) {
        synchronized(layers) { layers[scrimView] = layer }
    }

    internal fun unregister(scrimView: ScrimView, layer: RecentsBackgroundLayer) {
        synchronized(layers) {
            if (layers[scrimView] === layer) layers.remove(scrimView)
        }
    }

    private fun layerFor(scrimView: ScrimView?): RecentsBackgroundLayer? {
        if (scrimView == null) return null
        return synchronized(layers) { layers[scrimView] }
    }

    @JvmStatic
    fun isOverviewState(state: LauncherState?): Boolean =
        state === LauncherState.OVERVIEW ||
            state === LauncherState.OVERVIEW_MODAL_TASK ||
            state === LauncherState.OVERVIEW_SPLIT_SELECT

    @JvmStatic
    fun mapLauncherState(state: LauncherState?): RecentsBackgroundState = when (state) {
        null -> RecentsBackgroundState.OTHER
        LauncherState.NORMAL,
        LauncherState.HINT_STATE,
        LauncherState.HINT_STATE_TWO_BUTTON,
        -> RecentsBackgroundState.HOME
        LauncherState.BACKGROUND_APP,
        LauncherState.QUICK_SWITCH_FROM_HOME,
        -> RecentsBackgroundState.BACKGROUND_APP
        LauncherState.OVERVIEW,
        LauncherState.OVERVIEW_MODAL_TASK,
        LauncherState.OVERVIEW_SPLIT_SELECT,
        -> RecentsBackgroundState.OVERVIEW
        LauncherState.ALL_APPS -> RecentsBackgroundState.ALL_APPS
        else -> RecentsBackgroundState.OTHER
    }

    @JvmStatic
    fun mapRecentsState(state: RecentsState?): RecentsBackgroundState = when (state) {
        null -> RecentsBackgroundState.OTHER
        RecentsState.DEFAULT,
        RecentsState.MODAL_TASK,
        RecentsState.OVERVIEW_SPLIT_SELECT,
        -> RecentsBackgroundState.OVERVIEW
        RecentsState.BACKGROUND_APP -> RecentsBackgroundState.BACKGROUND_APP
        RecentsState.HOME,
        RecentsState.BG_LAUNCHER,
        -> RecentsBackgroundState.HOME
        else -> RecentsBackgroundState.OTHER
    }

    @JvmStatic
    fun onStateTransitionStart(
        scrimView: ScrimView?,
        fromState: RecentsBackgroundState,
        toState: RecentsBackgroundState,
    ) {
        layerFor(scrimView)?.onStateTransitionStart(fromState, toState)
    }

    @JvmStatic
    fun onStateTransitionEnd(
        scrimView: ScrimView?,
        finalState: RecentsBackgroundState,
    ) {
        layerFor(scrimView)?.onStateTransitionEnd(finalState)
    }

    @JvmStatic
    fun onSwipeUpProgress(
        scrimView: ScrimView?,
        fromApp: Boolean,
        goingHome: Boolean,
        progress: Float,
    ) {
        layerFor(scrimView)?.onSwipeUpProgress(fromApp, goingHome, progress)
    }

    @JvmStatic
    fun onSwipeUpEnded(scrimView: ScrimView?) {
        layerFor(scrimView)?.onSwipeUpEnded()
    }

    /** Applies the custom blur strength from the first frame of a Recents entry. */
    @JvmStatic
    fun adjustOverviewBlur(launcher: Launcher, baseBlurAmount: Float): Float =
        adjustOverviewBlur(launcher, baseBlurAmount, 0f)

    /**
     * Applies the custom blur strength, including 0%, from the first frame of a Recents
     * entry. Home, app drawer and folder blur keep their stock amount.
     */
    @JvmStatic
    fun adjustOverviewBlur(
        launcher: Launcher,
        baseBlurAmount: Float,
        depth: Float,
    ): Float {
        val layer = layerFor(launcher.scrimView) ?: return baseBlurAmount
        val overviewDepth = runCatching {
            LauncherState.OVERVIEW.getDepth(launcher)
        }.getOrDefault(1f)
        layer.onDepthUpdate(depth, overviewDepth)
        val result = layer.resolvePolicy()
        return result.blurOverride ?: baseBlurAmount
    }

    /** Applies the custom scrim opacity, including 0%, to the scrim view. */
    @JvmStatic
    fun adjustScrimColor(scrimView: ScrimView, color: Int): Int {
        val layer = layerFor(scrimView) ?: return color
        return layer.adjustScrimColor(color)
    }
}
