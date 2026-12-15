// upbox: search settings switches and Nextcloud Login Flow v2 account setup.
package app.upbox.search.ui

import android.Manifest
import android.content.Intent
import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.upbox.search.NextcloudClient
import app.upbox.search.NextcloudCredentialStore
import app.upbox.search.NextcloudPollResult
import app.upbox.search.UpboxSearchPrefs
import app.upbox.search.model.NextcloudUrls
import com.android.launcher3.R
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun UpboxSearchSettings(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var settings by remember { mutableStateOf(UpboxSearchPrefs.settings(context)) }
    val calendarPermission = rememberPermissionState(Manifest.permission.READ_CALENDAR)

    SwitchPreference(
        checked = settings.appTagsEnabled,
        onCheckedChange = { checked ->
            UpboxSearchPrefs.setAppTagsEnabled(context, checked)
            settings = settings.copy(appTagsEnabled = checked)
        },
        label = stringResource(R.string.upbox_search_tags_title),
        description = stringResource(R.string.upbox_search_tags_description),
        modifier = modifier,
    )

    SwitchPreference(
        checked = settings.conversionsEnabled,
        onCheckedChange = { checked ->
            UpboxSearchPrefs.setConversionsEnabled(context, checked)
            settings = settings.copy(conversionsEnabled = checked)
        },
        label = stringResource(R.string.upbox_search_conversions_title),
        description = stringResource(R.string.upbox_search_conversions_description),
    )

    SwitchPreference(
        checked = settings.calendarEnabled,
        onCheckedChange = { checked ->
            UpboxSearchPrefs.setCalendarEnabled(context, checked)
            settings = settings.copy(calendarEnabled = checked)
            if (checked && !calendarPermission.status.isGranted) {
                calendarPermission.launchPermissionRequest()
            }
        },
        label = stringResource(R.string.upbox_search_calendar_title),
        description = stringResource(R.string.upbox_search_calendar_description),
    )

    SwitchPreference(
        checked = settings.nextcloudEnabled,
        onCheckedChange = { checked ->
            UpboxSearchPrefs.setNextcloudEnabled(context, checked)
            settings = settings.copy(nextcloudEnabled = checked)
        },
        label = stringResource(R.string.upbox_search_nextcloud_title),
        description = stringResource(R.string.upbox_search_nextcloud_description),
    )

    if (settings.nextcloudEnabled) {
        NextcloudAccountSettings()
    }
}

private sealed interface NextcloudUiState {
    data object Idle : NextcloudUiState
    data object Starting : NextcloudUiState
    data object Waiting : NextcloudUiState
    data class Error(val message: String) : NextcloudUiState
}

@Composable
private fun NextcloudAccountSettings() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var credentials by remember { mutableStateOf(NextcloudCredentialStore.load(context)) }
    var serverUrl by remember { mutableStateOf("") }
    var state by remember { mutableStateOf<NextcloudUiState>(NextcloudUiState.Idle) }
    var loginUrl by remember { mutableStateOf<String?>(null) }
    var loginJob by remember { mutableStateOf<Job?>(null) }

    DisposableEffect(Unit) {
        onDispose { loginJob?.cancel() }
    }

    fun openLoginPage(url: String) {
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (_: Throwable) {
            // The URL stays visible and can be copied/opened manually.
        }
    }

    fun startLogin() {
        loginJob?.cancel()
        val normalized = NextcloudUrls.normalizeServer(serverUrl)
        if (normalized == null) {
            state = NextcloudUiState.Error(context.getString(R.string.upbox_search_nextcloud_invalid_url))
            return
        }
        val failedTemplate = context.getString(R.string.upbox_search_nextcloud_failed)
        val timeoutText = context.getString(R.string.upbox_search_nextcloud_timeout)
        loginJob = scope.launch {
            state = NextcloudUiState.Starting
            loginUrl = null
            val flow = NextcloudClient.startLoginFlow(normalized).getOrElse { error ->
                state = NextcloudUiState.Error(
                    failedTemplate.format(error.message ?: error.javaClass.simpleName),
                )
                return@launch
            }
            state = NextcloudUiState.Waiting
            loginUrl = flow.loginUrl
            openLoginPage(flow.loginUrl)
            val deadline = SystemClock.elapsedRealtime() + 180_000L
            while (SystemClock.elapsedRealtime() < deadline) {
                delay(2_000L)
                when (val poll = NextcloudClient.pollLoginFlow(flow, normalized)) {
                    NextcloudPollResult.Pending -> Unit
                    is NextcloudPollResult.Done -> {
                        try {
                            NextcloudCredentialStore.save(context, poll.credentials)
                            credentials = poll.credentials
                            state = NextcloudUiState.Idle
                            loginUrl = null
                        } catch (error: Throwable) {
                            state = NextcloudUiState.Error(
                                failedTemplate.format(error.message ?: error.javaClass.simpleName),
                            )
                        }
                        return@launch
                    }
                    is NextcloudPollResult.Failed -> {
                        state = NextcloudUiState.Error(failedTemplate.format(poll.message))
                        return@launch
                    }
                }
            }
            state = NextcloudUiState.Error(timeoutText)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.upbox_search_nextcloud_account),
            style = MaterialTheme.typography.titleSmall,
        )
        val connected = credentials
        if (connected != null) {
            Text(
                text = stringResource(
                    R.string.upbox_search_nextcloud_connected,
                    connected.server,
                    connected.loginName,
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(
                onClick = {
                    NextcloudCredentialStore.clear(context)
                    credentials = null
                    state = NextcloudUiState.Idle
                    loginUrl = null
                },
            ) {
                Text(stringResource(R.string.upbox_search_nextcloud_disconnect))
            }
        } else {
            Text(
                text = stringResource(R.string.upbox_search_nextcloud_needs_account),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = serverUrl,
                onValueChange = { serverUrl = it },
                label = { Text(stringResource(R.string.upbox_search_nextcloud_server)) },
                placeholder = { Text(stringResource(R.string.upbox_search_nextcloud_server_placeholder)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    enabled = state != NextcloudUiState.Starting && state != NextcloudUiState.Waiting,
                    onClick = { startLogin() },
                ) {
                    Text(stringResource(R.string.upbox_search_nextcloud_connect))
                }
                if (state == NextcloudUiState.Waiting || state == NextcloudUiState.Starting) {
                    TextButton(
                        onClick = {
                            loginJob?.cancel()
                            loginJob = null
                            state = NextcloudUiState.Idle
                            loginUrl = null
                        },
                    ) {
                        Text(stringResource(android.R.string.cancel))
                    }
                }
            }
        }
        when (val current = state) {
            NextcloudUiState.Starting -> {
                Text(
                    text = stringResource(R.string.upbox_search_nextcloud_connecting),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            NextcloudUiState.Waiting -> {
                Text(
                    text = stringResource(R.string.upbox_search_nextcloud_waiting),
                    style = MaterialTheme.typography.bodySmall,
                )
                loginUrl?.let { url ->
                    Text(
                        text = url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { openLoginPage(url) }) {
                        Text(stringResource(R.string.upbox_search_nextcloud_open_login))
                    }
                }
            }
            is NextcloudUiState.Error -> {
                Text(
                    text = current.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            NextcloudUiState.Idle -> Unit
        }
    }
}
