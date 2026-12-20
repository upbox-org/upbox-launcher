// upbox: observes layout, settings and customization changes and writes debounced automatic backups.
package app.upbox.data

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.net.Uri
import android.os.FileObserver
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.DocumentsContract
import android.util.Log
import app.lawnchair.LawnchairLauncher
import app.lawnchair.backup.LawnchairBackup
import app.lawnchair.preferences2.PreferenceManager2
import app.upbox.backup.BackupStore
import app.upbox.data.model.AutoBackupPolicy
import com.android.launcher3.LauncherAppState
import com.android.launcher3.LauncherFiles
import com.android.launcher3.R
import com.android.launcher3.util.LockedUserState
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Process-wide scheduler for automatic backups. Off by default and inert until installed. */
object AutoBackupManager {
    private const val TAG = "UpboxAutoBackup"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val suppressEvents = AtomicBoolean(false)
    @Volatile
    private var suppressUntilElapsedMs = 0L
    @Volatile
    private var startupGraceUntilElapsedMs = 0L
    private val installed = AtomicBoolean(false)

    private fun shouldSuppressEvents(): Boolean {
        val now = SystemClock.elapsedRealtime()
        return suppressEvents.get() || now < suppressUntilElapsedMs || now < startupGraceUntilElapsedMs
    }

    @Volatile
    private var appContext: Context? = null
    private var scheduled: Runnable? = null
    private val observers = mutableListOf<FileObserver>()

    // SharedPreferences keeps listeners weakly; this object keeps the listener alive.
    private val preferenceListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null || key.startsWith(AutoBackupStore.CONFIG_PREFIX)) {
            onConfigChanged()
        } else if (!shouldSuppressEvents()) {
            markChanged()
        }
    }

    fun install(context: Context) {
        if (!installed.compareAndSet(false, true)) return
        val app = context.applicationContext
        appContext = app
        // Direct Boot: prefs, DataStore, databases and files are credential encrypted.
        LockedUserState.get(app).runOnUserUnlocked(Runnable {
            // Startup must stay free of disk reads, directory probes and DataStore/preference
            // initialization on the main thread; run the whole observer setup on the IO scope.
            scope.launch {
                AutoBackupStore.configPrefs(app)
                    .registerOnSharedPreferenceChangeListener(preferenceListener)
                val initialConfig = AutoBackupStore.readConfig(app)
                if (initialConfig.enabled) {
                    // Launcher startup writes prediction/icon caches and touches databases; do not treat
                    // those as user changes right after a restart with automatic backups enabled.
                    startupGraceUntilElapsedMs = SystemClock.elapsedRealtime() + 10_000L
                }
                // Load the status preferences on this IO thread before the UI can touch them.
                val status = AutoBackupStore.readStatus(app)
                Log.i(TAG, "installed (enabled=${initialConfig.enabled})")
                // Settings in PreferenceManager2's DataStore.
                val prefs2 = PreferenceManager2.getInstance(app)
                scope.launch {
                    runCatching {
                        prefs2.preferencesDataStore.data
                            .drop(1)
                            .collect {
                                if (!shouldSuppressEvents()) markChanged()
                            }
                    }.onFailure { Log.w(TAG, "DataStore observer stopped", it) }
                }
                watchDirectory(app.getDatabasePath("launcher.db").parentFile, ::isTrackedDatabaseFile)
                watchDirectory(app.filesDir) { path -> path == "upbox_badge_custom.png" }
                listOf("customFonts", "wallpapers", "customIcons").forEach { dir ->
                    watchDirectory(File(app.filesDir, dir)) { true }
                }
                // Resume a debounce left over from a previous process (only after a real change).
                if (status.pending && AutoBackupStore.readConfig(app).enabled) {
                    mainHandler.post { schedule(status.pendingDeadlineMs) }
                } else if (status.pending) {
                    AutoBackupStore.updateStatus(app) { it.copy(pendingDeadlineMs = 0L) }
                }
            }
        })
    }

    private fun isTrackedDatabaseFile(path: String): Boolean {
        if (path.startsWith("restored.db")) return false
        if (path == "preferences" || path == "preferences-wal") return true
        if (!path.startsWith("launcher")) return false
        return path.endsWith(".db") || path.endsWith(".db-wal")
    }

    private fun watchDirectory(dir: File?, filter: (String) -> Boolean) {
        if (dir == null || !dir.exists()) return
        val masks = FileObserver.CLOSE_WRITE or FileObserver.MOVED_TO or
            FileObserver.CREATE or FileObserver.DELETE or FileObserver.MODIFY
        @Suppress("DEPRECATION")
        val observer = object : FileObserver(dir.path, masks) {
            override fun onEvent(event: Int, path: String?) {
                if (path == null) return
                if (!filter(path)) return
                if (shouldSuppressEvents()) return
                markChanged()
            }
        }
        observer.startWatching()
        observers += observer
    }

    private fun onConfigChanged() {
        val app = appContext ?: return
        val config = AutoBackupStore.readConfig(app)
        if (!config.enabled) {
            cancelScheduled()
            AutoBackupStore.updateStatus(app) { it.copy(pendingDeadlineMs = 0L) }
            return
        }
        val status = AutoBackupStore.readStatus(app)
        if (status.pending && !config.folderUri.isNullOrBlank()) {
            schedule(status.pendingDeadlineMs)
        }
    }

    private fun markChanged() {
        val app = appContext ?: return
        val config = AutoBackupStore.readConfig(app)
        if (!config.enabled) return
        val state = AutoBackupPolicy.onChange(
            nowMs = System.currentTimeMillis(),
            delayMs = config.delayMinutes * 60_000L,
        )
        AutoBackupStore.updateStatus(app) { it.copy(pendingDeadlineMs = state.deadlineMs) }
        Log.i(TAG, "change detected; backup scheduled in ${config.delayMinutes} min")
        if (!config.folderUri.isNullOrBlank()) schedule(state.deadlineMs)
    }

    private fun cancelScheduled() {
        scheduled?.let { mainHandler.removeCallbacks(it) }
        scheduled = null
    }

    private fun schedule(deadlineMs: Long) {
        cancelScheduled()
        val delay = (deadlineMs - System.currentTimeMillis()).coerceAtLeast(0L)
        val runnable = Runnable {
            scheduled = null
            scope.launch { performBackup() }
        }
        scheduled = runnable
        mainHandler.postDelayed(runnable, delay)
    }

    private suspend fun performBackup() {
        val app = appContext ?: return
        val config = AutoBackupStore.readConfig(app)
        if (!config.enabled) {
            AutoBackupStore.updateStatus(app) { it.copy(pendingDeadlineMs = 0L) }
            return
        }
        val folder = config.folderUri
        if (folder.isNullOrBlank()) {
            AutoBackupStore.updateStatus(app) {
                it.copy(
                    pendingDeadlineMs = 0L,
                    lastError = app.getString(R.string.upbox_auto_backup_error_folder),
                )
            }
            return
        }
        suppressEvents.set(true)
        try {
            val treeUri = Uri.parse(folder)
            val resolver = app.contentResolver
            val hasPermission = resolver.persistedUriPermissions.any {
                it.uri == treeUri && it.isWritePermission
            }
            if (!hasPermission) {
                throw IllegalStateException(app.getString(R.string.upbox_auto_backup_error_permission))
            }
            val launcherDb = app.getDatabasePath(LauncherAppState.getIDP(app).dbFile)
            BackupStore.prepareForBackup(app, launcherDb)
            val entries = snapshotEntries(app, launcherDb)
            val hash = AutoBackupPolicy.contentHash(
                entries.map { (name, file) -> name to file.readBytes() },
            )
            val status = AutoBackupStore.readStatus(app)
            if (!AutoBackupPolicy.shouldWrite(hash, status.lastHash)) {
                AutoBackupStore.updateStatus(app) {
                    it.copy(pendingDeadlineMs = 0L, lastError = null)
                }
                return
            }
            val treeDocumentId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocumentUri =
                DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocumentId)
            val now = System.currentTimeMillis()
            val fileName = AutoBackupPolicy.fileName(now)
            val documentUri = DocumentsContract.createDocument(
                resolver,
                parentDocumentUri,
                "application/zip",
                fileName,
            ) ?: throw IllegalStateException(app.getString(R.string.upbox_auto_backup_error_write))
            try {
                val placeholder = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
                withContext(Dispatchers.Main.immediate) {
                    LawnchairBackup.create(
                        app,
                        LawnchairBackup.INCLUDE_LAYOUT_AND_SETTINGS,
                        placeholder,
                        documentUri,
                    )
                }
            } catch (t: Throwable) {
                runCatching { DocumentsContract.deleteDocument(resolver, documentUri) }
                throw t
            }
            val actualName = readDisplayName(app, documentUri) ?: fileName
            pruneOldBackups(app, treeUri, treeDocumentId, config.keep)
            AutoBackupStore.writeStatus(
                app,
                AutoBackupStatus(
                    lastBackupMs = now,
                    lastFile = actualName,
                    lastError = null,
                    lastHash = hash,
                    pendingDeadlineMs = 0L,
                ),
            )
            Log.i(TAG, "Automatic backup written: $fileName")
        } catch (t: Throwable) {
            Log.w(TAG, "Automatic backup failed", t)
            val message = t.message?.takeIf { it.isNotBlank() }
                ?: t.javaClass.simpleName
            AutoBackupStore.updateStatus(app) {
                it.copy(pendingDeadlineMs = 0L, lastError = message)
            }
        } finally {
            // Ignore queued inotify events from our own checkpoint/write before re-enabling.
            suppressUntilElapsedMs = SystemClock.elapsedRealtime() + 2_000L
            suppressEvents.set(false)
        }
    }

    private fun readDisplayName(app: Context, uri: Uri): String? = runCatching {
        app.contentResolver.query(
            uri,
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

    private fun snapshotEntries(app: Context, launcherDb: File): Map<String, File> {
        val prefsXml = File(
            app.applicationInfo.dataDir,
            "shared_prefs/${LauncherFiles.SHARED_PREFERENCES_KEY}.xml",
        )
        val entries = linkedMapOf(
            "launcher.db" to launcherDb,
            "${LauncherFiles.SHARED_PREFERENCES_KEY}.xml" to prefsXml,
            "preferences" to app.getDatabasePath("preferences"),
            "preferences.preferences_pb" to File(
                app.filesDir,
                "datastore/preferences.preferences_pb",
            ),
        )
        entries.putAll(BackupStore.extraFiles(app))
        return entries.filterValues { it.exists() }
    }

    private fun pruneOldBackups(
        app: Context,
        treeUri: Uri,
        treeDocumentId: String,
        keep: Int,
    ) {
        val resolver = app.contentResolver
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocumentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        )
        val children = mutableListOf<Pair<String, String>>()
        resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            while (cursor.moveToNext()) {
                if (idIndex < 0 || nameIndex < 0) break
                val id = cursor.getString(idIndex) ?: continue
                val name = cursor.getString(nameIndex) ?: continue
                children += id to name
            }
        }
        val deleteNames = AutoBackupPolicy.backupsToDelete(children.map { it.second }, keep).toSet()
        if (deleteNames.isEmpty()) return
        children.filter { it.second in deleteNames }.forEach { (id, name) ->
            val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
            runCatching { DocumentsContract.deleteDocument(resolver, uri) }
                .onFailure { Log.w(TAG, "Could not delete old backup $name", it) }
        }
    }
}
