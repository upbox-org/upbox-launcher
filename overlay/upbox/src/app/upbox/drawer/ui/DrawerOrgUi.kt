// upbox: Compose UI for app tags and custom drawer tab/mixed-list settings.
package app.upbox.drawer.ui

import android.os.Process
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.window.Dialog
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.AppItem
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.components.layout.PreferenceTemplate
import app.lawnchair.util.appsState
import app.upbox.drawer.upboxSheetFieldProbe
import app.upbox.actions.WorkProfileSupport
import app.upbox.drawer.UpboxDrawerOrgPrefs
import app.upbox.drawer.model.CustomTab
import app.upbox.drawer.model.DrawerOrgConfig
import app.upbox.drawer.model.DrawerTagCatalog
import app.upbox.drawer.model.TabMatchMode
import com.android.launcher3.R
import com.android.launcher3.util.ComponentKey

/** Tags row inside the app long-press Customize sheet. */
@Composable
fun UpboxAppTagsSection(
    componentKey: ComponentKey,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val appKey = componentKey.toString()
    var config by remember(componentKey) {
        mutableStateOf(UpboxDrawerOrgPrefs.readConfig(context))
    }
    var newTag by remember { mutableStateOf("") }
    val assigned = config.tags.tagsFor(appKey)

    fun write(next: DrawerOrgConfig) {
        config = next
        UpboxDrawerOrgPrefs.writeTags(context, next.tags)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.upbox_drawer_tags_for_app),
            style = MaterialTheme.typography.titleSmall,
        )
        if (config.tags.tags.isEmpty()) {
            Text(
                text = stringResource(R.string.upbox_drawer_no_tags_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                config.tags.tags.forEach { tag ->
                    val active = tag in assigned
                    if (active) {
                        Button(onClick = {
                            val tags = config.tags.tagsFor(appKey) - tag
                            write(config.setAppTags(appKey, tags))
                        }) {
                            Text(tag)
                        }
                    } else {
                        OutlinedButton(onClick = {
                            write(config.addTagToApp(appKey, tag))
                        }) {
                            Text(tag)
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = newTag,
                onValueChange = { newTag = it },
                modifier = Modifier.weight(1f).upboxSheetFieldProbe("tag"),
                singleLine = true,
                label = { Text(stringResource(R.string.upbox_drawer_new_tag)) },
            )
            Button(
                enabled = DrawerTagCatalog.normalizeTag(newTag) != null,
                onClick = {
                    val normalized = DrawerTagCatalog.normalizeTag(newTag) ?: return@Button
                    write(config.addTagToApp(appKey, normalized))
                    newTag = ""
                },
            ) {
                Text(stringResource(R.string.upbox_drawer_add))
            }
        }
    }
}

/** App drawer settings page for tags, custom tabs and the mixed personal/work list. */
@Composable
fun UpboxDrawerOrgPreferences(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var config by remember { mutableStateOf(UpboxDrawerOrgPrefs.readConfig(context)) }
    var showAddTag by remember { mutableStateOf(false) }
    var tagToEdit by remember { mutableStateOf<String?>(null) }
    var showTabEditor by remember { mutableStateOf(false) }
    var tabToEdit by remember { mutableStateOf<CustomTab?>(null) }

    fun write(next: DrawerOrgConfig) {
        config = next
        UpboxDrawerOrgPrefs.writeConfig(context, next)
    }

    PreferenceLayout(
        label = stringResource(R.string.upbox_drawer_org_title),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup(
            heading = stringResource(R.string.upbox_drawer_mixed_section),
        ) {
            SwitchPreference(
                checked = config.tabs.mixedList,
                onCheckedChange = { checked ->
                    write(config.copy(tabs = config.tabs.copy(mixedList = checked)))
                },
                label = stringResource(R.string.upbox_drawer_mixed_list),
                description = stringResource(R.string.upbox_drawer_mixed_list_description),
            )
            if (WorkProfileSupport.hasWorkProfile(context)) {
                SwitchPreference(
                    checked = config.pauseWorkAppsButton,
                    onCheckedChange = { checked ->
                        write(config.copy(pauseWorkAppsButton = checked))
                    },
                    label = stringResource(R.string.upbox_drawer_pause_work_apps_button),
                    description = stringResource(
                        R.string.upbox_drawer_pause_work_apps_button_description,
                    ),
                )
            }
        }

        PreferenceGroup(
            heading = stringResource(R.string.upbox_drawer_tags_section),
            description = stringResource(R.string.upbox_drawer_tags_section_description),
        ) {
            PreferenceTemplate(
                title = { Text(stringResource(R.string.upbox_drawer_add_tag)) },
                startWidget = { Icon(Icons.Rounded.Add, contentDescription = null) },
                onClick = { showAddTag = true },
            )
            config.tags.tags.forEach { tag ->
                PreferenceTemplate(
                    title = { Text(tag) },
                    description = {
                        Text(stringResource(R.string.upbox_drawer_tag_app_count, config.tags.appCount(tag)))
                    },
                    onClick = { tagToEdit = tag },
                )
            }
        }

        PreferenceGroup(
            heading = stringResource(R.string.upbox_drawer_tabs_section),
            description = stringResource(R.string.upbox_drawer_tabs_section_description),
        ) {
            PreferenceTemplate(
                title = { Text(stringResource(R.string.upbox_drawer_add_tab)) },
                startWidget = { Icon(Icons.Rounded.Add, contentDescription = null) },
                onClick = {
                    tabToEdit = null
                    showTabEditor = true
                },
            )
            config.tabs.customTabs.forEachIndexed { index, tab ->
                PreferenceTemplate(
                    title = { Text(tab.title) },
                    description = { Text(tabSummary(tab)) },
                    onClick = {
                        tabToEdit = tab
                        showTabEditor = true
                    },
                    endWidget = {
                        Switch(
                            checked = tab.enabled,
                            onCheckedChange = { checked ->
                                val tabs = config.tabs.customTabs.map {
                                    if (it.id == tab.id) it.copy(enabled = checked) else it
                                }
                                write(config.copy(tabs = config.tabs.copy(customTabs = tabs)))
                            },
                        )
                    },
                )
            }
        }
    }

    if (showAddTag) {
        TagNameDialog(
            initial = "",
            title = stringResource(R.string.upbox_drawer_add_tag),
            onDismiss = { showAddTag = false },
            onConfirm = { name ->
                val normalized = DrawerTagCatalog.normalizeTag(name) ?: return@TagNameDialog
                val tags = if (normalized in config.tags.tags) {
                    config.tags.tags
                } else {
                    config.tags.tags + normalized
                }
                write(config.copy(tags = config.tags.copy(tags = tags)))
                showAddTag = false
            },
        )
    }

    tagToEdit?.let { tag ->
        TagEditDialog(
            tag = tag,
            appCount = config.tags.appCount(tag),
            allTags = config.tags.tags,
            onDismiss = { tagToEdit = null },
            onRename = { newName ->
                write(config.renameTag(tag, newName))
                tagToEdit = null
            },
            onMerge = { target ->
                write(config.mergeTag(tag, target))
                tagToEdit = null
            },
            onDelete = {
                write(config.deleteTag(tag))
                tagToEdit = null
            },
        )
    }

    if (showTabEditor) {
        val editing = tabToEdit
        val index = editing?.let { tab -> config.tabs.customTabs.indexOfFirst { it.id == tab.id } } ?: -1
        TabEditorDialog(
            initial = editing,
            allTags = config.tags.tags,
            canMoveUp = index > 0,
            canMoveDown = index >= 0 && index < config.tabs.customTabs.lastIndex,
            onDismiss = {
                showTabEditor = false
                tabToEdit = null
            },
            onSave = { tab ->
                val current = config.tabs.customTabs
                val tabs = if (editing == null) {
                    current + tab
                } else {
                    current.map { if (it.id == editing.id) tab else it }
                }
                write(config.copy(tabs = config.tabs.copy(customTabs = tabs)))
                showTabEditor = false
                tabToEdit = null
            },
            onDelete = {
                if (editing != null) {
                    write(
                        config.copy(
                            tabs = config.tabs.copy(
                                customTabs = config.tabs.customTabs.filterNot { it.id == editing.id },
                            ),
                        ),
                    )
                }
                showTabEditor = false
                tabToEdit = null
            },
            onMoveUp = {
                if (editing != null && index > 0) {
                    val tabs = config.tabs.customTabs.toMutableList()
                    val item = tabs.removeAt(index)
                    tabs.add(index - 1, item)
                    write(config.copy(tabs = config.tabs.copy(customTabs = tabs)))
                    tabToEdit = item
                }
            },
            onMoveDown = {
                if (editing != null && index >= 0 && index < config.tabs.customTabs.lastIndex) {
                    val tabs = config.tabs.customTabs.toMutableList()
                    val item = tabs.removeAt(index)
                    tabs.add(index + 1, item)
                    write(config.copy(tabs = config.tabs.copy(customTabs = tabs)))
                    tabToEdit = item
                }
            },
        )
    }
}

@Composable
private fun tabSummary(tab: CustomTab): String = when (tab.mode) {
    TabMatchMode.TAGS_ANY -> stringResource(
        R.string.upbox_drawer_tab_summary_tags_any,
        tab.tags.joinToString(", "),
    )
    TabMatchMode.TAGS_ALL -> stringResource(
        R.string.upbox_drawer_tab_summary_tags_all,
        tab.tags.joinToString(", "),
    )
    TabMatchMode.MANUAL -> stringResource(
        R.string.upbox_drawer_tab_summary_manual,
        tab.appKeys.size,
    )
}

@Composable
private fun TagNameDialog(
    initial: String,
    title: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.upbox_drawer_tag_name)) },
                singleLine = true,
            )
        },
        confirmButton = {
            Button(
                enabled = DrawerTagCatalog.normalizeTag(name) != null,
                onClick = { onConfirm(name) },
            ) {
                Text(stringResource(R.string.upbox_drawer_save))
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
private fun TagEditDialog(
    tag: String,
    appCount: Int,
    allTags: List<String>,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
    onMerge: (String) -> Unit,
    onDelete: () -> Unit,
) {
    var name by remember(tag) { mutableStateOf(tag) }
    var confirmDelete by remember(tag) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tag) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.upbox_drawer_tag_app_count, appCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.upbox_drawer_tag_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    enabled = DrawerTagCatalog.normalizeTag(name) != null &&
                        DrawerTagCatalog.normalizeTag(name) != tag,
                    onClick = { onRename(name) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.upbox_drawer_tag_rename))
                }
                val mergeTargets = allTags.filter { it != tag }
                if (mergeTargets.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.upbox_drawer_tag_merge_choose),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        mergeTargets.forEach { target ->
                            OutlinedButton(onClick = { onMerge(target) }) {
                                Text(target)
                            }
                        }
                    }
                }
                if (confirmDelete) {
                    Text(
                        text = stringResource(R.string.upbox_drawer_tag_delete_confirm),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Button(
                        onClick = onDelete,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.upbox_drawer_tag_delete))
                    }
                } else {
                    TextButton(
                        onClick = { confirmDelete = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.upbox_drawer_tag_delete))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}

@Composable
private fun TabEditorDialog(
    initial: CustomTab?,
    allTags: List<String>,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onDismiss: () -> Unit,
    onSave: (CustomTab) -> Unit,
    onDelete: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    var title by remember(initial) { mutableStateOf(initial?.title ?: "") }
    var mode by remember(initial) { mutableStateOf(initial?.mode ?: TabMatchMode.TAGS_ANY) }
    var selectedTags by remember(initial) { mutableStateOf(initial?.tags?.toSet() ?: emptySet()) }
    var selectedApps by remember(initial) { mutableStateOf(initial?.appKeys?.toSet() ?: emptySet()) }
    var showAppPicker by remember { mutableStateOf(false) }
    val editId = initial?.id

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (initial == null) R.string.upbox_drawer_add_tab else R.string.upbox_drawer_tab_edit,
                ),
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.upbox_drawer_tab_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.upbox_drawer_tab_mode),
                    style = MaterialTheme.typography.titleSmall,
                )
                TabMatchMode.entries.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { mode = option },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = mode == option, onClick = null)
                        Text(modeLabel(option))
                    }
                }
                if (mode == TabMatchMode.MANUAL) {
                    OutlinedButton(
                        onClick = { showAppPicker = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.upbox_drawer_tab_choose_apps))
                    }
                    Text(
                        text = stringResource(
                            R.string.upbox_drawer_tab_apps_chosen,
                            selectedApps.size,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    if (allTags.isEmpty()) {
                        Text(
                            text = stringResource(R.string.upbox_drawer_tab_no_tags),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.upbox_drawer_tab_tags),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        allTags.forEach { tag ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedTags = if (tag in selectedTags) {
                                            selectedTags - tag
                                        } else {
                                            selectedTags + tag
                                        }
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = tag in selectedTags, onCheckedChange = null)
                                Text(tag)
                            }
                        }
                    }
                }
                if (initial != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        TextButton(onClick = onMoveUp, enabled = canMoveUp) {
                            Text(stringResource(R.string.upbox_drawer_tab_move_up))
                        }
                        TextButton(onClick = onMoveDown, enabled = canMoveDown) {
                            Text(stringResource(R.string.upbox_drawer_tab_move_down))
                        }
                        TextButton(onClick = onDelete) {
                            Text(stringResource(R.string.upbox_drawer_tab_delete))
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank() &&
                    (mode == TabMatchMode.MANUAL || selectedTags.isNotEmpty()),
                onClick = {
                    val tab = CustomTab(
                        id = editId ?: "custom_${System.currentTimeMillis()}",
                        title = title.trim(),
                        mode = mode,
                        tags = selectedTags.toList(),
                        appKeys = selectedApps.toList(),
                        enabled = initial?.enabled ?: true,
                    )
                    onSave(tab)
                },
            ) {
                Text(stringResource(R.string.upbox_drawer_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )

    if (showAppPicker) {
        AppPickerDialog(
            selected = selectedApps,
            onDismiss = { showAppPicker = false },
            onDone = { keys ->
                selectedApps = keys
                showAppPicker = false
            },
        )
    }
}

@Composable
private fun modeLabel(mode: TabMatchMode): String = stringResource(
    when (mode) {
        TabMatchMode.TAGS_ANY -> R.string.upbox_drawer_tab_mode_any
        TabMatchMode.TAGS_ALL -> R.string.upbox_drawer_tab_mode_all
        TabMatchMode.MANUAL -> R.string.upbox_drawer_tab_mode_manual
    },
)

@Composable
private fun AppPickerDialog(
    selected: Set<String>,
    onDismiss: () -> Unit,
    onDone: (Set<String>) -> Unit,
) {
    val apps by appsState()
    var picked by remember { mutableStateOf(selected) }
    var query by remember { mutableStateOf("") }
    val myUser = Process.myUserHandle()
    val filtered = remember(apps, query) {
        if (query.isBlank()) {
            apps
        } else {
            apps.filter {
                it.label.contains(query.trim(), ignoreCase = true) ||
                    it.key.toString().contains(query.trim(), ignoreCase = true)
            }
        }
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.large,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.upbox_drawer_pick_apps_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.upbox_drawer_pick_apps_search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(filtered, key = { it.key.toString() }) { app ->
                        val key = app.key.toString()
                        val isWork = app.key.user != myUser
                        val label = if (isWork) {
                            stringResource(R.string.upbox_drawer_work_app_label, app.label)
                        } else {
                            app.label
                        }
                        AppItem(
                            label = label,
                            icon = app.icon,
                            onClick = {
                                picked = if (key in picked) picked - key else picked + key
                            },
                            endWidget = {
                                Checkbox(checked = key in picked, onCheckedChange = null)
                            },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(android.R.string.cancel))
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { onDone(picked) }) {
                        Text(stringResource(R.string.upbox_drawer_save))
                    }
                }
            }
        }
    }
}



/** Entry row shown in App drawer settings. */
@Composable
fun UpboxDrawerOrgEntry() {
    app.lawnchair.ui.preferences.components.NavigationActionPreference(
        label = stringResource(id = R.string.upbox_drawer_org_title),
        subtitle = stringResource(id = R.string.upbox_drawer_org_subtitle),
        destination = app.lawnchair.ui.preferences.navigation.UpboxDrawerOrg,
    )
}
