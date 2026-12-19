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
import app.lawnchair.ui.preferences.components.layout.ExpandAndShrink
import app.upbox.recents.RecentsErgonomicsListener
import app.upbox.recents.RecentsErgonomicsPrefs
import app.upbox.recents.model.RecentsOneHandedMode
import app.upbox.recents.model.RecentsOneHandedPolicy
import app.upbox.recents.model.RecentsSwipeDownAction
import com.android.launcher3.R

/** One-handed reach and swipe-down card gesture controls, gated on active Recents. */
@Composable
fun UpboxRecentsErgonomicsControls(
    recentsActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val prefs = remember(context) { RecentsErgonomicsPrefs.get(context) }
    var config by remember { mutableStateOf(prefs.snapshot()) }

    DisposableEffect(prefs) {
        val listener = RecentsErgonomicsListener { config = it }
        prefs.addListener(listener)
        onDispose { prefs.removeListener(listener) }
    }

    ListPreference(
        entries = listOf(
            ListPreferenceEntry(RecentsOneHandedMode.OFF) {
                stringResource(R.string.upbox_recents_one_handed_off)
            },
            ListPreferenceEntry(RecentsOneHandedMode.AUTO) {
                stringResource(R.string.upbox_recents_one_handed_auto)
            },
            ListPreferenceEntry(RecentsOneHandedMode.ALWAYS) {
                stringResource(R.string.upbox_recents_one_handed_always)
            },
        ),
        value = config.oneHandedMode,
        onValueChange = { prefs.setOneHandedMode(it) },
        label = stringResource(R.string.upbox_recents_one_handed_mode),
        enabled = recentsActive,
        modifier = modifier,
    )
    ExpandAndShrink(visible = config.oneHandedMode != RecentsOneHandedMode.OFF) {
        SliderPreference(
            label = stringResource(R.string.upbox_recents_one_handed_offset),
            adapter = customPreferenceAdapter(
                value = config.oneHandedOffsetDp,
                onValueChange = { prefs.setOneHandedOffsetDp(it) },
            ),
            valueRange = RecentsOneHandedPolicy.MIN_OFFSET_DP..RecentsOneHandedPolicy.MAX_OFFSET_DP,
            step = 1,
            showUnit = "dp",
            enabled = recentsActive,
        )
    }
    ListPreference(
        entries = listOf(
            ListPreferenceEntry(RecentsSwipeDownAction.OFF) {
                stringResource(R.string.upbox_recents_swipe_down_off)
            },
            ListPreferenceEntry(RecentsSwipeDownAction.LOCK_TOGGLE) {
                stringResource(R.string.upbox_recents_swipe_down_lock_toggle)
            },
            ListPreferenceEntry(RecentsSwipeDownAction.SPLIT_SCREEN) {
                stringResource(R.string.upbox_recents_swipe_down_split_screen)
            },
            ListPreferenceEntry(RecentsSwipeDownAction.BLUR_PREVIEW) {
                stringResource(R.string.upbox_recents_swipe_down_blur_preview)
            },
        ),
        value = config.swipeDownAction,
        onValueChange = { prefs.setSwipeDownAction(it) },
        label = stringResource(R.string.upbox_recents_swipe_down),
        enabled = recentsActive,
    )
}
