package app.upbox.recents

import android.content.ComponentName
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.graphics.drawable.RippleDrawable
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import app.upbox.recents.model.RecentsContentRotation
import app.upbox.recents.model.RecentsIconStripBadgePolicy
import app.upbox.recents.model.RecentsIconStripItem
import app.upbox.recents.model.RecentsIconStripPolicy
import app.upbox.recents.model.RecentsRotatedChromePolicy
import app.upbox.recents.model.RecentsStripBadgeColors
import app.upbox.recents.model.RecentsStripBadgeMode
import app.upbox.recents.model.RecentsStripBadgeSize
import app.upbox.style.NotificationBadgePainter
import app.upbox.style.StyleHooks
import app.upbox.style.StyleRepository
import app.upbox.style.model.BadgeStyleConfig
import com.android.launcher3.Insettable
import com.android.launcher3.LauncherAppState
import com.android.launcher3.R
import com.android.launcher3.icons.FastBitmapDrawable
import com.android.launcher3.util.CancellableTask
import com.android.launcher3.util.ComponentKey
import com.android.launcher3.util.Executors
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
    private var badgeMode = RecentsStripBadgeMode.DEFAULT
    private var badgeSize = RecentsStripBadgeSize.DEFAULT
    private val badgeColors = RecentsStripBadgeColors()
    private val sideFadeWidthPx = (SIDE_FADE_WIDTH_DP * density + 0.5f).toInt()
    private val mainHandler = Handler(Looper.getMainLooper())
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
        clipToPadding = false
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
        badgeColors.retain(newEntries.mapTo(HashSet()) { it.item.taskId })
        this.onEntryClick = onEntryClick
        this.onEntryLongClick = onEntryLongClick
        stripAdapter.notifyDataSetChanged()
    }

    fun clear() {
        entries = emptyList()
        pendingCenterIndex = -1
        badgeColors.clear()
        cancelChildIconRequests()
        stripAdapter.notifyDataSetChanged()
    }

    /** Badge content and size are strip-only settings; shape and colours come from the home style. */
    fun setBadgeOptions(mode: RecentsStripBadgeMode, size: RecentsStripBadgeSize) {
        if (badgeMode == mode && badgeSize == size) return
        badgeMode = mode
        badgeSize = size
        if (entries.isNotEmpty()) stripAdapter.notifyDataSetChanged()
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
        val manager = layoutManager as? LinearLayoutManager ?: return
        if (pendingCenterSmooth) {
            // Wait for a pending adapter/layout pass so the child position is current.
            if (isLayoutRequested) return
            pendingCenterIndex = -1
            val safeIndex = index.coerceIn(0, entries.size - 1)
            val targetOffset = RecentsIconStripPolicy.centerItemOffset(
                index = safeIndex,
                itemCount = entries.size,
                stripWidthPx = width,
                density = density,
            )
            val focusedChild = manager.findViewByPosition(safeIndex)
            if (focusedChild != null) {
                val targetLeft = paddingLeft + targetOffset
                val delta = focusedChild.left - targetLeft
                if (delta != 0) smoothScrollBy(delta, 0)
            } else {
                stopScroll()
                manager.scrollToPositionWithOffset(safeIndex, targetOffset)
            }
        } else {
            pendingCenterIndex = -1
            val safeIndex = index.coerceIn(0, entries.size - 1)
            val offset = RecentsIconStripPolicy.centerItemOffset(
                index = safeIndex,
                itemCount = entries.size,
                stripWidthPx = width,
                density = density,
            )
            stopScroll()
            manager.scrollToPositionWithOffset(safeIndex, offset)
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        val fadeLeft = canScrollHorizontally(-1)
        val fadeRight = canScrollHorizontally(1)
        val fade = sideFadeWidthPx.toFloat()
        if ((!fadeLeft && !fadeRight) || fade <= 0f) {
            super.dispatchDraw(canvas)
            return
        }
        val layer = canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
        super.dispatchDraw(canvas)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        if (fadeLeft) {
            paint.shader = LinearGradient(
                0f, 0f, fade, 0f,
                Color.TRANSPARENT, Color.BLACK, Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, fade, height.toFloat(), paint)
        }
        if (fadeRight) {
            paint.shader = LinearGradient(
                width - fade, 0f, width.toFloat(), 0f,
                Color.BLACK, Color.TRANSPARENT, Shader.TileMode.CLAMP,
            )
            canvas.drawRect(width - fade, 0f, width.toFloat(), height.toFloat(), paint)
        }
        canvas.restoreToCount(layer)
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
        private val badgeView: StripBadgeView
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
            badgeView = StripBadgeView(rowView.context)
            rowView.addView(
                badgeView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                ),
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
                FrameLayout.LayoutParams(lockSize, lockSize, Gravity.BOTTOM or Gravity.LEFT).apply {
                    bottomMargin = (itemSize - lockRect.bottom.toInt()).coerceAtLeast(0)
                    leftMargin = lockRect.left.toInt()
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
            val taskId = entry.item.taskId
            val existing = task.icon
            if (existing != null) {
                dominantColor(existing)?.let { badgeColors.updateIcon(taskId, it) }
            }
            badgeView.setBadge(
                count = entry.item.notificationCount,
                mode = badgeMode,
                size = badgeSize,
                appColor = badgeColors.colorFor(taskId),
                rtl = rowView.layoutDirection == View.LAYOUT_DIRECTION_RTL,
                hasLock = entry.item.isLocked,
            )
            requestLauncherColor(task, taskId)
            if (existing != null) {
                icon.setImageDrawable(existing)
                return
            }
            icon.setImageDrawable(null)
            request = runCatching {
                RecentsModel.INSTANCE.get(rowView.context).iconCache
                    .getIconInBackground(task) { loaded, _, _ ->
                        if (boundTaskId == taskId) {
                            icon.setImageDrawable(loaded)
                            updateIconColor(taskId, loaded)
                        }
                    }
            }.getOrNull()
        }

        fun updateBadgeColor() {
            if (boundTaskId != NO_TASK) {
                badgeView.setAppColor(badgeColors.colorFor(boundTaskId))
            }
        }

        fun cancelIconRequest() {
            request?.cancel()
            request = null
        }
    }

    private fun dominantColor(drawable: Drawable?): Int? =
        (drawable as? FastBitmapDrawable)?.getIconColor()?.takeIf { it != 0 }

    private fun updateIconColor(taskId: Int, drawable: Drawable?) {
        val color = dominantColor(drawable) ?: return
        if (badgeColors.updateIcon(taskId, color)) refreshBadgeColor(taskId)
    }

    private fun refreshBadgeColor(taskId: Int) {
        for (index in 0 until childCount) {
            val holder = getChildAt(index)?.let { getChildViewHolder(it) as? StripHolder }
            if (holder?.boundTaskId == taskId) holder.updateBadgeColor()
        }
    }

    /**
     * Uses the launcher's own in-memory icon entry for this component and user without any disk
     * work; until it is there the dominant colour of the loaded task icon stays visible. Runs on
     * the model looper because the icon cache is owned by it.
     */
    private fun requestLauncherColor(task: com.android.systemui.shared.recents.model.Task, taskId: Int) {
        val taskKey = runCatching { task.key }.getOrNull() ?: return
        val component: ComponentName = taskKey.component ?: return
        if (!badgeColors.beginLauncherLookup(taskId)) return
        val appContext = context.applicationContext
        val state = runCatching { LauncherAppState.INSTANCE.get(appContext) }.getOrNull()
        val user = runCatching { UserHandle.of(taskKey.userId) }.getOrNull()
        if (state == null || user == null) return
        val key = ComponentKey(component, user)
        Executors.MODEL_EXECUTOR.execute {
            val color = runCatching {
                val entry = state.iconCache.getInMemoryEntryLocked(key) ?: return@runCatching 0
                val base = entry.bitmap.color
                if (base == 0) {
                    0
                } else {
                    ColorUtils.compositeColors(Color.argb(138, 255, 255, 255), base)
                }
            }.getOrDefault(0)
            mainHandler.post {
                if (badgeColors.updateLauncher(taskId, color)) refreshBadgeColor(taskId)
            }
        }
    }

    private inner class StripBadgeView(context: Context) : View(context) {
        private var count = 0
        private var mode = RecentsStripBadgeMode.OFF
        private var size = RecentsStripBadgeSize.SMALL
        private var appColor = 0
        private var rtl = false
        private var hasLock = false
        private var badgeStyle: BadgeStyleConfig = BadgeStyleConfig.DEFAULT
        private var badgeBackground = 0
        private var metrics: NotificationBadgePainter.Metrics? = null
        private var rect: app.upbox.recents.model.StripRect? = null

        init {
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            isClickable = false
            isFocusable = false
        }

        fun setBadge(
            count: Int,
            mode: RecentsStripBadgeMode,
            size: RecentsStripBadgeSize,
            appColor: Int,
            rtl: Boolean,
            hasLock: Boolean,
        ) {
            this.count = count
            this.mode = mode
            this.size = size
            this.appColor = appColor
            this.rtl = rtl
            this.hasLock = hasLock
            refresh()
        }

        fun setAppColor(color: Int) {
            if (appColor == color) return
            appColor = color
            refresh()
        }

        private fun refresh() {
            if (mode == RecentsStripBadgeMode.OFF || count <= 0) {
                metrics = null
                rect = null
                visibility = View.GONE
                return
            }
            val style = StyleRepository.config(context).badge
            val nextMetrics = NotificationBadgePainter.metrics(
                context = context,
                badge = style,
                count = count,
                showNumber = mode == RecentsStripBadgeMode.NUMBER,
                iconSize = iconSizePx.toFloat(),
                heightPx = RecentsIconStripBadgePolicy.badgeHeightPx(mode, size, density),
            )
            badgeStyle = style
            badgeBackground = StyleHooks.notificationBadgeBackground(context, appColor)
            metrics = nextMetrics
            val bottomLimit = if (hasLock) {
                RecentsIconStripBadgePolicy.lockRectPx(
                    itemSizePx = itemSizePx.toFloat(),
                    iconSizePx = iconSizePx.toFloat(),
                    density = density,
                    rtl = rtl,
                ).top - RecentsIconStripBadgePolicy.LOCK_CLEARANCE_DP * density
            } else {
                Float.MAX_VALUE
            }
            rect = RecentsIconStripBadgePolicy.badgeRectPx(
                itemSizePx = itemSizePx.toFloat(),
                density = density,
                rtl = rtl,
                widthPx = nextMetrics.width,
                heightPx = nextMetrics.height,
                bottomLimitPx = bottomLimit,
            )
            visibility = View.VISIBLE
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val drawnMetrics = metrics ?: return
            val drawnRect = rect ?: return
            NotificationBadgePainter.draw(
                context = context,
                canvas = canvas,
                badge = badgeStyle,
                metrics = drawnMetrics,
                centerX = drawnRect.centerX,
                centerY = drawnRect.centerY,
                background = badgeBackground,
            )
        }
    }

    private fun dp(value: Float): Int =
        (value * density + 0.5f).toInt()

    companion object {
        private const val NO_TASK = Int.MIN_VALUE
        private const val SIDE_FADE_WIDTH_DP = 18f
    }
}
