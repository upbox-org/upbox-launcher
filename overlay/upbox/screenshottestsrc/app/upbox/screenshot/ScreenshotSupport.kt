package app.upbox.screenshot

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import androidx.navigation.compose.rememberNavController
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.LocalNavController
import app.lawnchair.ui.theme.LawnchairTheme
import app.lawnchair.ui.util.ProvideBottomSheetHandler
import app.lawnchair.util.ProvideLifecycleState
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import java.util.Locale
import org.robolectric.Shadows

internal fun goldenFile(name: String): File {
    val root = System.getProperty("upbox.screenshot.goldens") ?: "screenshots/roborazzi"
    return File(root, "$name.png").apply { parentFile?.mkdirs() }
}

@Composable
internal fun ScreenshotHost(
    darkTheme: Boolean,
    content: @Composable () -> Unit,
) {
    val navController = rememberNavController()
    LawnchairTheme(darkTheme = darkTheme) {
        ProvideLifecycleState {
            ProvideBottomSheetHandler {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    CompositionLocalProvider(
                        LocalNavController provides navController,
                        LocalIsExpandedScreen provides false,
                    ) {
                        content()
                    }
                }
            }
        }
    }
}

internal fun ComposeContentTestRule.captureLightAndDark(
    prefix: String,
    await: ComposeContentTestRule.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    val dark = mutableStateOf(false)
    setContent {
        ScreenshotHost(darkTheme = dark.value) {
            content()
        }
    }
    await()
    waitForIdle()
    onRoot().captureRoboImage(goldenFile("${prefix}_light").absolutePath)
    dark.value = true
    waitForIdle()
    onRoot().captureRoboImage(goldenFile("${prefix}_dark").absolutePath)
}

internal fun captureBitmap(name: String, bitmap: Bitmap) {
    bitmap.captureRoboImage(goldenFile(name).absolutePath)
}

internal fun localizedContext(
    base: Context,
    languageTag: String,
    night: Boolean,
): Context {
    val config = Configuration(base.resources.configuration)
    config.setLocale(Locale.forLanguageTag(languageTag))
    config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
        (if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
    return base.createConfigurationContext(config)
}

internal fun renderView(
    root: View,
    width: Int,
    height: Int?,
): Bitmap {
    val widthSpec = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY)
    val heightSpec = if (height == null) {
        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
    } else {
        View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
    }
    root.measure(widthSpec, heightSpec)
    val measuredHeight = height ?: root.measuredHeight
    root.layout(0, 0, width, measuredHeight)
    Shadows.shadowOf(Looper.getMainLooper()).idle()
    val bitmap = Bitmap.createBitmap(width, measuredHeight, Bitmap.Config.ARGB_8888)
    root.draw(Canvas(bitmap))
    return bitmap
}
