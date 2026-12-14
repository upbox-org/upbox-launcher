/*
 * Fugueti Launcher, an Android launcher based on Lawnchair.
 * Copyright (C) 2026 Fugueti Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Ported from Fugueti Launcher (fugueti/launcher) c08f34d1e1c0f4b29f6aa41b438b6c5f230b6005
 * for upbox-launcher. This is the part of Fugueti's GestureController that the overlay needs:
 * a synchronous config snapshot, the empty-space record, haptics and the accessibility actions.
 * Upstream's GestureController keeps its own button handlers.
 */

package app.upbox.gestures

import android.os.SystemClock
import android.view.View
import androidx.core.view.ViewCompat
import androidx.lifecycle.lifecycleScope
import app.lawnchair.LawnchairLauncher
import app.lawnchair.gestures.config.GestureHandlerConfig
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.preferences2.firstCached
import app.upbox.gestures.engine.GestureKind
import app.upbox.gestures.engine.Sensitivity
import com.android.launcher3.R
import com.android.launcher3.util.MSDLPlayerWrapper
import com.google.android.msdl.data.model.MSDLToken
import java.util.WeakHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/**
 * One instance per launcher. It reads the action of every gesture from [PreferenceManager2],
 * keeps the current values in memory for the touch controller and runs the configured handler.
 */
class UpboxGestureManager private constructor(
    private val launcher: LawnchairLauncher,
) {
    private val prefs = PreferenceManager2.getInstance(launcher)
    private val mMSDLPlayerWrapper = MSDLPlayerWrapper.INSTANCE.get(launcher)

    private val _configs = MutableStateFlow(
        GestureKind.entries.associateWith { prefs.gestureHandler(it).firstCached(prefs) },
    )

    /** Current action of every gesture, readable synchronously from touch code. */
    val configs: StateFlow<Map<GestureKind, GestureHandlerConfig>> = _configs.asStateFlow()

    @Volatile
    var hapticsEnabled: Boolean = prefs.gestureHaptics.firstCached(prefs)
        private set

    @Volatile
    var sensitivity: Sensitivity = Sensitivity.fromName(prefs.gestureSensitivity.firstCached(prefs))
        private set

    /**
     * Event times of the last ACTION_DOWNs that reached the empty workspace (not an icon or a
     * widget). Tap based gestures only fire when both taps landed on empty space.
     */
    private val emptySpaceDownTimes = ArrayDeque<Long>()

    private val accessibilityActionIds = mutableListOf<Int>()

    @Volatile
    private var accessibilityDirty = true

    init {
        val kinds = GestureKind.entries
        combine(kinds.map { prefs.gestureHandler(it).get() }) { values -> kinds.zip(values).toMap() }
            .distinctUntilChanged()
            .onEach { configs ->
                _configs.value = configs
                accessibilityDirty = true
                refreshAccessibilityActions()
            }
            .launchIn(launcher.lifecycleScope)
        prefs.gestureHaptics.get().onEach { hapticsEnabled = it }.launchIn(launcher.lifecycleScope)
        prefs.gestureSensitivity.get().onEach { sensitivity = Sensitivity.fromName(it) }.launchIn(launcher.lifecycleScope)
    }

    fun configOf(kind: GestureKind): GestureHandlerConfig = _configs.value[kind] ?: GestureHandlerConfig.NoOp

    /** True when [kind] has an action other than "do nothing". */
    fun isConfigured(kind: GestureKind): Boolean = configOf(kind) !is GestureHandlerConfig.NoOp

    /** Called by the workspace touch listener for every ACTION_DOWN on empty workspace. */
    fun noteEmptySpaceDown(eventTime: Long) {
        emptySpaceDownTimes.addLast(eventTime)
        while (emptySpaceDownTimes.size > 4) emptySpaceDownTimes.removeFirst()
    }

    fun wasEmptySpaceDown(eventTime: Long): Boolean = eventTime in emptySpaceDownTimes

    /** Runs the action configured for [kind]. */
    fun trigger(kind: GestureKind) {
        val config = configOf(kind)
        if (config is GestureHandlerConfig.NoOp) return
        lastTriggered = kind to SystemClock.uptimeMillis()
        val withHaptic = hapticsEnabled
        launcher.lifecycleScope.launch {
            config.createHandler(launcher).onTrigger(launcher)
            if (withHaptic) {
                mMSDLPlayerWrapper.playToken(MSDLToken.SWIPE_THRESHOLD_INDICATOR)
            }
        }
    }

    /** Last gesture whose action was started, with its uptime. Read by instrumentation tests. */
    @Volatile
    var lastTriggered: Pair<GestureKind, Long>? = null
        private set

    /** Refreshes the accessibility actions once when the workspace exists. */
    fun ensureAccessibilityActions() {
        if (accessibilityDirty) refreshAccessibilityActions()
    }

    /**
     * Publishes every configured gesture as an accessibility action of the workspace, so people
     * using TalkBack (which changes how touches are delivered) can still run them from its menu.
     */
    fun refreshAccessibilityActions() {
        val workspace: View = launcher.workspace ?: return
        accessibilityActionIds.forEach { ViewCompat.removeAccessibilityAction(workspace, it) }
        accessibilityActionIds.clear()
        GestureKind.entries.filter(::isConfigured).forEach { kind ->
            val label = launcher.getString(
                R.string.fg_a11y_run_gesture,
                launcher.getString(GestureLabels.labelRes(kind)),
                configOf(kind).getLabel(launcher),
            )
            accessibilityActionIds += ViewCompat.addAccessibilityAction(workspace, label) { _, _ ->
                trigger(kind)
                true
            }
        }
        accessibilityDirty = false
    }

    companion object {
        private val instances = WeakHashMap<LawnchairLauncher, UpboxGestureManager>()

        @JvmStatic
        fun get(launcher: LawnchairLauncher): UpboxGestureManager = synchronized(instances) {
            instances.getOrPut(launcher) { UpboxGestureManager(launcher) }
        }
    }
}
