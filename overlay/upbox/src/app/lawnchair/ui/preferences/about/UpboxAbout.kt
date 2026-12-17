package app.lawnchair.ui.preferences.about

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.lawnchair.preferences.PreferenceManager
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.NavigationActionPreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroupHeading
import app.lawnchair.ui.preferences.components.layout.PreferenceGroupItem
import app.lawnchair.ui.preferences.components.layout.PreferenceLayoutLazyColumn
import app.lawnchair.ui.preferences.components.layout.PreferenceTemplate
import app.lawnchair.ui.preferences.components.layout.preferenceGroupItems
import app.lawnchair.ui.preferences.navigation.AboutLicenses
import app.upbox.branding.model.OtherProjectCredit
import app.upbox.branding.model.UpboxAboutCredits
import com.android.launcher3.BuildConfig
import com.android.launcher3.R

/** Wobblechair About screen: independent fork header, upstream credits and third-party credits. */
@Composable
fun About(
    modifier: Modifier = Modifier,
    viewModel: AboutViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs: PreferenceManager = PreferenceManager.getInstance(LocalContext.current)
    val upstreamTeam = UpboxAboutCredits.upstreamMembers(uiState.coreTeam, uiState.supportAndPr)
    val versionText = if (prefs.hideVersionInfo.get()) {
        prefs.pseudonymVersion.get() + " (pseudonym)"
    } else {
        BuildConfig.VERSION_DISPLAY_NAME
    }

    PreferenceLayoutLazyColumn(
        label = stringResource(id = R.string.about_label),
        modifier = modifier,
        backArrowVisible = !LocalIsExpandedScreen.current,
    ) {
        item {
            Spacer(Modifier.padding(top = 8.dp))
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                Image(
                    painter = painterResource(id = R.drawable.upbox_ic_launcher_comp),
                    contentDescription = null,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape),
                )
            }
        }
        item {
            Spacer(modifier = Modifier.height(12.dp))
        }
        item {
            Text(
                text = stringResource(id = R.string.derived_app_name),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Text(
                text = stringResource(id = R.string.upbox_about_version, versionText),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Text(
                text = stringResource(id = R.string.upbox_about_fork_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp),
            )
        }
        item {
            Spacer(modifier = Modifier.height(16.dp))
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                LawnchairLink(
                    iconResId = R.drawable.ic_github,
                    label = stringResource(id = R.string.github),
                    modifier = Modifier.weight(weight = 1f),
                    url = UpboxAboutCredits.REPO_URL,
                )
                LawnchairLink(
                    iconResId = R.drawable.ic_bug_notification,
                    label = stringResource(id = R.string.upbox_about_issues),
                    modifier = Modifier.weight(weight = 1f),
                    url = UpboxAboutCredits.ISSUES_URL,
                )
            }
        }
        item {
            PreferenceGroupHeading(stringResource(R.string.upbox_about_upstream_heading))
        }
        item {
            Text(
                text = stringResource(R.string.upbox_about_upstream_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 32.dp),
            )
        }
        preferenceGroupItems(
            items = upstreamTeam,
            isFirstChild = false,
            key = { _, it -> it.name },
        ) { _, it ->
            ContributorRow(member = it)
        }
        preferenceGroupItems(
            items = UpboxAboutCredits.PROJECT_CREDITS,
            isFirstChild = false,
            heading = { stringResource(R.string.upbox_about_other_projects) },
            key = { _, it -> it.key },
        ) { _, it ->
            OtherProjectCreditRow(it)
        }
        item {
            PreferenceGroupHeading(stringResource(R.string.legal))
        }
        item {
            PreferenceGroupItem(
                cutTop = false,
                cutBottom = true,
            ) {
                NavigationActionPreference(
                    label = stringResource(id = R.string.acknowledgements),
                    destination = AboutLicenses,
                )
            }
        }
    }
}

@Composable
private fun OtherProjectCreditRow(credit: OtherProjectCredit) {
    val (titleResId, summaryResId) = when (credit.key) {
        "fugueti" -> R.string.upbox_about_credit_fugueti_title to R.string.upbox_about_credit_fugueti_summary
        "pixelarticons" -> R.string.upbox_about_credit_pixelarticons_title to R.string.upbox_about_credit_pixelarticons_summary
        "fontsource" -> R.string.upbox_about_credit_fontsource_title to R.string.upbox_about_credit_fontsource_summary
        else -> error("Unknown credit ${credit.key}")
    }
    PreferenceTemplate(
        title = { Text(stringResource(titleResId)) },
        description = { Text(stringResource(summaryResId)) },
    )
}
