// upbox: Compose entries and small style hooks called from the upstream preference screens.
package app.upbox.style

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.PreferenceActivity
import app.lawnchair.ui.preferences.components.NavigationActionPreference
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.navigation.UpboxBadgeStyle
import app.lawnchair.ui.preferences.navigation.UpboxFolderStyle
import app.lawnchair.ui.preferences.navigation.UpboxIconSettings
import com.android.launcher3.R

@Composable
fun UpboxIconSettingsGroup(onClose: () -> Unit) {
    val context = LocalContext.current
    PreferenceGroup {
        ClickablePreference(
            label = stringResource(id = R.string.upbox_icon_settings_title),
            subtitle = stringResource(id = R.string.upbox_icon_settings_description),
            onClick = {
                onClose()
                context.startActivity(PreferenceActivity.createIntent(context, UpboxIconSettings))
            },
        )
    }
}

@Composable
fun UpboxShapeScreen(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    PreferenceLayout(
        label = stringResource(id = R.string.icon_shape_label),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) { content() }
}

@Composable
fun UpboxFolderStyleEntry() {
    NavigationActionPreference(
        label = stringResource(id = R.string.upbox_folder_style_title),
        destination = UpboxFolderStyle,
    )
}

@Composable
fun UpboxFolderStyleDetailedEntry() {
    NavigationActionPreference(
        label = stringResource(id = R.string.upbox_folder_style_title),
        destination = UpboxFolderStyle,
        subtitle = stringResource(id = R.string.upbox_folder_style_entry_description),
    )
}

@Composable
fun UpboxBadgeStyleEntry() {
    NavigationActionPreference(
        label = stringResource(id = R.string.upbox_badge_style_title),
        destination = UpboxBadgeStyle,
    )
}
