package app.upbox.recents

import android.content.Context
import app.lawnchair.util.getPrefsIfUnlocked
import app.upbox.recents.model.RecentsCornerRadiusPolicy
import com.android.launcher3.util.Themes

/** Reads the live Recents corner radius preference for task cards and window transitions. */
object RecentsCornerRadius {
    @JvmStatic
    fun taskCardRadius(context: Context, overrideDimensionPx: Float): Float =
        taskCardRadius(context, overrideDimensionPx, Themes.getDialogCornerRadius(context))

    @JvmStatic
    fun taskCardRadius(
        context: Context,
        overrideDimensionPx: Float,
        dialogRadiusPx: Float,
    ): Float {
        val prefs = getPrefsIfUnlocked(context)
        val customEnabled = prefs?.overrideWindowCornerRadius?.get() == true
        val customRadiusPx = prefs?.windowCornerRadius?.get() ?: 0
        return RecentsCornerRadiusPolicy.taskCardRadius(
            customEnabled = customEnabled,
            customRadiusPx = customRadiusPx,
            overrideDimensionPx = overrideDimensionPx,
            dialogRadiusPx = dialogRadiusPx,
        )
    }

    @JvmStatic
    fun windowRadius(
        context: Context,
        systemRadiusPx: Float = 0f,
    ): Float {
        val prefs = getPrefsIfUnlocked(context)
        return RecentsCornerRadiusPolicy.windowRadius(
            customEnabled = prefs?.overrideWindowCornerRadius?.get() == true,
            customRadiusPx = prefs?.windowCornerRadius?.get() ?: 0,
            systemRadiusPx = systemRadiusPx,
        )
    }
}
