package app.upbox.screenshot

import android.app.Application
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.os.Process
import android.util.SizeF
import androidx.test.core.app.ApplicationProvider
import com.android.launcher3.Launcher
import com.android.launcher3.model.data.LauncherAppWidgetInfo
import com.android.launcher3.widget.LauncherWidgetHolder
import com.android.launcher3.widget.WidgetAddFlowHandler
import com.android.launcher3.widget.util.WidgetSizes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.CALLS_REAL_METHODS
import org.mockito.Mockito.eq
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/**
 * The permission dialog gets the size of the widget. No pictures. Uses only Launcher3 classes, so
 * it also runs without the overlay hooks and fails there.
 */
@RunWith(LauncherFlagsRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp-420dpi")
class WidgetBindTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val provider = ComponentName("org.upbox.dummy.widget", "org.upbox.dummy.widget.SizeWidget")
    private val info = providerInfo(provider)

    @Test
    fun `the permission dialog gets the size of the cells`() {
        val launcher = mock(Launcher::class.java)
        val holder = mock(LauncherWidgetHolder::class.java, CALLS_REAL_METHODS)
        `when`(launcher.appWidgetHolder).thenReturn(holder)
        `when`(launcher.applicationContext).thenReturn(context)
        `when`(launcher.resources).thenReturn(context.resources)
        val item = LauncherAppWidgetInfo(ID, provider).apply {
            spanX = 3
            spanY = 2
        }

        WidgetAddFlowHandler(info).startBindFlow(launcher, ID, item, REQUEST)

        val sent = ArgumentCaptor.forClass(Intent::class.java)
        verify(launcher).startActivityForResult(sent.capture(), eq(REQUEST))
        val options = sent.value.getParcelableExtra(
            AppWidgetManager.EXTRA_APPWIDGET_OPTIONS,
            Bundle::class.java,
        )
        assertNotNull("the dialog gets no options", options)
        val expected = WidgetSizes.getWidgetSizeOptions(context, provider, 3, 2)!!
        assertEquals(sizes(expected), sizes(options!!))
        assertEquals(
            expected.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH),
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH),
        )
    }

    private fun sizes(options: Bundle) =
        options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)

    companion object {
        const val REQUEST = 11
        const val ID = 41

        /** A provider as Android reports it, with the app and the user it belongs to. */
        fun providerInfo(name: ComponentName) = AppWidgetProviderInfo().apply {
            provider = name
            val activity = android.content.pm.ActivityInfo().apply {
                packageName = name.packageName
                this.name = name.className
                applicationInfo = android.content.pm.ApplicationInfo().apply {
                    packageName = name.packageName
                    uid = Process.myUid()
                }
            }
            ReflectionHelpers.setField(this, "providerInfo", activity)
        }
    }
}
