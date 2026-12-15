package app.upbox.style

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import app.lawnchair.icons.shape.PathShapeDelegate
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.preferences2.firstCached
import app.lawnchair.util.getFolderBackgroundAlpha
import app.lawnchair.util.resolveFolderBackgroundColor
import app.upbox.style.model.BadgeBackgroundSource
import app.upbox.style.model.BadgeMode
import app.upbox.style.model.FolderShapeOption
import com.android.launcher3.LauncherSettings
import com.android.launcher3.R
import com.android.launcher3.graphics.ShapeDelegate
import com.android.launcher3.icons.DotRenderer
import com.android.launcher3.model.data.FolderInfo
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.model.data.ItemInfoWithIcon
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** upbox: Android hooks for folder and notification badge styling. */
object StyleHooks {
    @JvmStatic
    fun install(context: Context) {
        StyleRepository.install(context)
    }

    @JvmStatic
    fun legacyNotificationControlsVisible(): Boolean = false

    @JvmStatic
    fun folderPreviewColor(context: Context): Int? =
        StyleRepository.config(context).folder.iconBackgroundColor

    @JvmStatic
    fun openFolderBackgroundColor(context: Context): Int? =
        StyleRepository.config(context).folder.openBackgroundColor

    @JvmStatic
    fun folderShape(context: Context): ShapeDelegate? {
        return when (StyleRepository.config(context).folder.shape) {
            FolderShapeOption.STOCK -> null
            FolderShapeOption.FOLLOW_ICON -> {
                val prefs2 = PreferenceManager2.getInstance(context)
                PathShapeDelegate(prefs2.iconShape.firstCached(prefs2))
            }
            FolderShapeOption.CIRCLE -> ShapeDelegate.Circle()
            FolderShapeOption.ROUNDED_SQUARE -> ShapeDelegate.RoundedSquare(0.28f)
            FolderShapeOption.SQUARE -> ShapeDelegate.RoundedSquare(0f)
        }
    }

    @JvmStatic
    fun drawFolderBorder(
        context: Context,
        shape: ShapeDelegate,
        canvas: Canvas,
        offsetX: Float,
        offsetY: Float,
        radius: Float,
        paint: Paint,
    ): Boolean {
        val folder = StyleRepository.config(context).folder
        if (!folder.iconBorderEnabled) return false
        val width = folder.iconBorderWidthDp * context.resources.displayMetrics.density
        paint.style = Paint.Style.STROKE
        paint.color = folder.iconBorderColor
        paint.strokeWidth = width
        val inset = width / 2f
        shape.drawShape(
            canvas,
            offsetX + inset,
            offsetY + inset,
            (radius - inset).coerceAtLeast(0f),
            paint,
        )
        return true
    }

    @JvmStatic
    fun applyOpenFolderBackground(context: Context, background: GradientDrawable): Boolean {
        val folder = StyleRepository.config(context).folder
        val customColor = folder.openBackgroundColor
        val hasBorder = folder.openBorderEnabled
        if (customColor == null && !hasBorder) return false
        val base = customColor ?: resolveFolderBackgroundColor(context)
        val alpha = if (customColor != null) {
            Color.alpha(customColor)
        } else {
            getFolderBackgroundAlpha(context)
        }
        background.setAlpha(255)
        background.setColor(ColorUtils.setAlphaComponent(base, alpha))
        if (hasBorder) {
            val width = (folder.openBorderWidthDp * context.resources.displayMetrics.density)
                .roundToInt()
                .coerceAtLeast(1)
            background.setStroke(width, folder.openBorderColor)
        } else {
            background.setStroke(0, Color.TRANSPARENT)
        }
        return true
    }

    @JvmStatic
    fun folderLabelVisible(context: Context, info: FolderInfo, visible: Boolean): Boolean {
        if (!visible) return false
        val config = StyleRepository.config(context).labels
        if (isDock(info.container)) {
            val prefs2 = PreferenceManager2.getInstance(context)
            if (!prefs2.enableLabelInDock.firstCached(prefs2)) return false
            if (config.hideDockLabels) return false
        }
        return info.id <= 0 || info.id !in config.hiddenFolderIds
    }

    @JvmStatic
    fun hideDockLabel(context: Context, info: ItemInfo?): Boolean {
        if (info == null) return false
        val config = StyleRepository.config(context).labels
        if (info is FolderInfo && info.id > 0 && info.id in config.hiddenFolderIds) return true
        return isDock(info.container) && config.hideDockLabels
    }

    private fun isDock(container: Int): Boolean =
        container == LauncherSettings.Favorites.CONTAINER_HOTSEAT ||
            container == LauncherSettings.Favorites.CONTAINER_HOTSEAT_PREDICTION

    @JvmStatic
    fun drawNotificationBadge(
        context: Context,
        canvas: Canvas,
        renderer: DotRenderer?,
        params: DotRenderer.DrawParams?,
        count: Int,
        iconSize: Int,
        appColor: Int,
    ): Boolean {
        if (renderer == null || params == null) return false
        val badge = StyleRepository.config(context).badge
        val showNumber = badge.mode == BadgeMode.NUMBER && count > 0
        val iconBounds = params.iconBounds
        val position = if (params.leftAlign) {
            renderer.leftDotPosition
        } else {
            renderer.rightDotPosition
        }
        val centerX = iconBounds.left + iconBounds.width() * position[0]
        val centerY = iconBounds.top + iconBounds.height() * position[1]
        val size = (if (showNumber) 0.348f else 0.228f) * iconSize
        val radius = max(size * 0.5f, 0.5f)

        val background = when {
            badge.backgroundSource == BadgeBackgroundSource.APP_ICON && appColor != 0 -> appColor
            badge.backgroundSource == BadgeBackgroundSource.CUSTOM -> badge.backgroundColor
            else -> stockDotColor(context, params)
        }

        canvas.save()
        val clip = canvas.clipBounds
        val offsetX = if (params.leftAlign) {
            max(0f, clip.left - (centerX - radius))
        } else {
            min(0f, clip.right - (centerX + radius))
        }
        val offsetY = max(0f, clip.top - (centerY - radius))
        canvas.translate(centerX + offsetX, centerY + offsetY)
        canvas.scale(params.scale, params.scale)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.style = Paint.Style.FILL
        paint.color = background
        canvas.drawCircle(0f, 0f, radius, paint)

        if (badge.borderEnabled) {
            val borderWidth = badge.borderWidthDp * context.resources.displayMetrics.density
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = borderWidth
            paint.color = badge.borderColor
            val borderRadius = (radius - borderWidth / 2f).coerceAtLeast(0f)
            canvas.drawCircle(0f, 0f, borderRadius, paint)
        }

        if (showNumber) {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            textPaint.color = badge.numberColor ?: stockNumberColor(context, background)
            textPaint.textSize = size * 0.65f
            textPaint.textAlign = Paint.Align.CENTER
            textPaint.typeface = badgeTypeface(context)
            val text = min(count, 99).toString()
            val metrics = textPaint.fontMetrics
            val baseline = -(metrics.ascent + metrics.descent) / 2f
            canvas.drawText(text, 0f, baseline, textPaint)
        }
        canvas.restore()
        return true
    }

    @JvmStatic
    fun drawFolderNotificationBadge(
        context: Context,
        canvas: Canvas,
        renderer: DotRenderer?,
        params: DotRenderer.DrawParams?,
        count: Int,
        iconSize: Int,
        info: FolderInfo,
    ): Boolean = drawNotificationBadge(
        context = context,
        canvas = canvas,
        renderer = renderer,
        params = params,
        count = count,
        iconSize = iconSize,
        appColor = firstAppColor(info),
    )

    private fun firstAppColor(info: FolderInfo): Int {
        val item = info.getContents().firstOrNull { it is ItemInfoWithIcon } as? ItemInfoWithIcon
            ?: return 0
        val base = item.bitmap.color
        if (base == 0) return 0
        return ColorUtils.compositeColors(Color.argb(138, 255, 255, 255), base)
    }

    private fun stockDotColor(context: Context, params: DotRenderer.DrawParams): Int {
        val prefs2 = PreferenceManager2.getInstance(context)
        val option = prefs2.notificationDotColor.firstCached(prefs2)
        val color = option.colorPreferenceEntry.lightColor.invoke(context)
        return if (color != 0) color else params.dotColor
    }

    private fun stockNumberColor(context: Context, background: Int): Int {
        val prefs2 = PreferenceManager2.getInstance(context)
        val option = prefs2.notificationDotTextColor.firstCached(prefs2)
        val color = option.colorPreferenceEntry.lightColor.invoke(context)
        if (color != 0) return color
        val opaque = Color.rgb(Color.red(background), Color.green(background), Color.blue(background))
        return if (ColorUtils.calculateLuminance(opaque) > 0.5) Color.BLACK else Color.WHITE
    }

    @Volatile
    private var badgeTypeface: Typeface? = null

    private fun badgeTypeface(context: Context): Typeface {
        badgeTypeface?.let { return it }
        val loaded = runCatching {
            ResourcesCompat.getFont(context, R.font.googlesansflex_variable)
        }.getOrNull() ?: Typeface.DEFAULT_BOLD
        badgeTypeface = loaded
        return loaded
    }
}
