package app.upbox.style

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.withClip
import app.lawnchair.icons.shape.IconShape
import app.lawnchair.icons.shape.PathShapeDelegate
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.preferences2.firstCached
import app.lawnchair.util.getFolderBackgroundAlpha
import app.lawnchair.util.resolveFolderBackgroundColor
import app.upbox.style.model.FolderIconShapeKeys
import app.upbox.style.model.FolderOpenGeometry
import app.upbox.style.model.FolderOpenShape
import app.upbox.style.model.FolderOpenTextColor
import app.upbox.style.model.FolderPreviewStyle
import app.upbox.style.model.FolderStyleConfig
import app.upbox.style.model.BadgeBackgroundSource
import app.upbox.style.model.BadgeGeometry
import app.upbox.style.model.BadgeMode
import com.android.launcher3.BubbleTextView
import com.android.launcher3.LauncherSettings
import com.android.launcher3.R
import com.android.launcher3.Utilities
import com.android.launcher3.apppairs.AppPairIcon
import com.android.launcher3.folder.Folder
import com.android.launcher3.folder.FolderIcon
import com.android.launcher3.folder.UpboxFolderBadge
import com.android.launcher3.folder.UpboxFolderMotion
import com.android.launcher3.dot.DotInfo
import com.android.launcher3.graphics.PathWrapper
import com.android.launcher3.graphics.ShapeDelegate
import com.android.launcher3.graphics.ThemeManager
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
    fun folderPreviewColorOrStock(context: Context, stock: Int): Int =
        folderPreviewColor(context) ?: stock

    @JvmStatic
    fun folderShapeOrStock(context: Context): ShapeDelegate =
        folderShape(context) ?: ThemeManager.INSTANCE.get(context).folderShape

    @JvmStatic
    fun bubbleTextVisible(view: BubbleTextView, visible: Boolean): Boolean {
        if (!visible) return false
        val tag = if (view.parent is FolderIcon) (view.parent as android.view.View).tag else view.tag
        return !hideDockLabel(view.context, tag as? ItemInfo)
    }

    @JvmStatic
    fun drawOpenFolder(folder: Folder, canvas: Canvas, background: android.graphics.drawable.Drawable): Int {
        val save = clipOpenFolder(folder, canvas)
        if (!drawOpenFolderBackground(folder, canvas)) background.draw(canvas)
        drawOpenFolderBorder(folder, canvas)
        return save
    }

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

    /** Resolves the stock rounded-square radius without reading a previously mutated drawable. */
    private fun defaultOpenCornerRadius(context: Context): Float {
        val drawable = runCatching {
            ResourcesCompat.getDrawable(context.resources, R.drawable.round_rect_folder, context.theme)
        }.getOrNull() as? GradientDrawable
        return FolderOpenGeometry.defaultCornerRadiusPx(
            drawable?.cornerRadius ?: 0f,
            context.resources.displayMetrics.density,
        )
    }

    @JvmStatic
    fun applyOpenFolderBackground(context: Context, background: GradientDrawable): Boolean {
        val folder = StyleRepository.config(context).folder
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
        applyOpenFolderShape(context, background)
        return true
    }

    private fun applyOpenFolderShape(context: Context, background: GradientDrawable) {
        when (StyleRepository.config(context).folder.openShape) {
            FolderOpenShape.SQUARE -> {
                background.setShape(GradientDrawable.RECTANGLE)
                background.setCornerRadius(0f)
            }
            FolderOpenShape.ROUNDED_SQUARE -> {
                background.setShape(GradientDrawable.RECTANGLE)
                background.setCornerRadius(defaultOpenCornerRadius(context))
            }
            FolderOpenShape.OVAL, FolderOpenShape.CIRCLE -> {
                // The folder's clip supplies the ellipse. An oval drawable would intersect that
                // clip with a second, full-size ellipse and cut the moving outline near its icon.
                background.setShape(GradientDrawable.RECTANGLE)
                background.setCornerRadius(0f)
            }
        }
    }

    /** Makes the background of [folder] a [plain] rectangle or gives it back its own shape. */
    @JvmStatic
    fun setPlainFolderBackground(folder: Folder, plain: Boolean) {
        // Backgrounds loaded from the same resource share their shape until they are mutated.
        val background = folder.background?.mutate() as? GradientDrawable ?: return
        if (plain) {
            background.setShape(GradientDrawable.RECTANGLE)
            background.setCornerRadius(0f)
        } else {
            applyOpenFolderShape(folder.context, background)
        }
    }

    private fun openFolderRadius(folder: Folder): Float = defaultOpenCornerRadius(folder.context)

    internal fun openFolderPathInBounds(
        shape: FolderOpenShape,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        cornerRadius: Float,
    ): Path {
        val path = Path()
        val w = (right - left).coerceAtLeast(0f)
        val h = (bottom - top).coerceAtLeast(0f)
        when (shape) {
            FolderOpenShape.SQUARE -> path.addRect(left, top, right, bottom, Path.Direction.CW)
            FolderOpenShape.ROUNDED_SQUARE -> {
                val radius = cornerRadius.coerceIn(0f, min(w, h) / 2f)
                path.addRoundRect(left, top, right, bottom, radius, radius, Path.Direction.CW)
            }
            FolderOpenShape.OVAL -> path.addOval(left, top, right, bottom, Path.Direction.CW)
            FolderOpenShape.CIRCLE -> {
                val radius = min(w, h) / 2f
                path.addCircle((left + right) / 2f, (top + bottom) / 2f, radius, Path.Direction.CW)
            }
        }
        return path
    }

    private fun openFolderPath(
        shape: FolderOpenShape,
        width: Float,
        height: Float,
        cornerRadius: Float,
        inset: Float = 0f,
    ): Path {
        val adjustedRadius = if (shape == FolderOpenShape.ROUNDED_SQUARE) {
            cornerRadius - inset
        } else {
            cornerRadius
        }
        return openFolderPathInBounds(
            shape = shape,
            left = inset,
            top = inset,
            right = width - inset,
            bottom = height - inset,
            cornerRadius = adjustedRadius,
        )
    }

    private data class OpenFolderBaseStyle(
        val contentPaddingLeft: Int,
        val contentPaddingTop: Int,
        val contentPaddingRight: Int,
        val contentPaddingBottom: Int,
        val folderPaddingBottom: Int,
    )

    private val openFolderBaseStyles = WeakHashMap<Folder, OpenFolderBaseStyle>()

    /** Stores stock folder spacing once and applies the current opened-folder text color. */
    @JvmStatic
    fun installOpenFolderStyle(folder: Folder) {
        val content = folder.getContent()
        openFolderBaseStyles[folder] = OpenFolderBaseStyle(
            content.paddingLeft,
            content.paddingTop,
            content.paddingRight,
            content.paddingBottom,
            folder.paddingBottom,
        )
        applyOpenFolderTextColors(folder)
    }

    /** Re-applies opened-folder background, shape-aware padding and contrast text. */
    @JvmStatic
    fun updateOpenFolderStyle(folder: Folder) {
        val background = folder.background as? GradientDrawable
        if (background != null) applyOpenFolderBackground(folder.context, background)
        val content = folder.getContent()
        val base = openFolderBaseStyles.getOrPut(folder) {
            OpenFolderBaseStyle(
                content.paddingLeft,
                content.paddingTop,
                content.paddingRight,
                content.paddingBottom,
                folder.paddingBottom,
            )
        }
        val gridWidth = content.desiredWidth - content.paddingLeft - content.paddingRight
        val gridHeight = content.desiredHeight - content.paddingTop - content.paddingBottom
        if (gridWidth > 0 && gridHeight > 0) {
            val title = folder.getUpboxFolderName().text
            val titleWidth = if (title == null || title.isEmpty()) {
                0
            } else {
                kotlin.math.ceil(
                    folder.getUpboxFolderName().paint.measureText(
                        title, 0, title.length,
                    ).toDouble(),
                ).toInt()
            }
            val metrics = FolderOpenGeometry.metrics(
                gridWidth = gridWidth.toFloat(),
                gridHeight = gridHeight.toFloat(),
                titleWidth = titleWidth.toFloat(),
                footerHeight = folder.getUpboxFooterHeight().toFloat(),
                baseContentPaddingLeft = base.contentPaddingLeft.toFloat(),
                baseContentPaddingTop = base.contentPaddingTop.toFloat(),
                baseContentPaddingRight = base.contentPaddingRight.toFloat(),
                baseFolderPaddingBottom = base.folderPaddingBottom.toFloat(),
                shape = StyleRepository.config(folder.context).folder.openShape,
            )
            content.setPadding(
                metrics.contentPaddingLeft,
                metrics.contentPaddingTop,
                metrics.contentPaddingRight,
                base.contentPaddingBottom,
            )
            folder.setPadding(
                folder.paddingLeft,
                folder.paddingTop,
                folder.paddingRight,
                metrics.folderPaddingBottom,
            )
        }
        applyOpenFolderTextColors(folder)
        folder.requestLayout()
    }

    /** Smoothly morphs the closed folder shape into the configured opened folder shape. */
    @JvmStatic
    fun createOpenFolderRevealAnimator(
        context: Context,
        folder: Folder,
        shapeDelegate: ShapeDelegate,
        startRect: Rect,
        endRect: Rect,
        @Suppress("UNUSED_PARAMETER") endRadius: Float,
        isReversed: Boolean,
    ): ValueAnimator = createOpenFolderRevealAnimator(
        context,
        folder,
        folder as View,
        shapeDelegate,
        startRect,
        endRect,
        endRadius,
        isReversed,
    )

    @JvmStatic
    fun createOpenFolderRevealAnimator(
        context: Context,
        folder: Folder,
        target: View,
        shapeDelegate: ShapeDelegate,
        startRect: Rect,
        endRect: Rect,
        @Suppress("UNUSED_PARAMETER") endRadius: Float,
        isReversed: Boolean,
    ): ValueAnimator {
        val openShape = StyleRepository.config(context).folder.openShape
        val cornerRadius = FolderOpenGeometry.cornerRadius(
            openShape,
            defaultOpenCornerRadius(context),
        )
        return OpenFolderReveal.createAnimator(
            target,
            shapeDelegate,
            startRect,
            endRect,
            openShape,
            cornerRadius,
            isReversed,
        )
    }

    private fun themeFolderBackgroundColor(context: Context): Int {
        val folderBackground = Themes.getAttrColor(context, R.attr.folderBackgroundColor)
        val windowBackground = Themes.getAttrColor(context, android.R.attr.colorBackground)
        val fallback = if (Color.alpha(windowBackground) == 255) {
            windowBackground
        } else {
            if (Utilities.isDarkTheme(context)) Color.BLACK else Color.WHITE
        }
        if (folderBackground == 0) return fallback
        return if (Color.alpha(folderBackground) == 255) {
            folderBackground
        } else {
            FolderOpenTextColor.compositeOver(folderBackground, fallback)
        }
    }

    /** Auto-contrast color or explicit override for opened folder title and child labels. */
    @JvmStatic
    fun openFolderTextColor(context: Context): Int {
        val folder = StyleRepository.config(context).folder
        return FolderOpenTextColor.resolve(
            customOpenColor = folder.openBackgroundColor,
            stockOpenColor = resolveFolderBackgroundColor(context),
            stockOpenAlpha = getFolderBackgroundAlpha(context),
            themeColor = themeFolderBackgroundColor(context),
            manualColor = folder.openTextColor,
            luminance = { ColorUtils.calculateLuminance(it).toFloat() },
        )
    }

    private fun applyOpenFolderTextColorToView(view: View, color: Int) {
        when (view) {
            is BubbleTextView -> view.setTextColor(color)
            is AppPairIcon -> view.getTitleTextView()?.setTextColor(color)
        }
    }

    @JvmStatic
    fun applyOpenFolderTextColors(folder: Folder) {
        val color = openFolderTextColor(folder.context)
        folder.getUpboxFolderName()?.let { name: TextView ->
            name.setTextColor(color)
            name.setHintTextColor(ColorUtils.setAlphaComponent(color, 0x99))
        }
        for (view in folder.getIconsInReadingOrder()) {
            applyOpenFolderTextColorToView(view, color)
        }
    }

    @JvmStatic
    fun applyOpenFolderItemTextColor(folder: Folder, item: View) {
        applyOpenFolderTextColorToView(item, openFolderTextColor(folder.context))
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

    private val folderClips = WeakHashMap<Folder, FolderClip>()

    /** Outline state of [folder]; the same object for all of its animations. */
    @JvmStatic
    fun folderClip(folder: Folder): FolderClip = folderClips.getOrPut(folder) { FolderClip() }

    @JvmStatic
    fun setFolderClipProgress(target: Any?, progress: Float) {
        if (target is Folder) folderClip(target).progress = progress.coerceIn(0f, 1f)
        if (target is OpenFolderReveal.OutlineRelay) target.show(progress.coerceIn(0f, 1f))
    }

    /** Remembers the outline that a reveal animation has just set on the folder view [target]. */
    internal fun setFolderClip(target: View, progress: Float, outline: PathWrapper) {
        setFolderClipProgress(target, progress)
        if (target is Folder) folderClip(target).outline = outline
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

    private val animationBorderPaint = borderPaint()

    /**
     * Draws the border of a folder that opens or closes. Folders with their own icon motion get it
     * later, on top of their icons, and clip their parts themselves.
     */
    @JvmStatic
    fun drawFolderAnimationBorder(folder: Folder, canvas: Canvas, path: Path) {
        if (!UpboxFolderMotion.liftClip(folder, canvas)) drawAnimationBorder(folder, canvas, path)
    }

    private fun drawAnimationBorder(folder: Folder, canvas: Canvas, path: Path) {
        val config = StyleRepository.config(folder.context).folder
        val progress = folderClip(folder).progress
        val density = folder.resources.displayMetrics.density
        val iconWidth = config.iconBorderWidthDp * density
        val openWidth = config.openBorderWidthDp * density
        val color: Int
        val width: Float
        if (config.iconBorderEnabled && config.openBorderEnabled) {
            color = ColorUtils.blendARGB(config.iconBorderColor, config.openBorderColor, progress)
            width = iconWidth + (openWidth - iconWidth) * progress
        } else if (config.iconBorderEnabled) {
            color = applyAlpha(config.iconBorderColor, 1f - progress)
            width = iconWidth
        } else if (config.openBorderEnabled) {
            color = applyAlpha(config.openBorderColor, progress)
            width = openWidth
        } else {
            return
        }
        if (Color.alpha(color) == 0 || width <= 0f) return
        animationBorderPaint.color = color
        // The canvas is clipped to the path, so only the inner half of this stroke remains.
        animationBorderPaint.strokeWidth = width * 2f
        canvas.drawPath(path, animationBorderPaint)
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
    fun drawOrder(container: ViewGroup, childCount: Int, i: Int): Int =
        UpboxFolderMotion.childDrawingOrder(container, childCount, i)

    @JvmStatic
    fun drawFolderAnimationBackdrop(view: BubbleTextView, canvas: Canvas) {
        UpboxFolderMotion.drawBackdrop(view, canvas)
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

    /** Draws what lies above the icons of a folder that opens or closes, as on its closed icon. */
    @JvmStatic
    fun drawFolderAnimationBadge(folder: Folder, canvas: Canvas, clipPath: Path?) {
        if (clipPath != null && UpboxFolderMotion.clipsParts(folder)) {
            canvas.withClip(clipPath) { drawAnimationBorder(folder, this, clipPath) }
        }
        UpboxFolderBadge.draw(folder, canvas, clipPath)
    }

    @JvmStatic
    fun drawBubbleBadge(
        view: BubbleTextView,
        canvas: Canvas,
        renderer: DotRenderer?,
        params: DotRenderer.DrawParams?,
        info: DotInfo?,
    ): Boolean {
        if (params == null) return false
        // The closed folder preview has no app badges, so they grow and shrink with its icons.
        val scale = params.scale
        params.scale = scale * UpboxFolderMotion.badgeScale(view)
        val drawn = drawNotificationBadge(
            context = view.context,
            canvas = canvas,
            renderer = renderer,
            params = params,
            count = info?.notificationCount ?: 0,
            iconSize = view.iconSize,
            appColor = params.appColor,
        )
        params.scale = scale
        return drawn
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
