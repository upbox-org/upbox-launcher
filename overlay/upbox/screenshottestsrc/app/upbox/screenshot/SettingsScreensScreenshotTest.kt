package app.upbox.screenshot

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import app.lawnchair.preferences.preferenceManager
import app.lawnchair.ui.preferences.about.About
import app.lawnchair.ui.preferences.about.AboutUiState
import app.lawnchair.ui.preferences.about.AboutViewModel
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.destinations.FontSelection
import app.lawnchair.ui.preferences.destinations.QuickstepPreferences
import app.upbox.badge.WorkBadgePreferences
import app.upbox.drawer.ui.UpboxDrawerOrgPreferences
import app.upbox.fonts.UpboxFontsource
import app.upbox.fonts.model.FontsourceCache
import app.upbox.fonts.model.FontsourceCatalog
import app.upbox.fonts.model.FontsourceIds
import app.upbox.search.ui.UpboxSearchSettings
import app.upbox.style.ui.UpboxBadgeStylePreferences
import app.upbox.style.ui.UpboxFolderStylePreferences
import com.android.launcher3.R
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class SettingsScreensScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun captureQuickstep(prefix: String) {
        compose.captureLightAndDark(prefix) { QuickstepPreferences() }
    }

    private fun captureBadgeStyle(prefix: String) {
        compose.captureLightAndDark(prefix) { UpboxBadgeStylePreferences() }
    }

    private fun captureWorkBadge(prefix: String) {
        compose.captureLightAndDark(prefix) { WorkBadgePreferences() }
    }

    private fun captureFolderStyle(prefix: String) {
        compose.captureLightAndDark(prefix) { UpboxFolderStylePreferences() }
    }

    private fun captureDrawerOrg(prefix: String) {
        compose.captureLightAndDark(prefix) { UpboxDrawerOrgPreferences() }
    }

    private fun captureSearch(prefix: String) {
        compose.captureLightAndDark(prefix) { UpboxSearchSettingsScreen() }
    }

    private fun captureFonts(prefix: String) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        seedFontsourceCache(context)
        compose.captureLightAndDark(
            prefix = prefix,
            await = {
                waitUntil(timeoutMillis = 10_000) {
                    onAllNodesWithText("ABeeZee", substring = true)
                        .fetchSemanticsNodes().isNotEmpty()
                }
                waitUntil(timeoutMillis = 10_000) {
                    onAllNodes(
                        SemanticsMatcher.keyIsDefined(
                            SemanticsProperties.ProgressBarRangeInfo,
                        ),
                    ).fetchSemanticsNodes().isEmpty()
                }
            },
        ) {
            FontSelection(fontPref = preferenceManager().fontWorkspace)
        }
    }

    private fun captureAbout(prefix: String) {
        val viewModel = Mockito.mock(AboutViewModel::class.java)
        Mockito.`when`(viewModel.uiState).thenReturn(MutableStateFlow(AboutUiState()))
        compose.captureLightAndDark(prefix) { About(viewModel = viewModel) }
    }

    @Test
    @Config(qualifiers = "en-rUS-w411dp-h2600dp-mdpi")
    fun recentsEnglish() = captureQuickstep("recents_settings_en")

    @Test
    @Config(qualifiers = "de-rDE-w411dp-h2850dp-mdpi")
    fun recentsGerman() = captureQuickstep("recents_settings_de")

    @Test
    @Config(qualifiers = "en-rUS-w411dp-h1100dp-mdpi")
    fun badgeStyleEnglish() = captureBadgeStyle("badge_style_en")

    @Test
    @Config(qualifiers = "de-rDE-w411dp-h1100dp-mdpi")
    fun badgeStyleGerman() = captureBadgeStyle("badge_style_de")

    @Test
    @Config(qualifiers = "en-rUS-w411dp-h820dp-mdpi")
    fun workBadgeEnglish() = captureWorkBadge("work_badge_en")

    @Test
    @Config(qualifiers = "de-rDE-w411dp-h820dp-mdpi")
    fun workBadgeGerman() = captureWorkBadge("work_badge_de")

    @Test
    @Config(qualifiers = "en-rUS-w411dp-h1650dp-mdpi")
    fun folderStyleEnglish() = captureFolderStyle("folder_style_en")

    @Test
    @Config(qualifiers = "de-rDE-w411dp-h1650dp-mdpi")
    fun folderStyleGerman() = captureFolderStyle("folder_style_de")

    @Test
    @Config(qualifiers = "en-rUS-w411dp-h820dp-mdpi")
    fun drawerOrgEnglish() = captureDrawerOrg("drawer_org_en")

    @Test
    @Config(qualifiers = "de-rDE-w411dp-h820dp-mdpi")
    fun drawerOrgGerman() = captureDrawerOrg("drawer_org_de")

    @Test
    @Config(qualifiers = "en-rUS-w411dp-h720dp-mdpi")
    fun searchEnglish() = captureSearch("search_settings_en")

    @Test
    @Config(qualifiers = "de-rDE-w411dp-h720dp-mdpi")
    fun searchGerman() = captureSearch("search_settings_de")

    @Test
    @Config(qualifiers = "en-rUS-w411dp-h1200dp-mdpi")
    fun fontsEnglish() = captureFonts("fonts_settings_en")

    @Test
    @Config(qualifiers = "de-rDE-w411dp-h1200dp-mdpi")
    fun fontsGerman() = captureFonts("fonts_settings_de")

    @Test
    @Config(qualifiers = "en-rUS-w411dp-h980dp-mdpi")
    fun aboutEnglish() = captureAbout("about_en")

    @Test
    @Config(qualifiers = "de-rDE-w411dp-h980dp-mdpi")
    fun aboutGerman() = captureAbout("about_de")
}

@Composable
private fun UpboxSearchSettingsScreen() {
    PreferenceLayout(label = stringResource(R.string.search_bar_label)) {
        PreferenceGroup(heading = stringResource(R.string.show_search_result_types)) {
            UpboxSearchSettings()
        }
    }
}

private fun seedFontsourceCache(context: Context, count: Int = 32) {
    val cache = FontsourceCache(File(context.filesDir, "upbox_fonts")).apply {
        ensureDirectories()
    }
    val root = JSONObject(
        context.assets.open("google_fonts.json").bufferedReader().use { it.readText() },
    )
    val items = root.getJSONArray("items")
    val families = (0 until items.length())
        .map { items.getJSONObject(it).getString("family") }
        .sorted()
        .take(count)
    val ttf = context.resources.openRawResource(R.font.googlesansflex_variable)
        .use { it.readBytes() }
    for (family in families) {
        val id = FontsourceIds.fromFamily(family)
        val normal = JSONObject()
        for (subset in listOf("latin", "latin-ext")) {
            val url = "https://cdn.jsdelivr.net/fontsource/fonts/$id@1.0.0/$subset-400-normal.ttf"
            normal.put(
                subset,
                JSONObject().put("url", JSONObject().put("ttf", url)),
            )
        }
        val metadata = JSONObject()
            .put("id", id)
            .put("family", family)
            .put("defSubset", "latin")
            .put("npmVersion", "1.0.0")
            .put("variants", JSONObject().put("400", JSONObject().put("normal", normal)))
            .toString()
        val parsed = FontsourceCatalog.parse(metadata)!!
        val selection = FontsourceCatalog.select(parsed, "regular")!!
        cache.writeMetadata(id, metadata)
        for (file in selection.files) {
            cache.writeAtomically(cache.fileFor(selection, file.subset), ttf)
        }
    }
    runBlocking {
        families.forEach { UpboxFontsource.result(context, it, "regular") }
    }
}
