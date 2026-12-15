/*
 * Fugueti Launcher, an Android launcher based on Lawnchair.
 * Copyright (C) 2026 Fugueti Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Ported from Fugueti Launcher (fugueti/launcher) c08f34d1e1c0f4b29f6aa41b438b6c5f230b6005
 * for upbox-launcher. Fugueti opens these pickers as preference routes and returns the chosen
 * config through an activity result; upbox shows them as dialogs inside the settings screen and
 * hands the config back with a lambda. The app, shortcut and activity queries are unchanged.
 */

package app.upbox.gestures.ui

import android.content.pm.ActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.os.Build
import android.os.Process
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.lawnchair.gestures.config.OpenActivity
import app.lawnchair.gestures.config.OpenIntent
import app.lawnchair.gestures.handlers.OpenAppTarget
import app.lawnchair.gestures.config.GestureHandlerConfig
import app.lawnchair.ui.preferences.components.AppItem
import app.lawnchair.ui.preferences.components.layout.PreferenceLazyColumn
import app.lawnchair.ui.preferences.components.layout.PreferenceScaffold
import app.lawnchair.ui.preferences.components.layout.PreferenceTemplate
import app.lawnchair.ui.preferences.components.layout.preferenceGroupItems
import app.lawnchair.util.App
import app.lawnchair.util.appsState
import app.upbox.gestures.actions.IntentUris
import com.android.launcher3.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Full-screen dialog frame shared by the pickers; the close and back actions sit in the top bar. */
@Composable
internal fun PickerDialog(
    title: String,
    onDismiss: () -> Unit,
    onBack: (() -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize()) {
            PreferenceScaffold(
                label = title,
                isExpandedScreen = true,
                backArrowVisible = false,
                actions = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = null)
                    }
                },
                content = content,
            )
        }
    }
}

/** App label with the profile name when it is not the personal profile. */
@Composable
private fun appDisplayLabel(app: App): String {
    val context = LocalContext.current
    return if (app.key.user == Process.myUserHandle()) {
        app.label
    } else {
        context.getString(R.string.fg_work_profile_app, app.label)
    }
}

/** A simple text row used by the second level of the pickers. */
@Composable
internal fun TextRow(title: String, subtitle: String?, onClick: () -> Unit) {
    PreferenceTemplate(
        title = { Text(title) },
        description = { if (subtitle != null) Text(subtitle) },
        onClick = onClick,
    )
}

/** Picks one installed app. */
@Composable
fun UpboxAppPickerDialog(
    onDismiss: () -> Unit,
    onPick: (App) -> Unit,
) {
    val apps by appsState()
    PickerDialog(title = stringResource(R.string.gesture_handler_open_app_option), onDismiss = onDismiss) { padding ->
        PreferenceLazyColumn(padding) {
            preferenceGroupItems(items = apps, isFirstChild = true) { _, app ->
                AppItem(label = appDisplayLabel(app), icon = app.icon, onClick = { onPick(app) })
            }
        }
    }
}

/**
 * Two level picker: first the installed apps, then the [Item]s of the chosen app produced by
 * [loadItems] (shortcuts or activities).
 */
@Composable
fun <Item> UpboxAppThenItemDialog(
    title: String,
    emptyText: String,
    loadItems: suspend (App) -> List<Item>,
    itemTitle: (Item) -> String,
    itemSubtitle: (Item) -> String?,
    onDismiss: () -> Unit,
    onPick: (App, Item) -> Unit,
) {
    var selected by remember { mutableStateOf<App?>(null) }
    var items by remember { mutableStateOf<List<Item>?>(null) }
    val currentLoadItems by rememberUpdatedState(loadItems)

    BackHandler(enabled = selected != null) { selected = null }
    LaunchedEffect(selected) {
        val app = selected
        items = null
        if (app != null) items = withContext(Dispatchers.IO) { currentLoadItems(app) }
    }

    val app = selected
    PickerDialog(
        title = app?.let { appDisplayLabel(it) } ?: title,
        onDismiss = onDismiss,
        onBack = if (app != null) ({ selected = null }) else null,
    ) { padding ->
        if (app == null) {
            val apps by appsState()
            PreferenceLazyColumn(padding) {
                preferenceGroupItems(items = apps, isFirstChild = true) { _, a ->
                    AppItem(label = appDisplayLabel(a), icon = a.icon, onClick = { selected = a })
                }
            }
        } else {
            val list = items
            LazyColumn(modifier = Modifier.padding(padding).fillMaxSize()) {
                when {
                    list == null -> Unit

                    list.isEmpty() -> item { TextRow(emptyText, null) { selected = null } }

                    else -> items(list) { item ->
                        TextRow(itemTitle(item), itemSubtitle(item)) { onPick(app, item) }
                    }
                }
            }
        }
    }
}

/** Shortcut picker: the launcher API returns the dynamic, manifest and pinned shortcuts. */
@Composable
fun UpboxShortcutPickerDialog(
    onDismiss: () -> Unit,
    onPick: (GestureHandlerConfig) -> Unit,
) {
    val context = LocalContext.current
    val launcherApps = context.getSystemService(LauncherApps::class.java)
    UpboxAppThenItemDialog<ShortcutInfo>(
        title = stringResource(R.string.fg_pick_shortcut),
        emptyText = stringResource(R.string.fg_no_shortcuts),
        loadItems = { app ->
            runCatching {
                val query = LauncherApps.ShortcutQuery()
                    .setPackage(app.key.componentName.packageName)
                    .setQueryFlags(
                        LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                            LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                            LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED,
                    )
                launcherApps?.getShortcuts(query, app.key.user).orEmpty()
                    .distinctBy { it.id }
                    .sortedBy { it.shortLabel?.toString().orEmpty() }
            }.getOrDefault(emptyList())
        },
        itemTitle = { (it.longLabel ?: it.shortLabel ?: it.id).toString() },
        itemSubtitle = { null },
        onDismiss = onDismiss,
        onPick = { app, shortcut ->
            onPick(
                GestureHandlerConfig.OpenApp(
                    appName = "${app.label}: ${shortcut.shortLabel ?: shortcut.id}",
                    target = OpenAppTarget.Shortcut(
                        intent = android.content.Intent(),
                        user = app.key.user,
                        packageName = shortcut.`package`,
                        id = shortcut.id,
                    ),
                ),
            )
        },
    )
}

/** Activity picker: only exported, enabled activities without a permission can be started. */
@Composable
fun UpboxActivityPickerDialog(
    onDismiss: () -> Unit,
    onPick: (GestureHandlerConfig) -> Unit,
) {
    val context = LocalContext.current
    val pm = context.packageManager
    UpboxAppThenItemDialog<ActivityInfo>(
        title = stringResource(R.string.fg_pick_activity),
        emptyText = stringResource(R.string.fg_no_activities),
        loadItems = { app ->
            val pkg = app.key.componentName.packageName
            runCatching {
                val info = if (Build.VERSION.SDK_INT >= 33) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(PackageManager.GET_ACTIVITIES.toLong()))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES)
                }
                // Only the main profile can be started directly with startActivity.
                if (app.key.user != Process.myUserHandle()) return@runCatching emptyList()
                info.activities.orEmpty()
                    .filter { it.exported && it.enabled && it.permission == null }
                    .sortedBy { it.name }
            }.getOrDefault(emptyList())
        },
        itemTitle = { it.loadLabel(pm).toString() },
        itemSubtitle = { it.name.removePrefix(it.packageName) },
        onDismiss = onDismiss,
        onPick = { app, info ->
            onPick(
                OpenActivity(
                    label = "${app.label}: ${info.loadLabel(pm)}",
                    packageName = info.packageName,
                    className = info.name,
                ),
            )
        },
    )
}

/** Intent editor: the URI can be tried before it is saved. */
@Composable
fun UpboxIntentEditorDialog(
    onDismiss: () -> Unit,
    onPick: (GestureHandlerConfig) -> Unit,
    initialLabel: String = "",
    initialUri: String = "",
) {
    val context = LocalContext.current
    var label by rememberSaveable(initialLabel, initialUri) { mutableStateOf(initialLabel) }
    var uri by rememberSaveable(initialLabel, initialUri) { mutableStateOf(initialUri) }
    var error by rememberSaveable { mutableStateOf(false) }
    val invalidText = stringResource(R.string.fg_intent_invalid)

    fun validate(): Boolean {
        error = !IntentUris.canResolve(context, uri)
        return !error
    }

    PickerDialog(title = stringResource(R.string.fg_intent_title), onDismiss = onDismiss) { padding ->
        Column(
            modifier = Modifier.padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text(stringResource(R.string.fg_intent_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = uri,
                onValueChange = {
                    uri = it
                    error = false
                },
                label = { Text(stringResource(R.string.fg_intent_uri)) },
                isError = error,
                supportingText = { Text(if (error) invalidText else stringResource(R.string.fg_intent_help)) },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = {
                    if (validate()) {
                        runCatching { context.startActivity(IntentUris.parse(uri)) }
                            .onFailure { Toast.makeText(context, invalidText, Toast.LENGTH_SHORT).show() }
                    }
                }) { Text(stringResource(R.string.fg_intent_try)) }
                Button(
                    enabled = uri.isNotBlank(),
                    onClick = {
                        if (validate()) {
                            onPick(
                                OpenIntent(
                                    label = label.ifBlank { uri.trim().take(40) },
                                    uri = uri.trim(),
                                ),
                            )
                        }
                    },
                ) { Text(stringResource(R.string.fg_intent_save)) }
            }
        }
    }
}
