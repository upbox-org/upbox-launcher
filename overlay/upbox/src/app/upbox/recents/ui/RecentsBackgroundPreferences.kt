package app.upbox.recents.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.lawnchair.preferences.customPreferenceAdapter
import app.lawnchair.ui.preferences.components.controls.SliderPreference
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.lawnchair.ui.preferences.components.layout.ExpandAndShrink
import app.lawnchair.ui.preferences.components.layout.PreferenceTemplate
import app.upbox.recents.RecentsBackgroundImage
import app.upbox.recents.RecentsBackgroundListener
import app.upbox.recents.RecentsBackgroundPrefs
import com.android.launcher3.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Custom Recents background blur and image controls for QuickstepPreferences.
 * All controls are gated on the live Recents provider state.
 */
@Composable
fun UpboxRecentsBackgroundControls(
    recentsActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val prefs = remember(context) { RecentsBackgroundPrefs.get(context) }
    var config by remember { mutableStateOf(prefs.snapshot()) }
    var importing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    DisposableEffect(prefs) {
        val listener = RecentsBackgroundListener { config = it }
        prefs.addListener(listener)
        onDispose { prefs.removeListener(listener) }
    }

    var imagePresent by remember(config.imageVersion) { mutableStateOf(false) }
    LaunchedEffect(config.imageVersion) {
        imagePresent = withContext(Dispatchers.IO) { prefs.hasImageFile() }
    }
    val imageName = config.imageFileName ?: "upbox_recents_bg.webp"
    val imageStatus = when {
        importing -> stringResource(R.string.upbox_recents_image_importing)
        imagePresent -> stringResource(R.string.upbox_recents_image_selected, imageName)
        else -> stringResource(R.string.upbox_recents_image_none)
    }

    val pickImage = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            importing = true
            val importedName = try {
                withContext(Dispatchers.IO) {
                    RecentsBackgroundImage.importFromUri(context, uri)
                }
            } finally {
                importing = false
            }
            if (importedName != null) {
                prefs.setBackgroundImage(importedName)
            } else {
                Toast.makeText(
                    context,
                    R.string.upbox_recents_image_error,
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    SwitchPreference(
        checked = config.customBlurEnabled,
        onCheckedChange = { prefs.setCustomBlurEnabled(it) },
        label = stringResource(R.string.upbox_recents_custom_blur),
        enabled = recentsActive,
        modifier = modifier,
    )
    ExpandAndShrink(visible = config.customBlurEnabled) {
        SliderPreference(
            label = stringResource(R.string.upbox_recents_blur_strength),
            adapter = customPreferenceAdapter(
                value = config.blurStrength,
                onValueChange = { prefs.setBlurStrength(it) },
            ),
            valueRange = 0..100,
            step = 5,
            showUnit = "%",
            enabled = recentsActive,
        )
    }

    SwitchPreference(
        checked = config.customBackgroundImageEnabled,
        onCheckedChange = { prefs.setCustomBackgroundImageEnabled(it) },
        label = stringResource(R.string.upbox_recents_custom_image),
        description = imageStatus,
        enabled = recentsActive,
    )
    ActionPreferenceRow(
        label = stringResource(R.string.upbox_recents_choose_image),
        subtitle = stringResource(R.string.upbox_recents_image_help),
        enabled = recentsActive && !importing,
        onClick = { pickImage.launch(arrayOf("image/*")) },
    )
    if (imagePresent) {
        ActionPreferenceRow(
            label = stringResource(R.string.upbox_recents_remove_image),
            enabled = recentsActive,
            onClick = { prefs.removeBackgroundImage() },
        )
    }
}

@Composable
private fun ActionPreferenceRow(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    subtitle: String? = null,
) {
    PreferenceTemplate(
        title = { Text(text = label) },
        description = subtitle?.let { { Text(text = it) } },
        enabled = enabled,
        onClick = if (enabled) onClick else null,
    )
}
