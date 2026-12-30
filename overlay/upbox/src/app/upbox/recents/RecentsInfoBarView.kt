package app.upbox.recents

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.view.View
import app.upbox.recents.model.RamPressureTier
import app.upbox.recents.model.RecentsInfoBarPolicy
import app.upbox.recents.model.RecentsInfoBarStyle
import app.upbox.recents.model.RecentsLoadDisplay
import com.android.launcher3.R
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Single custom-drawn view for all four Recents info bar styles. Keeping one
 * view per host avoids any child add/detach mutation during Overview
 * transitions and gives exact measured bounds for collision avoidance.
 */
internal class RecentsInfoBarView(context: Context) : View(context) {
    data class Content(
        val style: RecentsInfoBarStyle = RecentsInfoBarStyle.MINIMAL,
        val freeBytes: Long = 0L,
        val totalBytes: Long = 0L,
        val openCount: Int = 0,
        val lockedCount: Int = 0,
        val cpuLoad: RecentsLoadDisplay = RecentsLoadDisplay.Hidden,
        val gpuLoad: RecentsLoadDisplay = RecentsLoadDisplay.Hidden,
    )

    private var content = Content()
    private var hasContent = false

    private val density = resources.displayMetrics.density
    private val regularTypeface = Typeface.create("sans-serif", Typeface.NORMAL)
    private val mediumTypeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    private val measurePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        isSubpixelText = true
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val ringRect = RectF()

    private val ramIcon: Drawable? =
        context.getDrawable(R.drawable.pixelart_memory_stick)?.mutate()
    private val appsIcon: Drawable? =
        context.getDrawable(R.drawable.pixelart_grid_2x2_2)?.mutate()
    private val cpuIcon: Drawable? =
        context.getDrawable(R.drawable.pixelart_cpu)?.mutate()
    private val gpuIcon: Drawable? =
        context.getDrawable(R.drawable.pixelart_gpu)?.mutate()

    private sealed class Part(val width: Float) {
        class Text(
            val text: String,
            val sizeSp: Float,
            val color: Int,
            val medium: Boolean,
            width: Float,
            val centerInWidth: Boolean = false,
        ) : Part(width)

        class Icon(
            val drawable: Drawable?,
            val sizePx: Float,
            val color: Int,
        ) : Part(sizePx)

        class Gap(width: Float) : Part(width)

        class Bar(
            val widthPx: Float,
            val heightPx: Float,
            val fraction: Float,
            val color: Int,
            val trackColor: Int,
        ) : Part(widthPx)

        class Ring(
            val sizePx: Float,
            val strokePx: Float,
            val fraction: Float,
            val color: Int,
            val trackColor: Int,
        ) : Part(sizePx)

        class Dot(val radiusPx: Float, val color: Int) : Part(radiusPx * 2f)

        class Divider(
            val widthPx: Float,
            val heightPx: Float,
            val color: Int,
        ) : Part(widthPx)

        class Badge(
            val text: String,
            val sizeSp: Float,
            val textColor: Int,
            val background: Int,
            val drawable: Drawable?,
            val iconSizePx: Float,
            val iconColor: Int,
            val heightPx: Float,
            val paddingPx: Float,
            val iconGapPx: Float,
            val locked: Boolean,
            val lockedColor: Int,
            width: Float,
        ) : Part(width)
    }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_NONE
        isClickable = false
        isFocusable = false
        contentDescription = buildContentDescription(content)
    }

    fun setContent(newContent: Content) {
        if (hasContent && newContent == content) return
        content = newContent
        hasContent = true
        contentDescription = buildContentDescription(newContent)
        requestLayout()
        invalidate()
    }

    override fun onConfigurationChanged(newConfig: Configuration?) {
        super.onConfigurationChanged(newConfig)
        requestLayout()
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val parts = buildParts()
        val paddingH = dp(horizontalPaddingDp(content.style))
        val desiredWidth = parts.sumOf { it.width.toDouble() }.toFloat() + paddingH * 2f
        val lineHeight = maxLineHeight(parts)
        val verticalPadding = dp(verticalPaddingDp(content.style))
        val desiredHeight = max(
            dp(RecentsInfoBarPolicy.preferredHeightDp(content.style).toFloat()),
            lineHeight + verticalPadding * 2f,
        )

        val widthMode = MeasureSpec.getMode(widthMeasureSpec)
        val widthSize = MeasureSpec.getSize(widthMeasureSpec).toFloat()
        val screenMax = (resources.displayMetrics.widthPixels - dp(16f)).coerceAtLeast(dp(80f))
        val maxWidth = if (widthMode == MeasureSpec.UNSPECIFIED) {
            screenMax
        } else {
            min(widthSize, screenMax)
        }
        val measuredWidth = if (widthMode == MeasureSpec.EXACTLY) {
            widthSize
        } else {
            desiredWidth.coerceAtMost(maxWidth).coerceAtLeast(1f)
        }

        val heightMode = MeasureSpec.getMode(heightMeasureSpec)
        val heightSize = MeasureSpec.getSize(heightMeasureSpec).toFloat()
        val measuredHeight = when (heightMode) {
            MeasureSpec.EXACTLY -> heightSize
            MeasureSpec.AT_MOST -> min(desiredHeight, heightSize)
            else -> desiredHeight
        }
        setMeasuredDimension(
            measuredWidth.roundToInt().coerceAtLeast(1),
            measuredHeight.roundToInt().coerceAtLeast(1),
        )
    }

    override fun onDraw(canvas: Canvas) {
        val style = content.style
        val dark = isNightMode()
        val parts = buildParts()
        val paddingH = dp(horizontalPaddingDp(style))
        val totalWidth = parts.sumOf { it.width.toDouble() }.toFloat()
        val available = (width - paddingH * 2f).coerceAtLeast(1f)
        val scaleX = if (totalWidth > available && totalWidth > 0f) {
            (available / totalWidth).coerceAtLeast(0.55f)
        } else {
            1f
        }
        val contentWidth = totalWidth * scaleX
        val startX = (width - contentWidth) / 2f
        val centerY = height / 2f
        val radius = height / 2f

        fillPaint.color = if (style == RecentsInfoBarStyle.MINIMAL) {
            RecentsInfoBarPolicy.LEGACY_PILL_BACKGROUND
        } else {
            RecentsInfoBarPolicy.pillBackgroundColor(dark)
        }
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, fillPaint)

        if (style != RecentsInfoBarStyle.MINIMAL) {
            val strokeWidth = dp(1f).coerceAtLeast(1f)
            strokePaint.color = RecentsInfoBarPolicy.pillStrokeColor(dark)
            strokePaint.strokeWidth = strokeWidth
            val inset = strokeWidth / 2f
            canvas.drawRoundRect(
                inset,
                inset,
                width - inset,
                height - inset,
                radius - inset,
                radius - inset,
                strokePaint,
            )
        }

        canvas.save()
        canvas.clipRect(0f, 0f, width.toFloat(), height.toFloat())
        canvas.translate(startX, 0f)
        if (scaleX != 1f) canvas.scale(scaleX, 1f)
        var x = 0f
        for (part in parts) {
            drawPart(canvas, part, x, centerY)
            x += part.width
        }
        canvas.restore()
    }

    private fun drawPart(canvas: Canvas, part: Part, x: Float, centerY: Float) {
        when (part) {
            is Part.Text -> {
                textPaint.textSize = sp(part.sizeSp)
                textPaint.typeface = if (part.medium) mediumTypeface else regularTypeface
                textPaint.color = part.color
                val fm = textPaint.fontMetrics
                val baseline = centerY - (fm.ascent + fm.descent) / 2f
                val textX = if (part.centerInWidth) {
                    x + (part.width - textPaint.measureText(part.text)) / 2f
                } else {
                    x
                }
                canvas.drawText(part.text, textX, baseline, textPaint)
            }

            is Part.Icon -> {
                val drawable = part.drawable ?: return
                drawable.setTint(part.color)
                val top = centerY - part.sizePx / 2f
                drawable.setBounds(
                    x.roundToInt(),
                    top.roundToInt(),
                    (x + part.sizePx).roundToInt(),
                    (top + part.sizePx).roundToInt(),
                )
                drawable.draw(canvas)
            }

            is Part.Gap -> Unit

            is Part.Bar -> {
                val top = centerY - part.heightPx / 2f
                val barRadius = part.heightPx / 2f
                fillPaint.color = part.trackColor
                canvas.drawRoundRect(
                    x,
                    top,
                    x + part.widthPx,
                    top + part.heightPx,
                    barRadius,
                    barRadius,
                    fillPaint,
                )
                val fraction = part.fraction.coerceIn(0f, 1f)
                if (fraction > 0f) {
                    val fillWidth = part.widthPx * fraction
                    val radius = min(barRadius, fillWidth / 2f)
                    fillPaint.color = part.color
                    canvas.drawRoundRect(
                        x,
                        top,
                        x + fillWidth,
                        top + part.heightPx,
                        radius,
                        radius,
                        fillPaint,
                    )
                }
            }

            is Part.Ring -> {
                val inset = part.strokePx / 2f
                ringRect.set(
                    x + inset,
                    centerY - part.sizePx / 2f + inset,
                    x + part.sizePx - inset,
                    centerY + part.sizePx / 2f - inset,
                )
                strokePaint.strokeWidth = part.strokePx
                strokePaint.color = part.trackColor
                canvas.drawArc(ringRect, 0f, 360f, false, strokePaint)
                val fraction = part.fraction.coerceIn(0f, 1f)
                if (fraction > 0f) {
                    strokePaint.color = part.color
                    canvas.drawArc(ringRect, -90f, 360f * fraction, false, strokePaint)
                }
            }

            is Part.Dot -> {
                fillPaint.color = part.color
                canvas.drawCircle(x + part.radiusPx, centerY, part.radiusPx, fillPaint)
            }

            is Part.Divider -> {
                val top = centerY - part.heightPx / 2f
                fillPaint.color = part.color
                canvas.drawRoundRect(
                    x,
                    top,
                    x + part.widthPx,
                    top + part.heightPx,
                    part.widthPx / 2f,
                    part.widthPx / 2f,
                    fillPaint,
                )
            }

            is Part.Badge -> {
                val top = centerY - part.heightPx / 2f
                val radius = part.heightPx / 2f
                fillPaint.color = part.background
                canvas.drawRoundRect(
                    x,
                    top,
                    x + part.width,
                    top + part.heightPx,
                    radius,
                    radius,
                    fillPaint,
                )
                var innerX = x + part.paddingPx
                val drawable = part.drawable
                if (drawable != null) {
                    drawable.setTint(part.iconColor)
                    val iconTop = centerY - part.iconSizePx / 2f
                    drawable.setBounds(
                        innerX.roundToInt(),
                        iconTop.roundToInt(),
                        (innerX + part.iconSizePx).roundToInt(),
                        (iconTop + part.iconSizePx).roundToInt(),
                    )
                    drawable.draw(canvas)
                    innerX += part.iconSizePx
                    if (part.text.isNotEmpty()) innerX += part.iconGapPx
                }
                if (part.text.isNotEmpty()) {
                    textPaint.textSize = sp(part.sizeSp)
                    textPaint.typeface = mediumTypeface
                    textPaint.color = part.textColor
                    val fm = textPaint.fontMetrics
                    val baseline = centerY - (fm.ascent + fm.descent) / 2f
                    canvas.drawText(part.text, innerX, baseline, textPaint)
                    innerX += measureTextWidth(part.text, part.sizeSp, medium = true)
                }
                if (part.locked) {
                    if (part.text.isNotEmpty() || drawable != null) innerX += part.iconGapPx
                    val dotRadius = dp(2.5f)
                    fillPaint.color = part.lockedColor
                    canvas.drawCircle(innerX + dotRadius, centerY, dotRadius, fillPaint)
                }
            }
        }
    }

    private fun buildParts(): List<Part> {
        val c = content
        val style = c.style
        val dark = isNightMode()
        val locale = Locale.getDefault()
        val (ramFree, ramTotal) = RecentsInfoBarPolicy.formatFreeAndTotal(
            c.freeBytes,
            c.totalBytes,
            locale,
        )
        val openCount = c.openCount.coerceAtLeast(0)
        val lockedCount = c.lockedCount.coerceIn(0, openCount)
        val appsText = if (openCount == 1) {
            context.getString(R.string.upbox_recents_info_apps_one)
        } else {
            context.getString(R.string.upbox_recents_info_apps, openCount)
        }
        val lockedText = if (lockedCount > 0) {
            context.getString(R.string.upbox_recents_info_locked, lockedCount)
        } else {
            ""
        }
        val cpuVisible = c.cpuLoad != RecentsLoadDisplay.Hidden
        val gpuVisible = c.gpuLoad != RecentsLoadDisplay.Hidden
        val primary = if (style == RecentsInfoBarStyle.MINIMAL) {
            RecentsInfoBarPolicy.LEGACY_PILL_TEXT
        } else {
            RecentsInfoBarPolicy.pillTextColor(dark)
        }
        val muted = if (style == RecentsInfoBarStyle.MINIMAL) {
            RecentsInfoBarPolicy.LEGACY_PILL_TEXT
        } else {
            RecentsInfoBarPolicy.pillMutedTextColor(dark)
        }
        val usedFraction = RecentsInfoBarPolicy.ramUsedFraction(c.freeBytes, c.totalBytes)
        val usedPercent = RecentsInfoBarPolicy.ramUsedPercent(c.freeBytes, c.totalBytes)
        val pressure = RecentsInfoBarPolicy.pressureForFraction(usedFraction)
        val ramAccent = RecentsInfoBarPolicy.ramAccentColor(pressure, dark)
        val track = RecentsInfoBarPolicy.meterTrackColor(dark)
        val divider = RecentsInfoBarPolicy.pillStrokeColor(dark)

        val parts = ArrayList<Part>()
        when (style) {
            RecentsInfoBarStyle.MINIMAL -> {
                val base = context.getString(
                    R.string.upbox_recents_info_bar,
                    ramFree,
                    ramTotal,
                    appsText + lockedText,
                )
                parts += textPart(base, 11f, primary, medium = false)
                if (cpuVisible) {
                    parts += textPart(" \u00b7 ", 11f, primary, medium = false)
                    parts += loadTextPart(
                        c.cpuLoad,
                        R.string.upbox_recents_info_cpu_value,
                        R.string.upbox_recents_info_cpu_placeholder,
                        11f,
                        primary,
                        muted,
                    )
                }
                if (gpuVisible) {
                    parts += textPart(" \u00b7 ", 11f, primary, medium = false)
                    parts += loadTextPart(
                        c.gpuLoad,
                        R.string.upbox_recents_info_gpu_value,
                        R.string.upbox_recents_info_gpu_placeholder,
                        11f,
                        primary,
                        muted,
                    )
                }
            }

            RecentsInfoBarStyle.ICONS_PILL -> {
                parts += Part.Icon(ramIcon, dp(14f), ramAccent)
                parts += Part.Gap(dp(3f))
                val ramCompact = context.getString(
                    R.string.upbox_recents_info_ram_compact,
                    ramFree,
                    ramTotal,
                )
                parts += textPart(ramCompact, 11f, primary, medium = false)
                parts += Part.Gap(dp(9f))
                parts += Part.Icon(appsIcon, dp(14f), primary)
                parts += Part.Gap(dp(3f))
                parts += textPart(appsText, 11f, primary, medium = false)
                if (lockedText.isNotEmpty()) {
                    parts += textPart(lockedText, 11f, muted, medium = false)
                }
                if (cpuVisible) {
                    parts += Part.Gap(dp(9f))
                    parts += Part.Icon(cpuIcon, dp(13f), RecentsInfoBarPolicy.cpuAccentColor(dark))
                    parts += Part.Gap(dp(3f))
                    parts += loadTextPart(
                        c.cpuLoad,
                        R.string.upbox_recents_info_cpu_value,
                        R.string.upbox_recents_info_cpu_placeholder,
                        10.5f,
                        primary,
                        muted,
                    )
                }
                if (gpuVisible) {
                    parts += Part.Gap(dp(9f))
                    parts += Part.Icon(gpuIcon, dp(13f), RecentsInfoBarPolicy.gpuAccentColor(dark))
                    parts += Part.Gap(dp(3f))
                    parts += loadTextPart(
                        c.gpuLoad,
                        R.string.upbox_recents_info_gpu_value,
                        R.string.upbox_recents_info_gpu_placeholder,
                        10.5f,
                        primary,
                        muted,
                    )
                }
            }

            RecentsInfoBarStyle.BAR_METER -> {
                parts += Part.Dot(dp(2.5f), ramAccent)
                parts += Part.Gap(dp(5f))
                val ramFreeText = context.getString(
                    R.string.upbox_recents_info_ram_free,
                    ramFree,
                    ramTotal,
                )
                parts += textPart(ramFreeText, 11f, primary, medium = false)
                parts += Part.Gap(dp(7f))
                parts += Part.Bar(
                    widthPx = dp(52f),
                    heightPx = dp(6f),
                    fraction = usedFraction,
                    color = ramAccent,
                    trackColor = track,
                )
                parts += Part.Gap(dp(7f))
                parts += textPart(appsText, 11f, primary, medium = false)
                if (lockedText.isNotEmpty()) {
                    parts += textPart(lockedText, 11f, muted, medium = false)
                }
                if (cpuVisible || gpuVisible) {
                    addSeparator(parts, divider)
                    if (cpuVisible) {
                        parts += loadTextPart(
                            c.cpuLoad,
                            R.string.upbox_recents_info_cpu_value,
                            R.string.upbox_recents_info_cpu_placeholder,
                            10.5f,
                            primary,
                            muted,
                        )
                    }
                    if (cpuVisible && gpuVisible) {
                        parts += Part.Gap(dp(4f))
                        parts += Part.Dot(dp(1.25f), muted)
                        parts += Part.Gap(dp(4f))
                    }
                    if (gpuVisible) {
                        parts += loadTextPart(
                            c.gpuLoad,
                            R.string.upbox_recents_info_gpu_value,
                            R.string.upbox_recents_info_gpu_placeholder,
                            10.5f,
                            primary,
                            muted,
                        )
                    }
                }
            }

            RecentsInfoBarStyle.DASHBOARD_MINI -> {
                parts += Part.Ring(
                    sizePx = dp(20f),
                    strokePx = dp(3f),
                    fraction = usedFraction,
                    color = ramAccent,
                    trackColor = track,
                )
                parts += Part.Gap(dp(5f))
                val ramLabel = context.getString(
                    R.string.upbox_recents_info_ram_percent,
                    usedPercent,
                )
                parts += textPart(ramLabel, 10.5f, primary, medium = true)
                if (cpuVisible) {
                    parts += Part.Gap(dp(10f))
                    parts += Part.Ring(
                        sizePx = dp(18f),
                        strokePx = dp(2.8f),
                        fraction = loadFraction(c.cpuLoad),
                        color = RecentsInfoBarPolicy.cpuAccentColor(dark),
                        trackColor = track,
                    )
                    parts += Part.Gap(dp(4f))
                    parts += loadTextPart(
                        c.cpuLoad,
                        R.string.upbox_recents_info_cpu_value,
                        R.string.upbox_recents_info_cpu_placeholder,
                        10.5f,
                        primary,
                        muted,
                    )
                }
                if (gpuVisible) {
                    parts += Part.Gap(dp(10f))
                    parts += Part.Ring(
                        sizePx = dp(18f),
                        strokePx = dp(2.8f),
                        fraction = loadFraction(c.gpuLoad),
                        color = RecentsInfoBarPolicy.gpuAccentColor(dark),
                        trackColor = track,
                    )
                    parts += Part.Gap(dp(4f))
                    parts += loadTextPart(
                        c.gpuLoad,
                        R.string.upbox_recents_info_gpu_value,
                        R.string.upbox_recents_info_gpu_placeholder,
                        10.5f,
                        primary,
                        muted,
                    )
                }
                parts += Part.Gap(dp(10f))
                parts += makeBadge(
                    text = openCount.toString(),
                    sizeSp = 11f,
                    textColor = primary,
                    background = RecentsInfoBarPolicy.badgeBackgroundColor(dark),
                    drawable = appsIcon,
                    iconSizePx = dp(12f),
                    iconColor = primary,
                    heightPx = dp(22f),
                    paddingPx = dp(7f),
                    iconGapPx = dp(4f),
                    locked = lockedCount > 0,
                    lockedColor = RecentsInfoBarPolicy.ramAccentColor(
                        RamPressureTier.ELEVATED,
                        dark,
                    ),
                )
            }
        }
        return parts
    }

    /** True when the reserved load widths fit the screen without shrinking or cutting. */
    internal fun contentFits(): Boolean {
        val parts = buildParts()
        val paddingH = dp(horizontalPaddingDp(content.style)) * 2f
        val desired = parts.sumOf { it.width.toDouble() }.toFloat() + paddingH
        val screenMax = (resources.displayMetrics.widthPixels - dp(16f)).coerceAtLeast(dp(80f))
        return desired <= screenMax + 0.5f
    }

    private fun loadFraction(load: RecentsLoadDisplay): Float = when (load) {
        is RecentsLoadDisplay.Value -> load.percent.coerceIn(0, 100) / 100f
        else -> 0f
    }

    private fun loadText(
        load: RecentsLoadDisplay,
        valueRes: Int,
        placeholderRes: Int,
    ): String? = when (load) {
        RecentsLoadDisplay.Hidden -> null
        RecentsLoadDisplay.Placeholder -> context.getString(placeholderRes)
        is RecentsLoadDisplay.Value -> context.getString(valueRes, load.percent)
    }

    private fun loadTextPart(
        load: RecentsLoadDisplay,
        valueRes: Int,
        placeholderRes: Int,
        sizeSp: Float,
        primary: Int,
        muted: Int,
    ): Part.Text {
        val text = loadText(load, valueRes, placeholderRes).orEmpty()
        val color = if (load == RecentsLoadDisplay.Placeholder) muted else primary
        val reserved = measureTextWidth(context.getString(valueRes, 100), sizeSp, medium = false)
        val width = max(measureTextWidth(text, sizeSp, medium = false), reserved)
        return Part.Text(text, sizeSp, color, medium = false, width = width, centerInWidth = true)
    }

    private fun addSeparator(parts: MutableList<Part>, color: Int) {
        parts += Part.Gap(dp(6f))
        parts += Part.Dot(dp(1.25f), color)
        parts += Part.Gap(dp(6f))
    }

    private fun textPart(text: String, sizeSp: Float, color: Int, medium: Boolean): Part.Text =
        Part.Text(
            text = text,
            sizeSp = sizeSp,
            color = color,
            medium = medium,
            width = measureTextWidth(text, sizeSp, medium),
        )

    private fun makeBadge(
        text: String,
        sizeSp: Float,
        textColor: Int,
        background: Int,
        drawable: Drawable?,
        iconSizePx: Float,
        iconColor: Int,
        heightPx: Float,
        paddingPx: Float,
        iconGapPx: Float,
        locked: Boolean,
        lockedColor: Int,
    ): Part.Badge {
        val textWidth = if (text.isEmpty()) 0f else measureTextWidth(text, sizeSp, medium = true)
        var width = paddingPx * 2f
        if (drawable != null) {
            width += iconSizePx
            if (text.isNotEmpty()) width += iconGapPx
        }
        width += textWidth
        if (locked) {
            if (text.isNotEmpty() || drawable != null) width += iconGapPx
            width += dp(5f)
        }
        return Part.Badge(
            text = text,
            sizeSp = sizeSp,
            textColor = textColor,
            background = background,
            drawable = drawable,
            iconSizePx = iconSizePx,
            iconColor = iconColor,
            heightPx = heightPx,
            paddingPx = paddingPx,
            iconGapPx = iconGapPx,
            locked = locked,
            lockedColor = lockedColor,
            width = width,
        )
    }

    private fun measureTextWidth(text: String, sizeSp: Float, medium: Boolean): Float {
        measurePaint.textSize = sp(sizeSp)
        measurePaint.typeface = if (medium) mediumTypeface else regularTypeface
        return measurePaint.measureText(text)
    }

    private fun maxLineHeight(parts: List<Part>): Float {
        var height = 0f
        for (part in parts) {
            when (part) {
                is Part.Text -> {
                    measurePaint.textSize = sp(part.sizeSp)
                    measurePaint.typeface = if (part.medium) mediumTypeface else regularTypeface
                    val fm = measurePaint.fontMetrics
                    height = max(height, fm.descent - fm.ascent)
                }
                is Part.Badge -> height = max(height, dp(11.5f) * 1.5f)
                is Part.Ring -> height = max(height, part.sizePx)
                else -> Unit
            }
        }
        return height
    }

    private fun horizontalPaddingDp(style: RecentsInfoBarStyle): Float = when (style) {
        RecentsInfoBarStyle.MINIMAL -> 10f
        RecentsInfoBarStyle.ICONS_PILL -> 9f
        RecentsInfoBarStyle.BAR_METER -> 10f
        RecentsInfoBarStyle.DASHBOARD_MINI -> 10f
    }

    private fun verticalPaddingDp(style: RecentsInfoBarStyle): Float = when (style) {
        RecentsInfoBarStyle.MINIMAL -> 5f
        else -> 4f
    }

    private fun buildContentDescription(c: Content): String {
        val locale = Locale.getDefault()
        val (ramFree, ramTotal) = RecentsInfoBarPolicy.formatFreeAndTotal(
            c.freeBytes,
            c.totalBytes,
            locale,
        )
        val open = c.openCount.coerceAtLeast(0)
        val locked = c.lockedCount.coerceIn(0, open)
        val apps = if (open == 1) {
            context.getString(R.string.upbox_recents_info_apps_one)
        } else {
            context.getString(R.string.upbox_recents_info_apps, open)
        }
        val lockedSuffix = if (locked > 0) {
            context.getString(R.string.upbox_recents_info_locked, locked)
        } else {
            ""
        }
        val base = context.getString(
            R.string.upbox_recents_info_bar,
            ramFree,
            ramTotal,
            apps + lockedSuffix,
        )
        val extras = ArrayList<String>(2)
        loadText(
            c.cpuLoad,
            R.string.upbox_recents_info_cpu_value,
            R.string.upbox_recents_info_cpu_placeholder,
        )?.let { extras += it }
        loadText(
            c.gpuLoad,
            R.string.upbox_recents_info_gpu_value,
            R.string.upbox_recents_info_gpu_placeholder,
        )?.let { extras += it }
        return if (extras.isEmpty()) {
            base
        } else {
            base + " \u00b7 " + extras.joinToString(" \u00b7 ")
        }
    }

    private fun isNightMode(): Boolean =
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    private fun dp(value: Float): Float = value * density

    private fun sp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)
}
