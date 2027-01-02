package app.upbox.screenshot

import android.app.Application
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import androidx.test.core.app.ApplicationProvider
import com.android.launcher3.LauncherSettings.Favorites
import com.android.launcher3.model.DatabaseHelper
import com.android.launcher3.model.ItemInstallQueue
import com.android.launcher3.util.Executors.MODEL_EXECUTOR
import com.android.launcher3.widget.LauncherWidgetHolder
import java.util.concurrent.TimeUnit
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.model.FrameworkMethod
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.internal.bytecode.InstrumentationConfiguration
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import org.robolectric.util.ReflectionHelpers.ClassParameter.from

/**
 * Robolectric stops every background looper after a test, and with it the model thread of the
 * launcher. The unusual configuration gives this class its own launcher classes, so the model
 * thread runs. For the same reason the class may have only one test.
 */
class OwnModelThreadRunner(testClass: Class<*>) : LauncherFlagsRunner(testClass) {
    override fun createClassLoaderConfig(method: FrameworkMethod): InstrumentationConfiguration =
        InstrumentationConfiguration.Builder(super.createClassLoaderConfig(method))
            .doNotAcquireClass("app.upbox.screenshot.OwnModelThreadRunner")
            .build()
}

/**
 * The cleanup of the loader with the real install queue and database. No pictures. Uses only
 * Launcher3 classes, so it also runs without the overlay hooks and fails there.
 */
@RunWith(OwnModelThreadRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp-420dpi")
class WidgetQueueTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val provider = ComponentName("org.upbox.dummy.widget", "org.upbox.dummy.widget.SizeWidget")
    private val queue = ItemInstallQueue.INSTANCE.get(context)

    @Test
    fun `the loader keeps a queued widget and removes ghosts`() {
        // Without a queue every unknown id is a ghost, and a queued app protects no widget.
        removeGhosts(WAITING, GHOST).let {
            verify(it).deleteAppWidgetId(WAITING)
            verify(it).deleteAppWidgetId(GHOST)
        }
        enqueue(from(String::class.java, provider.packageName), from(UserHandle::class.java, Process.myUserHandle()))
        verify(removeGhosts(WAITING)).deleteAppWidgetId(WAITING)

        enqueue(
            from(AppWidgetProviderInfo::class.java, WidgetBindTest.providerInfo(provider)),
            from(Int::class.javaPrimitiveType!!, WAITING),
        )
        removeGhosts(WAITING, GHOST).let {
            verify(it, never()).deleteAppWidgetId(WAITING)
            verify(it).deleteAppWidgetId(GHOST)
        }
    }

    /**
     * What `queueItem` does on the model thread, without its log line: that line looks up the icon
     * and needs the whole launcher model, which does not start in Robolectric.
     */
    private fun enqueue(vararg item: ClassParameter<*>) = onModelThread {
        val pending = Class.forName("${ItemInstallQueue::class.java.name}\$PendingInstallShortcutInfo")
        val info = ReflectionHelpers.callConstructor(pending, *item)
        ReflectionHelpers.callInstanceMethod<Any?>(queue, "addToQueue", ClassParameter(pending, info))
    }

    /** Runs the cleanup with an empty workspace and [ids] registered in Android. */
    private fun removeGhosts(vararg ids: Int): LauncherWidgetHolder {
        val holder = mock(LauncherWidgetHolder::class.java)
        `when`(holder.appWidgetIds).thenReturn(ids)
        val helper = object : DatabaseHelper(context, null, { 0L }, {}) {
            override fun newLauncherWidgetHolder() = holder
        }
        onModelThread {
            helper.writableDatabase.use { db ->
                db.execSQL("DROP TABLE IF EXISTS ${Favorites.TABLE_NAME}")
                Favorites.addTableToDb(db, 0L, false)
                helper.removeGhostWidgets(db)
            }
        }
        return holder
    }

    /** Runs [work] after everything that waits there. It may need the main thread meanwhile. */
    private fun onModelThread(work: () -> Unit) {
        val done = MODEL_EXECUTOR.submit(work)
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(60)
        while (!done.isDone && System.nanoTime() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
        check(done.isDone) {
            "model thread: " + MODEL_EXECUTOR.looper.thread.run { "$state " + stackTrace.joinToString("\n") }
        }
        done.get()
    }

    private companion object {
        const val WAITING = 41
        const val GHOST = 42
    }
}
