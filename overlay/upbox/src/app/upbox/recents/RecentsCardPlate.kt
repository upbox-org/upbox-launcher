package app.upbox.recents

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewParent
import androidx.core.view.doOnPreDraw
import app.upbox.recents.model.RecentsThumbnailPolicy
import com.android.launcher3.R
import com.android.launcher3.util.Themes
import com.android.quickstep.RecentsModel
import com.android.quickstep.views.TaskContainer
import com.android.quickstep.views.TaskView

/**
 * Opaque plate with the app icon for a card without a picture, so it never looks like a hole.
 *
 * It is the background of the thumbnail view. Upstream sets that background anew with every state,
 * so the plate goes away by itself as soon as there is a picture or the live app.
 */
object RecentsCardPlate {
    /** Upstream does not report a card that never gets any data, so look once more after the first frames. */
    private const val SECOND_LOOK_MS = 120L

    /** Most pictures arrive earlier. The icon would only flash up for them. */
    private const val ICON_DELAY_MS = 200L

    @JvmStatic
    fun onBind(taskView: TaskView) {
        containersOf(taskView).forEach { container ->
            val view = container.snapshotView
            // Only now Recents knows which card shows the live app. Without this look a new card is a
            // hole until its data is there, on a busy phone for half a second.
            view.doOnPreDraw { update(view) }
            view.postDelayed({ if (view.isAttachedToWindow) update(view) }, SECOND_LOOK_MS)
        }
    }

    /** Shows the plate if the card has neither a picture nor the live app. */
    @JvmStatic
    fun update(thumbnailView: View) {
        val container = emptyContainerOf(thumbnailView) ?: return
        val color = RecentsThumbnailPolicy.plateColor(
            container.task.colorBackground,
            Themes.getAttrColor(thumbnailView.context, android.R.attr.colorBackground),
        )
        thumbnailView.setBackgroundColor(color)
        thumbnailView.postDelayed({ addIcon(thumbnailView, container, color) }, ICON_DELAY_MS)
    }

    private fun addIcon(thumbnailView: View, container: TaskContainer, color: Int) {
        if (emptyContainerOf(thumbnailView) !== container) return
        val icon = container.task.icon
        if (icon != null) {
            thumbnailView.background = withIcon(thumbnailView, color, icon)
            return
        }
        RecentsModel.INSTANCE.get(thumbnailView.context).iconCache
            .getIconInBackground(container.task) { loaded, _, _ ->
                if (emptyContainerOf(thumbnailView) === container) {
                    thumbnailView.background = withIcon(thumbnailView, color, loaded)
                }
            }
    }

    /** The task of a card that needs the plate and does not have it with the icon yet. */
    private fun emptyContainerOf(thumbnailView: View): TaskContainer? {
        val taskView = parentCard(thumbnailView) ?: return null
        val background = thumbnailView.background
        if (background is LayerDrawable) return null
        val needsPlate = RecentsThumbnailPolicy.needsPlate(
            snapshotShown = isShown(thumbnailView, R.id.task_thumbnail),
            liveTileShown = isShown(thumbnailView, R.id.task_thumbnail_live_tile),
            backgroundKnown = background is ColorDrawable && Color.alpha(background.color) != 0,
            runningTask = taskView.isRunningTask,
        )
        if (!needsPlate) return null
        return containersOf(taskView).firstOrNull { it.snapshotView === thumbnailView }
    }

    private fun withIcon(view: View, color: Int, icon: Drawable): Drawable {
        val size = view.resources.getDimensionPixelSize(R.dimen.task_thumbnail_splash_icon_size)
        val copy = icon.constantState?.newDrawable()?.mutate() ?: icon
        return LayerDrawable(arrayOf(ColorDrawable(color), copy)).apply {
            setLayerSize(1, size, size)
            setLayerGravity(1, Gravity.CENTER)
        }
    }

    private fun isShown(thumbnailView: View, id: Int): Boolean =
        thumbnailView.findViewById<View>(id)?.visibility == View.VISIBLE

    private fun parentCard(view: View): TaskView? {
        var parent: ViewParent? = view.parent
        while (parent != null && parent !is TaskView) parent = parent.parent
        return parent as TaskView?
    }

    private fun containersOf(taskView: TaskView): List<TaskContainer> =
        runCatching { taskView.taskContainers }.getOrDefault(emptyList())
}
