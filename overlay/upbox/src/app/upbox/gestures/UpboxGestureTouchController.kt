/*
 * Fugueti Launcher, an Android launcher based on Lawnchair.
 * Copyright (C) 2026 Fugueti Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Ported from Fugueti Launcher (fugueti/launcher) c08f34d1e1c0f4b29f6aa41b438b6c5f230b6005
 * for upbox-launcher. Differences: it reads the overlay's UpboxGestureManager instead of
 * Fugueti's modified GestureController, and it does not know Fugueti's paged dock.
 */

package app.upbox.gestures

import android.util.Log
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.core.view.WindowInsetsCompat
import app.lawnchair.LawnchairLauncher
import app.lawnchair.gestures.config.GestureHandlerConfig
import app.upbox.privacy.UpboxPrivacyHooks
import app.upbox.gestures.engine.GestureKind
import app.upbox.gestures.engine.GestureRecognizer
import app.upbox.gestures.engine.GestureRecognizer.Direction
import app.upbox.gestures.engine.MotionEventAdapter
import app.upbox.gestures.engine.RecognizerConfig
import app.upbox.gestures.engine.Sensitivity
import app.upbox.gestures.engine.TouchAction
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.LauncherState
import com.android.launcher3.Utilities
import com.android.launcher3.util.TouchController

/**
 * First touch controller of the drag layer. It watches every home screen touch without taking
 * it, feeds the [GestureRecognizer] and only intercepts the touch when a configured gesture
 * needs it (two fingers, double tap + swipe, or a one finger swipe with a custom action).
 *
 * Replaces upstream's VerticalSwipeTouchController, which is removed from the controller list.
 */
class UpboxGestureTouchController(
    private val launcher: LawnchairLauncher,
) : TouchController {

    private val gestures = UpboxGestureManager.get(launcher)

    private var currentSensitivity: Sensitivity? = null
    private val recognizer = GestureRecognizer(buildConfig(Sensitivity.MEDIUM))

    /** The current touch started somewhere we must leave alone (system gesture area, folder open...). */
    private var ignoreTouch = false

    /** We took over the current touch. */
    private var intercepting = false

    /** Horizontal swipes are only ours when the workspace cannot scroll that way. */
    private var canSwipeLeft = false
    private var canSwipeRight = false

    /** The touch started on a paged dock, whose pager owns horizontal swipes. */
    private var downOnPagedDock = false

    /** The touch started on an icon with its own vertical swipe gesture. */
    private var downOnIconSwipe = false

    /** Event time of the ACTION_DOWN that started the current touch. */
    private var touchDownTime = Long.MIN_VALUE

    /** Event time of the ACTION_DOWN of the previous touch (first tap of a double tap). */
    private var previousDownTime = Long.MIN_VALUE

    override fun onControllerInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            startTouch(ev)
        }
        if (ignoreTouch) return false
        process(ev)
        return intercepting
    }

    override fun onControllerTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) startTouch(ev)
        if (!ignoreTouch) process(ev)
        return true
    }

    private fun startTouch(ev: MotionEvent) {
        intercepting = false
        previousDownTime = touchDownTime
        touchDownTime = ev.eventTime
        refreshConfig()
        gestures.ensureAccessibilityActions()
        ignoreTouch = !canHandle(ev)
        if (ignoreTouch) {
            recognizer.reset()
            return
        }
        computeHorizontalEdges()
        downOnPagedDock = isOnPagedDock(ev)
        downOnIconSwipe = isOnIconWithSwipeGesture(ev)
    }

    private fun isOnPagedDock(ev: MotionEvent): Boolean {
        val hotseat = launcher.hotseat ?: return false
        return hotseat.pagedView.isPagingEnabled && launcher.dragLayer.isEventOverView(hotseat, ev)
    }

    /** Lawnchair lets icons run their own swipe actions; those touches are not ours. */
    private fun isOnIconWithSwipeGesture(ev: MotionEvent): Boolean {
        val workspace = launcher.workspace ?: return false
        val coord = floatArrayOf(ev.x, ev.y)
        launcher.dragLayer.mapCoordInSelfToDescendant(workspace, coord)
        if (workspace.isTouchOnIconWithSwipeGesture(coord[0], coord[1], true)) return true
        return launcher.hotseat?.isTouchOnIconWithSwipeGesture(ev.x, ev.y, true) == true
    }

    private fun process(ev: MotionEvent) {
        val sample = MotionEventAdapter.toSample(ev) ?: return
        val result = recognizer.onTouch(sample)
        if (!intercepting) intercepting = shouldIntercept()
        if (Log.isLoggable(TAG, Log.DEBUG)) {
            Log.d(TAG, "${sample.action} n=${sample.pointerCount} phase=${recognizer.phase} dir=${recognizer.oneFingerDirection()} intercept=$intercepting result=$result")
        }
        if (result != null) dispatch(result)
        if (sample.action == TouchAction.UP || sample.action == TouchAction.CANCEL) intercepting = false
    }

    private fun isSecret(kind: GestureKind): Boolean =
        UpboxPrivacyHooks.isSecretGesture(launcher, kind)

    private fun shouldIntercept(): Boolean {
        val r = recognizer
        if (r.phase == GestureRecognizer.Phase.TWO_FINGERS) {
            return GestureKind.entries.any {
                it.isMultiTouch && (gestures.isConfigured(it) || isSecret(it))
            }
        }
        if (r.isSecondTapDragging()) {
            return bothTapsOnEmptySpace() &&
                (gestures.isConfigured(GestureKind.DOUBLE_TAP_SWIPE_UP) ||
                    gestures.isConfigured(GestureKind.DOUBLE_TAP_SWIPE_DOWN) ||
                    isSecret(GestureKind.DOUBLE_TAP_SWIPE_UP) ||
                    isSecret(GestureKind.DOUBLE_TAP_SWIPE_DOWN))
        }
        return when (r.oneFingerDirection()) {
            Direction.UP -> !downOnIconSwipe &&
                (isCustom(GestureKind.SWIPE_UP, GestureHandlerConfig.OpenAppDrawer) || isSecret(GestureKind.SWIPE_UP))
            Direction.DOWN -> !downOnIconSwipe &&
                (isCustom(GestureKind.SWIPE_DOWN, GestureHandlerConfig.OpenNotifications) || isSecret(GestureKind.SWIPE_DOWN))
            Direction.LEFT -> !downOnPagedDock && canSwipeLeft &&
                (gestures.isConfigured(GestureKind.SWIPE_LEFT) || isSecret(GestureKind.SWIPE_LEFT))
            Direction.RIGHT -> !downOnPagedDock && canSwipeRight &&
                (gestures.isConfigured(GestureKind.SWIPE_RIGHT) || isSecret(GestureKind.SWIPE_RIGHT))
            null -> false
        }
    }

    /**
     * Vertical swipes keep upstream behaviour: when the action is the launcher's native one (app
     * drawer for up, notifications for down) the native controller handles the touch. "Do
     * nothing" is custom too: upstream's VerticalSwipeTouchController ate the touch so the drawer
     * stayed closed, and this controller keeps that behaviour.
     */
    private fun isCustom(kind: GestureKind, native: GestureHandlerConfig): Boolean {
        return gestures.configOf(kind) != native
    }

    private fun dispatch(kind: GestureKind) {
        val allowed = when (kind) {
            // One finger swipes only fire when we owned the touch, otherwise the workspace (page
            // scroll) or a native controller already reacted to it.
            GestureKind.SWIPE_UP, GestureKind.SWIPE_DOWN,
            GestureKind.SWIPE_LEFT, GestureKind.SWIPE_RIGHT,
            -> intercepting

            GestureKind.DOUBLE_TAP -> bothTapsOnEmptySpace()

            // A coarse MOVE can complete the whole drag before we intercept, so the empty-space
            // check is the same one the double tap uses.
            GestureKind.DOUBLE_TAP_SWIPE_UP, GestureKind.DOUBLE_TAP_SWIPE_DOWN -> bothTapsOnEmptySpace()

            else -> intercepting
        }
        if (allowed && isSecret(kind)) {
            UpboxPrivacyHooks.openVault(launcher)
            return
        }
        if (allowed && gestures.isConfigured(kind)) gestures.trigger(kind)
    }

    /**
     * The workspace listener records an ACTION_DOWN only when it lands on empty space. It runs
     * after us, but by the time a double tap is dispatched both downs have been recorded.
     */
    private fun bothTapsOnEmptySpace(): Boolean =
        gestures.wasEmptySpaceDown(touchDownTime) && gestures.wasEmptySpaceDown(previousDownTime)

    private fun canHandle(ev: MotionEvent): Boolean {
        if ((ev.edgeFlags and Utilities.EDGE_NAV_BAR) != 0) return false
        if (!launcher.isInState(LauncherState.NORMAL)) return false
        if (AbstractFloatingView.getTopOpenView(launcher) != null) return false
        return !isInSystemGestureArea(ev)
    }

    /** Android 10+ reserves the screen edges for back and home; never compete with them. */
    private fun isInSystemGestureArea(ev: MotionEvent): Boolean {
        val dragLayer = launcher.dragLayer ?: return false
        val rootInsets = dragLayer.rootWindowInsets ?: return false
        val insets = WindowInsetsCompat.toWindowInsetsCompat(rootInsets, dragLayer)
            .getInsets(WindowInsetsCompat.Type.systemGestures())
        val x = ev.x
        val y = ev.y
        return x < insets.left || x > dragLayer.width - insets.right ||
            y < insets.top || y > dragLayer.height - insets.bottom
    }

    private fun computeHorizontalEdges() {
        val workspace = launcher.workspace
        if (workspace == null) {
            canSwipeLeft = false
            canSwipeRight = false
            return
        }
        val page = workspace.nextPage
        val atFirst = page <= 0
        val atLast = page + workspace.panelCount >= workspace.pageCount
        // Finger moving right reveals the previous page in LTR and the next one in RTL.
        val rtl = Utilities.isRtl(launcher.resources)
        val previousBlocked = atFirst && !workspace.hasOverlay()
        canSwipeRight = if (rtl) atLast else previousBlocked
        canSwipeLeft = if (rtl) previousBlocked else atLast
        if (Log.isLoggable(TAG, Log.DEBUG)) {
            Log.d(TAG, "edges page=$page panels=${workspace.panelCount} pages=${workspace.pageCount} overlay=${workspace.hasOverlay()} left=$canSwipeLeft right=$canSwipeRight")
        }
    }

    private fun refreshConfig() {
        val wanted = gestures.sensitivity
        if (wanted != currentSensitivity) {
            currentSensitivity = wanted
            recognizer.config = buildConfig(wanted)
        }
    }

    private fun buildConfig(sensitivity: Sensitivity): RecognizerConfig {
        val vc = ViewConfiguration.get(launcher)
        return RecognizerConfig.forDensity(
            density = launcher.resources.displayMetrics.density,
            sensitivity = sensitivity,
            touchSlopPx = vc.scaledTouchSlop.toFloat(),
            doubleTapTimeoutMs = ViewConfiguration.getDoubleTapTimeout().toLong(),
            doubleTapSlopPx = vc.scaledDoubleTapSlop.toFloat(),
            maxTapDurationMs = ViewConfiguration.getLongPressTimeout().toLong(),
        )
    }

    private companion object {
        const val TAG = "UpboxGestures"
    }
}
