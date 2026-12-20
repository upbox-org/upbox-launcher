package app.upbox.fallback.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.LocalNavController
import app.lawnchair.ui.preferences.components.NavigationActionPreference
import app.lawnchair.ui.preferences.components.controls.ListPreference
import app.lawnchair.ui.preferences.components.controls.ListPreferenceEntry
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceGroupDescription
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.components.layout.PreferenceLayoutLazyColumn
import app.lawnchair.ui.preferences.components.layout.PreferenceTemplate
import app.lawnchair.ui.preferences.navigation.GeneralFallbackIconsPreview
import app.upbox.badge.model.BadgeColors
import app.upbox.fallback.PackAnalysisCache
import app.upbox.fallback.UncoveredIcon
import app.upbox.fallback.UpboxFallbackIcons
import app.upbox.fallback.activeIconPackPackage
import app.upbox.fallback.fallbackStore
import app.upbox.fallback.readFallbackConfig
import app.upbox.fallback.model.FallbackConfig
import app.upbox.fallback.model.FallbackMode
import app.upbox.fallback.model.PackAnalysis
import com.android.launcher3.R
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** upbox: Settings > General > Icons > Advanced icon settings > Fallback icons. */
@Composable
fun FallbackIconsPreferences(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val navController = LocalNavController.current
    val store = remember(context) { fallbackStore(context) }
    val initialConfig = remember { store.read() }
    var config by remember { mutableStateOf(initialConfig) }
    val packPackage = remember(context) { activeIconPackPackage(context) }
    var analysis by remember { mutableStateOf<PackAnalysis?>(null) }
    var analyzing by remember { mutableStateOf(false) }
    var showColorDialog by remember { mutableStateOf(false) }

    LaunchedEffect(packPackage) {
        analyzing = packPackage.isNotBlank()
        analysis = if (packPackage.isBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) { PackAnalysisCache.get(context, packPackage) }
        }
        analyzing = false
    }

    LaunchedEffect(config) {
        if (config != initialConfig) {
            delay(200)
            app.upbox.badge.BadgeReloader.reloadNow(context)
        }
    }

    val update: (FallbackConfig) -> Unit = { next ->
        store.write(next)
        config = next
    }

    PreferenceLayout(
        label = stringResource(R.string.upbox_fallback_title),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup(
            heading = stringResource(R.string.upbox_fallback_mode),
            description = if (packPackage.isBlank()) {
                stringResource(R.string.upbox_fallback_no_pack)
            } else {
                stringResource(R.string.upbox_fallback_description)
            },
        ) {
            ListPreference(
                entries = listOf(
                    ListPreferenceEntry(FallbackMode.OFF) {
                        stringResource(R.string.upbox_fallback_mode_off)
                    },
                    ListPreferenceEntry(FallbackMode.TINTED) {
                        stringResource(R.string.upbox_fallback_mode_tinted)
                    },
                    ListPreferenceEntry(FallbackMode.TINTED_PIXELATED) {
                        stringResource(R.string.upbox_fallback_mode_tinted_pixelated)
                    },
                    ListPreferenceEntry(FallbackMode.MONOGRAM) {
                        stringResource(R.string.upbox_fallback_mode_monogram)
                    },
                ),
                value = config.mode,
                onValueChange = { mode -> update(config.copy(mode = mode)) },
                label = stringResource(R.string.upbox_fallback_mode),
            )
        }

        if (config.enabled) {
            val palette = analysis?.palette.orEmpty()
            val resolvedColor = config.tintColor
                ?: palette.firstOrNull()
                ?: 0xFF4C6FFF.toInt()
            PreferenceGroup(heading = stringResource(R.string.upbox_fallback_tint_color)) {
                PreferenceTemplate(
                    title = { Text(stringResource(R.string.upbox_fallback_tint_color)) },
                    description = {
                        Text(
                            if (config.tintColor == null) {
                                stringResource(
                                    R.string.upbox_fallback_color_auto,
                                    BadgeColors.formatArgb(resolvedColor),
                                )
                            } else {
                                BadgeColors.formatArgb(resolvedColor)
                            },
                        )
                    },
                    endWidget = {
                        ColorSwatch(color = resolvedColor, diameter = 28.dp)
                    },
                    onClick = { showColorDialog = true },
                )
            }
            if (showColorDialog) {
                FallbackColorDialog(
                    title = stringResource(R.string.upbox_fallback_tint_color),
                    initialColor = resolvedColor,
                    palette = palette,
                    isAutomatic = config.tintColor == null,
                    onDismiss = { showColorDialog = false },
                    onAutomatic = {
                        showColorDialog = false
                        update(config.copy(tintColor = null))
                    },
                    onConfirm = { color ->
                        showColorDialog = false
                        update(config.copy(tintColor = color))
                    },
                )
            }
        }

        PreferenceGroup(heading = stringResource(R.string.upbox_fallback_preview_section)) {
            if (analyzing) {
                PreferenceGroupDescription(
                    description = stringResource(R.string.upbox_fallback_analyzing),
                    showDescription = true,
                )
            }
            NavigationActionPreference(
                label = stringResource(R.string.upbox_fallback_preview_title),
                subtitle = stringResource(R.string.upbox_fallback_preview_subtitle),
                destination = GeneralFallbackIconsPreview,
            )
        }
    }
}

@Composable
private fun FallbackColorDialog(
    title: String,
    initialColor: Int,
    palette: List<Int>,
    isAutomatic: Boolean,
    onDismiss: () -> Unit,
    onAutomatic: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var color by remember { mutableIntStateOf(initialColor) }
    var hex by remember { mutableStateOf(BadgeColors.formatArgb(initialColor)) }
    var hexError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (palette.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.upbox_fallback_palette),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    palette.chunked(4).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { swatch ->
                                ColorSwatch(
                                    color = swatch,
                                    diameter = 36.dp,
                                    selected = swatch == color,
                                    modifier = Modifier.clickable {
                                        color = swatch
                                        hex = BadgeColors.formatArgb(swatch)
                                        hexError = false
                                    },
                                )
                            }
                        }
                    }
                }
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
                        label = { Text(stringResource(R.string.upbox_fallback_hex)) },
                        isError = hexError,
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    )
                }
                Text(
                    text = stringResource(R.string.upbox_fallback_custom_color),
                    style = MaterialTheme.typography.labelLarge,
                )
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
            Row {
                if (!isAutomatic) {
                    TextButton(onClick = onAutomatic) {
                        Text(stringResource(R.string.upbox_fallback_color_automatic))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        },
    )
}

@Composable
private fun ColorSwatch(
    color: Int,
    diameter: Dp,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(diameter)
            .clip(CircleShape)
            .background(Color(color))
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outline
                },
                shape = CircleShape,
            ),
    )
}

/** upbox: preview screen listing uncovered apps with original and generated icons. */
@Composable
fun FallbackIconsPreviewScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val config = remember(context) { readFallbackConfig(context) }
    val packPackage = remember(context) { activeIconPackPackage(context) }
    var apps by remember { mutableStateOf<List<UncoveredIcon>?>(null) }

    LaunchedEffect(packPackage, config) {
        apps = withContext(Dispatchers.IO) {
            runCatching { UpboxFallbackIcons.listUncovered(context, config) }
                .getOrDefault(emptyList())
        }
    }

    PreferenceLayoutLazyColumn(
        label = stringResource(R.string.upbox_fallback_preview_title),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        if (packPackage.isBlank()) {
            item {
                PreferenceGroup {
                    PreferenceGroupDescription(
                        description = stringResource(R.string.upbox_fallback_preview_no_pack),
                        showDescription = true,
                    )
                }
            }
            return@PreferenceLayoutLazyColumn
        }
        val list = apps
        if (list == null) {
            item {
                PreferenceGroup {
                    PreferenceGroupDescription(
                        description = stringResource(R.string.upbox_fallback_preview_loading),
                        showDescription = true,
                    )
                }
            }
        } else if (list.isEmpty()) {
            item {
                PreferenceGroup {
                    PreferenceGroupDescription(
                        description = stringResource(R.string.upbox_fallback_preview_empty),
                        showDescription = true,
                    )
                }
            }
        } else {
            item {
                Text(
                    text = stringResource(R.string.upbox_fallback_preview_count, list.size),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp),
                )
            }
            items(
                items = list,
                key = { it.key.toString() + "#" + it.key.user.hashCode() + "#" + it.label },
            ) { app ->
                PreviewRow(app = app, mode = config.mode)
            }
        }
    }
}

@Composable
private fun PreviewRow(app: UncoveredIcon, mode: FallbackMode) {
    val label = if (app.workProfile) {
        stringResource(R.string.upbox_drawer_work_app_label, app.label)
    } else {
        app.label
    }
    PreferenceGroup {
        PreferenceTemplate(
            title = {
                Text(
                    text = label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            description = {
                Text(
                    text = app.key.componentName.flattenToShortString(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            startWidget = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconPreviewColumn(
                        drawable = app.original,
                        caption = stringResource(R.string.upbox_fallback_original),
                        description = "${stringResource(R.string.upbox_fallback_original)}: $label",
                    )
                    IconPreviewColumn(
                        drawable = app.generated,
                        caption = if (mode == FallbackMode.OFF) {
                            stringResource(R.string.upbox_fallback_mode_off)
                        } else {
                            stringResource(R.string.upbox_fallback_generated)
                        },
                        description = "${stringResource(R.string.upbox_fallback_generated)}: $label",
                    )
                }
            },
        )
    }
}

@Composable
private fun IconPreviewColumn(
    drawable: android.graphics.drawable.Drawable?,
    caption: String,
    description: String,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(76.dp),
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(MaterialTheme.shapes.small),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cell = size.minDimension / 4f
                drawRect(Color(0xFF9AA0A6))
                var row = 0
                var y = 0f
                while (y < size.height) {
                    var x = if (row % 2 == 0) 0f else cell
                    while (x < size.width) {
                        drawRect(
                            color = Color(0xFF7F868D),
                            topLeft = androidx.compose.ui.geometry.Offset(x, y),
                            size = androidx.compose.ui.geometry.Size(cell, cell),
                        )
                        x += cell * 2f
                    }
                    y += cell
                    row++
                }
            }
            if (drawable != null) {
                Image(
                    painter = rememberDrawablePainter(drawable = drawable),
                    contentDescription = description,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(3.dp),
                )
            } else {
                Text(text = "–", style = MaterialTheme.typography.titleMedium)
            }
        }
        Text(
            text = caption,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Entry row shown in Advanced icon settings. */
@Composable
fun FallbackIconsEntry() {
    NavigationActionPreference(
        label = stringResource(id = R.string.upbox_fallback_title),
        destination = app.lawnchair.ui.preferences.navigation.GeneralFallbackIcons,
    )
}
