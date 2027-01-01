package app.upbox.style.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.controls.ListPreference
import app.lawnchair.ui.preferences.components.controls.ListPreferenceEntry
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.lawnchair.ui.preferences.components.layout.ExpandAndShrink
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.components.layout.PreferenceTemplate
import app.lawnchair.ui.preferences.destinations.iconShapeEntries
import app.lawnchair.util.getFolderBackgroundAlpha
import app.lawnchair.util.resolveFolderBackgroundColor
import app.lawnchair.util.resolveFolderPreviewColor
import app.upbox.style.StyleHooks
import app.upbox.style.StyleRepository
import app.upbox.style.model.FolderIconShapeKeys
import app.upbox.style.model.FolderOpenShape
import app.upbox.style.model.FolderPreviewLayout
import app.upbox.style.model.FolderPreviewStyle
import app.upbox.style.model.FolderStyleConfig
import app.upbox.style.model.StyleConfig
import com.android.launcher3.R
import com.android.launcher3.graphics.ThemeManager
import androidx.core.graphics.ColorUtils
import kotlin.math.min
import kotlin.math.roundToInt

private val FOLDER_PREVIEW_ICON_COLORS = listOf(
    Color(0xFF22D3EE),
    Color(0xFFF472B6),
    Color(0xFFFACC15),
    Color(0xFF4ADE80),
)

@Composable
private fun folderOpenShapeLabel(shape: FolderOpenShape): String {
    val name = stringResource(
        when (shape) {
            FolderOpenShape.SQUARE -> R.string.upbox_folder_open_shape_square
            FolderOpenShape.ROUNDED_SQUARE -> R.string.upbox_folder_open_shape_rounded_square
            FolderOpenShape.OVAL -> R.string.upbox_folder_open_shape_oval
            FolderOpenShape.CIRCLE -> R.string.upbox_folder_open_shape_circle
        },
    )
    return if (shape == FolderOpenShape.OVAL || shape == FolderOpenShape.CIRCLE) {
        stringResource(R.string.upbox_folder_open_shape_experimental, name)
    } else {
        name
    }
}

@Composable
private fun folderOpenShapeDescription(shape: FolderOpenShape): String {
    val value = folderOpenShapeLabel(shape)
    val note = stringResource(R.string.upbox_folder_open_shape_experimental_description)
    return "$value\n$note"
}

@Composable
fun UpboxFolderStylePreferences(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var config by remember { mutableStateOf(StyleRepository.config(context)) }

    val update: ((StyleConfig) -> StyleConfig) -> Unit = { transform ->
        val next = transform(config)
        StyleRepository.write(context, next)
        config = next
    }
    val updateFolder: ((FolderStyleConfig) -> FolderStyleConfig) -> Unit = { transform ->
        update { it.copy(folder = transform(it.folder)) }
    }

    PreferenceLayout(
        label = stringResource(R.string.upbox_folder_style_title),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup(
            heading = stringResource(R.string.upbox_folder_preview_section),
            description = stringResource(R.string.upbox_folder_preview_description),
        ) {
            FolderStylePreview(
                config = config.folder,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        val iconBorderAdapter = config.folder.iconBorderEnabled
        PreferenceGroup(
            heading = stringResource(R.string.upbox_folder_icon_section),
            description = stringResource(R.string.upbox_folder_icon_section_description),
        ) {
            val iconShapes = iconShapeEntries(context)
            val closedShapeEntries = buildList {
                add(ListPreferenceEntry(FolderIconShapeKeys.FOLLOW_APP_ICON) {
                    stringResource(R.string.upbox_folder_shape_follow_icon)
                })
                iconShapes.forEach { entry ->
                    add(ListPreferenceEntry(entry.value.toString()) { entry.label() })
                }
                val current = config.folder.iconShape
                if (current != FolderIconShapeKeys.FOLLOW_APP_ICON &&
                    none { it.value == current }
                ) {
                    add(ListPreferenceEntry(current) {
                        stringResource(R.string.custom)
                    })
                }
            }
            ListPreference(
                entries = closedShapeEntries,
                value = config.folder.iconShape,
                onValueChange = { shape -> updateFolder { it.copy(iconShape = shape) } },
                label = stringResource(R.string.upbox_folder_shape),
            )
            UpboxColorPreference(
                label = stringResource(R.string.upbox_folder_icon_background),
                color = config.folder.iconBackgroundColor,
                stockPreviewColor = resolveFolderPreviewColor(context),
                onColorChange = { color -> updateFolder { it.copy(iconBackgroundColor = color) } },
            )
            SwitchPreference(
                checked = iconBorderAdapter,
                onCheckedChange = { enabled ->
                    updateFolder { it.copy(iconBorderEnabled = enabled) }
                },
                label = stringResource(R.string.upbox_folder_border),
                description = stringResource(
                    if (iconBorderAdapter) {
                        R.string.upbox_folder_border_on
                    } else {
                        R.string.upbox_folder_border_off
                    },
                ),
            )
            ExpandAndShrink(visible = iconBorderAdapter) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    UpboxColorPreference(
                        label = stringResource(R.string.upbox_folder_border_color),
                        color = config.folder.iconBorderColor,
                        stockPreviewColor = FolderStyleConfig.DEFAULT_BORDER_COLOR,
                        allowStock = false,
                        onColorChange = { color ->
                            if (color != null) updateFolder { it.copy(iconBorderColor = color) }
                        },
                    )
                    StyleSliderPreference(
                        label = stringResource(R.string.upbox_folder_border_width),
                        value = config.folder.iconBorderWidthDp,
                        valueRange = 0.5f..5f,
                        steps = 8,
                        unit = "dp",
                        onValueChange = { width ->
                            updateFolder {
                                it.copy(iconBorderWidthDp = (width * 2f).roundToInt() / 2f)
                            }
                        },
                    )
                }
            }
            ListPreference(
                entries = listOf(
                    ListPreferenceEntry(FolderPreviewStyle.GRID) {
                        stringResource(R.string.upbox_folder_preview_grid)
                    },
                    ListPreferenceEntry(FolderPreviewStyle.STACK) {
                        stringResource(R.string.upbox_folder_preview_stack)
                    },
                    ListPreferenceEntry(FolderPreviewStyle.FIRST_APP) {
                        stringResource(R.string.upbox_folder_preview_first_app)
                    },
                ),
                value = config.folder.previewStyle,
                onValueChange = { style -> updateFolder { it.copy(previewStyle = style) } },
                label = stringResource(R.string.upbox_folder_preview_style),
            )
        }

        val openBorderAdapter = config.folder.openBorderEnabled
        PreferenceGroup(
            heading = stringResource(R.string.upbox_folder_open_section),
            description = stringResource(R.string.upbox_folder_open_section_description),
        ) {
            ListPreference(
                entries = FolderOpenShape.entries.map { shape ->
                    ListPreferenceEntry(shape) { folderOpenShapeLabel(shape) }
                },
                value = config.folder.openShape,
                onValueChange = { shape -> updateFolder { it.copy(openShape = shape) } },
                label = stringResource(R.string.upbox_folder_open_shape),
                description = folderOpenShapeDescription(config.folder.openShape),
            )
            UpboxColorPreference(
                label = stringResource(R.string.upbox_folder_open_background),
                color = config.folder.openBackgroundColor,
                stockPreviewColor = ColorUtils.setAlphaComponent(
                    resolveFolderBackgroundColor(context),
                    getFolderBackgroundAlpha(context),
                ),
                onColorChange = { color -> updateFolder { it.copy(openBackgroundColor = color) } },
            )
            UpboxColorPreference(
                label = stringResource(R.string.upbox_folder_open_text_color),
                color = config.folder.openTextColor,
                stockPreviewColor = StyleHooks.openFolderTextColor(context),
                stockLabel = R.string.upbox_folder_open_text_color_auto,
                stockActionLabel = R.string.upbox_folder_open_text_color_use_auto,
                onColorChange = { color -> updateFolder { it.copy(openTextColor = color) } },
            )
            SwitchPreference(
                checked = openBorderAdapter,
                onCheckedChange = { enabled ->
                    updateFolder { it.copy(openBorderEnabled = enabled) }
                },
                label = stringResource(R.string.upbox_folder_open_border),
                description = stringResource(
                    if (openBorderAdapter) {
                        R.string.upbox_folder_open_border_on
                    } else {
                        R.string.upbox_folder_open_border_off
                    },
                ),
            )
            ExpandAndShrink(visible = openBorderAdapter) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    UpboxColorPreference(
                        label = stringResource(R.string.upbox_folder_open_border_color),
                        color = config.folder.openBorderColor,
                        stockPreviewColor = FolderStyleConfig.DEFAULT_BORDER_COLOR,
                        allowStock = false,
                        onColorChange = { color ->
                            if (color != null) updateFolder { it.copy(openBorderColor = color) }
                        },
                    )
                    StyleSliderPreference(
                        label = stringResource(R.string.upbox_folder_open_border_width),
                        value = config.folder.openBorderWidthDp,
                        valueRange = 0.5f..5f,
                        steps = 8,
                        unit = "dp",
                        onValueChange = { width ->
                            updateFolder {
                                it.copy(openBorderWidthDp = (width * 2f).roundToInt() / 2f)
                            }
                        },
                    )
                }
            }
        }

        PreferenceGroup(
            heading = stringResource(R.string.upbox_folder_labels_section),
            description = stringResource(R.string.upbox_folder_labels_section_description),
        ) {
            SwitchPreference(
                checked = config.labels.hideDockLabels,
                onCheckedChange = { hidden ->
                    update { it.copy(labels = it.labels.copy(hideDockLabels = hidden)) }
                },
                label = stringResource(R.string.upbox_hide_dock_labels),
                description = stringResource(
                    if (config.labels.hideDockLabels) {
                        R.string.upbox_hide_dock_labels_on
                    } else {
                        R.string.upbox_hide_dock_labels_off
                    },
                ),
            )
        }

        PreferenceGroup {
            ClickablePreference(
                label = stringResource(R.string.upbox_folder_reset),
                confirmationText = stringResource(R.string.upbox_folder_reset_confirmation),
                onClick = {
                    val next = config.copy(
                        folder = FolderStyleConfig.DEFAULT,
                        labels = config.labels.copy(hideDockLabels = false),
                    )
                    StyleRepository.write(context, next)
                    config = next
                },
            )
        }
    }
}

@Composable
private fun StyleSliderPreference(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    unit: String,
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
                        text = if (unit == "%") "${value.roundToInt()}$unit" else "$value $unit",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Slider(
                    value = value,
                    onValueChange = onValueChange,
                    valueRange = valueRange,
                    steps = steps,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    )
}

@Composable
fun FolderStylePreview(
    config: FolderStyleConfig,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val shape = remember(config.iconShape) {
        StyleHooks.folderShape(context, config) ?: ThemeManager.INSTANCE.get(context).folderShape
    }
    val stockPreviewColor = remember {
        resolveFolderPreviewColor(context)
    }
    val previewColor = config.iconBackgroundColor ?: stockPreviewColor
    val stockOpenColor = remember {
        ColorUtils.setAlphaComponent(
            resolveFolderBackgroundColor(context),
            getFolderBackgroundAlpha(context),
        )
    }
    val openColor = config.openBackgroundColor ?: stockOpenColor
    val previewDescription = stringResource(R.string.upbox_preview_folder_icon)
    val openDescription = stringResource(R.string.upbox_preview_open_folder)

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF101624))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(
                    modifier = Modifier
                        .size(96.dp)
                        .semantics { contentDescription = previewDescription },
                ) {
                    val side = size.minDimension
                    val padding = side * 0.06f
                    val boxSize = side - padding * 2f
                    // Checkerboard hints at alpha/transparency.
                    drawCheckerboard(side, padding)
                    translate(left = padding, top = padding) {
                        val shapePath = shape.getPath(boxSize).asComposePath()
                        drawPath(shapePath, Color(previewColor))
                        if (config.iconBorderEnabled) {
                            drawPath(
                                shapePath,
                                Color(config.iconBorderColor),
                                style = Stroke(width = config.iconBorderWidthDp.dp.toPx()),
                            )
                        }
                        clipPath(shapePath) {
                            drawFolderPreviewIcons(config.previewStyle, 0f, boxSize)
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.upbox_preview_folder_label),
                    color = Color(0xFFE5E7EB),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.upbox_folder_open_section),
                    color = Color(0xFF94A3B8),
                    style = MaterialTheme.typography.labelMedium,
                )
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                        .semantics { contentDescription = openDescription },
                ) {
                    val radius = 22.dp.toPx()
                    val borderWidth = if (config.openBorderEnabled) {
                        config.openBorderWidthDp.dp.toPx()
                    } else {
                        0f
                    }
                    val inset = borderWidth / 2f
                    val shapeTopLeft = Offset(inset, inset)
                    val shapeSize = Size(
                        size.width - inset * 2f,
                        size.height - inset * 2f,
                    )
                    val borderColor = Color(config.openBorderColor)
                    when (config.openShape) {
                        FolderOpenShape.SQUARE -> {
                            drawRect(Color(openColor), shapeTopLeft, shapeSize)
                            if (borderWidth > 0f) {
                                drawRect(
                                    color = borderColor,
                                    topLeft = shapeTopLeft,
                                    size = shapeSize,
                                    style = Stroke(width = borderWidth),
                                )
                            }
                        }
                        FolderOpenShape.ROUNDED_SQUARE -> {
                            drawRoundRect(
                                color = Color(openColor),
                                topLeft = shapeTopLeft,
                                size = shapeSize,
                                cornerRadius = CornerRadius(radius, radius),
                            )
                            if (borderWidth > 0f) {
                                drawRoundRect(
                                    color = borderColor,
                                    topLeft = shapeTopLeft,
                                    size = shapeSize,
                                    cornerRadius = CornerRadius(radius, radius),
                                    style = Stroke(width = borderWidth),
                                )
                            }
                        }
                        FolderOpenShape.OVAL -> {
                            drawOval(Color(openColor), shapeTopLeft, shapeSize)
                            if (borderWidth > 0f) {
                                drawOval(
                                    color = borderColor,
                                    topLeft = shapeTopLeft,
                                    size = shapeSize,
                                    style = Stroke(width = borderWidth),
                                )
                            }
                        }
                        FolderOpenShape.CIRCLE -> {
                            val circleRadius = min(size.width, size.height) / 2f - inset
                            val center = Offset(size.width / 2f, size.height / 2f)
                            drawCircle(Color(openColor), circleRadius, center)
                            if (borderWidth > 0f) {
                                drawCircle(
                                    color = borderColor,
                                    radius = circleRadius,
                                    center = center,
                                    style = Stroke(width = borderWidth),
                                )
                            }
                        }
                    }
                    val cell = min(size.width, size.height) * 0.22f
                    val gap = cell * 0.35f
                    val startX = (size.width - (cell * 3 + gap * 2)) / 2f
                    val startY = (size.height - cell) / 2f
                    for (i in 0 until 6) {
                        val col = i % 3
                        val row = i / 3
                        drawRoundRect(
                            color = FOLDER_PREVIEW_ICON_COLORS[i % FOLDER_PREVIEW_ICON_COLORS.size],
                            topLeft = Offset(startX + col * (cell + gap), startY + row * (cell + gap)),
                            size = Size(cell, cell),
                            cornerRadius = CornerRadius(cell * 0.24f, cell * 0.24f),
                        )
                    }
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCheckerboard(side: Float, padding: Float) {
    val cell = side / 8f
    var row = 0
    var y = padding
    while (y < side - padding) {
        var x = padding + if (row % 2 == 0) 0f else cell
        while (x < side - padding) {
            drawRect(
                color = if ((x / cell).toInt() + row % 2 == 0) {
                    Color(0xFF1E293B)
                } else {
                    Color(0xFF172033)
                },
                topLeft = Offset(x, y),
                size = Size(min(cell, side - padding - x), min(cell, side - padding - y)),
            )
            x += cell * 2f
        }
        y += cell
        row++
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFolderPreviewIcons(
    style: FolderPreviewStyle,
    origin: Float,
    boxSize: Float,
) {
    if (style == FolderPreviewStyle.GRID) {
        val side = 0.30f * boxSize
        val xs = floatArrayOf(0.16f, 0.54f, 0.16f, 0.54f)
        val ys = floatArrayOf(0.16f, 0.16f, 0.54f, 0.54f)
        for (i in 0 until 4) {
            drawRoundRect(
                color = FOLDER_PREVIEW_ICON_COLORS[i],
                topLeft = Offset(origin + xs[i] * boxSize, origin + ys[i] * boxSize),
                size = Size(side, side),
                cornerRadius = CornerRadius(side * 0.28f, side * 0.28f),
            )
        }
        return
    }
    val indices = if (style == FolderPreviewStyle.FIRST_APP) listOf(0) else listOf(2, 1, 0)
    indices.forEach { index ->
        val placement = FolderPreviewLayout.placement(
            style = style,
            index = index,
            count = 4,
            availableSpace = 100f,
            intrinsicIconSize = 100f,
            rtl = false,
        ) ?: return@forEach
        if (placement.hidden) return@forEach
        val side = placement.scale * boxSize
        val left = origin + placement.transX / 100f * boxSize
        val top = origin + placement.transY / 100f * boxSize
        if (style == FolderPreviewStyle.STACK) {
            drawCircle(
                color = Color(0x2EFFFFFF),
                radius = side * 0.46f,
                center = Offset(left + side / 2f, top + side / 2f),
            )
        }
        drawRoundRect(
            color = FOLDER_PREVIEW_ICON_COLORS[index % FOLDER_PREVIEW_ICON_COLORS.size],
            topLeft = Offset(left, top),
            size = Size(side, side),
            cornerRadius = CornerRadius(side * 0.28f, side * 0.28f),
        )
    }
}
