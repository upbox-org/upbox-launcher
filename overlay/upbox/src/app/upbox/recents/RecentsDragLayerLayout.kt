package app.upbox.recents

import android.graphics.Rect
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import app.upbox.recents.model.RecentsContentRotation
import com.android.launcher3.InsettableFrameLayout
import com.android.launcher3.views.BaseDragLayer

/**
 * Builds layout params accepted by Launcher's drag layers without losing
 * gravity or inset handling.
 *
 * BaseDragLayer.checkLayoutParams only accepts BaseDragLayer.LayoutParams and
 * its copy constructor drops gravity from a plain FrameLayout.LayoutParams or
 * InsettableFrameLayout.LayoutParams. Creating the matching subtype up front
 * keeps Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL and ignoreInsets intact.
 */
internal object RecentsDragLayerLayout {
    fun create(
        parent: ViewGroup,
        width: Int,
        height: Int,
        gravity: Int = Gravity.TOP or Gravity.CENTER_HORIZONTAL,
        ignoreInsets: Boolean = true,
    ): FrameLayout.LayoutParams {
        val lp: FrameLayout.LayoutParams = if (parent is BaseDragLayer<*>) {
            BaseDragLayer.LayoutParams(width, height)
        } else {
            InsettableFrameLayout.LayoutParams(width, height)
        }
        lp.gravity = gravity
        if (lp is InsettableFrameLayout.LayoutParams) {
            lp.ignoreInsets = ignoreInsets
        }
        return lp
    }

    /**
     * Places one bar in the drag layer. Natural content keeps [gravity] and
     * [margins]. Rotated content turns the bar upright for the user and centers
     * it on [centerXPx], the launcher coordinate of its band on the display.
     */
    fun placeBar(
        bar: View,
        gravity: Int,
        margins: Rect,
        rotation: RecentsContentRotation,
        centerXPx: Float,
    ) {
        val lp = bar.layoutParams as? FrameLayout.LayoutParams ?: return
        val rotated = rotation.isRotated
        val nextGravity = if (rotated) Gravity.CENTER else gravity
        val next = if (rotated) Rect() else margins
        if (lp.gravity != nextGravity ||
            lp.leftMargin != next.left || lp.topMargin != next.top ||
            lp.rightMargin != next.right || lp.bottomMargin != next.bottom
        ) {
            lp.gravity = nextGravity
            lp.setMargins(next.left, next.top, next.right, next.bottom)
            bar.layoutParams = lp
        }
        val parentWidth = (bar.parent as? View)?.width ?: 0
        bar.rotation = rotation.degrees
        bar.translationX = if (rotated && parentWidth > 0) centerXPx - parentWidth / 2f else 0f
    }
}
