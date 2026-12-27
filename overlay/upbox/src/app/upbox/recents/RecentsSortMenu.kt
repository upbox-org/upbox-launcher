package app.upbox.recents

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.CheckedTextView
import android.widget.LinearLayout
import android.widget.PopupWindow
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.view.ViewCompat
import app.upbox.recents.model.RecentsSortOrder
import com.android.launcher3.R

/** Full name for menus, settings and screen readers. */
@get:StringRes
internal val RecentsSortOrder.nameRes: Int
    get() = when (this) {
        RecentsSortOrder.RECENT -> R.string.upbox_recents_sort_recent
        RecentsSortOrder.ALPHA_ASC -> R.string.upbox_recents_sort_alpha
        RecentsSortOrder.LOCKED_FIRST -> R.string.upbox_recents_sort_locked
    }

/** Short name for the narrow sort chip. */
@get:StringRes
internal val RecentsSortOrder.shortNameRes: Int
    get() = when (this) {
        RecentsSortOrder.RECENT -> R.string.upbox_recents_sort_recent
        RecentsSortOrder.ALPHA_ASC -> R.string.upbox_recents_sort_alpha_short
        RecentsSortOrder.LOCKED_FIRST -> R.string.upbox_recents_sort_locked_short
    }

@get:DrawableRes
private val RecentsSortOrder.iconRes: Int
    get() = when (this) {
        RecentsSortOrder.RECENT -> R.drawable.pixelart_clock
        RecentsSortOrder.ALPHA_ASC -> R.drawable.pixelart_text_start_a
        RecentsSortOrder.LOCKED_FIRST -> R.drawable.pixelart_lock
    }

/**
 * Small menu below the sort chip: the three orders with a check mark on the
 * current one. Back or a tap outside closes only the menu.
 */
internal class RecentsSortMenu(
    private val context: Context,
    private val onChosen: (RecentsSortOrder) -> Unit,
) {
    private val density = context.resources.displayMetrics.density
    private var popup: PopupWindow? = null

    val isShowing: Boolean
        get() = popup != null

    fun show(anchor: View, current: RecentsSortOrder) {
        dismiss()
        if (!anchor.isAttachedToWindow) return
        val rows = createRows(current)
        // Without a direction a detached view measures its rows without their start icons.
        rows.layoutDirection = anchor.layoutDirection
        rows.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        // Only a known width lets the menu end below the end of the chip.
        val menu = PopupWindow(
            rows,
            rows.measuredWidth.coerceAtMost(context.resources.displayMetrics.widthPixels),
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true,
        )
        menu.inputMethodMode = PopupWindow.INPUT_METHOD_NOT_NEEDED
        menu.elevation = dp(8f).toFloat()
        menu.setBackgroundDrawable(
            GradientDrawable().apply {
                setColor(Color.rgb(28, 28, 32))
                cornerRadius = dp(CORNER_DP).toFloat()
                setStroke(dp(1f), 0x24FFFFFF)
            },
        )
        menu.setOnDismissListener { if (popup === menu) popup = null }
        // The window of the chip can go away between the tap and this call.
        popup = menu.takeIf {
            runCatching { it.showAsDropDown(anchor, 0, dp(8f), Gravity.END) }.isSuccess
        }
    }

    fun dismiss() {
        val menu = popup ?: return
        popup = null
        runCatching { menu.dismiss() }
    }

    private fun createRows(current: RecentsSortOrder): View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(6f), 0, dp(6f))
        ViewCompat.setAccessibilityPaneTitle(
            this,
            context.getString(R.string.upbox_recents_sort_menu),
        )
        for (order in RecentsSortOrder.entries) {
            addView(
                createRow(order, checked = order == current),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48f)),
            )
        }
    }

    private fun createRow(order: RecentsSortOrder, checked: Boolean): View =
        CheckedTextView(context).apply {
            setText(order.nameRes)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            gravity = Gravity.CENTER_VERTICAL
            minWidth = dp(200f)
            maxLines = 1
            setPaddingRelative(dp(16f), 0, dp(16f), 0)
            compoundDrawablePadding = dp(14f)
            compoundDrawableTintList = ColorStateList.valueOf(Color.argb(200, 255, 255, 255))
            setCompoundDrawablesRelative(icon(order.iconRes), null, null, null)
            isChecked = checked
            if (checked) {
                checkMarkDrawable = icon(R.drawable.pixelart_check)
                checkMarkTintList = ColorStateList.valueOf(Color.rgb(140, 180, 255))
            }
            background = RippleDrawable(
                ColorStateList.valueOf(Color.argb(50, 255, 255, 255)),
                null,
                ColorDrawable(Color.WHITE),
            )
            setOnClickListener {
                dismiss()
                onChosen(order)
            }
        }

    private fun icon(@DrawableRes res: Int) = context.getDrawable(res)?.mutate()?.apply {
        setBounds(0, 0, dp(20f), dp(20f))
    }

    private fun dp(value: Float): Int = (value * density + 0.5f).toInt().coerceAtLeast(1)

    private companion object {
        const val CORNER_DP = 20f
    }
}
