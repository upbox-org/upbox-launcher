// upbox: bitweather view setting, replaces-At-a-Glance note and runtime READ_WEATHER permission request.
package app.upbox.weather

import android.content.Context
import android.content.SharedPreferences
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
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

@Composable
fun UpboxBitweatherPreference(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val notifyChanged = { UpboxBitweather.notifyChanged(context) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        notifyChanged()
    }

    Column(modifier = modifier) {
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
        }
    }
}
