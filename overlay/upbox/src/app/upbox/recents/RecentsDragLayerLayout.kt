package app.upbox.recents

import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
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
}
