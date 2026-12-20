package app.upbox.recents.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ListItemDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.lawnchair.ui.preferences.components.controls.ListPreference
import app.lawnchair.ui.preferences.components.controls.ListPreferenceEntry
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.lawnchair.ui.preferences.components.layout.ExpandAndShrink
import app.upbox.recents.RecentsPowerListener
import app.upbox.recents.RecentsPowerPrefs
import app.upbox.recents.model.RecentsInfoBarStyle
import com.android.launcher3.R

/** Optional Recents info bar style, CPU/GPU load and App icon quick strip controls. */
@Composable
fun UpboxRecentsPowerControls(
    recentsActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val prefs = remember(context) { RecentsPowerPrefs.get(context) }
    var snapshot by remember { mutableStateOf(prefs.snapshot()) }

    DisposableEffect(prefs) {
        val listener = RecentsPowerListener { snapshot = it }
        prefs.addListener(listener)
        onDispose { prefs.removeListener(listener) }
    }

    SwitchPreference(
        checked = snapshot.showInfoBar,
        onCheckedChange = { prefs.setShowInfoBar(it) },
        label = stringResource(R.string.upbox_recents_show_info_bar),
        description = stringResource(R.string.upbox_recents_show_info_bar_description),
        enabled = recentsActive,
        modifier = modifier,
    )
    ExpandAndShrink(visible = snapshot.showInfoBar) {
        Column(
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            ListPreference(
                entries = listOf(
                    ListPreferenceEntry(RecentsInfoBarStyle.MINIMAL) {
                        stringResource(R.string.upbox_recents_info_bar_style_minimal)
                    },
                    ListPreferenceEntry(RecentsInfoBarStyle.ICONS_PILL) {
                        stringResource(R.string.upbox_recents_info_bar_style_icons_pill)
                    },
                    ListPreferenceEntry(RecentsInfoBarStyle.BAR_METER) {
                        stringResource(R.string.upbox_recents_info_bar_style_bar_meter)
                    },
                    ListPreferenceEntry(RecentsInfoBarStyle.DASHBOARD_MINI) {
                        stringResource(R.string.upbox_recents_info_bar_style_dashboard_mini)
                    },
                ),
                value = snapshot.infoBarStyle,
                onValueChange = { prefs.setInfoBarStyle(it) },
                label = stringResource(R.string.upbox_recents_info_bar_style),
                enabled = recentsActive,
            )
            SwitchPreference(
                checked = snapshot.showCpuLoad,
                onCheckedChange = { prefs.setShowCpuLoad(it) },
                label = stringResource(R.string.upbox_recents_show_cpu_load),
                description = stringResource(R.string.upbox_recents_show_cpu_load_description),
                enabled = recentsActive,
            )
            SwitchPreference(
                checked = snapshot.showGpuLoad,
                onCheckedChange = { prefs.setShowGpuLoad(it) },
                label = stringResource(R.string.upbox_recents_show_gpu_load),
                description = stringResource(R.string.upbox_recents_show_gpu_load_description),
                enabled = recentsActive,
            )
        }
    }
    SwitchPreference(
        checked = snapshot.showIconStrip,
        onCheckedChange = { prefs.setShowIconStrip(it) },
        label = stringResource(R.string.upbox_recents_show_icon_strip),
        description = stringResource(R.string.upbox_recents_show_icon_strip_description),
        enabled = recentsActive,
    )
}
