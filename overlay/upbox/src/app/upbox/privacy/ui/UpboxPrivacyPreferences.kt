// upbox: settings for the hidden-app privacy screen (warning, secret keyword and gesture).
package app.upbox.privacy.ui

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.LocalNavController
import app.lawnchair.ui.preferences.components.NavigationActionPreference
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.controls.ListPreference
import app.lawnchair.ui.preferences.components.controls.ListPreferenceEntry
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.navigation.UpboxPrivacy
import app.upbox.gestures.GestureLabels
import app.upbox.gestures.engine.GestureKind
import app.upbox.privacy.UpboxPrivacyHooks
import app.upbox.privacy.UpboxPrivacyVaultActivity
import com.android.launcher3.R

/** Entry row shown in App drawer settings. */
@Composable
fun UpboxPrivacySettingsEntry() {
    NavigationActionPreference(
        label = stringResource(R.string.upbox_privacy_entry_title),
        subtitle = stringResource(R.string.upbox_privacy_entry_subtitle),
        destination = UpboxPrivacy,
    )
}

@Composable
fun UpboxPrivacyPreferences(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(UpboxPrivacyHooks.isEnabled(context)) }
    var keyword by remember { mutableStateOf(UpboxPrivacyHooks.keyword(context)) }
    var gestureName by remember { mutableStateOf(UpboxPrivacyHooks.gestureName(context)) }
    var showWarning by remember { mutableStateOf(false) }
    val disableLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            enabled = false
        }
    }

    PreferenceLayout(
        label = stringResource(R.string.upbox_privacy_title),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup {
            SwitchPreference(
                checked = enabled,
                onCheckedChange = { checked ->
                    if (checked) {
                        showWarning = true
                    } else {
                        disableLauncher.launch(
                            Intent(context, UpboxPrivacyVaultActivity::class.java)
                                .putExtra(UpboxPrivacyVaultActivity.EXTRA_DISABLE, true),
                        )
                    }
                },
                label = stringResource(R.string.upbox_privacy_switch),
                description = stringResource(R.string.upbox_privacy_switch_description),
            )
        }

        if (enabled) {
            PreferenceGroup(heading = stringResource(R.string.upbox_privacy_secret_section)) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    OutlinedTextField(
                        value = keyword,
                        onValueChange = { value ->
                            keyword = value
                            UpboxPrivacyHooks.setKeyword(context, value)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(stringResource(R.string.upbox_privacy_keyword)) },
                    )
                    Text(
                        text = stringResource(R.string.upbox_privacy_keyword_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, start = 4.dp, end = 4.dp),
                    )
                }
                val selectedGesture = GestureKind.entries.firstOrNull { it.name == gestureName }
                val gestureDescription = stringResource(R.string.upbox_privacy_gesture_description)
                val gestureCurrent = if (selectedGesture != null) {
                    stringResource(GestureLabels.labelRes(selectedGesture))
                } else {
                    stringResource(R.string.upbox_privacy_gesture_none)
                }
                ListPreference(
                    entries = listOf(
                        ListPreferenceEntry("") {
                            stringResource(R.string.upbox_privacy_gesture_none)
                        },
                    ) + GestureKind.entries.map { kind ->
                        ListPreferenceEntry(kind.name) {
                            stringResource(GestureLabels.labelRes(kind))
                        }
                    },
                    value = gestureName,
                    onValueChange = { value ->
                        gestureName = value
                        UpboxPrivacyHooks.setGesture(
                            context,
                            GestureKind.entries.firstOrNull { it.name == value },
                        )
                    },
                    label = stringResource(R.string.upbox_privacy_gesture),
                    description = gestureDescription + "\n" + gestureCurrent,
                )
            }
        }
    }

    if (showWarning) {
        var acknowledged by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showWarning = false },
            title = { Text(stringResource(R.string.upbox_privacy_warning_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.upbox_privacy_warning_text))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { acknowledged = !acknowledged },
                    ) {
                        Checkbox(
                            checked = acknowledged,
                            onCheckedChange = { acknowledged = it },
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.upbox_privacy_warning_ack),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = acknowledged,
                    onClick = {
                        UpboxPrivacyHooks.setEnabled(context, true)
                        enabled = true
                        showWarning = false
                    },
                ) {
                    Text(stringResource(R.string.upbox_privacy_warning_enable))
                }
            },
            dismissButton = {
                TextButton(onClick = { showWarning = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }
}

/** Locks the hidden apps screen while privacy mode is enabled. */
@Composable
fun UpboxPrivacyGate(modifier: Modifier = Modifier): Boolean {
    if (!UpboxPrivacyHooks.isEnabled(LocalContext.current)) return false
    UpboxPrivacyHiddenAppsLocked(modifier)
    return true
}

/** Replaces Lawnchair's hidden apps list while the privacy screen is active. */
@Composable
fun UpboxPrivacyHiddenAppsLocked(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val navController = LocalNavController.current
    PreferenceLayout(
        label = stringResource(R.string.upbox_privacy_locked_title),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup {
            Text(
                text = stringResource(R.string.upbox_privacy_locked_text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            )
            ClickablePreference(
                label = stringResource(R.string.upbox_privacy_locked_open_settings),
                onClick = {
                    if (UpboxPrivacyHooks.isEnabled(context)) {
                        navController.navigate(UpboxPrivacy)
                    }
                },
            )
        }
    }
}
