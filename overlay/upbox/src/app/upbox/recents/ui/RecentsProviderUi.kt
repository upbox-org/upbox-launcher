package app.upbox.recents.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import app.lawnchair.util.lifecycleState
import app.upbox.recents.RecentsStatusProbe
import app.upbox.recents.model.RecentsProviderState
import app.upbox.recents.model.RecentsProviderStatus
import com.android.launcher3.R

/** Live Recents provider status plus a manual refresh callback. */
class RecentsProviderStatusHandle(
    val status: RecentsProviderStatus,
    val refresh: () -> Unit,
) {
    val active: Boolean get() = status.state.isActive
}

@Composable
fun rememberRecentsProviderStatusHandle(): RecentsProviderStatusHandle {
    val context = LocalContext.current
    var status by remember { mutableStateOf(RecentsStatusProbe.inspect(context)) }
    val resumed = lifecycleState().isAtLeast(Lifecycle.State.RESUMED)
    if (resumed) {
        DisposableEffect(context) {
            status = RecentsStatusProbe.inspect(context)
            onDispose {}
        }
    }
    return RecentsProviderStatusHandle(status) {
        status = RecentsStatusProbe.inspect(context)
    }
}

@Composable
fun upboxRecentsDashboardDescription(summary: String): String {
    val status = rememberRecentsProviderStatusHandle().status
    val activeLabel = stringResource(R.string.upbox_recents_status_active)
    val inactiveLabel = stringResource(R.string.upbox_recents_status_inactive)
    return if (status.state.isActive) "$activeLabel · $summary" else inactiveLabel
}

@Composable
fun UpboxRecentsProviderStatusCard(
    status: RecentsProviderStatus,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val active = status.state.isActive
    val containerColor = if (active) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val contentColor = if (active) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }
    Surface(
        modifier = modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.upbox_recents_provider_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (active) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    contentColor = if (active) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onError
                    },
                ) {
                    Text(
                        text = stringResource(
                            if (active) {
                                R.string.upbox_recents_status_active
                            } else {
                                R.string.upbox_recents_status_inactive
                            },
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            if (!active) {
                Text(
                    text = inactiveReason(status.state),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            DiagnosticLine(
                label = stringResource(R.string.upbox_recents_diag_component),
                value = status.configuredComponentName
                    ?: stringResource(R.string.upbox_recents_diag_not_set),
            )
            DiagnosticLine(
                label = stringResource(R.string.upbox_recents_diag_permission),
                value = stringResource(
                    if (status.permissionGranted) {
                        R.string.upbox_recents_diag_granted
                    } else {
                        R.string.upbox_recents_diag_not_granted
                    },
                ),
            )
            DiagnosticLine(
                label = stringResource(R.string.upbox_recents_diag_quickstep),
                value = stringResource(
                    if (status.recentsEnabled) {
                        R.string.upbox_recents_diag_enabled
                    } else {
                        R.string.upbox_recents_diag_disabled
                    },
                ),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                OutlinedButton(onClick = onRefresh) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.upbox_recents_refresh))
                }
            }
        }
    }
}

@Composable
fun UpboxRecentsInactiveNotice(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Text(
            text = stringResource(R.string.upbox_recents_controls_locked),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
private fun DiagnosticLine(
    label: String,
    value: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = LocalContentColor.current.copy(alpha = 0.75f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun inactiveReason(state: RecentsProviderState): String = stringResource(
    when (state) {
        RecentsProviderState.ACTIVE -> R.string.upbox_recents_status_active
        RecentsProviderState.OVERLAY_MISSING -> R.string.upbox_recents_reason_overlay_missing
        RecentsProviderState.PERMISSION_MISSING -> R.string.upbox_recents_reason_permission_missing
        RecentsProviderState.SERVICE_INACTIVE -> R.string.upbox_recents_reason_service_inactive
    },
)

/** Status card plus inactive explanation for an existing live provider status handle. */
@Composable
fun UpboxRecentsStatusSection(handle: RecentsProviderStatusHandle) {
    UpboxRecentsProviderStatusCard(status = handle.status, onRefresh = { handle.refresh() })
    if (!handle.active) {
        UpboxRecentsInactiveNotice()
    }
}

@Composable
fun UpboxRecentsStatusSection(): RecentsProviderStatusHandle {
    val handle = rememberRecentsProviderStatusHandle()
    UpboxRecentsStatusSection(handle)
    return handle
}
