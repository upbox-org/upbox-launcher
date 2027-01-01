package app.upbox.recents

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import app.upbox.recents.model.RecentsGridLayoutPolicy
import app.upbox.recents.model.RecentsPreviewBlurPolicy
import app.upbox.recents.model.RecentsStackLayoutPolicy
import app.upbox.recents.model.RecentsViewMode
import com.android.launcher3.R
import com.android.launcher3.util.CancellableTask
import com.android.quickstep.RecentsModel
import com.android.quickstep.views.TaskContainer
import com.android.quickstep.views.TaskView
import com.android.systemui.shared.recents.model.Task
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class RecentsAltEntry(
    val taskId: Int,
    val taskView: TaskView,
    val container: TaskContainer,
    val label: String,
    val packageName: String,
    val isLocked: Boolean,
    val recencyRank: Int,
    val accentColor: Int,
)

internal data class RecentsAltLayoutConfig(
    val mode: RecentsViewMode,
    val gridColumns: Int,
    val gridRows: Int,
    val gridScalePct: Int,
    val cornerRadiusPx: Float,
    val density: Float,
    val clearanceScale: Float = 1f,
)

internal interface RecentsAltCallbacks {
    fun onTaskClick(entry: RecentsAltEntry)
    fun onTaskLongClick(entry: RecentsAltEntry, anchor: View)
    fun onTaskSwiped(entry: RecentsAltEntry, position: Int)
}

internal data class RecentsAltItemMetrics(
    val gridMode: Boolean,
    val rowHeightPx: Int,
    val cardWidthPx: Int,
    val cardHeightPx: Int,
)

internal class RecentsAltCardView(context: Context) : FrameLayout(context) {
    val thumbnailView: ImageView
    val placeholderIcon: ImageView
    val titleView: TextView
    private val appIcon: ImageView
    private val lockBadge: ImageView
    private val header: LinearLayout
    private val cardBackground: GradientDrawable
    val blurIndicator: ImageView = RecentsPreviewBlur.createIndicator(context)
    private var boundTaskId: Int = NO_TASK
    private var thumbnailRequest: CancellableTask<*>? = null
    private var iconRequest: CancellableTask<*>? = null
    private val density = resources.displayMetrics.density

    init {
        clipToOutline = true
        clipChildren = true
        cardBackground = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(Color.rgb(28, 28, 32))
            setStroke(dp(1f).coerceAtLeast(1), Color.argb(42, 255, 255, 255))
            cornerRadius = dp(18f).toFloat()
        }
        background = cardBackground
        foreground = RippleDrawable(
            ColorStateList.valueOf(Color.argb(40, 255, 255, 255)),
            null,
            null,
        )
        elevation = dp(2f).toFloat()

        thumbnailView = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        addView(
            thumbnailView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )

        placeholderIcon = ImageView(context).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            visibility = View.VISIBLE
        }
        addView(
            placeholderIcon,
            LayoutParams(dp(44f), dp(44f), Gravity.CENTER),
        )

        header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(7f), dp(4f), dp(7f), dp(4f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(Color.argb(150, 0, 0, 0))
            }
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        appIcon = ImageView(context).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        header.addView(appIcon, LinearLayout.LayoutParams(dp(22f), dp(22f)))
        titleView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(Color.WHITE)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        header.addView(
            titleView,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(5f)
            },
        )
        lockBadge = ImageView(context).apply {
            setImageResource(R.drawable.ic_locked_recents)
            setColorFilter(Color.rgb(24, 24, 24))
            setPadding(dp(3f), dp(3f), dp(3f), dp(3f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(255, 193, 7))
            }
            visibility = View.GONE
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        header.addView(
            lockBadge,
            LinearLayout.LayoutParams(dp(22f), dp(22f)).apply {
                marginStart = dp(5f)
            },
        )
        addView(
            header,
            LayoutParams(LayoutParams.MATCH_PARENT, dp(32f), Gravity.TOP),
        )
        addView(
            blurIndicator,
            RecentsPreviewBlur.indicatorLayoutParams(context),
        )
    }

    fun bind(
        entry: RecentsAltEntry,
        cornerRadiusPx: Float,
        callbacks: RecentsAltCallbacks,
    ) {
        cancelRequests()
        boundTaskId = entry.taskId
        cardBackground.cornerRadius = cornerRadiusPx.coerceAtLeast(0f)
        cardBackground.setColor(blendAccent(entry.accentColor))
        background = cardBackground
        invalidateOutline()
        titleView.text = entry.label
        lockBadge.visibility = if (entry.isLocked) View.VISIBLE else View.GONE
        contentDescription = if (entry.isLocked) {
            context.getString(R.string.upbox_recents_overlay_card_locked, entry.label)
        } else {
            entry.label
        }
        isClickable = true
        isLongClickable = true
        setOnClickListener { callbacks.onTaskClick(entry) }
        setOnLongClickListener { view ->
            callbacks.onTaskLongClick(entry, view)
            true
        }

        val blurConfig = RecentsPreviewBlurPrefs.get(context).snapshot()
        val blurred = RecentsPreviewBlurPolicy.shouldBlur(
            blurConfig.blurPreviewsEnabled,
            entry.packageName,
            blurConfig.blurredPackages,
        )
        RecentsPreviewBlur.applyThumbnail(thumbnailView, blurred)
        blurIndicator.visibility = if (blurred) View.VISIBLE else View.GONE

        val task = entry.container.task
        val existingThumbnail = existingThumbnail(entry, task)
        if (existingThumbnail != null) {
            showThumbnail(existingThumbnail)
        } else {
            thumbnailView.setImageDrawable(null)
            placeholderIcon.visibility = View.VISIBLE
            val request = runCatching {
                RecentsModel.INSTANCE.get(context).thumbnailCache
                    .getThumbnailInBackground(task) { data ->
                        task.thumbnail = data
                        val bitmap = data.thumbnail
                            ?: task.thumbnail?.thumbnail
                            ?: entry.container.thumbnail
                        if (boundTaskId == entry.taskId && bitmap != null) {
                            showThumbnail(bitmap)
                        }
                    }
            }.getOrNull()
            thumbnailRequest = request
        }

        val existingIcon = task.icon
        if (existingIcon != null) {
            showIcon(existingIcon)
        } else {
            appIcon.setImageDrawable(null)
            placeholderIcon.setImageDrawable(null)
            val request = runCatching {
                RecentsModel.INSTANCE.get(context).iconCache
                    .getIconInBackground(task) { loaded, _, title ->
                        if (boundTaskId == entry.taskId) {
                            showIcon(loaded)
                            if (!title.isNullOrBlank()) titleView.text = title
                        }
                    }
            }.getOrNull()
            iconRequest = request
        }
    }

    fun cancelRequests() {
        thumbnailRequest?.cancel()
        thumbnailRequest = null
        iconRequest?.cancel()
        iconRequest = null
        boundTaskId = NO_TASK
        RecentsPreviewBlur.applyThumbnail(thumbnailView, false)
        blurIndicator.visibility = View.GONE
    }

    private fun existingThumbnail(entry: RecentsAltEntry, task: Task): Bitmap? =
        entry.container.thumbnail
            ?: entry.taskView.firstTaskContainer?.thumbnail
            ?: task.thumbnail?.thumbnail

    private fun showThumbnail(bitmap: Bitmap) {
        thumbnailView.setImageBitmap(bitmap)
        thumbnailView.visibility = View.VISIBLE
        placeholderIcon.visibility = View.GONE
    }

    private fun showIcon(icon: android.graphics.drawable.Drawable) {
        appIcon.setImageDrawable(icon)
        placeholderIcon.setImageDrawable(icon)
    }

    private fun blendAccent(color: Int): Int {
        if (color == 0) return Color.rgb(30, 30, 34)
        val r = (Color.red(color) * 0.28f + 20f).roundToInt().coerceIn(0, 255)
        val g = (Color.green(color) * 0.28f + 20f).roundToInt().coerceIn(0, 255)
        val b = (Color.blue(color) * 0.28f + 22f).roundToInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun dp(value: Float): Int = (value * density + 0.5f).toInt().coerceAtLeast(1)

    companion object {
        private const val NO_TASK = Int.MIN_VALUE
    }
}

/**
 * Holds the list above the hidden stock cards.
 *
 * The launcher still offers every vertical drag to the cards below. They would take it from the
 * list: a swipe up closes the hidden app and a swipe down opens it, whichever card is touched.
 */
internal class RecentsAltModeHost(context: Context) : FrameLayout(context) {
    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN && isOverContent(ev.x, ev.y)) {
            requestDisallowInterceptTouchEvent(true)
        }
        return false
    }

    /** The bars around the list lie in the padding and keep their gestures. */
    private fun isOverContent(x: Float, y: Float): Boolean =
        x >= paddingLeft && x < width - paddingRight &&
            y >= paddingTop && y < height - paddingBottom
}

internal class RecentsAltModeRecyclerView(context: Context) : RecyclerView(context) {
    var callbacks: RecentsAltCallbacks? = null
        set(value) {
            field = value
            overlayAdapter.callbacks = value
        }
    var layoutConfig: RecentsAltLayoutConfig = RecentsAltLayoutConfig(
        mode = RecentsViewMode.VERTICAL_STACK,
        gridColumns = RecentsGridLayoutPolicy.DEFAULT_COLUMNS,
        gridRows = RecentsGridLayoutPolicy.DEFAULT_ROWS,
        gridScalePct = RecentsGridLayoutPolicy.DEFAULT_CARD_SCALE_PCT,
        cornerRadiusPx = 18f * resources.displayMetrics.density,
        density = resources.displayMetrics.density,
    )
        set(value) {
            if (field == value) return
            field = value
            updateLayoutConfig()
        }

    private val density = resources.displayMetrics.density
    private val overlayAdapter = RecentsAltAdapter(this)
    private var gridDecorationAdded = false

    /** The list rests at its start, which can be its end, until it is scrolled. */
    private var atStart = true
    private var startsAtEnd = false
    private var currentMetrics = RecentsAltItemMetrics(
        gridMode = false,
        rowHeightPx = 1,
        cardWidthPx = 1,
        cardHeightPx = 1,
    )
    private val swipeCallback = object : ItemTouchHelper.SimpleCallback(
        0,
        ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT,
    ) {
        override fun onMove(
            recyclerView: RecyclerView,
            viewHolder: ViewHolder,
            target: ViewHolder,
        ): Boolean = false

        override fun onSwiped(viewHolder: ViewHolder, direction: Int) {
            val position = viewHolder.bindingAdapterPosition
            val entry = entries().getOrNull(position) ?: return
            callbacks?.onTaskSwiped(entry, position)
        }
    }
    private val itemTouchHelper = ItemTouchHelper(swipeCallback)
    private val gridGapDecoration = object : ItemDecoration() {
        override fun getItemOffsets(
            outRect: android.graphics.Rect,
            view: View,
            parent: RecyclerView,
            state: State,
        ) {
            val position = parent.getChildAdapterPosition(view)
            if (layoutConfig.mode == RecentsViewMode.MINI_GRID &&
                position >= 0 &&
                position < state.itemCount - 1
            ) {
                outRect.bottom = dp(6f)
            }
        }
    }

    init {
        adapter = overlayAdapter
        itemAnimator = null
        overScrollMode = OVER_SCROLL_NEVER
        clipToPadding = false
        clipChildren = true
        itemTouchHelper.attachToRecyclerView(this)
        addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            onLayoutMetricsMaybeChanged()
        }
        addOnScrollListener(object : OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                updateStackDepth()
            }

            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState != SCROLL_STATE_IDLE) atStart = false
            }
        })
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        // The cards get their depth with their place. One frame later they would flash in full size.
        updateStackDepth()
    }

    fun entries(): List<RecentsAltEntry> = overlayAdapter.entries

    /** With [startsAtEnd] the list opens at its last card, the newest app of oldest first. */
    fun submit(newEntries: List<RecentsAltEntry>, startsAtEnd: Boolean) {
        this.startsAtEnd = startsAtEnd
        overlayAdapter.entries = newEntries
        notifyEntriesChanged()
    }

    /** Shows the start of the list again, as soon as its next entries are there. */
    fun returnToStart() {
        atStart = true
    }

    private fun notifyEntriesChanged() {
        overlayAdapter.notifyDataSetChanged()
        if (!atStart || overlayAdapter.entries.isEmpty()) return
        if (!startsAtEnd) {
            scrollToPosition(0)
            return
        }
        // scrollToPosition would place the last card with the size it had before. Asked for at the
        // top, it is measured again, and the list then moves it down to its end.
        stopScroll()
        (layoutManager as? LinearLayoutManager)
            ?.scrollToPositionWithOffset(overlayAdapter.entries.lastIndex, 0)
    }

    /** Brings a card back whose app must stay open. */
    fun snapBack(position: Int) {
        val row = findViewHolderForAdapterPosition(position)?.itemView ?: return
        val swipedTo = row.translationX
        // There is no item animator, so the helper would hold the card outside the list for good.
        itemTouchHelper.attachToRecyclerView(null)
        itemTouchHelper.attachToRecyclerView(this)
        row.translationX = swipedTo
        row.animate().translationX(0f).setDuration(SNAP_BACK_MS).start()
    }

    fun removeEntryAt(position: Int) {
        val index = position
        if (index < 0 || index >= overlayAdapter.entries.size) return
        val next = overlayAdapter.entries.toMutableList()
        next.removeAt(index)
        overlayAdapter.entries = next
        overlayAdapter.notifyItemRemoved(index)
        // The last card of the stack is the only one that is not cut off by the next one.
        if (index == next.size && index > 0) overlayAdapter.notifyItemChanged(index - 1)
    }

    fun clearEntries() {
        if (overlayAdapter.entries.isEmpty()) return
        overlayAdapter.entries = emptyList()
        overlayAdapter.notifyDataSetChanged()
    }

    fun cancelRequests() {
        for (index in 0 until childCount) {
            (getChildAt(index) as? RowHolderView)?.card?.cancelRequests()
        }
        overlayAdapter.entries = emptyList()
        overlayAdapter.notifyDataSetChanged()
    }

    fun itemMetrics(): RecentsAltItemMetrics = currentMetrics

    fun updateLayoutConfig() {
        val grid = effectiveGridMode()
        if (grid) {
            val columns = RecentsGridLayoutPolicy.clampColumns(layoutConfig.gridColumns)
            val current = layoutManager as? GridLayoutManager
            if (current == null || current.spanCount != columns) {
                layoutManager = GridLayoutManager(context, columns).apply {
                    recycleChildrenOnDetach = true
                }
                returnToStart()
            }
            if (!gridDecorationAdded) {
                addItemDecoration(gridGapDecoration)
                gridDecorationAdded = true
            }
        } else {
            if (layoutManager !is LinearLayoutManager || layoutManager is GridLayoutManager) {
                layoutManager = LinearLayoutManager(context, VERTICAL, false).apply {
                    recycleChildrenOnDetach = true
                }
                returnToStart()
            }
            if (gridDecorationAdded) {
                removeItemDecoration(gridGapDecoration)
                gridDecorationAdded = false
            }
        }
        recomputeMetrics()
        notifyEntriesChanged()
    }

    private fun effectiveGridMode(): Boolean =
        layoutConfig.mode == RecentsViewMode.MINI_GRID

    private fun onLayoutMetricsMaybeChanged() {
        val next = computeMetrics()
        if (next != currentMetrics) {
            currentMetrics = next
            // The running layout pass drops a request for the next one, which the cards need.
            post { notifyEntriesChanged() }
        }
    }

    private fun recomputeMetrics() {
        currentMetrics = computeMetrics()
    }

    private fun computeMetrics(): RecentsAltItemMetrics {
        val width = (width - paddingLeft - paddingRight).coerceAtLeast(1)
        val height = (height - paddingTop).coerceAtLeast(1)
        val clearanceScale = layoutConfig.clearanceScale
            .let { if (it.isFinite()) it.coerceIn(0.85f, 1f) else 1f }
        if (effectiveGridMode()) {
            val hGap = dp(6f)
            val vGap = dp(6f)
            val grid = RecentsGridLayoutPolicy.layout(
                availableWidthPx = width,
                availableHeightPx = height,
                columns = layoutConfig.gridColumns,
                rows = layoutConfig.gridRows,
                cardScalePct = layoutConfig.gridScalePct,
                horizontalGapPx = hGap,
                verticalGapPx = vGap,
            )
            return RecentsAltItemMetrics(
                gridMode = true,
                rowHeightPx = grid.cellHeightPx.coerceAtLeast(1),
                cardWidthPx = (grid.cardWidthPx * clearanceScale)
                    .roundToInt()
                    .coerceAtLeast(1),
                cardHeightPx = (grid.cardHeightPx * clearanceScale)
                    .roundToInt()
                    .coerceAtLeast(1),
            )
        }
        val stack = RecentsStackLayoutPolicy.layout(
            availableWidthPx = width,
            availableHeightPx = height,
            density = density,
        )
        return RecentsAltItemMetrics(
            gridMode = false,
            rowHeightPx = (stack.rowHeightPx * clearanceScale)
                .roundToInt()
                .coerceAtLeast(1),
            cardWidthPx = (stack.cardWidthPx * clearanceScale)
                .roundToInt()
                .coerceAtLeast(1),
            cardHeightPx = (stack.cardHeightPx * clearanceScale)
                .roundToInt()
                .coerceAtLeast(1),
        )
    }

    private fun updateStackDepth() {
        if (effectiveGridMode()) {
            for (index in 0 until childCount) {
                val row = getChildAt(index) as? RowHolderView ?: continue
                val card = row.card
                if (row.translationZ != 0f) row.translationZ = 0f
                if (card.translationZ != 0f) card.translationZ = 0f
                if (card.scaleX != 1f) card.scaleX = 1f
                if (card.scaleY != 1f) card.scaleY = 1f
                if (card.alpha != 1f) card.alpha = 1f
                val baseElevation = dp(RecentsStackLayoutPolicy.BASE_ELEVATION_DP).toFloat()
                if (card.elevation != baseElevation) {
                    card.elevation = baseElevation
                }
            }
            return
        }
        val halfHeight = (height / 2f).coerceAtLeast(1f)
        for (index in 0 until childCount) {
            val row = getChildAt(index) as? RowHolderView ?: continue
            val centerY = row.top + currentMetrics.rowHeightPx / 2f - paddingTop
            val distance = (abs(centerY - halfHeight) / halfHeight).coerceIn(0f, 1f)
            val scale = 1f - STACK_DEPTH_SCALE_RANGE * distance
            val alpha = (1f - STACK_DEPTH_ALPHA_RANGE * distance).coerceIn(0.80f, 1f)
            val card = row.card
            if (card.scaleX != scale) card.scaleX = scale
            if (card.scaleY != scale) card.scaleY = scale
            if (card.alpha != alpha) card.alpha = alpha
            val elevation = RecentsStackLayoutPolicy.elevationForDistance(distance, density)
            if (card.elevation != elevation) card.elevation = elevation
            val rowZ = RecentsStackLayoutPolicy.translationZForDistance(distance, density)
            if (row.translationZ != rowZ) row.translationZ = rowZ
            if (card.translationZ != 0f) card.translationZ = 0f
        }
    }

    private fun dp(value: Float): Int = (value * density + 0.5f).roundToInt().coerceAtLeast(1)

    private class RecentsAltAdapter(
        private val host: RecentsAltModeRecyclerView,
    ) : Adapter<RecentsAltAdapter.Holder>() {
        var entries: List<RecentsAltEntry> = emptyList()
        var callbacks: RecentsAltCallbacks? = null

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val row = RowHolderView(parent.context)
            return Holder(row)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val entry = entries.getOrNull(position) ?: return
            val row = holder.row
            val metrics = host.itemMetrics()
            val lp = (row.layoutParams as? RecyclerView.LayoutParams)
                ?: RecyclerView.LayoutParams(LayoutParams.MATCH_PARENT, metrics.rowHeightPx)
            row.translationX = 0f
            row.translationY = 0f
            row.translationZ = 0f
            lp.width = LayoutParams.MATCH_PARENT
            // No card follows the last one of the stack, so it is shown in full.
            lp.height = if (!metrics.gridMode && position == entries.lastIndex) {
                metrics.cardHeightPx
            } else {
                metrics.rowHeightPx
            }
            row.layoutParams = lp
            val cardLp = row.card.layoutParams as? FrameLayout.LayoutParams
                ?: FrameLayout.LayoutParams(metrics.cardWidthPx, metrics.cardHeightPx)
            cardLp.width = metrics.cardWidthPx
            cardLp.height = metrics.cardHeightPx
            cardLp.gravity = if (metrics.gridMode) {
                Gravity.CENTER
            } else {
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            }
            row.card.layoutParams = cardLp
            row.card.scaleX = 1f
            row.card.scaleY = 1f
            row.card.alpha = 1f
            row.card.translationZ = 0f
            row.card.bind(entry, host.layoutConfig.cornerRadiusPx, callbacks ?: host.callbacks ?: NO_CALLBACKS)
        }

        override fun getItemCount(): Int = entries.size

        override fun onViewRecycled(holder: Holder) {
            holder.row.card.cancelRequests()
        }

        class Holder(val row: RowHolderView) : ViewHolder(row)
    }

    private class RowHolderView(context: Context) : FrameLayout(context) {
        val card: RecentsAltCardView = RecentsAltCardView(context)
        init {
            layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
            clipChildren = false
            clipToPadding = false
            addView(
                card,
                LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                },
            )
        }
    }

    companion object {
        private const val STACK_DEPTH_SCALE_RANGE = 0.08f
        private const val STACK_DEPTH_ALPHA_RANGE = 0.18f
        private const val SNAP_BACK_MS = 200L
        private val NO_CALLBACKS = object : RecentsAltCallbacks {
            override fun onTaskClick(entry: RecentsAltEntry) = Unit
            override fun onTaskLongClick(entry: RecentsAltEntry, anchor: View) = Unit
            override fun onTaskSwiped(entry: RecentsAltEntry, position: Int) = Unit
        }
    }
}
