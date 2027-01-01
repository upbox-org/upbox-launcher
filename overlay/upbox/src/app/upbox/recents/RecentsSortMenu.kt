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
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import app.upbox.recents.model.RecentsSortKey
import app.upbox.recents.model.RecentsSortOrder
import com.android.launcher3.R

/** Full name for menus, settings and screen readers. */
@get:StringRes
internal val RecentsSortOrder.nameRes: Int
    get() = when (this) {
        RecentsSortOrder.RECENT -> R.string.upbox_recents_sort_recent
        RecentsSortOrder.OLDEST_FIRST -> R.string.upbox_recents_sort_oldest
        RecentsSortOrder.ALPHA_ASC -> R.string.upbox_recents_sort_alpha
        RecentsSortOrder.ALPHA_DESC -> R.string.upbox_recents_sort_alpha_desc
        RecentsSortOrder.LOCKED_FIRST -> R.string.upbox_recents_sort_locked
        RecentsSortOrder.LOCKED_LAST -> R.string.upbox_recents_sort_locked_last
    }

/** Short name for the narrow sort chip. */
@get:StringRes
internal val RecentsSortOrder.shortNameRes: Int
    get() = when (this) {
        RecentsSortOrder.RECENT -> R.string.upbox_recents_sort_recent_short
        RecentsSortOrder.OLDEST_FIRST -> R.string.upbox_recents_sort_oldest_short
        RecentsSortOrder.ALPHA_ASC -> R.string.upbox_recents_sort_alpha_short
        RecentsSortOrder.ALPHA_DESC -> R.string.upbox_recents_sort_alpha_desc_short
        RecentsSortOrder.LOCKED_FIRST,
        RecentsSortOrder.LOCKED_LAST,
        -> R.string.upbox_recents_sort_locked_short
    }

/** The direction on the sort chip, which the short name alone does not always tell. */
@get:DrawableRes
internal val RecentsSortOrder.chipIconRes: Int
    get() = if (isReversed) {
        R.drawable.pixelart_arrow_up_narrow_wide
    } else {
        R.drawable.pixelart_arrow_down_wide_narrow
    }

@get:DrawableRes
private val RecentsSortKey.iconRes: Int
    get() = when (this) {
        RecentsSortKey.RECENCY -> R.drawable.pixelart_clock
        RecentsSortKey.NAME -> R.drawable.pixelart_text_start_a
        RecentsSortKey.LOCK -> R.drawable.pixelart_lock
    }

/**
 * Small menu below the sort chip with one row for each [RecentsSortKey]. The current one has an
 * arrow for its direction. A tap on it reverses the order and keeps the menu open, a tap on
 * another row picks that one. Back or a tap outside closes only the menu.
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
        val rows = createRows(current.key)
        // Without a direction a detached view measures its rows without their start icons.
        rows.layoutDirection = anchor.layoutDirection
        // Only a known width lets the menu end below the end of the chip. The longer name of the
        // two directions sets it, so that reversing the order does not change the size.
        val width = listOf(current.reversed, current).maxOf { order ->
            bindRows(rows, order)
            rows.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
            rows.measuredWidth
        }
        val menu = PopupWindow(
            rows,
            width.coerceAtMost(context.resources.displayMetrics.widthPixels),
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

    private fun createRows(currentKey: RecentsSortKey) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(6f), 0, dp(6f))
        ViewCompat.setAccessibilityPaneTitle(
            this,
            context.getString(R.string.upbox_recents_sort_menu),
        )
        for (key in RecentsSortKey.entries) {
            addView(
                createRow(isCurrent = key == currentKey),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48f)),
            )
        }
    }

    private fun createRow(isCurrent: Boolean) = TextView(context).apply {
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        gravity = Gravity.CENTER_VERTICAL
        minWidth = dp(200f)
        maxLines = 1
        setPaddingRelative(dp(16f), 0, dp(16f), 0)
        compoundDrawablePadding = dp(14f)
        background = RippleDrawable(
            ColorStateList.valueOf(Color.argb(50, 255, 255, 255)),
            null,
            ColorDrawable(Color.WHITE),
        )
        if (!isCurrent) return@apply
        isSelected = true
        ViewCompat.replaceAccessibilityAction(
            this,
            AccessibilityActionCompat.ACTION_CLICK,
            context.getString(R.string.upbox_recents_sort_reverse),
            null,
        )
        // The row stays under the finger when its order is reversed, so its new name is read out.
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }

    private fun bindRows(rows: LinearLayout, current: RecentsSortOrder) {
        RecentsSortOrder.menuRows(current).forEachIndexed { index, order ->
            val isCurrent = order == current
            val row = rows.getChildAt(index) as TextView
            row.setText(order.nameRes)
            row.setCompoundDrawablesRelative(
                icon(order.key.iconRes, Color.argb(200, 255, 255, 255)),
                null,
                if (isCurrent) icon(order.arrowRes, Color.rgb(140, 180, 255)) else null,
                null,
            )
            row.setOnClickListener {
                if (isCurrent) bindRows(rows, order.reversed) else dismiss()
                onChosen(if (isCurrent) order.reversed else order)
            }
        }
    }

    private fun icon(@DrawableRes res: Int, color: Int) =
        context.getDrawable(res)?.mutate()?.apply {
            setTint(color)
            setBounds(0, 0, dp(20f), dp(20f))
        }

    private fun dp(value: Float): Int = (value * density + 0.5f).toInt().coerceAtLeast(1)

    private companion object {
        const val CORNER_DP = 20f

        val RecentsSortOrder.arrowRes: Int
            @DrawableRes get() =
                if (isReversed) R.drawable.pixelart_arrow_up else R.drawable.pixelart_arrow_down
    }
}
