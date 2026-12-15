/*
 * Fugueti Launcher, an Android launcher based on Lawnchair.
 * Copyright (C) 2026 Fugueti Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Ported from Fugueti Launcher (fugueti/launcher) c08f34d1e1c0f4b29f6aa41b438b6c5f230b6005
 * for upbox-launcher. The screen lists the same 13 gestures grouped by kind, plus haptics,
 * sensitivity, the swipe-up hint switch and the gesture test pad. The action picker is shared
 * with the per-item swipe-up preference.
 */

package app.upbox.gestures.ui

import android.R as AndroidR
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.lawnchair.gestures.config.GestureHandlerConfig
import app.lawnchair.gestures.handlers.SleepMode
import app.lawnchair.preferences.PreferenceAdapter
import app.lawnchair.preferences.getAdapter
import app.lawnchair.preferences2.preferenceManager2
import app.lawnchair.ui.ModalBottomSheetContent
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.LocalNavController
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.controls.ListPreference
import app.lawnchair.ui.preferences.components.controls.ListPreferenceEntry
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.components.layout.PreferenceTemplate
import app.lawnchair.ui.preferences.navigation.UpboxGesturesTestPad
import app.lawnchair.ui.util.bottomSheetHandler
import app.upbox.actions.UpboxItemSwipe
import app.upbox.gestures.GestureLabels
import app.upbox.gestures.engine.GestureKind
import app.upbox.gestures.engine.Sensitivity
import com.android.launcher3.R
import com.android.launcher3.util.MSDLPlayerWrapper
import com.google.android.msdl.data.model.MSDLToken

private class SheetRequest(
    val adapter: PreferenceAdapter<GestureHandlerConfig>,
    val label: String,
    val currentConfig: GestureHandlerConfig,
)

@Composable
fun UpboxGesturePreferences(
    modifier: Modifier = Modifier,
) {
    val prefs = preferenceManager2()
    val context = LocalContext.current
    val navController = LocalNavController.current
    val mMSDLPlayerWrapper = MSDLPlayerWrapper.INSTANCE.get(context)

    var pendingAdapter by remember { mutableStateOf<PreferenceAdapter<GestureHandlerConfig>?>(null) }
    var picker by remember { mutableStateOf<UpboxPickerRequest?>(null) }
    var sheet by remember { mutableStateOf<SheetRequest?>(null) }
    var hintEnabled by remember { mutableStateOf(UpboxItemSwipe.isHintEnabled(context)) }

    fun choose(adapter: PreferenceAdapter<GestureHandlerConfig>, option: UpboxActionOption) {
        val kind = option.picker
        if (kind == null) {
            option.config?.let(adapter::onChange)
        } else {
            pendingAdapter = adapter
            picker = UpboxPickerRequest(kind)
        }
    }

    fun closePicker() {
        picker = null
        pendingAdapter = null
    }

    fun pick(config: GestureHandlerConfig) {
        pendingAdapter?.onChange(config)
        closePicker()
    }

    PreferenceLayout(
        label = stringResource(id = R.string.gestures_label),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        GestureKind.Group.entries.forEach { group ->
            PreferenceGroup(heading = stringResource(GestureLabels.groupRes(group))) {
                GestureKind.entries.filter { it.group == group }.forEach { kind ->
                    val adapter = prefs.gestureHandler(kind).getAdapter()
                    val hint = GestureLabels.hintRes(kind)
                    GestureActionPreference(
                        adapter = adapter,
                        label = stringResource(GestureLabels.labelRes(kind)),
                        hint = if (hint != 0) context.getString(hint) else null,
                        onOpen = { current, label ->
                            mMSDLPlayerWrapper.playToken(MSDLToken.TAP_MEDIUM_EMPHASIS)
                            sheet = SheetRequest(current, label, current.state.value)
                        },
                    )
                }
            }
        }
        PreferenceGroup(heading = stringResource(R.string.fg_group_buttons)) {
            GestureActionPreference(
                adapter = prefs.homePressGestureHandler.getAdapter(),
                label = stringResource(id = R.string.gesture_home_tap),
                hint = null,
                onOpen = { current, label ->
                    mMSDLPlayerWrapper.playToken(MSDLToken.TAP_MEDIUM_EMPHASIS)
                    sheet = SheetRequest(current, label, current.state.value)
                },
            )
            GestureActionPreference(
                adapter = prefs.backPressGestureHandler.getAdapter(),
                label = stringResource(id = R.string.gesture_back_tap),
                hint = null,
                onOpen = { current, label ->
                    mMSDLPlayerWrapper.playToken(MSDLToken.TAP_MEDIUM_EMPHASIS)
                    sheet = SheetRequest(current, label, current.state.value)
                },
            )
        }
        PreferenceGroup(heading = stringResource(id = R.string.sleep_mode_label)) {
            ListPreference(
                adapter = prefs.sleepMode.getAdapter(),
                entries = SleepMode.entries(),
                label = stringResource(id = R.string.sleep_mode_label),
            )
        }
        PreferenceGroup(heading = stringResource(R.string.fg_group_options)) {
            SwitchPreference(
                adapter = prefs.gestureHaptics.getAdapter(),
                label = stringResource(R.string.fg_haptics_label),
                description = stringResource(R.string.fg_haptics_description),
            )
            ListPreference(
                adapter = prefs.gestureSensitivity.getAdapter(),
                label = stringResource(R.string.fg_sensitivity_label),
                entries = listOf(
                    ListPreferenceEntry(Sensitivity.LOW.name) { stringResource(R.string.fg_sensitivity_low) },
                    ListPreferenceEntry(Sensitivity.MEDIUM.name) { stringResource(R.string.fg_sensitivity_medium) },
                    ListPreferenceEntry(Sensitivity.HIGH.name) { stringResource(R.string.fg_sensitivity_high) },
                ),
            )
            SwitchPreference(
                checked = hintEnabled,
                onCheckedChange = { checked ->
                    hintEnabled = checked
                    UpboxItemSwipe.setHintEnabled(context, checked)
                },
                label = stringResource(R.string.upbox_swipe_hint_label),
                description = stringResource(R.string.upbox_swipe_hint_description),
            )
            ClickablePreference(
                label = stringResource(R.string.fg_test_pad_label),
                subtitle = stringResource(R.string.fg_test_pad_description),
                onClick = { navController.navigate(UpboxGesturesTestPad) },
            )
        }
    }

    sheet?.let { request ->
        GestureActionSheet(
            request = request,
            onDismiss = { sheet = null },
            onSelect = { option ->
                sheet = null
                choose(request.adapter, option)
            },
        )
    }

    picker?.let { request ->
        UpboxPickerDialogs(
            request = request,
            onDismiss = ::closePicker,
            onPick = ::pick,
        )
    }
}

/** One gesture row; tapping it opens the action bottom sheet. */
@Composable
private fun GestureActionPreference(
    adapter: PreferenceAdapter<GestureHandlerConfig>,
    label: String,
    hint: String?,
    onOpen: (PreferenceAdapter<GestureHandlerConfig>, String) -> Unit,
) {
    val context = LocalContext.current
    val currentConfig = adapter.state.value
    PreferenceTemplate(
        title = { Text(text = label) },
        description = {
            Text(text = currentConfig.getLabel(context) + if (hint != null) "\n$hint" else "")
        },
        onClick = { onOpen(adapter, label) },
    )
}

/** Shows the shared action list in a bottom sheet. */
@Composable
private fun GestureActionSheet(
    request: SheetRequest,
    onDismiss: () -> Unit,
    onSelect: (UpboxActionOption) -> Unit,
) {
    val context = LocalContext.current
    val sheetHandler = bottomSheetHandler
    LaunchedEffect(request) {
        sheetHandler.show {
            ModalBottomSheetContent(
                title = { Text(request.label) },
                buttons = {
                    OutlinedButton(
                        onClick = {
                            sheetHandler.hide()
                            onDismiss()
                        },
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(text = stringResource(id = AndroidR.string.cancel))
                    }
                },
            ) {
                val mMSDLPlayerWrapper = MSDLPlayerWrapper.INSTANCE.get(context)
                UpboxActionChoiceContent(
                    currentConfig = request.currentConfig,
                    onSelect = { option ->
                        sheetHandler.hide()
                        mMSDLPlayerWrapper.playToken(MSDLToken.TAP_LOW_EMPHASIS)
                        onSelect(option)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
