// upbox: settings screen for automatic backups and readable settings JSON export/import.
package app.upbox.data.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import app.lawnchair.LawnchairLauncher
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.NavigationActionPreference
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.controls.ListPreference
import app.lawnchair.ui.preferences.components.controls.ListPreferenceEntry
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.components.layout.PreferenceTemplate
import app.lawnchair.ui.preferences.navigation.UpboxData
import app.upbox.data.AutoBackupConfig
import app.upbox.data.AutoBackupStatus
import app.upbox.data.AutoBackupStore
import app.upbox.data.SettingsTransfer
import app.upbox.data.model.AutoBackupPolicy
import app.upbox.data.model.SettingChange
import app.upbox.data.model.SettingsDiff
import app.upbox.data.model.SettingsImport
import app.upbox.data.model.SettingsJson
import com.android.launcher3.R
import java.text.DateFormat as JavaDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Entry rows shown in Backup & restore. */
@Composable
fun UpboxBackupDataEntries() {
    NavigationActionPreference(
        label = stringResource(R.string.upbox_data_entry_title),
        subtitle = stringResource(R.string.upbox_data_entry_subtitle),
        destination = UpboxData,
    )
}

@Composable
fun UpboxDataPreferences(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var config by remember { mutableStateOf(AutoBackupStore.readConfig(context)) }
    var status by remember { mutableStateOf(AutoBackupStatus()) }
    var statusPrefs by remember { mutableStateOf<android.content.SharedPreferences?>(null) }
    var pendingImport by remember { mutableStateOf<Pair<SettingsImport, SettingsDiff>?>(null) }
    var importError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(context) {
        val loaded = withContext(Dispatchers.IO) {
            AutoBackupStore.readStatus(context) to AutoBackupStore.statusPrefs(context)
        }
        status = loaded.first
        statusPrefs = loaded.second
    }

    DisposableEffect(context, statusPrefs) {
        val configListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            config = AutoBackupStore.readConfig(context)
            status = AutoBackupStore.readStatus(context)
        }
        val statusListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            status = AutoBackupStore.readStatus(context)
        }
        AutoBackupStore.configPrefs(context).registerOnSharedPreferenceChangeListener(configListener)
        statusPrefs?.registerOnSharedPreferenceChangeListener(statusListener)
        onDispose {
            AutoBackupStore.configPrefs(context).unregisterOnSharedPreferenceChangeListener(configListener)
            statusPrefs?.unregisterOnSharedPreferenceChangeListener(statusListener)
        }
    }

    fun updateConfig(next: AutoBackupConfig) {
        config = next
    }

    val folderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, flags)
            }
            AutoBackupStore.setFolderUri(context, uri.toString())
            config = AutoBackupStore.readConfig(context)
        }
    }

    val exportTextFileName = remember {
        "wobblechair-settings-${DateFormat.format("yyyy-MM-dd", System.currentTimeMillis())}.json"
    }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = runCatching {
                val json = SettingsTransfer.exportJson(context)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "w")?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Could not open file")
                }
            }
            Toast.makeText(
                context,
                result.fold(
                    { context.getString(R.string.upbox_settings_export_success) },
                    { context.getString(R.string.upbox_settings_export_failed, it.message ?: it.javaClass.simpleName) },
                ),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText() } ?: error("Could not read file")
                }
                val imported = SettingsTransfer.parseImport(context, text)
                val current = SettingsTransfer.currentSnapshot(context)
                val diff = SettingsJson.diff(current, imported)
                pendingImport = imported to diff
            }.onFailure {
                importError = it.message ?: it.javaClass.simpleName
            }
        }
    }

    PreferenceLayout(
        label = stringResource(R.string.upbox_data_title),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup(
            heading = stringResource(R.string.upbox_auto_backup_section),
        ) {
            SwitchPreference(
                checked = config.enabled,
                onCheckedChange = { checked ->
                    AutoBackupStore.setEnabled(context, checked)
                    updateConfig(config.copy(enabled = checked))
                },
                label = stringResource(R.string.upbox_auto_backup_enable),
                description = stringResource(R.string.upbox_auto_backup_enable_description),
            )
            PreferenceTemplate(
                title = { Text(stringResource(R.string.upbox_auto_backup_folder)) },
                description = {
                    Text(
                        config.folderUri?.let { folderLabel(it) }
                            ?: stringResource(R.string.upbox_auto_backup_folder_none),
                    )
                },
                endWidget = {
                    TextButton(onClick = { folderLauncher.launch(null) }) {
                        Text(stringResource(R.string.upbox_auto_backup_folder_choose))
                    }
                },
                onClick = { folderLauncher.launch(null) },
            )
            val keepOptions = (AutoBackupPolicy.KEEP_OPTIONS + config.keep).distinct().sorted()
            ListPreference(
                entries = keepOptions.map { value ->
                    ListPreferenceEntry(value) {
                        context.getString(R.string.upbox_auto_backup_keep_option, value)
                    }
                },
                value = config.keep,
                onValueChange = { keep ->
                    AutoBackupStore.setKeep(context, keep)
                    updateConfig(config.copy(keep = AutoBackupPolicy.clampKeep(keep)))
                },
                label = stringResource(R.string.upbox_auto_backup_keep),
            )
            val delayOptions = (AutoBackupPolicy.DELAY_OPTIONS_MINUTES + config.delayMinutes)
                .distinct().sorted()
            ListPreference(
                entries = delayOptions.map { value ->
                    ListPreferenceEntry(value) {
                        context.getString(R.string.upbox_auto_backup_delay_option, value)
                    }
                },
                value = config.delayMinutes,
                onValueChange = { minutes ->
                    AutoBackupStore.setDelayMinutes(context, minutes)
                    updateConfig(
                        config.copy(
                            delayMinutes = AutoBackupPolicy.clampDelayMinutes(minutes),
                        ),
                    )
                },
                label = stringResource(R.string.upbox_auto_backup_delay),
            )
            PreferenceTemplate(
                title = { Text(stringResource(R.string.upbox_auto_backup_status)) },
                description = { Text(statusText(context, config, status)) },
            )
        }

        PreferenceGroup(
            heading = stringResource(R.string.upbox_settings_file_section),
            description = stringResource(R.string.upbox_settings_file_description),
        ) {
            ClickablePreference(
                label = stringResource(R.string.upbox_settings_export),
                subtitle = stringResource(R.string.upbox_settings_export_description),
                onClick = { exportLauncher.launch(exportTextFileName) },
            )
            ClickablePreference(
                label = stringResource(R.string.upbox_settings_import),
                subtitle = stringResource(R.string.upbox_settings_import_description),
                onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
            )
        }
    }

    pendingImport?.let { (imported, diff) ->
        ImportDiffDialog(
            diff = diff,
            onDismiss = { pendingImport = null },
            onApply = {
                pendingImport = null
                scope.launch {
                    runCatching { SettingsTransfer.applyImport(context, imported) }
                        .onSuccess {
                            Toast.makeText(
                                context,
                                R.string.upbox_settings_import_applied,
                                Toast.LENGTH_SHORT,
                            ).show()
                            LawnchairLauncher.instance?.recreateIfNotScheduled()
                            (context as? Activity)?.finish()
                        }
                        .onFailure {
                            importError = it.message ?: it.javaClass.simpleName
                        }
                }
            },
        )
    }

    importError?.let { message ->
        AlertDialog(
            onDismissRequest = { importError = null },
            title = { Text(stringResource(R.string.upbox_settings_import_invalid_title)) },
            text = {
                Text(
                    stringResource(R.string.upbox_settings_import_invalid_message, message),
                )
            },
            confirmButton = {
                TextButton(onClick = { importError = null }) {
                    Text(stringResource(android.R.string.ok))
                }
            },
        )
    }
}

private fun folderLabel(uriString: String): String {
    val uri = Uri.parse(uriString)
    val treeId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
    val raw = treeId ?: uri.lastPathSegment ?: return uriString
    val decoded = Uri.decode(raw)
    val name = decoded.substringAfterLast(':', decoded.substringAfterLast('/'))
    return name.ifBlank { decoded }
}

private fun statusText(
    context: Context,
    config: AutoBackupConfig,
    status: AutoBackupStatus,
): String {
    val lines = mutableListOf<String>()
    if (status.lastBackupMs != null) {
        val format = JavaDateFormat.getDateTimeInstance(JavaDateFormat.MEDIUM, JavaDateFormat.SHORT)
        lines += context.getString(
            R.string.upbox_auto_backup_status_last,
            format.format(Date(status.lastBackupMs)),
        )
    } else {
        lines += context.getString(R.string.upbox_auto_backup_status_never)
    }
    if (config.enabled && config.folderUri.isNullOrBlank()) {
        lines += context.getString(R.string.upbox_auto_backup_status_no_folder)
    }
    if (status.pending) {
        lines += context.getString(R.string.upbox_auto_backup_status_pending)
    }
    status.lastError?.let { error ->
        lines += context.getString(R.string.upbox_auto_backup_status_error, error)
    }
    return lines.joinToString("\n")
}

@Composable
private fun ImportDiffDialog(
    diff: SettingsDiff,
    onDismiss: () -> Unit,
    onApply: () -> Unit,
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.upbox_settings_import_diff_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = stringResource(
                        R.string.upbox_settings_import_diff_summary,
                        diff.added.size,
                        diff.changed.size,
                        diff.removed.size,
                        diff.unchanged,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (diff.unknownKeys.isNotEmpty()) {
                    DiffSection(
                        heading = stringResource(
                            R.string.upbox_settings_import_diff_unknown,
                            diff.unknownKeys.size,
                        ),
                        lines = diff.unknownKeys,
                    )
                }
                if (diff.added.isNotEmpty()) {
                    DiffSection(
                        heading = stringResource(
                            R.string.upbox_settings_import_diff_added,
                            diff.added.size,
                        ),
                        lines = diff.added.map { change ->
                            context.getString(
                                R.string.upbox_settings_import_diff_value,
                                change.key,
                                "",
                                short(change.newValue?.display().orEmpty()),
                            )
                        },
                    )
                }
                if (diff.changed.isNotEmpty()) {
                    DiffSection(
                        heading = stringResource(
                            R.string.upbox_settings_import_diff_changed,
                            diff.changed.size,
                        ),
                        lines = diff.changed.map { change ->
                            context.getString(
                                R.string.upbox_settings_import_diff_value,
                                change.key,
                                short(change.oldValue?.display().orEmpty()),
                                short(change.newValue?.display().orEmpty()),
                            )
                        },
                    )
                }
                if (diff.removed.isNotEmpty()) {
                    DiffSection(
                        heading = stringResource(
                            R.string.upbox_settings_import_diff_removed,
                            diff.removed.size,
                        ),
                        lines = diff.removed.map { change -> change.key },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onApply) {
                Text(stringResource(R.string.upbox_settings_import_apply))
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
private fun DiffSection(heading: String, lines: List<String>) {
    Text(
        text = heading,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
    )
    val shown = lines.take(40)
    shown.forEach { line ->
        Text(
            text = line,
            style = MaterialTheme.typography.bodySmall,
        )
    }
    if (lines.size > shown.size) {
        Text(
            text = stringResource(R.string.upbox_settings_import_diff_more, lines.size - shown.size),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun short(value: String): String =
    if (value.length > 80) value.take(77) + "…" else value
