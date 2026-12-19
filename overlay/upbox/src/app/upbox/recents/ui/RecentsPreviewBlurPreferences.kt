package app.upbox.recents.ui

import android.content.Context
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.lawnchair.ui.preferences.components.layout.PreferenceTemplate
import app.upbox.recents.RecentsPreviewBlurListener
import app.upbox.recents.RecentsPreviewBlurPrefs
import app.upbox.recents.model.RecentsPreviewBlurPolicy
import com.android.launcher3.R

/**
 * Per-app Recents preview blur toggle and compact marked-app list.
 * Gated on an active Recents provider like the other Recents controls.
 */
@Composable
fun UpboxRecentsPreviewBlurControls(
    recentsActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val prefs = remember(context) { RecentsPreviewBlurPrefs.get(context) }
    var config by remember { mutableStateOf(prefs.snapshot()) }

    DisposableEffect(prefs) {
        val listener = RecentsPreviewBlurListener { config = it }
        prefs.addListener(listener)
        onDispose { prefs.removeListener(listener) }
    }

    val labels = remember(config.blurredPackages) {
        config.blurredPackages.associateWith { packageLabel(context, it) }
    }
    val ordered = remember(config.blurredPackages, labels) {
        RecentsPreviewBlurPolicy.displayOrder(config.blurredPackages, labels)
    }

    SwitchPreference(
        checked = config.blurPreviewsEnabled,
        onCheckedChange = { prefs.setBlurPreviewsEnabled(it) },
        label = stringResource(R.string.upbox_recents_blur_previews),
        description = stringResource(R.string.upbox_recents_blur_previews_description),
        enabled = recentsActive,
        modifier = modifier,
    )

    if (ordered.isEmpty()) {
        PreferenceTemplate(
            title = {
                Text(
                    text = stringResource(R.string.upbox_recents_blur_previews_empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
        )
    } else {
        for (packageName in ordered) {
            val label = labels[packageName] ?: packageName
            PreferenceTemplate(
                title = { Text(text = label) },
                endWidget = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { prefs.removePackage(packageName) },
                            enabled = recentsActive,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(
                                    R.string.upbox_recents_blur_remove_app,
                                    label,
                                ),
                            )
                        }
                    }
                },
            )
        }
    }
}

private fun packageLabel(context: Context, packageName: String): String =
    runCatching {
        val manager = context.packageManager
        manager.getApplicationLabel(manager.getApplicationInfo(packageName, 0)).toString()
    }.getOrDefault(packageName)
