/*
 * Fugueti Launcher, an Android launcher based on Lawnchair.
 * Copyright (C) 2026 Fugueti Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Ported from Fugueti Launcher (fugueti/launcher) c08f34d1e1c0f4b29f6aa41b438b6c5f230b6005
 * for upbox-launcher. The screen lists the same 13 gestures grouped by kind, plus haptics,
 * sensitivity and the gesture test pad. Fugueti's preference routes are gone: the pickers are
 * dialogs and the test pad is a route of the upstream preference navigation.
 */

package app.upbox.gestures.ui

import android.R as AndroidR
import androidx.annotation.StringRes
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.lawnchair.gestures.config.GestureHandlerConfig
import app.lawnchair.gestures.config.OpenActivity
import app.lawnchair.gestures.config.OpenIntent
import app.lawnchair.gestures.handlers.OpenAppTarget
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
import app.lawnchair.ui.preferences.components.layout.PreferenceDivider
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.components.layout.PreferenceTemplate
import app.lawnchair.ui.preferences.navigation.UpboxGesturesTestPad
import app.lawnchair.ui.util.bottomSheetHandler
import app.upbox.gestures.GestureLabels
import app.upbox.gestures.engine.GestureKind
import app.upbox.gestures.engine.Sensitivity
import com.android.launcher3.R
import com.android.launcher3.util.MSDLPlayerWrapper
import com.google.android.msdl.data.model.MSDLToken

/** A picker that has to run before the chosen config can be stored. */
private enum class PickerKind { APP, SHORTCUT, ACTIVITY, INTENT }

private class SheetRequest(
    val adapter: PreferenceAdapter<GestureHandlerConfig>,
    val label: String,
    val currentConfig: GestureHandlerConfig,
)

private class ActionOption(
    @StringRes val labelRes: Int,
    val config: GestureHandlerConfig? = null,
    val picker: PickerKind? = null,
)

private val actionOptions = listOf(
    ActionOption(GestureHandlerConfig.NoOp.labelRes, config = GestureHandlerConfig.NoOp),
    ActionOption(GestureHandlerConfig.Sleep.labelRes, config = GestureHandlerConfig.Sleep),
    ActionOption(GestureHandlerConfig.Recents.labelRes, config = GestureHandlerConfig.Recents),
    ActionOption(GestureHandlerConfig.OpenNotifications.labelRes, config = GestureHandlerConfig.OpenNotifications),
    ActionOption(GestureHandlerConfig.OpenQuickSettings.labelRes, config = GestureHandlerConfig.OpenQuickSettings),
    ActionOption(GestureHandlerConfig.OpenAppDrawer.labelRes, config = GestureHandlerConfig.OpenAppDrawer),
    ActionOption(GestureHandlerConfig.OpenAppSearch.labelRes, config = GestureHandlerConfig.OpenAppSearch),
    ActionOption(GestureHandlerConfig.OpenSearch.labelRes, config = GestureHandlerConfig.OpenSearch),
    ActionOption(GestureHandlerConfig.OpenAssistant.labelRes, config = GestureHandlerConfig.OpenAssistant),
    ActionOption(R.string.gesture_handler_open_app_option, picker = PickerKind.APP),
    ActionOption(R.string.fg_action_open_shortcut_option, picker = PickerKind.SHORTCUT),
    ActionOption(R.string.fg_action_open_activity_option, picker = PickerKind.ACTIVITY),
    ActionOption(R.string.fg_action_open_intent_option, picker = PickerKind.INTENT),
)

private fun ActionOption.matches(config: GestureHandlerConfig): Boolean = when (picker) {
    PickerKind.APP -> config is GestureHandlerConfig.OpenApp && config.target is OpenAppTarget.App
    PickerKind.SHORTCUT -> config is GestureHandlerConfig.OpenApp && config.target is OpenAppTarget.Shortcut
    PickerKind.ACTIVITY -> config is OpenActivity
    PickerKind.INTENT -> config is OpenIntent
    null -> config == this.config
}

@Composable
fun UpboxGesturePreferences(
    modifier: Modifier = Modifier,
) {
    val prefs = preferenceManager2()
    val context = LocalContext.current
    val navController = LocalNavController.current
    val mMSDLPlayerWrapper = MSDLPlayerWrapper.INSTANCE.get(context)

    var pendingAdapter by remember { mutableStateOf<PreferenceAdapter<GestureHandlerConfig>?>(null) }
    var picker by remember { mutableStateOf<PickerKind?>(null) }
    var sheet by remember { mutableStateOf<SheetRequest?>(null) }

    fun choose(adapter: PreferenceAdapter<GestureHandlerConfig>, option: ActionOption) {
        when (val kind = option.picker) {
            null -> {
                option.config?.let(adapter::onChange)
            }

            else -> {
                pendingAdapter = adapter
                picker = kind
            }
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

    when (picker) {
        PickerKind.APP -> UpboxAppPickerDialog(
            onDismiss = ::closePicker,
            onPick = { app ->
                pick(GestureHandlerConfig.OpenApp(appName = app.label, target = OpenAppTarget.App(app.key)))
            },
        )

        PickerKind.SHORTCUT -> UpboxShortcutPickerDialog(onDismiss = ::closePicker, onPick = ::pick)
        PickerKind.ACTIVITY -> UpboxActivityPickerDialog(onDismiss = ::closePicker, onPick = ::pick)
        PickerKind.INTENT -> UpboxIntentEditorDialog(onDismiss = ::closePicker, onPick = ::pick)
        null -> Unit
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

/** Shows the action list; the selected row has a radio button, like upstream's bottom sheet. */
@Composable
private fun GestureActionSheet(
    request: SheetRequest,
    onDismiss: () -> Unit,
    onSelect: (ActionOption) -> Unit,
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
                LazyColumn {
                    itemsIndexed(actionOptions) { index, option ->
                        if (index > 0) {
                            PreferenceDivider(startIndent = 40.dp)
                        }
                        PreferenceTemplate(
                            title = { Text(context.getString(option.labelRes)) },
                            onClick = {
                                sheetHandler.hide()
                                mMSDLPlayerWrapper.playToken(MSDLToken.TAP_LOW_EMPHASIS)
                                onSelect(option)
                            },
                            startWidget = {
                                RadioButton(
                                    selected = option.matches(request.currentConfig),
                                    onClick = null,
                                )
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                    }
                }
            }
        }
    }
}
