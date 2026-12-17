// upbox: bitweather view setting, replaces-At-a-Glance note and runtime READ_WEATHER permission request.
package app.upbox.weather

import android.content.Context
import android.content.SharedPreferences
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.lawnchair.ui.preferences.components.controls.ListPreference
import app.lawnchair.ui.preferences.components.controls.ListPreferenceEntry
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.upbox.weather.model.WeatherDetailMetric
import app.upbox.weather.model.WeatherDetailSettings
import app.upbox.weather.model.WindUnit
import com.android.launcher3.LauncherFiles
import com.android.launcher3.R

/** Live bitweather setting state for the At a Glance settings screen. */
@Composable
fun rememberUpboxBitweatherEnabled(): MutableState<Boolean> {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.applicationContext.getSharedPreferences(
            LauncherFiles.SHARED_PREFERENCES_KEY,
            Context.MODE_PRIVATE,
        )
    }
    val enabled = remember { mutableStateOf(UpboxBitweather.isEnabled(context)) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == UpboxBitweather.PREFERENCE_ENABLED) {
                enabled.value = UpboxBitweather.isEnabled(context)
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return enabled
}

/** Live detail-row settings for the At a Glance screen (detail switch, slot pickers, wind unit). */
@Composable
fun rememberUpboxBitweatherDetailSettings(): MutableState<WeatherDetailSettings> {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.applicationContext.getSharedPreferences(
            LauncherFiles.SHARED_PREFERENCES_KEY,
            Context.MODE_PRIVATE,
        )
    }
    val settings = remember { mutableStateOf(UpboxBitweather.detailSettings(context)) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null ||
                key == UpboxBitweather.PREFERENCE_DETAIL_ENABLED ||
                key == UpboxBitweather.PREFERENCE_WIND_UNIT ||
                key.startsWith(UpboxBitweather.PREFERENCE_DETAIL_SLOT_PREFIX)
            ) {
                settings.value = UpboxBitweather.detailSettings(context)
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return settings
}

@Composable
private fun detailMetricEntries(): List<ListPreferenceEntry<WeatherDetailMetric>> = listOf(
    ListPreferenceEntry(WeatherDetailMetric.FEELS_LIKE) {
        stringResource(R.string.upbox_bitweather_metric_feels)
    },
    ListPreferenceEntry(WeatherDetailMetric.HUMIDITY) {
        stringResource(R.string.upbox_bitweather_metric_humidity)
    },
    ListPreferenceEntry(WeatherDetailMetric.WIND) {
        stringResource(R.string.upbox_bitweather_metric_wind)
    },
    ListPreferenceEntry(WeatherDetailMetric.PRECIPITATION) {
        stringResource(R.string.upbox_bitweather_metric_precip)
    },
    ListPreferenceEntry(WeatherDetailMetric.PRESSURE) {
        stringResource(R.string.upbox_bitweather_metric_pressure)
    },
    ListPreferenceEntry(WeatherDetailMetric.UV) {
        stringResource(R.string.upbox_bitweather_metric_uv)
    },
    ListPreferenceEntry(WeatherDetailMetric.NONE) {
        stringResource(R.string.upbox_bitweather_metric_none)
    },
)

@Composable
fun UpboxBitweatherPreference(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val notifyChanged = { UpboxBitweather.notifyChanged(context) }
    val detailSettings = rememberUpboxBitweatherDetailSettings()
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        notifyChanged()
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SwitchPreference(
            checked = enabled,
            onCheckedChange = { checked ->
                onEnabledChange(checked)
                UpboxBitweather.setEnabled(context, checked)
                if (checked && UpboxBitweather.isInstalled(context) && !UpboxBitweather.hasPermission(context)) {
                    permissionLauncher.launch(UpboxBitweather.PERMISSION_READ_WEATHER)
                } else {
                    notifyChanged()
                }
            },
            label = stringResource(R.string.upbox_bitweather_view_label),
            description = stringResource(R.string.upbox_bitweather_view_description),
        )
        if (enabled) {
            Text(
                text = stringResource(R.string.upbox_bitweather_replaces_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
            SwitchPreference(
                checked = detailSettings.value.enabled,
                onCheckedChange = { checked ->
                    detailSettings.value = detailSettings.value.copy(enabled = checked)
                    UpboxBitweather.setDetailEnabled(context, checked)
                },
                label = stringResource(R.string.upbox_bitweather_detail_label),
                description = stringResource(R.string.upbox_bitweather_detail_description),
            )
            val metricEntries = detailMetricEntries()
            for (index in 0 until WeatherDetailSettings.SLOT_COUNT) {
                val current = detailSettings.value.slot(index)
                ListPreference(
                    entries = metricEntries,
                    value = current,
                    onValueChange = { metric ->
                        val slots = detailSettings.value.normalizedSlots().toMutableList()
                        slots[index] = metric
                        detailSettings.value = detailSettings.value.copy(slots = slots)
                        UpboxBitweather.setDetailSlot(context, index, metric)
                    },
                    label = stringResource(R.string.upbox_bitweather_detail_slot, index + 1),
                )
            }
            val windUnitEntries = listOf(
                ListPreferenceEntry(WindUnit.KMH) {
                    stringResource(R.string.upbox_bitweather_wind_unit_kmh)
                },
                ListPreferenceEntry(WindUnit.BEAUFORT) {
                    stringResource(R.string.upbox_bitweather_wind_unit_beaufort)
                },
            )
            ListPreference(
                entries = windUnitEntries,
                value = detailSettings.value.windUnit,
                onValueChange = { unit ->
                    detailSettings.value = detailSettings.value.copy(windUnit = unit)
                    UpboxBitweather.setWindUnit(context, unit)
                },
                label = stringResource(R.string.upbox_bitweather_wind_unit),
            )
        }
    }
}
