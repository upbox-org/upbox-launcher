package app.upbox.style

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.lawnchair.views.ComposeBottomSheet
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
            SwitchPreference(
                checked = hidden,
                onCheckedChange = { checked ->
                    hidden = checked
                    StyleRepository.setFolderLabelHidden(context, folderId, checked)
                },
                label = stringResource(R.string.upbox_folder_hide_label),
                description = stringResource(R.string.upbox_folder_hide_label_description),
            )
            SwitchPreference(
                checked = coverMode,
                onCheckedChange = { checked ->
                    coverMode = checked
                    if (FolderCoverMode.isEnabled(folderIcon.mInfo) != checked) {
                        folderIcon.toggleCoverMode()
                    }
                },
                label = stringResource(R.string.upbox_folder_cover_mode),
                description = stringResource(R.string.upbox_folder_cover_mode_description),
            )
        }
    }
}
