package app.upbox.recents

import app.upbox.recents.model.RecentsBackgroundPolicy
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherState
import com.android.launcher3.views.ScrimView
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
            layer.onViewAttachedToWindow(scrimView)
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

    @JvmStatic
    fun isOverviewState(state: LauncherState?): Boolean =
        state === LauncherState.OVERVIEW ||
            state === LauncherState.OVERVIEW_MODAL_TASK ||
            state === LauncherState.OVERVIEW_SPLIT_SELECT

    /**
     * Applies the custom blur strength only while the launcher is entering,
     * inside or leaving Overview. Home, app drawer and folder blur keep their
     * stock blur amount. Also feeds the current overview progress to the
     * custom background image layer.
     */
    @JvmStatic
    fun adjustOverviewBlur(launcher: Launcher, baseBlurAmount: Float): Float {
        val stateManager = launcher.stateManager
        val state = stateManager.state
        val stable = stateManager.currentStableState
        val target = stateManager.targetState
        val inOverview = isOverviewState(state) ||
            isOverviewState(target) ||
            (state === LauncherState.NORMAL && isOverviewState(stable))
        val layer = synchronized(layers) { layers[launcher.scrimView] }
        layer?.setOverviewProgress(if (inOverview) baseBlurAmount else 0f)
        val config = RecentsBackgroundPrefs.get(launcher).snapshot()
        return RecentsBackgroundPolicy.overviewBlurAmount(
            baseBlurAmount = baseBlurAmount,
            isOverview = inOverview,
            customBlurEnabled = config.customBlurEnabled,
            blurStrengthPercent = config.blurStrength,
        )
    }
}
