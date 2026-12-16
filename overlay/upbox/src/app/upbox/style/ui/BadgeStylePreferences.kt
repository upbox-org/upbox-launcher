package app.upbox.style.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.preferences2.firstCached
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.controls.ListPreference
import app.lawnchair.ui.preferences.components.controls.ListPreferenceEntry
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.lawnchair.ui.preferences.components.layout.ExpandAndShrink
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.components.layout.PreferenceTemplate
import app.upbox.style.StyleHooks
import app.upbox.style.StyleRepository
import app.upbox.style.model.BadgeBackgroundSource
import app.upbox.style.model.BadgeGeometry
import app.upbox.style.model.BadgeMode
import app.upbox.style.model.BadgeShape
import app.upbox.style.model.BadgeStyleConfig
import com.android.launcher3.R
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun UpboxBadgeStylePreferences(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var config by remember { mutableStateOf(StyleRepository.config(context)) }
    val prefs2 = remember { PreferenceManager2.getInstance(context) }

    val stockDotColor = remember { StyleHooks.defaultBadgeColor(context) }
    val stockTextColor = remember {
        val option = prefs2.notificationDotTextColor.firstCached(prefs2)
        val resolved = option.colorPreferenceEntry.lightColor.invoke(context)
        if (resolved != 0) resolved else android.graphics.Color.WHITE
    }

    val updateBadge: ((BadgeStyleConfig) -> BadgeStyleConfig) -> Unit = { transform ->
        val next = config.copy(badge = transform(config.badge))
        StyleRepository.write(context, next)
        config = next
    }

    PreferenceLayout(
        label = stringResource(R.string.upbox_badge_style_title),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup(
            heading = stringResource(R.string.upbox_badge_style_preview),
            description = stringResource(R.string.upbox_badge_style_preview_description),
        ) {
            BadgeStylePreview(
                config = config.badge,
                stockDotColor = stockDotColor,
                stockTextColor = stockTextColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        PreferenceGroup(heading = stringResource(R.string.upbox_badge_style_content_section)) {
            ListPreference(
                entries = listOf(
                    ListPreferenceEntry(BadgeMode.DOT) {
                        stringResource(R.string.upbox_badge_style_mode_dot)
                    },
                    ListPreferenceEntry(BadgeMode.NUMBER) {
                        stringResource(R.string.upbox_badge_style_number)
                    },
                ),
                value = config.badge.mode,
                onValueChange = { mode -> updateBadge { it.copy(mode = mode) } },
                label = stringResource(R.string.upbox_badge_style_mode),
            )
            ListPreference(
                entries = listOf(
                    ListPreferenceEntry(BadgeShape.CIRCLE) {
                        stringResource(R.string.upbox_badge_shape_circle)
                    },
                    ListPreferenceEntry(BadgeShape.PILL) {
                        stringResource(R.string.upbox_badge_shape_pill)
                    },
                    ListPreferenceEntry(BadgeShape.ROUNDED_SQUARE) {
                        stringResource(R.string.upbox_badge_shape_rounded_square)
                    },
                    ListPreferenceEntry(BadgeShape.SQUARE) {
                        stringResource(R.string.upbox_badge_shape_square)
                    },
                ),
                value = config.badge.shape,
                onValueChange = { shape -> updateBadge { it.copy(shape = shape) } },
                label = stringResource(R.string.upbox_badge_style_shape),
            )
        }

        PreferenceGroup(heading = stringResource(R.string.upbox_badge_style_colors_section)) {
            ListPreference(
                entries = listOf(
                    ListPreferenceEntry(BadgeBackgroundSource.STOCK) {
                        stringResource(R.string.upbox_badge_style_bg_stock)
                    },
                    ListPreferenceEntry(BadgeBackgroundSource.CUSTOM) {
                        stringResource(R.string.upbox_badge_style_bg_custom)
                    },
                    ListPreferenceEntry(BadgeBackgroundSource.APP_ICON) {
                        stringResource(R.string.upbox_badge_style_bg_app_icon)
                    },
                ),
                value = config.badge.backgroundSource,
                onValueChange = { source ->
                    updateBadge { it.copy(backgroundSource = source) }
                },
                label = stringResource(R.string.upbox_badge_style_background),
            )
            ExpandAndShrink(visible = config.badge.backgroundSource == BadgeBackgroundSource.CUSTOM) {
                UpboxColorPreference(
                    label = stringResource(R.string.upbox_badge_style_background_color),
                    color = config.badge.backgroundColor,
                    stockPreviewColor = stockDotColor,
                    allowStock = false,
                    onColorChange = { color ->
                        if (color != null) updateBadge { it.copy(backgroundColor = color) }
                    },
                )
            }
            ExpandAndShrink(visible = config.badge.mode == BadgeMode.NUMBER) {
                UpboxColorPreference(
                    label = stringResource(R.string.upbox_badge_style_number_color),
                    color = config.badge.numberColor,
                    stockPreviewColor = stockTextColor,
                    onColorChange = { color -> updateBadge { it.copy(numberColor = color) } },
                )
            }
        }

        val borderAdapter = config.badge.borderEnabled
        PreferenceGroup(
            heading = stringResource(R.string.upbox_badge_style_border_section),
            description = stringResource(R.string.upbox_badge_style_border_section_description),
        ) {
            SwitchPreference(
                checked = borderAdapter,
                onCheckedChange = { enabled ->
                    updateBadge { it.copy(borderEnabled = enabled) }
                },
                label = stringResource(R.string.upbox_badge_style_border),
                description = stringResource(
                    if (borderAdapter) {
                        R.string.upbox_badge_style_border_on
                    } else {
                        R.string.upbox_badge_style_border_off
                    },
                ),
            )
            ExpandAndShrink(visible = borderAdapter) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    UpboxColorPreference(
                        label = stringResource(R.string.upbox_badge_style_border_color),
                        color = config.badge.borderColor,
                        stockPreviewColor = BadgeStyleConfig.DEFAULT_BORDER_COLOR,
                        allowStock = false,
                        onColorChange = { color ->
                            if (color != null) updateBadge { it.copy(borderColor = color) }
                        },
                    )
                    StyleWidthSlider(
                        label = stringResource(R.string.upbox_badge_style_border_width),
                        value = config.badge.borderWidthDp,
                        onValueChange = { width ->
                            updateBadge {
                                it.copy(borderWidthDp = (width * 2f).roundToInt() / 2f)
                            }
                        },
                    )
                }
            }
        }

        PreferenceGroup {
            ClickablePreference(
                label = stringResource(R.string.upbox_badge_style_reset),
                confirmationText = stringResource(R.string.upbox_badge_style_reset_confirmation),
                onClick = {
                    val next = config.copy(badge = BadgeStyleConfig.DEFAULT)
                    StyleRepository.write(context, next)
                    config = next
                },
            )
        }
    }
}

@Composable
private fun StyleWidthSlider(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    PreferenceTemplate(
        modifier = modifier,
        title = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(label)
                    Text(
                        text = "$value dp",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Slider(
                    value = value,
                    onValueChange = onValueChange,
                    valueRange = 0.5f..5f,
                    steps = 8,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    )
}

@Composable
private fun BadgeStylePreview(
    config: BadgeStyleConfig,
    stockDotColor: Int,
    stockTextColor: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BadgePreviewTile(
            config = config,
            stockDotColor = stockDotColor,
            stockTextColor = stockTextColor,
            dark = false,
            modifier = Modifier.weight(1f),
        )
        BadgePreviewTile(
            config = config,
            stockDotColor = stockDotColor,
            stockTextColor = stockTextColor,
            dark = true,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun BadgePreviewTile(
    config: BadgeStyleConfig,
    stockDotColor: Int,
    stockTextColor: Int,
    dark: Boolean,
    modifier: Modifier = Modifier,
) {
    val background = if (dark) Color(0xFF1C1B1F) else Color(0xFFF6F7FB)
    val iconColor = if (dark) Color(0xFF8AB4F8) else Color(0xFF4C6FFF)
    val previewDescription = stringResource(
        if (dark) R.string.upbox_badge_preview_dark else R.string.upbox_badge_preview_light,
    )

    Box(
        modifier = modifier
            .height(132.dp)
            .clip(MaterialTheme.shapes.large)
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .size(96.dp)
                .semantics { contentDescription = previewDescription },
        ) {
            val iconSize = size.minDimension * 0.78f
            val left = (size.width - iconSize) / 2f
            val top = (size.height - iconSize) / 2f
            drawRoundRect(
                color = iconColor,
                topLeft = Offset(left, top),
                size = Size(iconSize, iconSize),
                cornerRadius = CornerRadius(iconSize * 0.24f, iconSize * 0.24f),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.9f),
                radius = iconSize * 0.18f,
                center = Offset(size.width / 2f, size.height / 2f),
            )
            val showNumber = config.mode == BadgeMode.NUMBER
            val bg = when (config.backgroundSource) {
                BadgeBackgroundSource.APP_ICON -> iconColor.toArgb()
                BadgeBackgroundSource.CUSTOM -> config.backgroundColor
                BadgeBackgroundSource.STOCK -> stockDotColor
            }
            val numberColor = config.numberColor ?: run {
                val opaque = android.graphics.Color.rgb(
                    android.graphics.Color.red(bg),
                    android.graphics.Color.green(bg),
                    android.graphics.Color.blue(bg),
                )
                if (ColorUtils.calculateLuminance(opaque) > 0.5) {
                    android.graphics.Color.BLACK
                } else {
                    stockTextColor
                }
            }
            drawPreviewBadge(
                config = config,
                showNumber = showNumber,
                count = 12,
                bg = bg,
                numberColor = numberColor,
                iconSizePx = iconSize,
                center = Offset(left + iconSize * 0.86f, top + iconSize * 0.14f),
            )
        }
    }
}

private fun DrawScope.drawPreviewBadge(
    config: BadgeStyleConfig,
    showNumber: Boolean,
    count: Int,
    bg: Int,
    numberColor: Int,
    iconSizePx: Float,
    center: Offset,
) {
    val height = max(BadgeGeometry.height(iconSizePx, showNumber), 1f)
    val text = if (showNumber) BadgeGeometry.displayText(count) else ""
    val baseTextSize = BadgeGeometry.textSize(height)
    val textPaint = if (showNumber) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = baseTextSize
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
    } else {
        null
    }
    val measuredTextWidth = textPaint?.measureText(text) ?: 0f
    val width = BadgeGeometry.width(config.shape, height, measuredTextWidth)
    val halfWidth = width / 2f
    val halfHeight = height / 2f
    val cornerRadius = BadgeGeometry.cornerRadius(config.shape, width, height)

    drawRoundRect(
        color = Color(bg),
        topLeft = Offset(center.x - halfWidth, center.y - halfHeight),
        size = Size(width, height),
        cornerRadius = CornerRadius(cornerRadius, cornerRadius),
    )
    if (config.borderEnabled) {
        val borderWidth = config.borderWidthDp.dp.toPx()
        val inset = borderWidth / 2f
        val innerWidth = width - borderWidth
        val innerHeight = height - borderWidth
        if (innerWidth > 0f && innerHeight > 0f && borderWidth > 0f) {
            val innerCorner = BadgeGeometry.borderCornerRadius(
                config.shape,
                width,
                height,
                borderWidth,
            )
            drawRoundRect(
                color = Color(config.borderColor),
                topLeft = Offset(center.x - halfWidth + inset, center.y - halfHeight + inset),
                size = Size(innerWidth, innerHeight),
                cornerRadius = CornerRadius(innerCorner, innerCorner),
                style = Stroke(width = borderWidth),
            )
        }
    }
    if (showNumber && textPaint != null) {
        textPaint.color = numberColor
        textPaint.textSize = BadgeGeometry.fitTextSize(
            baseTextSize,
            measuredTextWidth,
            width * BadgeGeometry.TEXT_MAX_WIDTH_FACTOR,
        )
        drawIntoCanvas { canvas ->
            val metrics = textPaint.fontMetrics
            val baseline = center.y - (metrics.ascent + metrics.descent) / 2f
            canvas.nativeCanvas.drawText(text, center.x, baseline, textPaint)
        }
    }
}

private fun Color.toArgb(): Int =
    android.graphics.Color.argb(
        (alpha * 255f).roundToInt(),
        (red * 255f).roundToInt(),
        (green * 255f).roundToInt(),
        (blue * 255f).roundToInt(),
    )
