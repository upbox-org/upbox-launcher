package app.upbox.gestures.ui

import android.content.Context
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.lawnchair.gestures.config.GestureHandlerConfig
import app.lawnchair.gestures.config.Webhook
import app.upbox.actions.WebhookTexts
import app.upbox.actions.model.ActionTemplate
import app.upbox.actions.model.ActionTemplateKind
import app.upbox.actions.model.ActionTemplates
import app.upbox.actions.model.WebhookClient
import app.upbox.actions.model.WebhookError
import app.upbox.actions.model.WebhookRequest
import com.android.launcher3.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@StringRes
fun templateTitleRes(template: ActionTemplate): Int = when (template.id) {
    ActionTemplates.WIFI_PANEL -> R.string.upbox_template_wifi_panel
    ActionTemplates.BLUETOOTH_SETTINGS -> R.string.upbox_template_bluetooth_settings
    ActionTemplates.INTERNET_PANEL -> R.string.upbox_template_internet_panel
    ActionTemplates.OPEN_URL -> R.string.upbox_template_open_url
    ActionTemplates.DIAL -> R.string.upbox_template_dial
    ActionTemplates.SHARE_TEXT -> R.string.upbox_template_share_text
    ActionTemplates.HOME_ASSISTANT_WEBHOOK -> R.string.upbox_template_home_assistant_webhook
    else -> R.string.upbox_action_templates_title
}

fun templateTitle(context: Context, template: ActionTemplate): String =
    context.getString(templateTitleRes(template))

fun templateSubtitle(template: ActionTemplate): String? =
    template.intentUri ?: template.webhook?.let { "${it.method} ${it.url}" }

/** List of built-in templates; choosing one prefills the matching editor. */
@Composable
fun UpboxTemplatePickerDialog(
    onDismiss: () -> Unit,
    onPick: (ActionTemplate) -> Unit,
) {
    val context = LocalContext.current
    PickerDialog(
        title = stringResource(R.string.upbox_action_templates_title),
        onDismiss = onDismiss,
    ) { padding ->
        LazyColumn(modifier = Modifier.padding(padding).fillMaxSize()) {
            items(ActionTemplates.all, key = { it.id }) { template ->
                TextRow(
                    title = templateTitle(context, template),
                    subtitle = templateSubtitle(template),
                ) { onPick(template) }
            }
        }
    }
}

/** Editor for the HTTP request (webhook) action with validation and a test request. */
@Composable
fun UpboxWebhookEditorDialog(
    onDismiss: () -> Unit,
    onPick: (GestureHandlerConfig) -> Unit,
    initialLabel: String = "",
    initialUrl: String = "",
    initialMethod: String = "POST",
    initialBody: String = "",
    initialTimeout: Int = 10,
    initialAllowPrivate: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val key = listOf(initialLabel, initialUrl, initialMethod, initialBody, initialTimeout.toString(), initialAllowPrivate.toString())
    var label by rememberSaveable(key) { mutableStateOf(initialLabel) }
    var url by rememberSaveable(key) { mutableStateOf(initialUrl) }
    var method by rememberSaveable(key) { mutableStateOf(initialMethod.uppercase()) }
    var body by rememberSaveable(key) { mutableStateOf(initialBody) }
    var timeoutText by rememberSaveable(key) { mutableStateOf(initialTimeout.toString()) }
    var allowPrivate by rememberSaveable(key) { mutableStateOf(initialAllowPrivate) }
    var error by remember { mutableStateOf<WebhookError?>(null) }
    var testing by remember { mutableStateOf(false) }

    fun requestOrNull(): WebhookRequest? {
        val timeout = timeoutText.trim().toIntOrNull() ?: -1
        val validation = app.upbox.actions.model.WebhookValidator.validate(
            url = url,
            method = method,
            timeoutSeconds = timeout,
            allowPrivateNetwork = allowPrivate,
        )
        error = validation
        if (validation != null) return null
        return WebhookRequest(
            url = url.trim(),
            method = method,
            body = body,
            timeoutSeconds = timeout,
            allowPrivateNetwork = allowPrivate,
        )
    }

    val urlError = error == WebhookError.EMPTY_URL ||
        error == WebhookError.INVALID_URL ||
        error == WebhookError.UNSUPPORTED_SCHEME ||
        error == WebhookError.HTTPS_REQUIRED ||
        error == WebhookError.PRIVATE_NETWORK_OPT_IN_REQUIRED
    val errorText = error?.let { stringResource(WebhookTexts.errorRes(it)) }

    PickerDialog(
        title = stringResource(R.string.upbox_webhook_title),
        onDismiss = onDismiss,
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text(stringResource(R.string.upbox_webhook_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = url,
                onValueChange = {
                    url = it
                    error = null
                },
                label = { Text(stringResource(R.string.upbox_webhook_url)) },
                isError = urlError,
                supportingText = {
                    Text(
                        if (urlError && errorText != null) {
                            errorText
                        } else {
                            stringResource(R.string.upbox_webhook_url_help)
                        },
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(stringResource(R.string.upbox_webhook_method))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                RadioButton(
                    selected = method == "GET",
                    onClick = {
                        method = "GET"
                        error = null
                    },
                )
                Text(
                    text = "GET",
                    modifier = Modifier.clickable {
                        method = "GET"
                        error = null
                    },
                )
                RadioButton(
                    selected = method == "POST",
                    onClick = {
                        method = "POST"
                        error = null
                    },
                )
                Text(
                    text = "POST",
                    modifier = Modifier.clickable {
                        method = "POST"
                        error = null
                    },
                )
            }
            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                label = { Text(stringResource(R.string.upbox_webhook_body)) },
                enabled = method == "POST",
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = timeoutText,
                onValueChange = {
                    timeoutText = it.filter(Char::isDigit)
                    error = null
                },
                label = { Text(stringResource(R.string.upbox_webhook_timeout)) },
                isError = error == WebhookError.INVALID_TIMEOUT,
                supportingText = if (error == WebhookError.INVALID_TIMEOUT && errorText != null) {
                    { Text(errorText) }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        allowPrivate = !allowPrivate
                        error = null
                    },
            ) {
                Checkbox(
                    checked = allowPrivate,
                    onCheckedChange = {
                        allowPrivate = it
                        error = null
                    },
                )
                Column(modifier = Modifier.padding(start = 4.dp, top = 4.dp)) {
                    Text(
                        text = stringResource(R.string.upbox_webhook_allow_private),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = stringResource(R.string.upbox_webhook_allow_private_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (error != null && !urlError && error != WebhookError.INVALID_TIMEOUT && errorText != null) {
                Text(
                    text = errorText,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    enabled = !testing,
                    onClick = {
                        val request = requestOrNull() ?: return@OutlinedButton
                        testing = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                WebhookClient.send(request)
                            }
                            testing = false
                            Toast.makeText(
                                context,
                                WebhookTexts.resultMessage(context, result),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                ) {
                    Text(stringResource(R.string.upbox_webhook_try))
                }
                Button(
                    enabled = url.isNotBlank(),
                    onClick = {
                        val request = requestOrNull() ?: return@Button
                        onPick(
                            Webhook(
                                label = label.trim(),
                                url = request.url,
                                method = request.method,
                                body = if (request.method == "POST") request.body else "",
                                timeoutSeconds = request.timeoutSeconds,
                                allowPrivateNetwork = request.allowPrivateNetwork,
                            ),
                        )
                    },
                ) {
                    Text(stringResource(R.string.upbox_webhook_save))
                }
            }
        }
    }
}
