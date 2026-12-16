package app.upbox.style.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.NavigationActionPreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.destinations.ShapeRoute
import app.lawnchair.ui.preferences.navigation.GeneralAdvancedIcons
import app.lawnchair.ui.preferences.navigation.GeneralIconPack
import app.lawnchair.ui.preferences.navigation.GeneralIconShape
import app.lawnchair.ui.preferences.navigation.GeneralThemedIcons
import com.android.launcher3.R

/** upbox: icon settings hub linked from the app icon Customize sheet. */
@Composable
fun UpboxIconSettingsPreferences(modifier: Modifier = Modifier) {
    PreferenceLayout(
        label = stringResource(R.string.upbox_icon_settings_title),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup(heading = stringResource(R.string.icons)) {
            NavigationActionPreference(
                label = stringResource(R.string.icon_pack),
                destination = GeneralIconPack,
            )
            NavigationActionPreference(
                label = stringResource(R.string.themed_icon_title),
                destination = GeneralThemedIcons,
            )
            NavigationActionPreference(
                label = stringResource(R.string.icon_shape_label),
                destination = GeneralIconShape(ShapeRoute.APP_SHAPE),
            )
            NavigationActionPreference(
                label = stringResource(R.string.advanced_icon_settings_title),
                destination = GeneralAdvancedIcons,
            )
        }
    }
}
