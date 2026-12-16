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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import app.upbox.style.StyleRepository
import app.upbox.style.model.BadgeBackgroundSource
import app.upbox.style.model.BadgeMode
import app.upbox.style.model.BadgeStyleConfig
import com.android.launcher3.R
import com.android.launcher3.util.Themes
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun UpboxBadgeStylePreferences(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var config by remember { mutableStateOf(StyleRepository.config(context)) }
    val prefs2 = remember { PreferenceManager2.getInstance(context) }

    val stockDotColor = remember {
        val option = prefs2.notificationDotColor.firstCached(prefs2)
        val resolved = option.colorPreferenceEntry.lightColor.invoke(context)
        if (resolved != 0) resolved else Themes.getAttrColor(context, R.attr.notificationDotColor)
    }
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
        PreferenceGroup(heading = stringResource(R.string.upbox_badge_style_preview)) {
            BadgeStylePreview(
                config = config.badge,
                stockDotColor = stockDotColor,
                stockTextColor = stockTextColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        PreferenceGroup(heading = stringResource(R.string.upbox_badge_style_mode)) {
            ListPreference(
                entries = listOf(
                    ListPreferenceEntry(BadgeMode.NUMBER) {
                        stringResource(R.string.upbox_badge_style_number)
                    },
                    ListPreferenceEntry(BadgeMode.DOT) {
                        stringResource(R.string.upbox_badge_style_mode_dot)
                    },
                ),
                value = config.badge.mode,
                onValueChange = { mode -> updateBadge { it.copy(mode = mode) } },
                label = stringResource(R.string.upbox_badge_style_mode),
            )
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
        }

        val borderAdapter = config.badge.borderEnabled
        PreferenceGroup(heading = stringResource(R.string.upbox_badge_style_border)) {
            SwitchPreference(
                checked = borderAdapter,
                onCheckedChange = { enabled ->
                    updateBadge { it.copy(borderEnabled = enabled) }
                },
                label = stringResource(R.string.upbox_badge_style_border),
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

        ExpandAndShrink(visible = config.badge.mode == BadgeMode.NUMBER) {
            PreferenceGroup(heading = stringResource(R.string.upbox_badge_style_number_color)) {
                UpboxColorPreference(
                    label = stringResource(R.string.upbox_badge_style_number_color),
                    color = config.badge.numberColor,
                    stockPreviewColor = stockTextColor,
                    onColorChange = { color -> updateBadge { it.copy(numberColor = color) } },
                )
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
    val size = (if (showNumber) 0.348f else 0.228f) * iconSizePx
    val radius = max(size * 0.5f, 0.5f)
    drawCircle(color = Color(bg), radius = radius, center = center)
    if (config.borderEnabled) {
        val width = config.borderWidthDp.dp.toPx()
        drawCircle(
            color = Color(config.borderColor),
            radius = (radius - width / 2f).coerceAtLeast(0f),
            center = center,
            style = Stroke(width = width),
        )
    }
    if (showNumber) {
        drawIntoCanvas { canvas ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = numberColor
                textSize = size * 0.65f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.DEFAULT_BOLD
            }
            val metrics = paint.fontMetrics
            val baseline = center.y - (metrics.ascent + metrics.descent) / 2f
            canvas.nativeCanvas.drawText(min(count, 99).toString(), center.x, baseline, paint)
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
