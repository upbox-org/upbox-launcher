package app.upbox.screenshot

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.upbox.drawer.DrawerSearchBarBackgroundPreference
import com.android.launcher3.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class AppDrawerSettingRowScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = "en-rUS-w411dp-h300dp-mdpi")
    fun bottomSearchBarBackgroundEnglish() =
        compose.captureLightAndDark("drawer_search_background_en") {
            BottomSearchBarBackgroundRow()
        }

    @Test
    @Config(qualifiers = "de-rDE-w411dp-h300dp-mdpi")
    fun bottomSearchBarBackgroundGerman() =
        compose.captureLightAndDark("drawer_search_background_de") {
            BottomSearchBarBackgroundRow()
        }
}

@Composable
private fun BottomSearchBarBackgroundRow() {
    PreferenceLayout(label = stringResource(R.string.app_drawer_label)) {
        PreferenceGroup {
            DrawerSearchBarBackgroundPreference()
        }
    }
}
