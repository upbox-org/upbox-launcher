/*
 * upbox-launcher: shared action picker for home-screen gestures and per-item swipe actions.
 */

package app.upbox.gestures.ui

import android.R as AndroidR
import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.lawnchair.gestures.config.GestureHandlerConfig
import app.lawnchair.gestures.config.OpenActivity
import app.lawnchair.gestures.config.OpenIntent
import app.lawnchair.gestures.config.ToggleWorkProfile
import app.lawnchair.gestures.config.Webhook
import app.lawnchair.gestures.handlers.OpenAppTarget
import app.lawnchair.ui.ModalBottomSheetContent
import app.lawnchair.ui.preferences.components.layout.PreferenceDivider
import app.lawnchair.ui.preferences.components.layout.PreferenceTemplate
import app.upbox.actions.WorkProfileSupport
import app.upbox.actions.model.ActionTemplate
import app.upbox.actions.model.ActionTemplateKind
import com.android.launcher3.R

enum class UpboxPickerKind { APP, SHORTCUT, ACTIVITY, INTENT, WEBHOOK, TEMPLATE }

class UpboxActionOption(
    @StringRes val labelRes: Int,
    val config: GestureHandlerConfig? = null,
    val picker: UpboxPickerKind? = null,
)

data class UpboxPickerRequest(val kind: UpboxPickerKind)

fun upboxActionOptions(context: Context): List<UpboxActionOption> = buildList {
    add(UpboxActionOption(GestureHandlerConfig.NoOp.labelRes, config = GestureHandlerConfig.NoOp))
    add(UpboxActionOption(GestureHandlerConfig.Sleep.labelRes, config = GestureHandlerConfig.Sleep))
    add(UpboxActionOption(GestureHandlerConfig.Recents.labelRes, config = GestureHandlerConfig.Recents))
    add(UpboxActionOption(GestureHandlerConfig.OpenNotifications.labelRes, config = GestureHandlerConfig.OpenNotifications))
    add(UpboxActionOption(GestureHandlerConfig.OpenQuickSettings.labelRes, config = GestureHandlerConfig.OpenQuickSettings))
    add(UpboxActionOption(GestureHandlerConfig.OpenAppDrawer.labelRes, config = GestureHandlerConfig.OpenAppDrawer))
    add(UpboxActionOption(GestureHandlerConfig.OpenAppSearch.labelRes, config = GestureHandlerConfig.OpenAppSearch))
    add(UpboxActionOption(GestureHandlerConfig.OpenSearch.labelRes, config = GestureHandlerConfig.OpenSearch))
    add(UpboxActionOption(GestureHandlerConfig.OpenAssistant.labelRes, config = GestureHandlerConfig.OpenAssistant))
    add(UpboxActionOption(R.string.gesture_handler_open_app_option, picker = UpboxPickerKind.APP))
    add(UpboxActionOption(R.string.fg_action_open_shortcut_option, picker = UpboxPickerKind.SHORTCUT))
    add(UpboxActionOption(R.string.fg_action_open_activity_option, picker = UpboxPickerKind.ACTIVITY))
    add(UpboxActionOption(R.string.fg_action_open_intent_option, picker = UpboxPickerKind.INTENT))
    add(UpboxActionOption(R.string.upbox_action_webhook_option, picker = UpboxPickerKind.WEBHOOK))
    add(UpboxActionOption(R.string.upbox_action_templates_option, picker = UpboxPickerKind.TEMPLATE))
    if (WorkProfileSupport.hasWorkProfile(context)) {
        add(
            UpboxActionOption(
                R.string.upbox_action_work_profile_toggle,
                config = ToggleWorkProfile,
            ),
        )
    }
}

fun UpboxActionOption.matches(config: GestureHandlerConfig): Boolean = when (picker) {
    UpboxPickerKind.APP -> config is GestureHandlerConfig.OpenApp && config.target is OpenAppTarget.App
    UpboxPickerKind.SHORTCUT -> config is GestureHandlerConfig.OpenApp && config.target is OpenAppTarget.Shortcut
    UpboxPickerKind.ACTIVITY -> config is OpenActivity
    UpboxPickerKind.INTENT -> config is OpenIntent
    UpboxPickerKind.WEBHOOK -> config is Webhook
    UpboxPickerKind.TEMPLATE -> false
    null -> config == this.config
}

@Composable
fun UpboxActionChoiceContent(
    currentConfig: GestureHandlerConfig,
    onSelect: (UpboxActionOption) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val options = upboxActionOptions(context)
    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 560.dp),
    ) {
        itemsIndexed(options) { index, option ->
            if (index > 0) {
                PreferenceDivider(startIndent = 40.dp)
            }
            PreferenceTemplate(
                title = { Text(context.getString(option.labelRes)) },
                onClick = { onSelect(option) },
                startWidget = {
                    RadioButton(
                        selected = option.matches(currentConfig),
                        onClick = null,
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }
    }
}

/** Bottom-sheet style action list used from the long-press customize sheet. */
@Composable
fun UpboxActionChoiceDialog(
    title: String,
    currentConfig: GestureHandlerConfig,
    onDismiss: () -> Unit,
    onSelect: (UpboxActionOption) -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            ) {
                ModalBottomSheetContent(
                    title = { Text(title) },
                    buttons = {
                        OutlinedButton(
                            onClick = onDismiss,
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Text(stringResource(AndroidR.string.cancel))
                        }
                    },
                ) {
                    UpboxActionChoiceContent(
                        currentConfig = currentConfig,
                        onSelect = onSelect,
                    )
                }
            }
        }
    }
}

@Composable
fun UpboxPickerDialogs(
    request: UpboxPickerRequest,
    onDismiss: () -> Unit,
    onPick: (GestureHandlerConfig) -> Unit,
) {
    when (request.kind) {
        UpboxPickerKind.APP -> UpboxAppPickerDialog(
            onDismiss = onDismiss,
            onPick = { app ->
                onPick(
                    GestureHandlerConfig.OpenApp(
                        appName = app.label,
                        target = OpenAppTarget.App(app.key),
                    ),
                )
            },
        )

        UpboxPickerKind.SHORTCUT -> UpboxShortcutPickerDialog(onDismiss = onDismiss, onPick = onPick)
        UpboxPickerKind.ACTIVITY -> UpboxActivityPickerDialog(onDismiss = onDismiss, onPick = onPick)
        UpboxPickerKind.INTENT -> UpboxIntentEditorDialog(onDismiss = onDismiss, onPick = onPick)
        UpboxPickerKind.WEBHOOK -> UpboxWebhookEditorDialog(onDismiss = onDismiss, onPick = onPick)
        UpboxPickerKind.TEMPLATE -> UpboxTemplateFlow(onDismiss = onDismiss, onPick = onPick)
    }
}

@Composable
private fun UpboxTemplateFlow(
    onDismiss: () -> Unit,
    onPick: (GestureHandlerConfig) -> Unit,
) {
    val context = LocalContext.current
    var selected by remember { mutableStateOf<ActionTemplate?>(null) }
    val template = selected
    if (template == null) {
        UpboxTemplatePickerDialog(
            onDismiss = onDismiss,
            onPick = { selected = it },
        )
        return
    }
    when (template.kind) {
        ActionTemplateKind.INTENT -> UpboxIntentEditorDialog(
            onDismiss = { selected = null },
            onPick = onPick,
            initialLabel = templateTitle(context, template),
            initialUri = template.intentUri.orEmpty(),
        )

        ActionTemplateKind.WEBHOOK -> {
            val webhook = template.webhook
            if (webhook != null) {
                UpboxWebhookEditorDialog(
                    onDismiss = { selected = null },
                    onPick = onPick,
                    initialLabel = templateTitle(context, template),
                    initialUrl = webhook.url,
                    initialMethod = webhook.method,
                    initialBody = webhook.body,
                    initialTimeout = webhook.timeoutSeconds,
                    initialAllowPrivate = webhook.allowPrivateNetwork,
                )
            }
        }
    }
}
