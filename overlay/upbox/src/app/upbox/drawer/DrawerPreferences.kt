// upbox: app drawer settings for the bottom search bar, ported from Fugueti Launcher
// (fugueti/launcher) c08f34d1e1c0f4b29f6aa41b438b6c5f230b6005, GPL-3.0-or-later.
package app.upbox.drawer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.lawnchair.LawnchairLauncher
import app.lawnchair.ui.preferences.components.controls.ListPreference
import app.lawnchair.ui.preferences.components.controls.ListPreferenceEntry
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.upbox.drawer.model.DrawerSearchBarBackground
import com.android.launcher3.R

@Composable
fun DrawerSearchBarBottomPreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var atBottom by remember {
        mutableStateOf(DrawerSearchBarPreferences.drawerSearchBarAtBottom(context))
    }
    SwitchPreference(
        checked = atBottom,
        onCheckedChange = { checked ->
            atBottom = checked
            DrawerSearchBarPreferences.setSearchBarAtBottom(context, checked)
            LawnchairLauncher.instance?.recreateIfNotScheduled()
        },
        label = stringResource(R.string.upbox_drawer_search_bar_bottom),
        description = stringResource(R.string.upbox_drawer_search_bar_bottom_description),
        modifier = modifier,
    )
    DrawerSearchBarBackgroundPreference()
}

@Composable
fun DrawerSearchBarBackgroundPreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var background by remember {
        mutableStateOf(DrawerSearchBarPreferences.drawerSearchBarBackground(context))
    }
    ListPreference(
        entries = listOf(
            ListPreferenceEntry(DrawerSearchBarBackground.TRANSPARENT) {
                stringResource(R.string.upbox_drawer_search_bar_background_transparent)
            },
            ListPreferenceEntry(DrawerSearchBarBackground.PILL) {
                stringResource(R.string.upbox_drawer_search_bar_background_pill)
            },
        ),
        value = background,
        onValueChange = { next ->
            background = next
            DrawerSearchBarPreferences.setSearchBarBackground(context, next)
            LawnchairLauncher.instance?.recreateIfNotScheduled()
        },
        label = stringResource(R.string.upbox_drawer_search_bar_background),
        modifier = modifier,
    )
}
