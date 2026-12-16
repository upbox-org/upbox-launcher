// upbox: bitweather view setting and runtime READ_WEATHER permission request.
package app.upbox.weather

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import com.android.launcher3.R

@Composable
fun UpboxBitweatherPreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(UpboxBitweather.isEnabled(context)) }
    val notifyChanged = { UpboxBitweather.notifyChanged(context) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        notifyChanged()
    }

    SwitchPreference(
        checked = enabled,
        onCheckedChange = { checked ->
            enabled = checked
            UpboxBitweather.setEnabled(context, checked)
            if (checked && UpboxBitweather.isInstalled(context) && !UpboxBitweather.hasPermission(context)) {
                permissionLauncher.launch(UpboxBitweather.PERMISSION_READ_WEATHER)
            } else {
                notifyChanged()
            }
        },
        label = stringResource(R.string.upbox_bitweather_view_label),
        description = stringResource(R.string.upbox_bitweather_view_description),
        modifier = modifier,
    )
}
