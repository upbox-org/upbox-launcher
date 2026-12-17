// upbox: live bitweather/original Smartspace swap host (observer, broadcast, resume, span/migration).
package app.upbox.weather

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import app.lawnchair.smartspace.BcSmartspaceView
import app.upbox.weather.model.BitweatherAvailability
import app.upbox.weather.model.BitweatherSwapStateMachine
import app.upbox.weather.model.SmartspaceContent
import com.android.launcher3.CellLayout
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherFiles
import com.android.launcher3.R
import com.android.launcher3.celllayout.CellLayoutLayoutParams

/**
 * Owns the single child of Lawnchair's Smartspace container. While the original Smartspace is
 * shown it keeps observing bitweather (content observer, permission check on launcher resume,
 * settings listener and package broadcasts) and swaps the child in place as soon as all
 * conditions are met or when they are lost again.
 */
class UpboxBitweatherSmartspaceHost(
    private val container: FrameLayout,
    private val context: Context,
    private val previewMode: Boolean,
) {
    private val machine = BitweatherSwapStateMachine()
    private var current: View? = null
    private var currentKind: SmartspaceContent = SmartspaceContent.ORIGINAL
    private var attached = false
    private var prefs: SharedPreferences? = null
    private var workspaceMigrated = false

    val currentView: View
        get() = current ?: throw IllegalStateException("bitweather host not installed")

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null || key == UpboxBitweather.PREFERENCE_ENABLED) refreshNow()
    }

    private val contentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = refreshNow()

        override fun onChange(selfChange: Boolean, uri: Uri?) = refreshNow()
    }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            val pkg = intent.data?.schemeSpecificPart
            if (pkg != null && pkg != UpboxBitweather.PACKAGE_WEATHER) return
            if (action == Intent.ACTION_PACKAGE_REMOVED &&
                intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
            ) {
                return
            }
            refreshNow()
        }
    }

    private val attachListener = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = onAttach()
        override fun onViewDetachedFromWindow(v: View) = onDetach()
    }

    fun install(inflater: LayoutInflater): View {
        val evaluation = evaluateConditions()
        machine.evaluate(evaluation.availability)
        currentKind = machine.content
        val view = createView(currentKind, evaluation.snapshot, inflater)
        applyPadding(view)
        current = view
        container.addView(view)
        container.addOnAttachStateChangeListener(attachListener)
        return view
    }

    private fun onAttach() {
        if (attached) return
        attached = true
        if (!previewMode) {
            val appContext = context.applicationContext
            runCatching {
                val shared = appContext.getSharedPreferences(
                    LauncherFiles.SHARED_PREFERENCES_KEY,
                    Context.MODE_PRIVATE,
                )
                shared.registerOnSharedPreferenceChangeListener(prefsListener)
                prefs = shared
            }
            runCatching {
                appContext.contentResolver.registerContentObserver(
                    UpboxBitweather.BASE_URI,
                    true,
                    contentObserver,
                )
            }
            runCatching {
                val filter = IntentFilter().apply {
                    addAction(Intent.ACTION_PACKAGE_REMOVED)
                    addAction(Intent.ACTION_PACKAGE_ADDED)
                    addAction(Intent.ACTION_PACKAGE_REPLACED)
                    addDataScheme("package")
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    appContext.registerReceiver(packageReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
                } else {
                    @Suppress("UnspecifiedRegisterReceiverFlag")
                    appContext.registerReceiver(packageReceiver, filter)
                }
            }
        }
        synchronized(HOSTS) { HOSTS.add(this) }
        // Checks the current permission + snapshot state and reconciles the row span.
        refreshNow()
    }

    private fun onDetach() {
        if (!attached) return
        attached = false
        synchronized(HOSTS) { HOSTS.remove(this) }
        if (!previewMode) {
            val appContext = context.applicationContext
            prefs?.let { shared ->
                runCatching { shared.unregisterOnSharedPreferenceChangeListener(prefsListener) }
            }
            prefs = null
            runCatching { appContext.contentResolver.unregisterContentObserver(contentObserver) }
            runCatching { appContext.unregisterReceiver(packageReceiver) }
        }
    }

    private data class Evaluation(
        val availability: BitweatherAvailability,
        val snapshot: app.upbox.weather.model.WeatherSnapshotV1?,
    )

    private fun evaluateConditions(): Evaluation {
        val appContext = context.applicationContext
        val enabled = UpboxBitweather.isEnabled(appContext)
        val installed = UpboxBitweather.isInstalled(appContext)
        val permission = UpboxBitweather.hasPermission(appContext)
        val snapshot = if (enabled && installed && permission) {
            UpboxBitweather.readSnapshot(appContext)
        } else {
            null
        }
        val font = if (snapshot != null) UpboxBitweather.typeface(appContext) else null
        val availability = BitweatherAvailability(
            settingEnabled = enabled,
            installed = installed,
            permissionGranted = permission,
            snapshotPresent = snapshot != null,
            fontPresent = font != null,
        )
        return Evaluation(availability, snapshot)
    }

    private fun refreshNow() {
        if (!previewMode && !attached) return
        val evaluation = evaluateConditions()
        val target = machine.evaluate(evaluation.availability)
        if (target != currentKind) {
            swapTo(target, evaluation.snapshot)
        } else if (currentKind == SmartspaceContent.BITWEATHER) {
            reconcileSpan()
        }
    }

    private fun swapTo(target: SmartspaceContent, snapshot: app.upbox.weather.model.WeatherSnapshotV1?) {
        val inflater = LayoutInflater.from(context)
        val replacement = createView(target, snapshot, inflater)
        val old = current ?: return
        if (replacement === old) return
        applyPadding(replacement)
        container.removeView(old)
        container.addView(replacement)
        current = replacement
        currentKind = target
        Log.d(TAG, "swapped Smartspace content to $target")
        reconcileSpan()
        container.requestLayout()
        container.invalidate()
    }

    private fun createView(
        kind: SmartspaceContent,
        snapshot: app.upbox.weather.model.WeatherSnapshotV1?,
        inflater: LayoutInflater,
    ): View {
        if (kind == SmartspaceContent.BITWEATHER && snapshot != null) {
            return BitweatherSmartspaceView(context, snapshot)
        }
        val original = inflater.inflate(R.layout.smartspace_enhanced, container, false) as BcSmartspaceView
        original.previewMode = previewMode
        return original
    }

    private fun applyPadding(view: View) {
        val dp = com.android.launcher3.InvariantDeviceProfile.INSTANCE
            .get(context)
            .getDeviceProfile(context)
        view.setPadding(dp.widgetPadding.left, 0, dp.widgetPadding.right, 0)
    }

    /** Keeps the pinned item's grid height in sync: 2 rows for bitweather, 1 for original. */
    private fun reconcileSpan() {
        if (previewMode) return
        val parent = container.parent ?: return
        val lp = container.layoutParams as? CellLayoutLayoutParams ?: return
        val cellLayout = parent.parent as? CellLayout ?: return
        val desiredSpan = if (currentKind == SmartspaceContent.BITWEATHER) 2 else 1
        if (lp.cellVSpan == desiredSpan) return
        val launcher = runCatching { Launcher.getLauncher(context) }.getOrNull()
        if (desiredSpan == 2 && lp.cellVSpan < 2 && !workspaceMigrated && launcher != null) {
            workspaceMigrated = true
            UpboxBitweatherMigration.migrateWorkspace(launcher)
        }
        cellLayout.markCellsAsUnoccupiedForView(container)
        lp.cellVSpan = desiredSpan
        cellLayout.markCellsAsOccupiedForView(container)
        container.requestLayout()
        cellLayout.requestLayout()
    }

    companion object {
        private const val TAG = "UpboxBitweather"
        private val HOSTS = ArrayList<UpboxBitweatherSmartspaceHost>()

        @JvmStatic
        fun refreshAll() {
            val snapshot = synchronized(HOSTS) { HOSTS.toList() }
            snapshot.forEach { it.refreshNow() }
        }

        /** Called from Lawnchair's onResume: re-checks the runtime permission and snapshot. */
        @JvmStatic
        fun onLauncherResume(@Suppress("UNUSED_PARAMETER") context: Context) {
            refreshAll()
        }
    }
}
