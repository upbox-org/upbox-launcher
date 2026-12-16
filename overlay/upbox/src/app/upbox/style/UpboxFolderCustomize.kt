package app.upbox.style

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.lawnchair.folder.FolderCoverMode
import app.lawnchair.ui.ModalBottomSheetContent
import app.lawnchair.ui.preferences.PreferenceActivity
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceTemplate
import app.lawnchair.ui.preferences.navigation.UpboxFolderStyle
import app.lawnchair.views.ComposeBottomSheet
import app.upbox.style.model.FolderPreviewStyle
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.Launcher
import com.android.launcher3.R
import com.android.launcher3.folder.FolderIcon
import com.android.launcher3.logging.StatsLogManager
import com.android.launcher3.views.OptionsPopupView

/** upbox: the per-folder customize sheet opened from the folder long-press menu. */
object UpboxFolderCustomize {

    @JvmStatic
    fun option(launcher: Launcher, folderIcon: FolderIcon): OptionsPopupView.OptionItem =
        OptionsPopupView.OptionItem(
            launcher,
            R.string.upbox_folder_customize,
            R.drawable.ic_edit,
            StatsLogManager.LauncherEvent.IGNORE,
        ) {
            showSheet(launcher, folderIcon)
            true
        }

    private fun showSheet(launcher: Launcher, folderIcon: FolderIcon) {
        val folderId = folderIcon.mInfo.id
        AbstractFloatingView.closeAllOpenViews(launcher)
        ComposeBottomSheet.show(
            context = launcher,
            contentPaddings = PaddingValues(bottom = 24.dp),
        ) {
            UpboxFolderCustomizeSheet(folderId, folderIcon) { close(true) }
        }
    }
}

@Composable
private fun UpboxFolderCustomizeSheet(folderId: Int, folderIcon: FolderIcon, onDone: () -> Unit) {
    val context = LocalContext.current
    var hidden by remember(folderId) {
        mutableStateOf(StyleRepository.isFolderLabelHidden(context, folderId))
    }
    var coverMode by remember(folderId) {
        mutableStateOf(FolderCoverMode.isEnabled(folderIcon.mInfo))
    }
    var folderConfig by remember(folderId) {
        mutableStateOf(StyleRepository.config(context).folder)
    }
    val previewOverride = folderConfig.previewStyleOverrides[folderId]
    val globalPreview = folderConfig.previewStyle
    val setPreviewStyle: (FolderPreviewStyle?) -> Unit = { style ->
        StyleRepository.setFolderPreviewStyle(context, folderId, style)
        folderConfig = StyleRepository.config(context).folder
    }

    ModalBottomSheetContent(
        title = { Text(stringResource(R.string.upbox_folder_customize)) },
        buttons = {
            Button(
                onClick = onDone,
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(android.R.string.ok))
            }
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            PreferenceGroup(
                heading = stringResource(R.string.upbox_folder_customize_label_section),
            ) {
                SwitchPreference(
                    checked = hidden,
                    onCheckedChange = { checked ->
                        hidden = checked
                        StyleRepository.setFolderLabelHidden(context, folderId, checked)
                    },
                    label = stringResource(R.string.upbox_folder_hide_label),
                    description = stringResource(
                        if (hidden) {
                            R.string.upbox_folder_hide_label_on
                        } else {
                            R.string.upbox_folder_hide_label_off
                        },
                    ),
                )
            }
            PreferenceGroup(
                heading = stringResource(R.string.upbox_folder_customize_open_section),
            ) {
                SwitchPreference(
                    checked = coverMode,
                    onCheckedChange = { checked ->
                        coverMode = checked
                        if (FolderCoverMode.isEnabled(folderIcon.mInfo) != checked) {
                            folderIcon.toggleCoverMode()
                        }
                    },
                    label = stringResource(R.string.upbox_folder_cover_mode),
                    description = stringResource(
                        if (coverMode) {
                            R.string.upbox_folder_cover_mode_on
                        } else {
                            R.string.upbox_folder_cover_mode_off
                        },
                    ),
                )
            }
            PreferenceGroup(heading = stringResource(R.string.upbox_folder_preview_style)) {
                PreviewStyleRow(
                    label = stringResource(R.string.upbox_folder_preview_use_global),
                    description = stringResource(
                        R.string.upbox_folder_preview_global_description,
                        previewStyleLabel(globalPreview),
                    ),
                    selected = previewOverride == null,
                    onClick = { setPreviewStyle(null) },
                )
                FolderPreviewStyle.entries.forEach { style ->
                    PreviewStyleRow(
                        label = previewStyleLabel(style),
                        selected = previewOverride == style,
                        onClick = { setPreviewStyle(style) },
                    )
                }
            }
            PreferenceGroup {
                ClickablePreference(
                    label = stringResource(R.string.upbox_folder_more_settings),
                    subtitle = stringResource(R.string.upbox_folder_more_settings_description),
                    onClick = {
                        onDone()
                        context.startActivity(
                            PreferenceActivity.createIntent(context, UpboxFolderStyle),
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun PreviewStyleRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    description: String? = null,
) {
    PreferenceTemplate(
        title = { Text(label) },
        description = description?.let { { Text(it) } },
        startWidget = {
            RadioButton(
                selected = selected,
                onClick = null,
            )
        },
        onClick = onClick,
    )
}

@Composable
private fun previewStyleLabel(style: FolderPreviewStyle): String = when (style) {
    FolderPreviewStyle.GRID -> stringResource(R.string.upbox_folder_preview_grid)
    FolderPreviewStyle.STACK -> stringResource(R.string.upbox_folder_preview_stack)
    FolderPreviewStyle.FIRST_APP -> stringResource(R.string.upbox_folder_preview_first_app)
}
