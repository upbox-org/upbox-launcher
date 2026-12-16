package app.upbox.style

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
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
import app.upbox.style.model.BadgeGeometry
import app.upbox.style.model.BadgeMode
import app.upbox.style.model.FolderPreviewStyle
import app.upbox.style.model.FolderShapeOption
import com.android.launcher3.LauncherSettings
import com.android.launcher3.R
import com.android.launcher3.folder.Folder
import com.android.launcher3.folder.FolderIcon
import com.android.launcher3.graphics.ShapeDelegate
import com.android.launcher3.icons.DotRenderer
import com.android.launcher3.model.data.FolderInfo
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.model.data.ItemInfoWithIcon
import com.android.launcher3.util.Themes
import java.util.WeakHashMap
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

    /** Unified badge content setting for both our drawing and Lawnchair's DotRenderer setup. */
    @JvmStatic
    fun showNotificationCount(context: Context): Boolean =
        StyleRepository.showNotificationCount(context)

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
        // The custom border is drawn in Folder.dispatchDraw so it follows the clip path
        // and the folder icon border smoothly during open and close animations.
        background.setStroke(0, Color.TRANSPARENT)
        return true
    }

    private val clipProgress = WeakHashMap<Folder, Float>()

    @JvmStatic
    fun setFolderClipProgress(target: Any?, progress: Float) {
        if (target is Folder) {
            clipProgress[target] = progress.coerceIn(0f, 1f)
        }
    }

    private data class BorderSpec(val color: Int, val widthPx: Float, val alpha: Float)

    private fun animationBorder(folder: Folder, progress: Float): BorderSpec? {
        val config = StyleRepository.config(folder.context).folder
        val density = folder.resources.displayMetrics.density
        val iconColor = config.iconBorderColor
        val openColor = config.openBorderColor
        val iconWidth = config.iconBorderWidthDp * density
        val openWidth = config.openBorderWidthDp * density
        return when {
            config.iconBorderEnabled && config.openBorderEnabled -> BorderSpec(
                color = ColorUtils.blendARGB(iconColor, openColor, progress),
                widthPx = iconWidth + (openWidth - iconWidth) * progress,
                alpha = 1f,
            )
            config.iconBorderEnabled -> BorderSpec(iconColor, iconWidth, 1f - progress)
            config.openBorderEnabled -> BorderSpec(openColor, openWidth, progress)
            else -> null
        }
    }

    private fun borderPaint(): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }

    private fun applyAlpha(color: Int, factor: Float): Int {
        val alpha = (Color.alpha(color) * factor.coerceIn(0f, 1f)).roundToInt()
        return ColorUtils.setAlphaComponent(color, alpha)
    }

    @JvmStatic
    fun drawFolderAnimationBorder(folder: Folder, canvas: Canvas, path: Path) {
        val progress = clipProgress[folder] ?: 1f
        val spec = animationBorder(folder, progress) ?: return
        val color = applyAlpha(spec.color, spec.alpha)
        if (Color.alpha(color) == 0 || spec.widthPx <= 0f) return
        val paint = borderPaint()
        paint.color = color
        // The canvas is clipped to the path, so only the inner half of this stroke remains.
        paint.strokeWidth = spec.widthPx * 2f
        canvas.drawPath(path, paint)
    }

    @JvmStatic
    fun drawOpenFolderBorder(folder: Folder, canvas: Canvas) {
        val config = StyleRepository.config(folder.context).folder
        if (!config.openBorderEnabled) return
        val width = config.openBorderWidthDp * folder.resources.displayMetrics.density
        if (width <= 0f || folder.width <= 0 || folder.height <= 0) return
        val inset = width / 2f
        val background = folder.background as? GradientDrawable
        val corner = background?.cornerRadius ?: 0f
        val radius = max(0f, corner - inset)
        val paint = borderPaint()
        paint.color = config.openBorderColor
        paint.strokeWidth = width
        canvas.drawRoundRect(
            inset,
            inset,
            folder.width - inset,
            folder.height - inset,
            radius,
            radius,
            paint,
        )
    }

    @JvmStatic
    fun drawPreviewItemBackdrop(
        icon: FolderIcon,
        canvas: Canvas,
        index: Float,
        intrinsicIconSize: Float,
    ) {
        if (index < 0f || intrinsicIconSize <= 0f) return
        val folderId = icon.mInfo?.id ?: -1
        val style = StyleRepository.current().folder.previewStyleFor(folderId)
        if (style != FolderPreviewStyle.STACK) return
        val center = intrinsicIconSize / 2f
        val radius = intrinsicIconSize * 0.46f
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.FILL
            color = 0x2EFFFFFF
        }
        canvas.drawCircle(center, center, radius, fill)
        val ring = borderPaint().apply {
            color = 0x1F000000
            strokeWidth = max(1f, intrinsicIconSize * 0.012f)
        }
        canvas.drawCircle(center, center, radius, ring)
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
        val height = max(BadgeGeometry.height(iconSize.toFloat(), showNumber), 1f)
        val text = if (showNumber) BadgeGeometry.displayText(count) else ""
        val baseTextSize = BadgeGeometry.textSize(height)
        val textPaint = if (showNumber) {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = baseTextSize
                textAlign = Paint.Align.CENTER
                typeface = badgeTypeface(context)
            }
        } else {
            null
        }
        val measuredTextWidth = textPaint?.measureText(text) ?: 0f
        val width = BadgeGeometry.width(badge.shape, height, measuredTextWidth)
        val halfWidth = width / 2f
        val halfHeight = height / 2f

        val background = when {
            badge.backgroundSource == BadgeBackgroundSource.APP_ICON && appColor != 0 -> appColor
            badge.backgroundSource == BadgeBackgroundSource.CUSTOM -> badge.backgroundColor
            else -> stockDotColor(context, params)
        }

        canvas.save()
        val clip = canvas.clipBounds
        val offsetX = if (params.leftAlign) {
            max(0f, clip.left - (centerX - halfWidth))
        } else {
            min(0f, clip.right - (centerX + halfWidth))
        }
        val offsetY = max(0f, clip.top - (centerY - halfHeight))
        canvas.translate(centerX + offsetX, centerY + offsetY)
        canvas.scale(params.scale, params.scale)

        val cornerRadius = BadgeGeometry.cornerRadius(badge.shape, width, height)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.style = Paint.Style.FILL
        paint.color = background
        canvas.drawRoundRect(
            -halfWidth,
            -halfHeight,
            halfWidth,
            halfHeight,
            cornerRadius,
            cornerRadius,
            paint,
        )

        if (badge.borderEnabled) {
            val borderWidth = badge.borderWidthDp * context.resources.displayMetrics.density
            val inset = borderWidth / 2f
            val innerHalfWidth = (halfWidth - inset).coerceAtLeast(0f)
            val innerHalfHeight = (halfHeight - inset).coerceAtLeast(0f)
            if (innerHalfWidth > 0f && innerHalfHeight > 0f && borderWidth > 0f) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = borderWidth
                paint.color = badge.borderColor
                val innerCorner = BadgeGeometry.borderCornerRadius(
                    badge.shape,
                    width,
                    height,
                    borderWidth,
                )
                canvas.drawRoundRect(
                    -innerHalfWidth,
                    -innerHalfHeight,
                    innerHalfWidth,
                    innerHalfHeight,
                    innerCorner,
                    innerCorner,
                    paint,
                )
            }
        }

        if (showNumber && textPaint != null) {
            textPaint.color = badge.numberColor ?: stockNumberColor(context, background)
            val maxTextWidth = width * BadgeGeometry.TEXT_MAX_WIDTH_FACTOR
            textPaint.textSize = BadgeGeometry.fitTextSize(
                baseTextSize,
                measuredTextWidth,
                maxTextWidth,
            )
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

    /** Stock launcher badge background color, including contexts where the theme attr is unset. */
    @JvmStatic
    fun defaultBadgeColor(context: Context): Int {
        val prefs2 = PreferenceManager2.getInstance(context)
        val option = prefs2.notificationDotColor.firstCached(prefs2)
        val color = option.colorPreferenceEntry.lightColor.invoke(context)
        if (color != 0) return color
        val attr = Themes.getAttrColor(context, R.attr.notificationDotColor)
        if (attr != 0) return attr
        return ResourcesCompat.getColor(
            context.resources,
            R.color.notification_dot_color_light,
            context.theme,
        )
    }

    private fun stockDotColor(context: Context, params: DotRenderer.DrawParams): Int {
        val color = defaultBadgeColor(context)
        if (color != 0) return color
        if (params.dotColor != 0) return params.dotColor
        // Folder badges get a transparent fallback color from PreviewBackground when Lawnchair's
        // dot color is "default"; use the resolved stock badge color instead.
        return defaultBadgeColor(context)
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
