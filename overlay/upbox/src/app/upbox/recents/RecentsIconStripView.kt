package app.upbox.recents

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import app.upbox.recents.model.RecentsContentRotation
import app.upbox.recents.model.RecentsIconStripBadgePolicy
import app.upbox.recents.model.RecentsIconStripItem
import app.upbox.recents.model.RecentsIconStripPolicy
import app.upbox.recents.model.RecentsRotatedChromePolicy
import com.android.launcher3.Insettable
import com.android.launcher3.util.CancellableTask
import com.android.quickstep.RecentsModel
import com.android.quickstep.views.TaskContainer
import com.android.quickstep.views.TaskView

/**
 * Slim, horizontally scrollable rounded pill showing one crisp icon per open
 * Recents task. RecyclerView holders are recycled and icon loads cancelled
 * when a row is rebound or detached.
 */
class RecentsIconStripView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : RecyclerView(context, attrs, defStyleAttr), Insettable {

    /** One icon entry tied to the task/card it represents. */
    data class Entry(
        val item: RecentsIconStripItem,
        val container: TaskContainer,
    ) {
        val taskView: TaskView get() = container.taskView
    }

    private val density = resources.displayMetrics.density
    private val itemSizePx = RecentsIconStripPolicy.itemSizePx(density)
    private val itemGapPx = RecentsIconStripPolicy.itemGapPx(density)
    private val iconSizePx = RecentsIconStripPolicy.itemIconPx(density)

    private val systemInsets = Rect()
    private var contentRotation = RecentsContentRotation.NATURAL
    private var rotatedCenterXPx = 0f
    private var entries: List<Entry> = emptyList()
    private var onEntryClick: (Entry) -> Unit = {}
    private var onEntryLongClick: (Entry, View) -> Unit = { _, _ -> }
    private var pendingCenterIndex = -1
    private var pendingCenterSmooth = false
    var onInsetsChanged: (() -> Unit)? = null

    private val stripAdapter = IconStripAdapter()

    init {
        // Items are ordered from screen left to right by the policy; an LTR list keeps the
        // adapter index, the visible order and the TalkBack order identical in RTL languages.
        layoutDirection = View.LAYOUT_DIRECTION_LTR
        layoutManager = LinearLayoutManager(context, HORIZONTAL, false)
        adapter = stripAdapter
        overScrollMode = OVER_SCROLL_NEVER
        setHasFixedSize(true)
        clipToOutline = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        val horizontalPadding = RecentsIconStripPolicy.horizontalPaddingPx(density)
        val verticalPadding = RecentsIconStripPolicy.verticalPaddingPx(density)
        setPadding(horizontalPadding, verticalPadding, horizontalPadding, verticalPadding)
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = RecentsIconStripPolicy.heightPx(density) / 2f
            setColor(Color.argb(210, 26, 26, 28))
            setStroke(dp(1f).coerceAtLeast(1), Color.argb(36, 255, 255, 255))
        }
        elevation = dp(2f).toFloat()
        addItemDecoration(object : ItemDecoration() {
            override fun getItemOffsets(
                outRect: Rect,
                view: View,
                parent: RecyclerView,
                state: State,
            ) {
                val position = parent.getChildAdapterPosition(view)
                if (position >= 0 && position < entries.size - 1) {
                    outRect.right = itemGapPx
                }
            }
        })
        visibility = View.GONE
        alpha = 0f
    }

    override fun setInsets(insets: Rect) {
        systemInsets.set(insets)
        applyPlacement()
        onInsetsChanged?.invoke()
    }

    /** Moves the strip to the lower display edge while the content is rotated. */
    fun setContentRotation(next: RecentsContentRotation, centerXPx: Float) {
        contentRotation = next
        rotatedCenterXPx = centerXPx
        applyPlacement()
    }

    private fun applyPlacement() {
        RecentsDragLayerLayout.placeBar(
            bar = this,
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
            margins = Rect(
                RecentsRotatedChromePolicy.centeringMarginPx(systemInsets.left),
                0,
                RecentsRotatedChromePolicy.centeringMarginPx(systemInsets.right),
                RecentsIconStripPolicy.bottomMarginPx(density, systemInsets.bottom),
            ),
            rotation = contentRotation,
            centerXPx = rotatedCenterXPx,
        )
    }

    /** Space along the strip: the launcher height once the content is rotated. */
    fun availableWidthPx(): Int {
        if (contentRotation.isRotated) {
            val parentHeight = (parent as? View)?.height ?: resources.displayMetrics.heightPixels
            return (parentHeight - systemInsets.top - systemInsets.bottom).coerceAtLeast(0)
        }
        val parentWidth = (parent as? View)?.width ?: resources.displayMetrics.widthPixels
        return (parentWidth - systemInsets.left - systemInsets.right).coerceAtLeast(0)
    }

    fun submit(
        newEntries: List<Entry>,
        onEntryClick: (Entry) -> Unit,
        onEntryLongClick: (Entry, View) -> Unit,
    ) {
        entries = newEntries
        this.onEntryClick = onEntryClick
        this.onEntryLongClick = onEntryLongClick
        stripAdapter.notifyDataSetChanged()
    }

    fun clear() {
        entries = emptyList()
        pendingCenterIndex = -1
        cancelChildIconRequests()
        stripAdapter.notifyDataSetChanged()
    }

    fun setInteractive(interactive: Boolean) {
        isClickable = interactive
        isFocusable = interactive
        for (index in 0 until childCount) {
            getChildAt(index)?.let { child ->
                child.isEnabled = interactive
                child.isClickable = interactive
            }
        }
        importantForAccessibility = if (interactive) {
            IMPORTANT_FOR_ACCESSIBILITY_AUTO
        } else {
            IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
    }

    fun centerOn(index: Int, smooth: Boolean) {
        if (index < 0 || entries.isEmpty()) return
        pendingCenterIndex = index
        pendingCenterSmooth = smooth
        post { performPendingCenter() }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        if (pendingCenterIndex >= 0) {
            post { performPendingCenter() }
        }
    }

    override fun onDetachedFromWindow() {
        cancelChildIconRequests()
        super.onDetachedFromWindow()
    }

    private fun cancelChildIconRequests() {
        for (index in 0 until childCount) {
            val holder = getChildAt(index)?.let { getChildViewHolder(it) as? StripHolder }
            holder?.cancelIconRequest()
        }
    }

    private fun performPendingCenter() {
        val index = pendingCenterIndex
        if (index < 0 || width <= 0 || entries.isEmpty()) return
        pendingCenterIndex = -1
        val target = RecentsIconStripPolicy.centerScrollX(
            index = index,
            itemCount = entries.size,
            stripWidthPx = width,
            density = density,
        )
        val delta = target - computeHorizontalScrollOffset()
        if (delta == 0) return
        if (pendingCenterSmooth) {
            smoothScrollBy(delta, 0)
        } else {
            scrollTo(target, 0)
        }
    }

    private inner class IconStripAdapter : Adapter<StripHolder>() {
        override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): StripHolder {
            val itemView = FrameLayout(parent.context).apply {
                layoutParams = LayoutParams(itemSizePx, itemSizePx)
                isClickable = true
                isFocusable = true
                isLongClickable = true
                clipToOutline = true
                foreground = RippleDrawable(
                    ColorStateList.valueOf(Color.argb(56, 255, 255, 255)),
                    null,
                    null,
                )
            }
            return StripHolder(itemView)
        }

        override fun onBindViewHolder(holder: StripHolder, position: Int) {
            val entry = entries.getOrNull(position) ?: return
            holder.bind(entry)
        }

        override fun getItemCount(): Int = entries.size

        override fun onViewRecycled(holder: StripHolder) {
            holder.cancelIconRequest()
            holder.boundTaskId = NO_TASK
            holder.icon.setImageDrawable(null)
            holder.itemView.setOnClickListener(null)
            holder.itemView.setOnLongClickListener(null)
        }
    }

    private inner class StripHolder(val rowView: FrameLayout) : ViewHolder(rowView) {
        val icon: ImageView
        private val lockMark: ImageView
        private val focusedBackground: GradientDrawable
        private val idleBackground: GradientDrawable
        var request: CancellableTask<*>? = null
        var boundTaskId: Int = NO_TASK

        init {
            val itemSize = RecentsIconStripPolicy.itemSizePx(density)
            focusedBackground = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = itemSize / 2f
                setColor(Color.argb(40, 255, 255, 255))
                setStroke(
                    dp(RecentsIconStripPolicy.STRIP_FOCUS_RING_DP).coerceAtLeast(1),
                    Color.argb(168, 255, 255, 255),
                )
            }
            idleBackground = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = itemSize / 2f
                setColor(Color.TRANSPARENT)
            }
            icon = ImageView(rowView.context).apply {
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            rowView.addView(
                icon,
                FrameLayout.LayoutParams(iconSizePx, iconSizePx, Gravity.CENTER),
            )
            rowView.layoutDirection = if (
                rowView.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
            ) {
                View.LAYOUT_DIRECTION_RTL
            } else {
                View.LAYOUT_DIRECTION_LTR
            }
            val lockRect = RecentsIconStripBadgePolicy.lockRectPx(
                itemSizePx = itemSize.toFloat(),
                iconSizePx = iconSizePx.toFloat(),
                density = density,
                rtl = rowView.layoutDirection == View.LAYOUT_DIRECTION_RTL,
            )
            val lockSize = dp(RecentsIconStripBadgePolicy.LOCK_MARK_DP)
            lockMark = ImageView(rowView.context).apply {
                setImageResource(R.drawable.pixelart_lock)
                imageTintList = ColorStateList.valueOf(Color.WHITE)
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(dp(1.5f), dp(1.5f), dp(1.5f), dp(1.5f))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.argb(240, 24, 24, 28))
                    setStroke(dp(1f).coerceAtLeast(1), Color.argb(90, 255, 255, 255))
                }
                visibility = View.GONE
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            rowView.addView(
                lockMark,
                FrameLayout.LayoutParams(lockSize, lockSize, Gravity.BOTTOM or Gravity.END).apply {
                    bottomMargin = (itemSize - lockRect.bottom.toInt()).coerceAtLeast(0)
                    marginEnd = if (rowView.layoutDirection == View.LAYOUT_DIRECTION_RTL) {
                        lockRect.left.toInt()
                    } else {
                        (itemSize - lockRect.right.toInt()).coerceAtLeast(0)
                    }
                },
            )
        }

        fun bind(entry: Entry) {
            cancelIconRequest()
            boundTaskId = entry.item.taskId
            rowView.contentDescription = entry.item.contentDescription
            rowView.isSelected = entry.item.isFocused
            rowView.background = if (entry.item.isFocused) focusedBackground else idleBackground
            lockMark.visibility = if (entry.item.isLocked) View.VISIBLE else View.GONE
            rowView.setOnClickListener { onEntryClick(entry) }
            rowView.setOnLongClickListener { view ->
                onEntryLongClick(entry, view)
                true
            }
            val task = entry.container.task
            val existing = task.icon
            if (existing != null) {
                icon.setImageDrawable(existing)
                return
            }
            icon.setImageDrawable(null)
            val taskId = entry.item.taskId
            request = runCatching {
                RecentsModel.INSTANCE.get(rowView.context).iconCache
                    .getIconInBackground(task) { loaded, _, _ ->
                        if (boundTaskId == taskId) {
                            icon.setImageDrawable(loaded)
                        }
                    }
            }.getOrNull()
        }

        fun cancelIconRequest() {
            request?.cancel()
            request = null
        }
    }

    private fun dp(value: Float): Int =
        (value * density + 0.5f).toInt()

    companion object {
        private const val NO_TASK = Int.MIN_VALUE
    }
}
