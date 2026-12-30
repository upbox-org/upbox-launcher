package app.upbox.recents

import android.app.TaskStackListener
import android.util.Log
import android.window.TaskSnapshot
import android.window.TaskSnapshotListener
import app.lawnchair.LawnchairApp
import com.android.systemui.shared.system.TaskStackChangeListeners
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Second way to hear about new app pictures.
 *
 * Android 16 QPR2 (API 36.1) no longer calls `ITaskStackListener.onTaskSnapshotChanged`. It only
 * tells listeners registered with `TaskSnapshotManager`. They forward to the old listener, so both
 * ways end in the same code. Older versions do not have the class and keep the old way.
 */
object RecentsSnapshotListener {
    private const val TAG = "RecentsSnapshotListener"
    private const val MANAGER = "android.window.TaskSnapshotManager"
    private const val LISTENER = "android.window.TaskSnapshotListener"

    private val registered = AtomicBoolean()

    /** Registers once per process. The listener stays for as long as the process lives. */
    @JvmStatic
    fun register() {
        if (!LawnchairApp.isRecentsEnabled || !registered.compareAndSet(false, true)) return
        try {
            val manager = Class.forName(MANAGER)
            val listener = Class.forName(LISTENER)
            val target = TaskStackChangeListeners.getInstance().listenerImpl
            manager.getMethod("registerTaskSnapshotListener", listener)
                .invoke(manager.getMethod("getInstance").invoke(null), SnapshotForwarder(target))
            Log.i(TAG, "registered with TaskSnapshotManager")
        } catch (e: ClassNotFoundException) {
            Log.i(TAG, "no TaskSnapshotListener on this Android version")
        } catch (e: ReflectiveOperationException) {
            Log.w(TAG, "could not register with TaskSnapshotManager", e.cause ?: e)
        } catch (e: LinkageError) {
            Log.w(TAG, "TaskSnapshotListener does not fit", e)
        }
    }
}

/** Loaded only after [RecentsSnapshotListener] found its super class. Keep rule: proguard-upbox.pro. */
private class SnapshotForwarder(private val target: TaskStackListener) : TaskSnapshotListener() {
    override fun onTaskSnapshotChanged(taskId: Int, snapshot: TaskSnapshot?) {
        if (snapshot != null) target.onTaskSnapshotChanged(taskId, snapshot)
    }

    override fun onTaskSnapshotInvalidated(taskId: Int) {
        target.onTaskSnapshotInvalidated(taskId)
    }
}
