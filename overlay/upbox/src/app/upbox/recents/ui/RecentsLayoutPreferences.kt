package app.upbox.recents.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.lawnchair.preferences.customPreferenceAdapter
import app.lawnchair.ui.preferences.components.controls.ListPreference
import app.lawnchair.ui.preferences.components.controls.ListPreferenceEntry
import app.lawnchair.ui.preferences.components.controls.SliderPreference
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.upbox.recents.RecentsViewListener
import app.upbox.recents.RecentsViewPrefs
import app.upbox.recents.model.RecentsGridLayoutPolicy
import app.upbox.recents.model.RecentsSortOrder
import app.upbox.recents.model.RecentsViewMode
import com.android.launcher3.R

/** Layout & views group in QuickstepPreferences: modes, miniature grid and search/sort. */
@Composable
fun UpboxRecentsLayoutControls(
    recentsActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val prefs = remember(context) { RecentsViewPrefs.get(context) }
    var config by remember { mutableStateOf(prefs.snapshot()) }

    DisposableEffect(prefs) {
        val listener = RecentsViewListener { config = it }
        prefs.addListener(listener)
        onDispose { prefs.removeListener(listener) }
    }

    PreferenceGroup(
        heading = stringResource(R.string.upbox_recents_layout_views),
        modifier = modifier,
    ) {
        ListPreference(
            entries = listOf(
                ListPreferenceEntry(RecentsViewMode.STANDARD) {
                    stringResource(R.string.upbox_recents_mode_standard)
                },
                ListPreferenceEntry(RecentsViewMode.CAROUSEL) {
                    stringResource(R.string.upbox_recents_mode_carousel)
                },
                ListPreferenceEntry(RecentsViewMode.CARD_FAN) {
                    stringResource(R.string.upbox_recents_mode_card_fan)
                },
                ListPreferenceEntry(RecentsViewMode.COMPACT_STACK) {
                    stringResource(R.string.upbox_recents_mode_compact_stack)
                },
                ListPreferenceEntry(RecentsViewMode.VERTICAL_STACK) {
                    stringResource(R.string.upbox_recents_mode_vertical_stack)
                },
                ListPreferenceEntry(RecentsViewMode.MINI_GRID) {
                    stringResource(R.string.upbox_recents_mode_mini_grid)
                },
            ),
            value = config.viewMode,
            onValueChange = { prefs.setViewMode(it) },
            label = stringResource(R.string.upbox_recents_layout_style),
            enabled = recentsActive,
        )
        SliderPreference(
            label = stringResource(R.string.upbox_recents_mini_grid_columns),
            adapter = customPreferenceAdapter(
                value = config.miniGridColumns,
                onValueChange = { prefs.setMiniGridColumns(it) },
            ),
            valueRange = RecentsGridLayoutPolicy.MIN_COLUMNS..RecentsGridLayoutPolicy.MAX_COLUMNS,
            step = 1,
            enabled = recentsActive,
        )
        SliderPreference(
            label = stringResource(R.string.upbox_recents_mini_grid_rows),
            adapter = customPreferenceAdapter(
                value = config.miniGridRows,
                onValueChange = { prefs.setMiniGridRows(it) },
            ),
            valueRange = RecentsGridLayoutPolicy.MIN_ROWS..RecentsGridLayoutPolicy.MAX_ROWS,
            step = 1,
            enabled = recentsActive,
        )
        SliderPreference(
            label = stringResource(R.string.upbox_recents_mini_grid_card_size),
            adapter = customPreferenceAdapter(
                value = config.miniGridCardScalePct,
                onValueChange = { prefs.setMiniGridCardScalePct(it) },
            ),
            valueRange = RecentsGridLayoutPolicy.MIN_CARD_SCALE_PCT..RecentsGridLayoutPolicy.MAX_CARD_SCALE_PCT,
            step = 1,
            showUnit = "%",
            enabled = recentsActive,
        )
        SwitchPreference(
            checked = config.showSearchAndSort,
            onCheckedChange = { prefs.setShowSearchAndSort(it) },
            label = stringResource(R.string.upbox_recents_show_search_and_sort),
            description = stringResource(R.string.upbox_recents_show_search_and_sort_description),
            enabled = recentsActive,
        )
        ListPreference(
            entries = listOf(
                ListPreferenceEntry(RecentsSortOrder.RECENT) {
                    stringResource(R.string.upbox_recents_sort_recent)
                },
                ListPreferenceEntry(RecentsSortOrder.ALPHA_ASC) {
                    stringResource(R.string.upbox_recents_sort_alpha)
                },
                ListPreferenceEntry(RecentsSortOrder.LOCKED_FIRST) {
                    stringResource(R.string.upbox_recents_sort_locked)
                },
            ),
            value = config.defaultSortOrder,
            onValueChange = { prefs.setDefaultSortOrder(it) },
            label = stringResource(R.string.upbox_recents_default_sort_order),
            enabled = recentsActive,
        )
    }
}
