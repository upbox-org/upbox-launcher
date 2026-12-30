package app.upbox.screenshot

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.upbox.recents.RecentsViewPrefs
import app.upbox.recents.model.RecentsViewMode
import app.upbox.recents.ui.UpboxRecentsLayoutControls
import com.android.launcher3.R
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runners.MethodSorters
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class RecentsLayoutPreferencesScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @After
    fun resetFontScale() {
        RuntimeEnvironment.setFontScale(1f)
    }

    @Test
    @Config(qualifiers = "en-rUS-w411dp-h1150dp-mdpi")
    fun layoutListEnglish() = captureList("recents_layout_list_en", "Layout style")

    @Test
    @Config(qualifiers = "de-rDE-w411dp-h1150dp-mdpi")
    fun layoutListGerman() = captureList("recents_layout_list_de", "Layout-Stil")

    @Test
    @Config(qualifiers = "en-rUS-w411dp-h1600dp-mdpi", fontScale = 2f)
    fun layoutListEnglishLargeFont() = captureList("recents_layout_list_en_large", "Layout style", 2f)

    @Test
    @Config(qualifiers = "de-rDE-w411dp-h1600dp-mdpi", fontScale = 2f)
    fun layoutListGermanLargeFont() = captureList("recents_layout_list_de_large", "Layout-Stil", 2f)

    @Test
    @Config(qualifiers = "en-rUS-w411dp-h1150dp-mdpi")
    fun layoutSettingEnglish() = captureSetting("recents_layout_setting_en")

    @Test
    @Config(qualifiers = "de-rDE-w411dp-h1150dp-mdpi")
    fun layoutSettingGerman() = captureSetting("recents_layout_setting_de")

    @Test
    @Config(qualifiers = "en-rUS-w411dp-h1600dp-mdpi", fontScale = 2f)
    fun layoutSettingEnglishLargeFont() = captureSetting("recents_layout_setting_en_large", 2f)

    @Test
    @Config(qualifiers = "de-rDE-w411dp-h1600dp-mdpi", fontScale = 2f)
    fun layoutSettingGermanLargeFont() = captureSetting("recents_layout_setting_de_large", 2f)

    private fun captureSetting(prefix: String, fontScale: Float = 1f) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = RecentsViewPrefs.get(context)
        prefs.setViewMode(RecentsViewMode.COMPACT_STACK)
        try {
            captureLightAndDarkScreen(prefix, fontScale = fontScale) {
                LayoutControls()
            }
        } finally {
            prefs.setViewMode(RecentsViewMode.STANDARD)
        }
    }

    private fun captureList(prefix: String, layoutStyleLabel: String, fontScale: Float = 1f) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        try {
            captureLightAndDarkScreen(prefix, openList = layoutStyleLabel, fontScale = fontScale) {
                LayoutControls()
            }
        } finally {
            RecentsViewPrefs.get(context).setViewMode(RecentsViewMode.STANDARD)
        }
    }

    private fun captureLightAndDarkScreen(
        prefix: String,
        openList: String? = null,
        @Suppress("UNUSED_PARAMETER") fontScale: Float = 1f,
        content: @Composable () -> Unit,
    ) {
        val dark = mutableStateOf(false)
        compose.setContent {
            ScreenshotHost(darkTheme = dark.value) {
                content()
            }
        }
        compose.waitForIdle()
        if (openList != null) {
            compose.onNodeWithText(openList).performClick()
            compose.mainClock.advanceTimeBy(1_000)
            compose.waitForIdle()
        }
        compose.onRoot().captureRoboImage(goldenFile("${prefix}_light").absolutePath)
        dark.value = true
        compose.waitForIdle()
        if (openList != null) {
            compose.mainClock.advanceTimeBy(1_000)
            compose.waitForIdle()
        }
        compose.onRoot().captureRoboImage(goldenFile("${prefix}_dark").absolutePath)
    }
}

@Composable
private fun LayoutControls() {
    PreferenceLayout(label = stringResource(R.string.quickstep_label)) {
        UpboxRecentsLayoutControls(recentsActive = true)
    }
}
