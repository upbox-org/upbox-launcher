package app.upbox.recents

import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextView
import app.upbox.recents.model.RecentsActionButtonPolicy
import com.android.launcher3.R
import com.android.quickstep.util.LayoutUtils

/** Shared Recents action-button layout and per-button enablement helpers. */
object RecentsActionButtons {
    private const val COMPACT_BUTTON_COUNT = 4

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
        if (buttons.size >= COMPACT_BUTTON_COUNT) {
            layoutCompact(container, buttons, density)
        } else {
            layoutSpaced(container, buttons, density)
        }
    }

    private fun layoutCompact(container: LinearLayout, buttons: List<View>, density: Float) {
        container.gravity = Gravity.CENTER_VERTICAL
        val padding = dp(density, 2)
        val drawablePadding = dp(density, 2)
        buttons.forEach { view ->
            (view as? TextView)?.apply {
                setSingleLine(false)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                compoundDrawablePadding = drawablePadding
                setPadding(padding, paddingTop, padding, paddingBottom)
                gravity = Gravity.CENTER
                includeFontPadding = false
            }
            container.addView(
                view,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
        }
    }

    private fun layoutSpaced(container: LinearLayout, buttons: List<View>, density: Float) {
        container.gravity = Gravity.CENTER_VERTICAL
        val padding = dp(density, 16)
        val drawablePadding = dp(density, 8)
        container.addView(space(container))
        buttons.forEach { view ->
            (view as? TextView)?.apply {
                setSingleLine(true)
                maxLines = 1
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                compoundDrawablePadding = drawablePadding
                setPadding(padding, paddingTop, padding, paddingBottom)
                gravity = Gravity.CENTER
                includeFontPadding = false
            }
            container.addView(
                view,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ),
            )
            container.addView(space(container))
        }
    }

    private fun space(container: LinearLayout): View =
        Space(container.context).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1).apply { weight = 1f }
        }

    private fun dp(density: Float, value: Int): Int =
        (value * density + 0.5f).toInt()
}
