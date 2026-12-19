package app.upbox.recents

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import app.upbox.recents.model.RecentsSwipeDownAction
import app.upbox.recents.model.RecentsSwipeDownPolicy
import app.upbox.recents.model.RecentsSwipeDragKind
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.Utilities
import com.android.launcher3.touch.SingleAxisSwipeDetector
import com.android.launcher3.uioverrides.touchcontrollers.TaskViewRecentsTouchContext
import com.android.quickstep.views.RecentsView
import com.android.quickstep.views.RecentsViewContainer
import com.android.quickstep.views.TaskView
import java.util.WeakHashMap

/**
 * Minimal touch hooks called from the stock task-card launch controller.
 *
 * When [RecentsSwipeDownAction.OFF] is configured every hook returns false and
 * the stock behavior is completely untouched. When an action is configured,
 * downward card drags are handled with a damped pull, threshold haptic and
 * snap-back before executing the action; upward dismiss and horizontal page
 * scrolling never enter this gesture.
 */
object RecentsSwipeDownHooks {
    private val gestures = WeakHashMap<Any, Gesture>()

    @JvmStatic
    fun onIntercept(
        container: Context,
        owner: Any,
        touchContext: TaskViewRecentsTouchContext,
        ev: MotionEvent,
    ): Boolean {
        val rvContainer = container as? RecentsViewContainer ?: return false
        val recentsView = runCatching {
            rvContainer.getOverviewPanel<RecentsView<*, *>>()
        }.getOrNull() ?: return false
        var gesture = synchronized(gestures) { gestures[owner] }
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val action = RecentsErgonomicsPrefs.get(container).snapshot().swipeDownAction
                if (action == RecentsSwipeDownAction.OFF) {
                    gesture?.reset()
                    return false
                }
                if (!canStart(rvContainer, recentsView, touchContext, ev)) {
                    gesture?.reset()
                    return false
                }
                val taskView = findTaskView(rvContainer, recentsView, ev)
                if (taskView == null) {
                    gesture?.reset()
                    return false
                }
                if (gesture == null || gesture.recentsView !== recentsView) {
                    gesture?.reset()
                    gesture = Gesture(container, recentsView)
                    synchronized(gestures) { gestures[owner] = gesture }
                }
                gesture.begin(ev, taskView, action)
                return false
            }

            MotionEvent.ACTION_MOVE -> {
                val current = gesture ?: return false
                if (!current.pending) return false
                val dx = ev.x - current.downX
                val dy = ev.y - current.downY
                when (RecentsSwipeDownPolicy.classifyDrag(dx, dy, current.touchSlopPx)) {
                    RecentsSwipeDragKind.NONE -> return false
                    RecentsSwipeDragKind.UPWARD,
                    RecentsSwipeDragKind.HORIZONTAL,
                    -> {
                        current.reset()
                        return false
                    }

                    RecentsSwipeDragKind.DOWNWARD -> Unit
                }
                current.detector.onTouchEvent(ev)
                if (current.detector.isDraggingState) {
                    current.active = true
                    return true
                }
                return false
            }

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL,
            -> {
                gesture?.reset()
                return false
            }
        }
        return false
    }

    @JvmStatic
    fun onTouch(container: Context, owner: Any, ev: MotionEvent): Boolean {
        val gesture = synchronized(gestures) { gestures[owner] } ?: return false
        if (!gesture.active) return false
        gesture.onTouch(ev)
        return true
    }

    private fun canStart(
        recentsContainer: RecentsViewContainer,
        recentsView: RecentsView<*, *>,
        touchContext: TaskViewRecentsTouchContext,
        ev: MotionEvent,
    ): Boolean {
        if ((ev.edgeFlags and Utilities.EDGE_NAV_BAR) != 0) return false
        if (AbstractFloatingView.getTopOpenViewWithType(
                recentsContainer,
                AbstractFloatingView.TYPE_TOUCH_CONTROLLER_NO_INTERCEPT,
            ) != null
        ) {
            return false
        }
        if (touchContext.isRecentsModal) return false
        if (!touchContext.isRecentsInteractive) return false
        if (!recentsView.scroller.isFinished) return false
        if (recentsView.isSplitSelectionActive) return false
        return true
    }

    private fun findTaskView(
        container: RecentsViewContainer,
        recentsView: RecentsView<*, *>,
        ev: MotionEvent,
    ): TaskView? {
        val dragLayer = container.dragLayer
        return recentsView.taskViews.firstOrNull { taskView ->
            recentsView.isTaskViewVisible(taskView) && dragLayer.isEventOverView(taskView, ev)
        }
    }

    private class Gesture(
        context: Context,
        val recentsView: RecentsView<*, *>,
    ) : SingleAxisSwipeDetector.Listener {
        private val isRtl = Utilities.isRtl(context.resources)
        private val downDirection = recentsView.pagedOrientationHandler.getDownDirection(isRtl)
        private val thresholdPx =
            RecentsSwipeDownPolicy.DEFAULT_THRESHOLD_DP * context.resources.displayMetrics.density
        private val maxPullPx =
            RecentsSwipeDownPolicy.MAX_FEEDBACK_PULL_DP * context.resources.displayMetrics.density
        val touchSlopPx: Float = ViewConfiguration.get(context).scaledTouchSlop.toFloat()

        val detector: SingleAxisSwipeDetector = SingleAxisSwipeDetector(
            context,
            this,
            recentsView.pagedOrientationHandler.upDownSwipeDirection,
        )

        var downX = 0f
            private set
        var downY = 0f
            private set
        var pending = false
        var active = false

        private var taskBeingDragged: TaskView? = null
        private var action = RecentsSwipeDownAction.OFF
        private var initialSlop = 0f
        private var lastDistance = 0f
        private var hapticTriggered = false
        private var canceled = false
        private var snapAnimator: ValueAnimator? = null

        fun begin(ev: MotionEvent, taskView: TaskView, swipeDownAction: RecentsSwipeDownAction) {
            cancelSnap()
            taskBeingDragged?.upboxSwipeDownPullY = 0f
            taskBeingDragged = taskView
            action = swipeDownAction
            downX = ev.x
            downY = ev.y
            pending = true
            active = false
            canceled = false
            hapticTriggered = false
            initialSlop = 0f
            lastDistance = 0f
            detector.finishedScrolling()
            detector.setDetectableScrollConditions(downDirection, false)
            detector.onTouchEvent(ev)
        }

        fun onTouch(ev: MotionEvent) {
            if (!active) return
            if (ev.actionMasked == MotionEvent.ACTION_CANCEL) canceled = true
            detector.onTouchEvent(ev)
        }

        fun reset() {
            pending = false
            active = false
            canceled = false
            action = RecentsSwipeDownAction.OFF
            hapticTriggered = false
            taskBeingDragged?.let { if (it.upboxSwipeDownPullY != 0f) it.upboxSwipeDownPullY = 0f }
            taskBeingDragged = null
            cancelSnap()
            detector.finishedScrolling()
            detector.setDetectableScrollConditions(0, false)
        }

        override fun onDragStart(start: Boolean, startDisplacement: Float) {
            val taskView = taskBeingDragged ?: return
            initialSlop = startDisplacement.coerceAtLeast(0f)
            lastDistance = initialSlop
            updatePull(taskView, lastDistance)
        }

        override fun onDrag(displacement: Float): Boolean {
            val taskView = taskBeingDragged ?: return false
            val distance = (displacement + initialSlop).coerceAtLeast(0f)
            lastDistance = distance
            updatePull(taskView, distance)
            if (!hapticTriggered && RecentsSwipeDownPolicy.shouldTrigger(action, distance, thresholdPx)) {
                hapticTriggered = true
                taskView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
            return true
        }

        override fun onDragEnd(velocity: Float) {
            val taskView = taskBeingDragged
            val actionToRun = RecentsSwipeDownPolicy.actionToTrigger(action, lastDistance, thresholdPx)
            val shouldRun = !canceled
            taskBeingDragged = null
            pending = false
            active = false
            action = RecentsSwipeDownAction.OFF
            hapticTriggered = false
            detector.finishedScrolling()
            detector.setDetectableScrollConditions(0, false)
            if (taskView == null) return
            snapBack(taskView)
            if (shouldRun && actionToRun != RecentsSwipeDownAction.OFF) {
                RecentsSwipeDownActions.perform(recentsView, taskView, actionToRun)
            }
        }

        private fun updatePull(taskView: TaskView, distancePx: Float) {
            taskView.upboxSwipeDownPullY =
                RecentsSwipeDownPolicy.dampedPullPx(distancePx, maxPullPx)
        }

        private fun snapBack(taskView: TaskView) {
            cancelSnap()
            val start = taskView.upboxSwipeDownPullY
            if (start == 0f) return
            val animator = ValueAnimator.ofFloat(start, 0f).apply {
                duration = 150L
                interpolator = DecelerateInterpolator()
                addUpdateListener { animation ->
                    taskView.upboxSwipeDownPullY = animation.animatedValue as Float
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        if (snapAnimator === animation) snapAnimator = null
                        taskView.upboxSwipeDownPullY = 0f
                    }
                })
            }
            snapAnimator = animator
            animator.start()
        }

        private fun cancelSnap() {
            snapAnimator?.cancel()
            snapAnimator = null
        }
    }
}
