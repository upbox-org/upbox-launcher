package app.upbox.style

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.preferences2.firstCached
import app.upbox.style.model.BadgeBackgroundSource
import app.upbox.style.model.BadgeGeometry
import app.upbox.style.model.BadgeStyleConfig
import com.android.launcher3.R
import kotlin.math.max

/**
 * Shared notification badge painting for home screen icons, folders and the Recents icon strip.
 *
 * The caller resolves the background colour and the anchor; the pill/circle/square shape, border,
 * alpha and text fitting come from the home screen notification badge style.
 */
object NotificationBadgePainter {

    data class Metrics(
        val showNumber: Boolean,
        val text: String,
        val width: Float,
        val height: Float,
        val textSize: Float,
        val measuredTextWidth: Float,
    )

    fun metrics(
        context: Context,
        badge: BadgeStyleConfig,
        count: Int,
        showNumber: Boolean,
        iconSize: Float,
        sizeScale: Float = 1f,
        heightPx: Float? = null,
    ): Metrics {
        var height = max(heightPx ?: BadgeGeometry.height(iconSize * sizeScale, showNumber), 1f)
        val text = if (showNumber) BadgeGeometry.displayText(count) else ""
        val textPaint = if (showNumber) {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                typeface = badgeTypeface(context)
            }
        } else {
            null
        }
        var measuredTextWidth = 0f
        if (textPaint != null) {
            textPaint.textSize = BadgeGeometry.textSize(height)
            measuredTextWidth = textPaint.measureText(text)
        }
        val width = BadgeGeometry.width(badge.shape, height, measuredTextWidth)
        val baseTextSize = if (showNumber) BadgeGeometry.textSize(height) else 0f
        val textSize = if (showNumber) {
            BadgeGeometry.fitTextSize(
                baseTextSize,
                measuredTextWidth,
                width * BadgeGeometry.TEXT_MAX_WIDTH_FACTOR,
            )
        } else {
            0f
        }
        return Metrics(showNumber, text, width, height, textSize, measuredTextWidth)
    }

    fun draw(
        context: Context,
        canvas: Canvas,
        badge: BadgeStyleConfig,
        metrics: Metrics,
        centerX: Float,
        centerY: Float,
        background: Int,
        opacity: Float = 1f,
        scale: Float = 1f,
        clipBounds: Rect? = null,
        leftAlign: Boolean = false,
    ) {
        val halfWidth = metrics.width / 2f
        val halfHeight = metrics.height / 2f
        var offsetX = 0f
        var offsetY = 0f
        if (clipBounds != null) {
            offsetX = if (leftAlign) {
                max(0f, clipBounds.left - (centerX - halfWidth))
            } else {
                minOf(0f, clipBounds.right - (centerX + halfWidth))
            }
            offsetY = max(0f, clipBounds.top - (centerY - halfHeight))
        }
        val textPaint = if (metrics.showNumber) {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = metrics.textSize
                textAlign = Paint.Align.CENTER
                typeface = badgeTypeface(context)
            }
        } else {
            null
        }
        canvas.save()
        canvas.translate(centerX + offsetX, centerY + offsetY)
        canvas.scale(scale, scale)

        val cornerRadius = BadgeGeometry.cornerRadius(badge.shape, metrics.width, metrics.height)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.style = Paint.Style.FILL
        paint.color = StyleHooks.applyAlpha(background, opacity)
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
                paint.color = StyleHooks.applyAlpha(badge.borderColor, opacity)
                val innerCorner = BadgeGeometry.borderCornerRadius(
                    badge.shape,
                    metrics.width,
                    metrics.height,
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

        if (metrics.showNumber && textPaint != null) {
            textPaint.color = StyleHooks.applyAlpha(
                badge.numberColor ?: stockNumberColor(context, background),
                opacity,
            )
            textPaint.textSize = metrics.textSize
            val fontMetrics = textPaint.fontMetrics
            val baseline = -(fontMetrics.ascent + fontMetrics.descent) / 2f
            canvas.drawText(metrics.text, 0f, baseline, textPaint)
        }
        canvas.restore()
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

    /** Background colour for a badge; [stockDotColor] is the resolved launcher dot colour. */
    fun background(
        badge: BadgeStyleConfig,
        appColor: Int,
        stockDotColor: Int,
    ): Int = when {
        badge.backgroundSource == BadgeBackgroundSource.APP_ICON && appColor != 0 -> appColor
        badge.backgroundSource == BadgeBackgroundSource.CUSTOM -> badge.backgroundColor
        else -> stockDotColor
    }
}
