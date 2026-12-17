package app.upbox.style

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import app.lawnchair.icons.shape.IconShape
import app.lawnchair.icons.shape.PathShapeDelegate
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.preferences2.firstCached
import app.lawnchair.util.getFolderBackgroundAlpha
import app.lawnchair.util.resolveFolderBackgroundColor
import app.upbox.style.model.BadgeBackgroundSource
import app.upbox.style.model.BadgeGeometry
import app.upbox.style.model.BadgeMode
import app.upbox.style.model.FolderIconShapeKeys
import app.upbox.style.model.FolderOpenShape
import app.upbox.style.model.FolderPreviewStyle
import app.upbox.style.model.FolderStyleConfig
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
    fun folderShape(context: Context): ShapeDelegate? =
        folderShape(context, StyleRepository.config(context).folder)

    /** Resolves the closed folder icon shape for both the live preview and real folder icons. */
    @JvmStatic
    fun folderShape(context: Context, folder: FolderStyleConfig): ShapeDelegate? {
        val key = FolderIconShapeKeys.sanitize(folder.iconShape)
        val shape = if (key == FolderIconShapeKeys.FOLLOW_APP_ICON) {
            val prefs2 = PreferenceManager2.getInstance(context)
            prefs2.iconShape.firstCached(prefs2)
        } else {
            IconShape.fromString(key, context.applicationContext) ?: return null
        }
        return PathShapeDelegate(shape)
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

    private val stockOpenCornerRadius = WeakHashMap<GradientDrawable, Float>()

    @JvmStatic
    fun applyOpenFolderBackground(context: Context, background: GradientDrawable): Boolean {
        val folder = StyleRepository.config(context).folder
        val stockRadius = stockOpenCornerRadius.getOrPut(background) { background.cornerRadius }
        val customColor = folder.openBackgroundColor
        if (customColor != null) {
            val alpha = Color.alpha(customColor)
            background.setAlpha(255)
            background.setColor(ColorUtils.setAlphaComponent(customColor, alpha))
        } else {
            background.setColor(resolveFolderBackgroundColor(context))
            background.setAlpha(getFolderBackgroundAlpha(context))
        }
        // The custom border is drawn in Folder.dispatchDraw so it follows the clip path
        // and the folder icon border smoothly during open and close animations.
        background.setStroke(0, Color.TRANSPARENT)
        when (folder.openShape) {
            FolderOpenShape.SQUARE -> {
                background.setShape(GradientDrawable.RECTANGLE)
                background.setCornerRadius(0f)
            }
            FolderOpenShape.ROUNDED_SQUARE -> {
                background.setShape(GradientDrawable.RECTANGLE)
                background.setCornerRadius(stockRadius)
            }
            FolderOpenShape.OVAL, FolderOpenShape.CIRCLE -> {
                background.setShape(GradientDrawable.OVAL)
                background.setCornerRadius(0f)
            }
        }
        return true
    }

    private fun openFolderRadius(folder: Folder): Float {
        val background = folder.background as? GradientDrawable ?: return 0f
        stockOpenCornerRadius[background]?.let { return it }
        val stock = background.cornerRadius
        stockOpenCornerRadius[background] = stock
        return stock
    }

    private fun openFolderPath(
        shape: FolderOpenShape,
        width: Float,
        height: Float,
        cornerRadius: Float,
        inset: Float = 0f,
    ): Path {
        val path = Path()
        val left = inset
        val top = inset
        val right = width - inset
        val bottom = height - inset
        val w = (right - left).coerceAtLeast(0f)
        val h = (bottom - top).coerceAtLeast(0f)
        when (shape) {
            FolderOpenShape.SQUARE -> path.addRect(left, top, right, bottom, Path.Direction.CW)
            FolderOpenShape.ROUNDED_SQUARE -> {
                val radius = (cornerRadius - inset).coerceIn(0f, min(w, h) / 2f)
                path.addRoundRect(left, top, right, bottom, radius, radius, Path.Direction.CW)
            }
            FolderOpenShape.OVAL -> path.addOval(left, top, right, bottom, Path.Direction.CW)
            FolderOpenShape.CIRCLE -> {
                val radius = min(w, h) / 2f
                path.addCircle(width / 2f, height / 2f, radius, Path.Direction.CW)
            }
        }
        return path
    }

    private data class OpenClipCache(
        val shape: FolderOpenShape,
        val width: Int,
        val height: Int,
        val radius: Float,
        val path: Path,
    )

    private val openClipPaths = WeakHashMap<Folder, OpenClipCache>()

    private fun openFolderClipPath(folder: Folder): Path {
        val shape = StyleRepository.config(folder.context).folder.openShape
        val radius = openFolderRadius(folder)
        val cached = openClipPaths[folder]
        if (cached != null &&
            cached.shape == shape &&
            cached.width == folder.width &&
            cached.height == folder.height &&
            cached.radius == radius
        ) {
            return cached.path
        }
        val path = openFolderPath(
            shape = shape,
            width = folder.width.toFloat(),
            height = folder.height.toFloat(),
            cornerRadius = radius,
        )
        openClipPaths[folder] = OpenClipCache(shape, folder.width, folder.height, radius, path)
        return path
    }

    @JvmStatic
    fun clipOpenFolder(folder: Folder, canvas: Canvas): Int {
        if (folder.width <= 0 || folder.height <= 0) return -1
        val save = canvas.save()
        canvas.clipPath(openFolderClipPath(folder))
        return save
    }

    @JvmStatic
    fun restoreOpenFolderClip(canvas: Canvas, saveCount: Int) {
        if (saveCount >= 0) canvas.restoreToCount(saveCount)
    }

    @JvmStatic
    fun drawOpenFolderBackground(folder: Folder, canvas: Canvas): Boolean {
        val shape = StyleRepository.config(folder.context).folder.openShape
        if (shape != FolderOpenShape.CIRCLE) return false
        val background = folder.background as? GradientDrawable ?: return false
        val colorState = background.color ?: return false
        val baseColor = colorState.defaultColor
        val alpha = (Color.alpha(baseColor) * background.alpha / 255f).roundToInt()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = ColorUtils.setAlphaComponent(baseColor, alpha)
        }
        canvas.drawPath(
            openFolderPath(
                shape = shape,
                width = folder.width.toFloat(),
                height = folder.height.toFloat(),
                cornerRadius = 0f,
            ),
            paint,
        )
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
        val paint = borderPaint()
        paint.color = config.openBorderColor
        paint.strokeWidth = width
        canvas.drawPath(
            openFolderPath(
                shape = config.openShape,
                width = folder.width.toFloat(),
                height = folder.height.toFloat(),
                cornerRadius = openFolderRadius(folder),
                inset = inset,
            ),
            paint,
        )
    }

    @JvmStatic
    fun folderChildDrawingOrder(container: ViewGroup, childCount: Int, i: Int): Int =
        com.android.launcher3.folder.UpboxFolderCloseAnimation.childDrawingOrder(
            container,
            childCount,
            i,
        )

    @JvmStatic
    fun drawFolderAnimationBackdrop(view: View, canvas: Canvas) {
        com.android.launcher3.folder.UpboxFolderCloseAnimation.drawPreviewBackdrop(view, canvas)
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

    @Volatile
    private var folderAnimationBadgeAlpha: Float = 1f

    /** Sets a temporary alpha multiplier for the folder badge overlay during open/close. */
    @JvmStatic
    fun setFolderAnimationBadgeAlpha(alpha: Float) {
        folderAnimationBadgeAlpha = alpha.coerceIn(0f, 1f)
    }

    @JvmStatic
    fun drawFolderAnimationBadge(folder: Folder, canvas: Canvas, clipPath: Path?) {
        com.android.launcher3.folder.UpboxFolderCloseAnimation.drawFolderBadge(
            folder,
            canvas,
            clipPath,
        )
    }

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
        val opacity = folderAnimationBadgeAlpha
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
        paint.color = applyAlpha(background, opacity)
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
                paint.color = applyAlpha(badge.borderColor, opacity)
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
            textPaint.color = applyAlpha(
                badge.numberColor ?: stockNumberColor(context, background),
                opacity,
            )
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
