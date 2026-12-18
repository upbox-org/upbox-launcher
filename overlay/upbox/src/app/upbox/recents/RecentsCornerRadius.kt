package app.upbox.recents

import android.content.Context
import app.lawnchair.util.getPrefsIfUnlocked
import app.upbox.recents.model.RecentsCornerRadiusPolicy

/** Reads the live Recents corner radius preference for task card drawing. */
object RecentsCornerRadius {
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
}
