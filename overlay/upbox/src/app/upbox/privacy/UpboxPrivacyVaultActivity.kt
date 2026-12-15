// upbox: authenticated screen that lists hidden apps after the secret entry.
package app.upbox.privacy

import android.app.Activity
import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.lawnchair.preferences2.firstCached
import app.lawnchair.preferences2.preferenceManager2
import app.lawnchair.ui.preferences.components.AppItem
import app.lawnchair.ui.theme.EdgeToEdge
import app.lawnchair.ui.theme.LawnchairTheme
import app.lawnchair.util.App
import app.lawnchair.util.appsState
import com.android.launcher3.R

class UpboxPrivacyVaultActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val disableMode = intent.getBooleanExtra(EXTRA_DISABLE, false)
        setContent {
            LawnchairTheme {
                EdgeToEdge()
                PrivacyGateScreen(this, disableMode)
            }
        }
    }

    companion object {
        const val EXTRA_DISABLE = "upbox_privacy_disable"
    }
}

@Composable
private fun PrivacyGateScreen(activity: ComponentActivity, disableMode: Boolean) {
    val context = LocalContext.current
    var authorized by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }

    fun handleSuccess() {
        if (disableMode) {
            UpboxPrivacyHooks.setEnabled(context, false)
            activity.setResult(Activity.RESULT_OK)
            activity.finish()
        } else {
            errorText = null
            authorized = true
        }
    }

    val keyguardLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            handleSuccess()
        } else {
            errorText = context.getString(
                R.string.upbox_privacy_vault_auth_failed,
                context.getString(android.R.string.cancel),
            )
        }
    }

    fun startAuthentication() {
        errorText = null
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        if (keyguard == null || !keyguard.isDeviceSecure) {
            errorText = context.getString(R.string.upbox_privacy_vault_no_credential)
            return
        }
        val title = context.getString(
            if (disableMode) R.string.upbox_privacy_disable_title
            else R.string.upbox_privacy_vault_authenticate_title,
        )
        val subtitle = context.getString(
            if (disableMode) R.string.upbox_privacy_disable_subtitle
            else R.string.upbox_privacy_vault_authenticate_subtitle,
        )
        if (PrivacyAuth.usesPlatformBiometricPrompt()) {
            PrivacyAuth.authenticateWithBiometric(
                activity = activity,
                title = title,
                subtitle = subtitle,
                onSuccess = { handleSuccess() },
                onError = { _, message ->
                    errorText = context.getString(
                        R.string.upbox_privacy_vault_auth_failed,
                        message,
                    )
                },
            )
        } else {
            val intent = keyguard.createConfirmDeviceCredentialIntent(title, subtitle)
            if (intent == null) {
                errorText = context.getString(R.string.upbox_privacy_vault_no_credential)
            } else {
                keyguardLauncher.launch(intent)
            }
        }
    }

    LaunchedEffect(attempt) {
        if (!authorized) startAuthentication()
    }

    if (authorized) {
        HiddenAppsVault(activity)
        return
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(
                    if (disableMode) R.string.upbox_privacy_disable_title
                    else R.string.upbox_privacy_vault_authenticate_title,
                ),
                style = MaterialTheme.typography.headlineSmall,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(
                    if (disableMode) R.string.upbox_privacy_disable_subtitle
                    else R.string.upbox_privacy_vault_authenticate_subtitle,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            errorText?.let { message ->
                Spacer(Modifier.height(16.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.height(24.dp))
            Button(onClick = { attempt++ }) {
                Text(stringResource(R.string.upbox_privacy_vault_retry))
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { activity.finish() }) {
                Text(stringResource(android.R.string.cancel))
            }
        }
    }
}

@Composable
private fun HiddenAppsVault(activity: ComponentActivity) {
    val context = LocalContext.current
    val prefs2 = preferenceManager2()
    val hiddenKeys by prefs2.hiddenApps.get()
        .collectAsState(initial = prefs2.hiddenApps.firstCached())
    val apps by appsState()
    var query by remember { mutableStateOf("") }
    val hiddenApps = remember(apps, hiddenKeys, query) {
        apps.filter { app ->
            app.key.toString() in hiddenKeys &&
                (query.isBlank() || app.label.contains(query.trim(), ignoreCase = true))
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(top = 16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.upbox_privacy_vault_title),
                    style = MaterialTheme.typography.headlineSmall,
                )
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                singleLine = true,
                label = { Text(stringResource(R.string.upbox_privacy_vault_search_hint)) },
            )
            if (hiddenApps.isEmpty()) {
                Text(
                    text = stringResource(R.string.upbox_privacy_vault_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    items(hiddenApps, key = { it.key.toString() }) { app ->
                        AppItem(
                            app = app,
                            onClick = { launchHiddenApp(context, activity, app) },
                        )
                    }
                }
            }
        }
    }
}

private fun launchHiddenApp(context: android.content.Context, activity: Activity, app: App) {
    val launcherApps = context.getSystemService(LauncherApps::class.java)
    val launched = runCatching {
        launcherApps?.startMainActivity(
            app.key.componentName,
            app.key.user,
            null,
            null,
        )
    }.isSuccess
    if (launched) activity.finish()
}
