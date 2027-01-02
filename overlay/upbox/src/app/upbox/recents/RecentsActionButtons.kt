package app.upbox.recents

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextView
import app.upbox.recents.model.RecentsActionButtonLayoutPolicy
import app.lawnchair.overview.LawnchairOverviewActionsView
import app.upbox.recents.model.RecentsActionButtonPolicy
import com.android.launcher3.R
import com.android.quickstep.util.LayoutUtils
import com.android.quickstep.views.OverviewActionsView
import com.android.quickstep.views.RecentsView
import com.android.quickstep.views.TaskView
import com.android.quickstep.views.UpboxRecentsViewHooks
import java.lang.ref.WeakReference
import java.util.WeakHashMap

/**
 * Recents action buttons: which card they work with, their layout and when each one is enabled.
 *
 * The buttons belong to the card Recents shows or scrolls to, see
 * [UpboxRecentsViewHooks.getActionCard]. Upstream gives them to every card that reports itself as
 * the central one. Each card does that from its own background flow, so the card that just left
 * could report last, and the buttons then stayed with it.
 */
object RecentsActionButtons {
    private val links = WeakHashMap<OverviewActionsView<*>, Link>()

    /** One Recents view with its buttons, and the card that has them. Main thread only. */
    private class Link(view: RecentsView<*, *>) {
        val viewRef = WeakReference(view)
        var cardRef = WeakReference<TaskView>(null)
        var taskId: Int? = null

        fun remember(card: TaskView?) {
            cardRef = WeakReference(card)
            taskId = taskIdOf(card)
        }

        // Cards are recycled, so the same view can show another app later.
        fun has(card: TaskView?) = cardRef.get() === card && taskId == taskIdOf(card)
    }

    @JvmStatic
    fun attach(view: RecentsView<*, *>, actionsView: OverviewActionsView<*>) {
        if (links[actionsView]?.viewRef?.get() !== view) links[actionsView] = Link(view)
    }

    /**
     * Whether [taskView] may connect itself to the buttons. Any other card than the right one gives
     * them back, because upstream has already connected it by then.
     */
    @JvmStatic
    fun takeButtons(actionsView: OverviewActionsView<*>, taskView: TaskView): Boolean {
        val link = links[actionsView] ?: return true
        val view = link.viewRef.get() ?: return true
        val card = UpboxRecentsViewHooks.getActionCard(view)
        if (card === taskView) {
            link.remember(card)
            return true
        }
        connect(link, actionsView, card)
        return false
    }

    /** Connects the buttons as soon as open Recents shows or scrolls to another card. */
    @JvmStatic
    fun follow(view: RecentsView<*, *>) {
        for ((actionsView, link) in links.entries.toList()) {
            if (link.viewRef.get() !== view || !UpboxRecentsViewHooks.isInOverview(view)) continue
            val card = UpboxRecentsViewHooks.getActionCard(view)
            if (!link.has(card)) connect(link, actionsView, card)
        }
    }

    /** Connects the buttons right before one of them runs, whatever was connected until then. */
    @JvmStatic
    fun beforeAction(host: View) {
        val link = links[host] ?: return
        val view = link.viewRef.get() ?: return
        connect(link, host as OverviewActionsView<*>, UpboxRecentsViewHooks.getActionCard(view))
    }

    /** The Lock button: locks or unlocks the card that has the buttons. */
    @JvmStatic
    fun toggleLock(host: LawnchairOverviewActionsView) {
        val card = links[host]?.cardRef?.get() ?: return
        RecentsCardLock.toggle(host.context.applicationContext, card)?.let(host::updateLockAction)
    }

    private fun connect(link: Link, actionsView: OverviewActionsView<*>, card: TaskView?) {
        link.remember(card)
        val container = card?.firstTaskContainer
        if (container == null) {
            actionsView.setCallbacks(null)
            return
        }
        val overlay = container.overlay
        // A card that was not at rest yet has dropped its picture from the overlay.
        overlay.setThumbnailState(container.thumbnailData)
        overlay.initOverlay(
            container.task,
            container.thumbnail,
            container.thumbnailPosition?.matrix ?: Matrix(),
            overlay.isThumbnailRotationDifferentFromTask,
        )
        if (card.taskContainers.size > 1 && actionsView is LawnchairOverviewActionsView) {
            val context = actionsView.context.applicationContext
            actionsView.updateLockAction(RecentsCardLock.isLocked(context, card))
        }
    }

    private fun taskIdOf(card: TaskView?): Int? = card?.firstTaskContainer?.task?.key?.id

    private val SECONDARY_ACTION_IDS = setOf(
        R.id.action_screenshot,
        R.id.action_share,
        R.id.action_locked,
        R.id.action_clear_all,
    )

    @JvmStatic
    fun applyEnabled(view: OverviewActionsView<*>, hasFocusedTask: Boolean) {
        val hasTasks = (view.getHiddenFlags() and
            (OverviewActionsView.HIDDEN_NO_TASKS or OverviewActionsView.HIDDEN_NO_RECENTS)) == 0
        applyEnabled(view, disabledFlags(view), hasFocusedTask, hasTasks)
    }

    /** The picture flags of the card that has the buttons. Any card may have set those of [view]. */
    private fun disabledFlags(view: OverviewActionsView<*>): Int {
        val card = links[view]?.cardRef?.get() ?: return view.getDisabledFlags()
        return RecentsActionButtonPolicy.forFocusedTask(
            disabledFlags = view.getDisabledFlags(),
            hasThumbnail = card.taskContainers.all { it.thumbnail != null },
            rotated = card.firstTaskContainer?.overlay?.isThumbnailRotationDifferentFromTask == true,
            settled = false,
        )
    }

    @JvmStatic
    fun applyEnabled(
        root: View,
        disabledFlags: Int,
        hasFocusedTask: Boolean,
        hasTasks: Boolean,
    ) {
        LayoutUtils.setViewEnabled(root, true)
        val quickEnabled = RecentsActionButtonPolicy.isThumbnailActionEnabled(disabledFlags)
        for (id in intArrayOf(
            R.id.action_screenshot,
            R.id.action_share,
            R.id.action_lens,
            R.id.action_split,
            R.id.action_save_app_pair,
        )) {
            root.findViewById<View>(id)?.isEnabled = quickEnabled
        }
        root.findViewById<View>(R.id.action_locked)?.isEnabled =
            RecentsActionButtonPolicy.isLockEnabled(hasFocusedTask)
        root.findViewById<View>(R.id.action_clear_all)?.isEnabled =
            RecentsActionButtonPolicy.isClearAllEnabled(hasTasks)
    }

    @JvmStatic
    fun layout(container: LinearLayout, buttons: List<View>, density: Float) {
        container.removeAllViews()
        if (buttons.isEmpty()) return
        buttons.forEach { it.visibility = View.VISIBLE }
        if (buttons.size >= 4) {
            layoutCompact(container, buttons, density)
        } else {
            layoutSpaced(container, buttons, density)
        }
    }

    private fun layoutCompact(container: LinearLayout, buttons: List<View>, density: Float) {
        container.gravity = Gravity.CENTER_VERTICAL
        val outer = RecentsActionButtonLayoutPolicy.compactOuterPaddingPx(density)
        val halfGap = RecentsActionButtonLayoutPolicy.compactHalfGapPx(density)
        val drawablePadding = RecentsActionButtonLayoutPolicy.compactDrawablePaddingPx(density)
        val innerPadding = dp(density, 2)
        container.setPadding(outer, 0, outer, 0)
        container.clipToPadding = false
        buttons.forEach { view ->
            (view as? TextView)?.apply {
                setSingleLine(false)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setTextSize(
                    TypedValue.COMPLEX_UNIT_SP,
                    RecentsActionButtonLayoutPolicy.COMPACT_BUTTON_TEXT_SP,
                )
                compoundDrawablePadding = drawablePadding
                setPadding(innerPadding, paddingTop, innerPadding, paddingBottom)
                gravity = Gravity.CENTER
                textAlignment = View.TEXT_ALIGNMENT_CENTER
                includeFontPadding = false
            }
            val lp = LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f,
            ).apply {
                leftMargin = halfGap
                rightMargin = halfGap
            }
            container.addView(view, lp)
            applyCornerHint(view, density)
        }
    }

    private fun layoutSpaced(container: LinearLayout, buttons: List<View>, density: Float) {
        container.gravity = Gravity.CENTER_VERTICAL
        val padding = dp(density, 16)
        val drawablePadding = dp(density, 8)
        val outer = RecentsActionButtonLayoutPolicy.spacedOuterPaddingPx(density)
        container.setPadding(outer, 0, outer, 0)
        container.clipToPadding = false
        container.addView(space(container))
        buttons.forEach { view ->
            (view as? TextView)?.apply {
                setSingleLine(true)
                maxLines = 1
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                compoundDrawablePadding = drawablePadding
                setPadding(padding, paddingTop, padding, paddingBottom)
                gravity = Gravity.CENTER
                textAlignment = View.TEXT_ALIGNMENT_CENTER
                includeFontPadding = false
            }
            container.addView(
                view,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ),
            )
            applyCornerHint(view, density)
            container.addView(space(container))
        }
    }

    private fun applyCornerHint(view: View, density: Float) {
        if (view.id !in SECONDARY_ACTION_IDS) return
        val color = (view as? TextView)?.currentTextColor ?: Color.WHITE
        val size = dp(density, 3.5f).coerceAtLeast(1)
        val rightInset = dp(density, 10)
        val bottomInset = dp(density, 7)
        view.foreground = CornerHintDrawable(color, size, rightInset, bottomInset)
    }

    private fun space(container: LinearLayout): View =
        Space(container.context).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1).apply { weight = 1f }
        }

    private fun dp(density: Float, value: Int): Int =
        (value * density + 0.5f).toInt()

    private fun dp(density: Float, value: Float): Int =
        (value * density + 0.5f).toInt()

    /** Tiny low-opacity bottom-right triangle drawn as a foreground without layout impact. */
    private class CornerHintDrawable(
        color: Int,
        private val sizePx: Int,
        private val rightInsetPx: Int,
        private val bottomInsetPx: Int,
    ) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            alpha = BASE_ALPHA
        }
        private val path = Path()

        override fun draw(canvas: Canvas) {
            val bounds = bounds
            if (bounds.isEmpty) return
            val right = bounds.right - rightInsetPx
            val bottom = bounds.bottom - bottomInsetPx
            val left = right - sizePx
            val top = bottom - sizePx
            path.reset()
            path.moveTo(left.toFloat(), bottom.toFloat())
            path.lineTo(right.toFloat(), bottom.toFloat())
            path.lineTo(right.toFloat(), top.toFloat())
            path.close()
            canvas.drawPath(path, paint)
        }

        override fun setAlpha(alpha: Int) {
            paint.alpha = BASE_ALPHA * alpha.coerceIn(0, 255) / 255
            invalidateSelf()
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            paint.colorFilter = colorFilter
            invalidateSelf()
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

        companion object {
            private const val BASE_ALPHA = 84
        }
    }
}
