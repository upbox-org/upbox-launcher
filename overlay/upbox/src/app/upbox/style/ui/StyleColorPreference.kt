package app.upbox.style.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.lawnchair.ui.preferences.components.layout.PreferenceTemplate
import app.upbox.badge.model.BadgeColors
import com.android.launcher3.R
import kotlin.math.roundToInt

/** upbox: ARGB colour row with hex, alpha and transparent support; null means stock. */
@Composable
fun UpboxColorPreference(
    label: String,
    color: Int?,
    stockPreviewColor: Int,
    onColorChange: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    allowStock: Boolean = true,
    stockLabel: Int? = null,
    stockActionLabel: Int? = null,
) {
    var showDialog by remember { mutableStateOf(false) }
    PreferenceTemplate(
        title = { Text(label) },
        modifier = modifier,
        description = {
            Text(
                if (color == null) {
                    stringResource(stockLabel ?: R.string.upbox_color_stock)
                } else {
                    BadgeColors.formatArgb(color)
                },
            )
        },
        endWidget = {
            StyleColorSwatch(
                color = color ?: stockPreviewColor,
                diameter = 28.dp,
            )
        },
        onClick = { showDialog = true },
    )
    if (showDialog) {
        StyleColorDialog(
            title = label,
            initialColor = color ?: stockPreviewColor,
            allowStock = allowStock && color != null,
            stockActionLabel = stockActionLabel,
            onDismiss = { showDialog = false },
            onStock = {
                showDialog = false
                onColorChange(null)
            },
            onConfirm = {
                showDialog = false
                onColorChange(it)
            },
        )
    }
}

@Composable
private fun StyleColorDialog(
    title: String,
    initialColor: Int,
    allowStock: Boolean,
    stockActionLabel: Int?,
    onDismiss: () -> Unit,
    onStock: () -> Unit,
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
                    StyleColorSwatch(color = color, diameter = 48.dp)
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
                    style = androidx.compose.material3.MaterialTheme.typography.labelLarge,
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
                            StyleColorSwatch(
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
            Row {
                if (allowStock) {
                    TextButton(onClick = onStock) {
                        Text(stringResource(stockActionLabel ?: R.string.upbox_color_reset_stock))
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
fun StyleColorSwatch(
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
