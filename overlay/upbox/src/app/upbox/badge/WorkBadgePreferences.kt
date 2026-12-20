package app.upbox.badge

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.controls.ListPreference
import app.lawnchair.ui.preferences.components.controls.ListPreferenceEntry
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.lawnchair.ui.preferences.components.layout.ExpandAndShrink
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.components.layout.PreferenceTemplate
import app.upbox.badge.model.BadgeColors
import app.upbox.badge.model.BadgeConfig
import app.upbox.badge.model.BadgeStyle
import app.upbox.badge.model.PIXELART_ICON_NAMES
import app.upbox.badge.model.PixelIconSearch
import com.android.launcher3.R
import com.android.launcher3.icons.BaseIconFactory
import com.android.launcher3.icons.UserBadgeDrawable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * upbox: Settings > General > Icons > Advanced > Work profile badge.
 *
 * The screen edits SharedPreferences directly; there is no opto preference in
 * the launcher for these fields. Every edit is written at once and the icon
 * cache is refreshed after a short debounce.
 */
@Composable
fun WorkBadgePreferences(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { badgeStore(context) }
    var config by remember { mutableStateOf(store.read()) }
    var showIconPicker by remember { mutableStateOf(false) }
    var recentIcons by remember { mutableStateOf(store.readRecentIcons()) }
    var customImagePresent by remember { mutableStateOf(false) }
    val currentIcon = config.iconName ?: BadgeConfig.DEFAULT_ICON_NAME

    LaunchedEffect(config.customImageName) {
        val name = config.customImageName
        customImagePresent = name != null && withContext(Dispatchers.IO) {
            BadgeArt.customFile(context, name).isFile
        }
    }

    // The preview builds a real UserBadgeDrawable, so the bridge has to exist
    // even when this screen is opened without the launcher process running.
    remember(context) { UpboxBadgeController.install(context) }

    val update: (BadgeConfig) -> Unit = { newConfig ->
        store.write(newConfig)
        config = newConfig
    }

    LaunchedEffect(config) {
        delay(250)
        BadgeReloader.reloadNow(context)
    }

    val pickImage = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val imported = withContext(Dispatchers.IO) {
                    runCatching {
                        BadgeArt.importCustomImage(context) {
                            context.contentResolver.openInputStream(uri)
                        }
                    }.getOrDefault(false)
                }
                if (imported) {
                    update(
                        config.copy(
                            style = BadgeStyle.CUSTOM,
                            customImageName = BadgeArt.CUSTOM_IMAGE_FILE,
                        ),
                    )
                } else {
                    Toast.makeText(
                        context,
                        R.string.upbox_badge_image_error,
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }
    }

    PreferenceLayout(
        label = stringResource(R.string.upbox_badge_title),
        modifier = modifier,
    ) {
        PreferenceGroup(heading = stringResource(R.string.upbox_badge_preview)) {
            BadgePreview(config = config)
        }

        PreferenceGroup(heading = stringResource(R.string.upbox_badge_style)) {
            ListPreference(
                entries = badgeStyleEntries(),
                value = config.style,
                onValueChange = { style ->
                    update(
                        config.copy(
                            style = style,
                            iconName = if (style == BadgeStyle.ICON) {
                                config.iconName ?: BadgeConfig.DEFAULT_ICON_NAME
                            } else {
                                config.iconName
                            },
                        ),
                    )
                    if (style == BadgeStyle.ICON) {
                        recentIcons = store.readRecentIcons()
                        showIconPicker = true
                    }
                },
                label = stringResource(R.string.upbox_badge_style),
            )
        }

        ExpandAndShrink(visible = config.style == BadgeStyle.ICON) {
            PreferenceGroup(heading = stringResource(R.string.upbox_badge_icon)) {
                ClickablePreference(
                    label = stringResource(R.string.upbox_badge_choose_icon),
                    subtitle = PixelIconSearch.displayName(currentIcon),
                    onClick = {
                        recentIcons = store.readRecentIcons()
                        showIconPicker = true
                    },
                )
            }
        }

        ExpandAndShrink(visible = config.style == BadgeStyle.CUSTOM) {
            PreferenceGroup(heading = stringResource(R.string.upbox_badge_own_image)) {
                ClickablePreference(
                    label = stringResource(R.string.upbox_badge_choose_image),
                    subtitle = if (customImagePresent) {
                        stringResource(R.string.upbox_badge_image_selected)
                    } else {
                        stringResource(R.string.upbox_badge_image_missing)
                    },
                    onClick = { pickImage.launch(arrayOf("image/png", "image/webp")) },
                )
                if (customImagePresent) {
                    SwitchPreference(
                        checked = config.tintCustomImage,
                        onCheckedChange = { update(config.copy(tintCustomImage = it)) },
                        label = stringResource(R.string.upbox_badge_tint_custom),
                        description = stringResource(R.string.upbox_badge_tint_custom_description),
                    )
                }
            }
        }

        PreferenceGroup(heading = stringResource(R.string.upbox_badge_colors)) {
            ColorPreference(
                label = stringResource(R.string.upbox_badge_foreground_color),
                color = config.foregroundColor,
                onColorChange = { update(config.copy(foregroundColor = it)) },
            )
            ColorPreference(
                label = stringResource(R.string.upbox_badge_background_color),
                color = config.backgroundColor,
                onColorChange = { update(config.copy(backgroundColor = it)) },
            )
            SwitchPreference(
                checked = config.drawBackground,
                onCheckedChange = { update(config.copy(drawBackground = it)) },
                label = stringResource(R.string.upbox_badge_draw_background),
                description = stringResource(R.string.upbox_badge_draw_background_description),
            )
        }

        PreferenceGroup {
            ClickablePreference(
                label = stringResource(R.string.upbox_badge_reset),
                confirmationText = stringResource(R.string.upbox_badge_reset_confirmation),
                onClick = {
                    BadgeArt.deleteCustomImage(context)
                    store.reset()
                    config = store.read()
                    recentIcons = emptyList()
                    Toast.makeText(
                        context,
                        R.string.upbox_badge_reset_done,
                        Toast.LENGTH_SHORT,
                    ).show()
                },
            )
        }
    }

    if (showIconPicker) {
        IconPickerDialog(
            currentIcon = currentIcon,
            recentIcons = recentIcons,
            onDismiss = { showIconPicker = false },
            onPick = { name ->
                update(config.copy(style = BadgeStyle.ICON, iconName = name))
                recentIcons = store.recordRecentIcon(name)
                showIconPicker = false
            },
        )
    }
}

@Composable
private fun badgeStyleEntries(): List<ListPreferenceEntry<BadgeStyle>> = listOf(
    ListPreferenceEntry(
        value = BadgeStyle.STOCK,
        label = { stringResource(R.string.upbox_badge_style_stock) },
    ),
    ListPreferenceEntry(
        value = BadgeStyle.ICON,
        label = { stringResource(R.string.upbox_badge_style_icon) },
    ),
    ListPreferenceEntry(
        value = BadgeStyle.DOT,
        label = { stringResource(R.string.upbox_badge_style_dot) },
    ),
    ListPreferenceEntry(
        value = BadgeStyle.RING,
        label = { stringResource(R.string.upbox_badge_style_ring) },
    ),
    ListPreferenceEntry(
        value = BadgeStyle.CUSTOM,
        label = { stringResource(R.string.upbox_badge_style_custom) },
    ),
)

@Composable
private fun BadgePreview(config: BadgeConfig, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BadgePreviewTile(
            config = config,
            dark = false,
            modifier = Modifier.weight(1f),
        )
        BadgePreviewTile(
            config = config,
            dark = true,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun BadgePreviewTile(config: BadgeConfig, dark: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val badge = remember(config, context) {
        UserBadgeDrawable(
            context,
            com.android.launcher3.icons.R.drawable.ic_work_app_badge,
            com.android.launcher3.icons.R.color.badge_tint_work,
            false,
            null,
        )
    }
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
                .size(64.dp)
                .semantics { contentDescription = previewDescription },
        ) {
            val iconSize = size.minDimension
            val left = (size.width - iconSize) / 2f
            val top = (size.height - iconSize) / 2f
            drawRoundRect(
                color = iconColor,
                topLeft = Offset(left, top),
                size = Size(iconSize, iconSize),
                cornerRadius = CornerRadius(iconSize * 0.24f),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.9f),
                radius = iconSize * 0.18f,
                center = Offset(size.width / 2f, size.height / 2f),
            )
            val badgeSize = BaseIconFactory.getBadgeSizeForIconSize(iconSize.roundToInt())
            val badgeLeft = left + iconSize - badgeSize
            val badgeTop = top + iconSize - badgeSize
            badge.setBounds(
                badgeLeft.roundToInt(),
                badgeTop.roundToInt(),
                (badgeLeft + badgeSize).roundToInt(),
                (badgeTop + badgeSize).roundToInt(),
            )
            drawIntoCanvas { canvas -> badge.draw(canvas.nativeCanvas) }
        }
    }
}

@Composable
private fun IconPickerDialog(
    currentIcon: String,
    recentIcons: List<String>,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val allIcons = remember { PixelArtCatalog.all }
    val results = remember(query) {
        if (query.isBlank()) {
            allIcons
        } else {
            val names = PixelIconSearch.search(PIXELART_ICON_NAMES, query).toSet()
            allIcons.filter { it.name in names }
        }
    }
    val recent = remember(recentIcons) {
        recentIcons.mapNotNull(PixelArtCatalog::find)
    }
    val gridState = rememberLazyGridState()

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            ) {
                Text(
                    text = stringResource(R.string.upbox_badge_choose_icon),
                    style = MaterialTheme.typography.titleLarge,
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.upbox_badge_icon_search)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                )
                Text(
                    text = stringResource(R.string.upbox_badge_icon_count, results.size),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                )
                if (results.isEmpty()) {
                    Text(
                        text = stringResource(R.string.upbox_badge_icon_no_results, query),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 64.dp),
                        state = gridState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (query.isBlank() && recent.isNotEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                IconSectionHeader(stringResource(R.string.upbox_badge_icon_recent))
                            }
                            items(recent, key = { "recent-${it.name}" }) { icon ->
                                IconCell(
                                    icon = icon,
                                    selected = icon.name == currentIcon,
                                    onClick = { onPick(icon.name) },
                                )
                            }
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                IconSectionHeader(stringResource(R.string.upbox_badge_icon_all))
                            }
                        }
                        items(results, key = { it.name }) { icon ->
                            IconCell(
                                icon = icon,
                                selected = icon.name == currentIcon,
                                onClick = { onPick(icon.name) },
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(android.R.string.cancel))
                    }
                }
            }
        }
    }
}

@Composable
private fun IconSectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
    )
}

@Composable
private fun IconCell(
    icon: PixelIcon,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val background = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        Color.Transparent
    }
    Column(
        modifier = Modifier
            .clip(MaterialTheme.shapes.medium)
            .background(background)
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(icon.resId),
            contentDescription = PixelIconSearch.displayName(icon.name),
            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurface),
            modifier = Modifier.size(30.dp),
        )
        Text(
            text = PixelIconSearch.displayName(icon.name),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
private fun ColorPreference(
    label: String,
    color: Int,
    onColorChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showDialog by remember { mutableStateOf(false) }
    PreferenceTemplate(
        title = { Text(label) },
        modifier = modifier,
        description = { Text(BadgeColors.formatArgb(color)) },
        endWidget = { ColorSwatch(color = color, diameter = 28.dp) },
        onClick = { showDialog = true },
    )
    if (showDialog) {
        BadgeColorDialog(
            title = label,
            initialColor = color,
            onDismiss = { showDialog = false },
            onConfirm = {
                showDialog = false
                onColorChange(it)
            },
        )
    }
}

@Composable
private fun BadgeColorDialog(
    title: String,
    initialColor: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var color by remember { mutableIntStateOf(initialColor) }
    var hex by remember { mutableStateOf(BadgeColors.formatArgb(initialColor)) }
    var hexError by remember { mutableStateOf(false) }
    val alpha = (color ushr 24) and 0xFF

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ColorSwatch(color = color, diameter = 48.dp)
                    OutlinedTextField(
                        value = hex,
                        onValueChange = { value ->
                            hex = value
                            val parsed = BadgeColors.parseArgb(value)
                            hexError = parsed == null
                            if (parsed != null) color = parsed
                        },
                        label = { Text(stringResource(R.string.upbox_badge_hex)) },
                        isError = hexError,
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    )
                }
                Text(stringResource(R.string.upbox_badge_alpha, alpha * 100 / 255))
                Slider(
                    value = alpha.toFloat(),
                    onValueChange = { value ->
                        color = (color and 0x00FFFFFF) or ((value.roundToInt() and 0xFF) shl 24)
                        hex = BadgeColors.formatArgb(color)
                        hexError = false
                    },
                    valueRange = 0f..255f,
                )
                Text(
                    text = stringResource(R.string.upbox_badge_color_presets),
                    style = MaterialTheme.typography.labelLarge,
                )
                val transparentDescription = stringResource(R.string.upbox_badge_color_transparent)
                val presets = listOf(
                    0x00000000,
                    0xFF000000.toInt(),
                    0xFFFFFFFF.toInt(),
                    0xFF1A73E8.toInt(),
                    0xFFE53935.toInt(),
                    0xFF43A047.toInt(),
                    0xFFFB8C00.toInt(),
                    0xFF8E24AA.toInt(),
                )
                presets.chunked(4).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { preset ->
                            ColorSwatch(
                                color = preset,
                                diameter = 36.dp,
                                modifier = Modifier
                                    .clickable {
                                        color = preset
                                        hex = BadgeColors.formatArgb(preset)
                                        hexError = false
                                    }
                                    .semantics {
                                        contentDescription = if (preset == 0) {
                                            transparentDescription
                                        } else {
                                            BadgeColors.formatArgb(preset)
                                        }
                                    },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !hexError,
                onClick = { onConfirm(color) },
            ) {
                Text(stringResource(android.R.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}

@Composable
private fun ColorSwatch(
    color: Int,
    diameter: Dp,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier
            .size(diameter)
            .clip(CircleShape),
    ) {
        val cell = size.minDimension / 4f
        drawRect(Color(0xFFE6E6E6))
        var row = 0
        var y = 0f
        while (y < size.height) {
            var x = if (row % 2 == 0) 0f else cell
            while (x < size.width) {
                drawRect(
                    color = Color(0xFFBFBFBF),
                    topLeft = Offset(x, y),
                    size = Size(cell, cell),
                )
                x += cell * 2f
            }
            y += cell
            row++
        }
        drawRect(Color(color))
        drawCircle(
            color = Color.Black.copy(alpha = 0.18f),
            radius = size.minDimension / 2f - 0.5f,
            style = Stroke(width = 1.dp.toPx()),
        )
    }
}

/** Entry row shown in Advanced icon settings. */
@Composable
fun WorkBadgeEntry() {
    app.lawnchair.ui.preferences.components.NavigationActionPreference(
        label = stringResource(id = com.android.launcher3.R.string.upbox_badge_title),
        destination = app.lawnchair.ui.preferences.navigation.GeneralWorkBadge,
    )
}
