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
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.upbox.recents.RecentsPowerListener
import app.upbox.recents.RecentsPowerPrefs
import com.android.launcher3.R

/** Optional Recents memory and app-count pill switch, gated on active Recents. */
@Composable
fun UpboxRecentsPowerControls(
    recentsActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val prefs = remember(context) { RecentsPowerPrefs.get(context) }
    var showInfoBar by remember { mutableStateOf(prefs.snapshot().showInfoBar) }

    DisposableEffect(prefs) {
        val listener = RecentsPowerListener { showInfoBar = it.showInfoBar }
        prefs.addListener(listener)
        onDispose { prefs.removeListener(listener) }
    }

    SwitchPreference(
        checked = showInfoBar,
        onCheckedChange = { prefs.setShowInfoBar(it) },
        label = stringResource(R.string.upbox_recents_show_info_bar),
        description = stringResource(R.string.upbox_recents_show_info_bar_description),
        enabled = recentsActive,
        modifier = modifier,
    )
}
