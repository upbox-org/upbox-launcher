package app.upbox.actions

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import app.lawnchair.gestures.config.GestureHandlerConfig
import app.lawnchair.gestures.type.GestureType
import app.lawnchair.preferences2.PreferenceManager2
import app.upbox.actions.model.ItemSwipeSettings
import com.android.launcher3.BubbleTextView
import com.android.launcher3.LauncherFiles
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.util.ComponentKey
import kotlin.math.max

/**
 * Per-item swipe-up actions stored in the backed-up main launcher preferences under
 * `upbox_item_swipe_up_<componentKey>`. Missing keys fall back to Lawnchair's existing per-app
 * swipe preference; an explicit "Do nothing" entry overrides it.
 */
object UpboxItemSwipe {
    @Volatile
    private var revision = 0L

    @Volatile
    private var installed = false

    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(
        LauncherFiles.SHARED_PREFERENCES_KEY,
        Context.MODE_PRIVATE,
    )

    private fun install(context: Context) {
        if (installed) return
        synchronized(this) {
            if (installed) return
            prefs(context).registerOnSharedPreferenceChangeListener { _, _ -> revision++ }
            installed = true
        }
    }

    @JvmStatic
    fun revision(context: Context): Long {
        install(context)
        return revision
    }

    @JvmStatic
    fun isHintEnabled(context: Context): Boolean {
        install(context)
        return prefs(context).getBoolean(ItemSwipeSettings.HINT_ENABLED_KEY, false)
    }

    @JvmStatic
    fun setHintEnabled(context: Context, enabled: Boolean) {
        install(context)
        prefs(context).edit().putBoolean(ItemSwipeSettings.HINT_ENABLED_KEY, enabled).apply()
        app.lawnchair.LawnchairLauncher.instance?.dragLayer?.invalidate()
    }

    /** Raw stored override, including an explicit [GestureHandlerConfig.NoOp]; null if absent. */
    @JvmStatic
    fun read(context: Context, componentKey: ComponentKey): GestureHandlerConfig? {
        install(context)
        val raw = prefs(context).getString(
            ItemSwipeSettings.itemKey(componentKey.toString()),
            null,
        ) ?: return null
        return GestureHandlerConfig.fromString(raw)
    }

    @JvmStatic
    fun write(context: Context, componentKey: ComponentKey, config: GestureHandlerConfig) {
        install(context)
        prefs(context).edit().putString(
            ItemSwipeSettings.itemKey(componentKey.toString()),
            GestureHandlerConfig.toString(config),
        ).apply()
        revision++
        app.lawnchair.LawnchairLauncher.instance?.dragLayer?.invalidate()
    }

    @JvmStatic
    fun resolve(context: Context, componentKey: ComponentKey): GestureHandlerConfig? {
        val stored = read(context, componentKey) ?: return null
        return stored.takeUnless { it is GestureHandlerConfig.NoOp }
    }

    @JvmStatic
    private var lastHintRevision = -1L

    data class SwipeOverride(val value: GestureHandlerConfig?)

    /** Returns an explicit reset value that overrides an upstream per-app gesture, if stored. */
    @JvmStatic
    fun resolveOverride(
        context: Context,
        componentKey: ComponentKey,
        gestureType: GestureType,
    ): SwipeOverride? {
        if (gestureType != GestureType.SWIPE_UP) return null
        val stored = read(context, componentKey) ?: return null
        return SwipeOverride(stored.takeUnless { it is GestureHandlerConfig.NoOp })
    }

    @JvmStatic
    fun hasSwipeUpAction(context: Context, componentKey: ComponentKey): Boolean {
        val stored = read(context, componentKey)
        if (stored != null) return stored !is GestureHandlerConfig.NoOp
        return runCatching {
            PreferenceManager2.getInstance(context)
                .getGestureForAppCached(componentKey, GestureType.SWIPE_UP)
        }.getOrNull().let { it != null && it !is GestureHandlerConfig.NoOp }
    }

    /** Draws the optional small up-chevron at the icon's top-right corner (off by default). */
    @JvmStatic
    fun drawHint(view: BubbleTextView, canvas: Canvas, info: ItemInfo) {
        val context = view.context
        if (!isHintEnabled(context)) return
        val componentKey = info.getComponentKey() ?: return
        if (!hasSwipeUpAction(context, componentKey)) return
        val bounds = Rect()
        view.getIconBounds(bounds)
        val icon = max(bounds.width().toFloat(), 1f)
        val cx = bounds.right - icon * 0.16f
        val cy = bounds.top + icon * 0.16f
        val size = max(icon * 0.10f, 4f)
        hintPaint.strokeWidth = max(size * 0.44f, 2.2f)
        hintPaint.color = 0x99000000.toInt()
        drawChevron(canvas, cx, cy, size)
        hintPaint.strokeWidth = max(size * 0.24f, 1.4f)
        hintPaint.color = 0xFFFFFFFF.toInt()
        drawChevron(canvas, cx, cy, size)
    }

    private fun drawChevron(canvas: Canvas, cx: Float, cy: Float, size: Float) {
        val path = Path()
        path.moveTo(cx - size, cy + size * 0.55f)
        path.lineTo(cx, cy - size * 0.55f)
        path.lineTo(cx + size, cy + size * 0.55f)
        canvas.drawPath(path, hintPaint)
    }
}
