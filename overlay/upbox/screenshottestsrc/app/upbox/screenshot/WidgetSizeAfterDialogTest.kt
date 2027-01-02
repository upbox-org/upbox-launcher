package app.upbox.screenshot

import android.app.Activity
import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.util.SizeF
import androidx.test.core.app.ApplicationProvider
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherConstants.ActivityCodes
import com.android.launcher3.UpboxWidgetHooks
import com.android.launcher3.model.data.LauncherAppWidgetInfo
import com.android.launcher3.util.PendingRequestArgs
import com.android.launcher3.widget.LauncherWidgetHolder
import com.android.launcher3.widget.WidgetAddFlowHandler
import com.android.launcher3.widget.util.WidgetSizes
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.anyInt
import org.mockito.Mockito.eq
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.robolectric.annotation.Config

/**
 * What happens when the permission dialog returns: the widget gets its size even if the dialog
 * ignored the options, and a canceled one leaves no widget id. No pictures.
 */
@RunWith(LauncherFlagsRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp-420dpi")
class WidgetSizeAfterDialogTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val provider = ComponentName("org.upbox.dummy.widget", "org.upbox.dummy.widget.SizeWidget")
    private val manager = mock(AppWidgetManager::class.java)
    private val holder = mock(LauncherWidgetHolder::class.java)
    private val launcher = mock(Launcher::class.java)
    private val expected = WidgetSizes.getWidgetSizeOptions(context, provider, 3, 2)!!

    @Before
    fun setUp() {
        `when`(launcher.appWidgetHolder).thenReturn(holder)
        `when`(launcher.applicationContext).thenReturn(context)
        `when`(launcher.resources).thenReturn(context.resources)
        `when`(launcher.getSystemService(Context.APPWIDGET_SERVICE)).thenReturn(manager)
        `when`(manager.getAppWidgetOptions(ID)).thenReturn(Bundle())
    }

    @Test
    fun `a picked widget gets its size when the dialog ignored it`() {
        result(PICKED, Activity.RESULT_OK)
        assertSizeStored()
    }

    @Test
    fun `a restored widget gets its size when the dialog ignored it`() {
        result(RESTORED, Activity.RESULT_OK)
        assertSizeStored()
    }

    @Test
    fun `a widget that has its size is not woken up again`() {
        val stored = Bundle(expected).apply { putInt("appWidgetCategory", 1) }
        `when`(manager.getAppWidgetOptions(ID)).thenReturn(stored)
        result(PICKED, Activity.RESULT_OK)
        verify(manager, never()).updateAppWidgetOptions(anyInt(), any())
    }

    @Test
    fun `a canceled pick frees its id`() {
        result(PICKED, Activity.RESULT_CANCELED)
        verify(holder).deleteAppWidgetId(ID)
        verify(manager, never()).updateAppWidgetOptions(anyInt(), any())
    }

    @Test
    fun `a canceled restore keeps its id for the next try`() {
        result(RESTORED, Activity.RESULT_CANCELED)
        verify(holder, never()).deleteAppWidgetId(anyInt())
    }

    @Test
    fun `other results change nothing`() {
        result(ActivityCodes.REQUEST_RECONFIGURE_APPWIDGET, Activity.RESULT_CANCELED)
        result(ActivityCodes.REQUEST_RECONFIGURE_APPWIDGET, Activity.RESULT_OK)
        verify(holder, never()).deleteAppWidgetId(anyInt())
        verify(manager, never()).updateAppWidgetOptions(anyInt(), any())
    }

    private fun result(requestCode: Int, resultCode: Int) {
        val item = LauncherAppWidgetInfo(ID, provider).apply {
            spanX = 3
            spanY = 2
        }
        val handler = WidgetAddFlowHandler(WidgetBindTest.providerInfo(provider))
        UpboxWidgetHooks.onBindResult(
            launcher,
            requestCode,
            resultCode,
            PendingRequestArgs.forWidgetInfo(ID, handler, item),
        )
    }

    private fun assertSizeStored() {
        val stored = ArgumentCaptor.forClass(Bundle::class.java)
        verify(manager).updateAppWidgetOptions(eq(ID), stored.capture())
        assertEquals(sizes(expected), sizes(stored.value))
    }

    private fun sizes(options: Bundle) =
        options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)

    private companion object {
        const val ID = 41
        const val PICKED = 11
        const val RESTORED = ActivityCodes.REQUEST_BIND_PENDING_APPWIDGET
    }
}
