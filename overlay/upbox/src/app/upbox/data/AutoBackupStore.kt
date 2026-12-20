// upbox: settings and status storage for automatic backups (config in backed-up main prefs).
package app.upbox.data

import android.content.Context
import android.content.SharedPreferences
import app.upbox.data.model.AutoBackupPolicy
import com.android.launcher3.LauncherPrefs

data class AutoBackupConfig(
    val enabled: Boolean = false,
    val folderUri: String? = null,
    val keep: Int = AutoBackupPolicy.DEFAULT_KEEP,
    val delayMinutes: Int = AutoBackupPolicy.DEFAULT_DELAY_MINUTES,
)

data class AutoBackupStatus(
    val lastBackupMs: Long? = null,
    val lastFile: String? = null,
    val lastError: String? = null,
    val lastHash: String? = null,
    val pendingDeadlineMs: Long = 0L,
) {
    val pending: Boolean get() = pendingDeadlineMs > 0L
}

object AutoBackupStore {
    const val KEY_ENABLED = "upbox_auto_backup_enabled"
    const val KEY_FOLDER = "upbox_auto_backup_folder"
    const val KEY_KEEP = "upbox_auto_backup_keep"
    const val KEY_DELAY = "upbox_auto_backup_delay_minutes"
    const val CONFIG_PREFIX = "upbox_auto_backup_"

    private const val STATUS_PREFS = "upbox_auto_backup_state"
    private const val STATUS_LAST_BACKUP = "last_backup_ms"
    private const val STATUS_LAST_FILE = "last_file"
    private const val STATUS_LAST_ERROR = "last_error"
    private const val STATUS_LAST_HASH = "last_hash"
    private const val STATUS_PENDING_DEADLINE = "pending_deadline_ms"

    @Volatile
    private var statusPrefsCache: SharedPreferences? = null

    fun configPrefs(context: Context): SharedPreferences = LauncherPrefs.getPrefs(context)

    fun statusPrefs(context: Context): SharedPreferences =
        statusPrefsCache ?: synchronized(this) {
            statusPrefsCache ?: context.applicationContext
                .getSharedPreferences(STATUS_PREFS, Context.MODE_PRIVATE)
                .also { statusPrefsCache = it }
        }

    fun readConfig(context: Context): AutoBackupConfig {
        val prefs = configPrefs(context)
        return AutoBackupConfig(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            folderUri = prefs.getString(KEY_FOLDER, null)?.takeIf { it.isNotBlank() },
            keep = AutoBackupPolicy.clampKeep(prefs.getInt(KEY_KEEP, AutoBackupPolicy.DEFAULT_KEEP)),
            delayMinutes = AutoBackupPolicy.clampDelayMinutes(
                prefs.getInt(KEY_DELAY, AutoBackupPolicy.DEFAULT_DELAY_MINUTES),
            ),
        )
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        configPrefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun setFolderUri(context: Context, uri: String?) {
        configPrefs(context).edit().apply {
            if (uri.isNullOrBlank()) remove(KEY_FOLDER) else putString(KEY_FOLDER, uri)
        }.apply()
    }

    fun setKeep(context: Context, keep: Int) {
        configPrefs(context).edit().putInt(KEY_KEEP, AutoBackupPolicy.clampKeep(keep)).apply()
    }

    fun setDelayMinutes(context: Context, minutes: Int) {
        configPrefs(context).edit()
            .putInt(KEY_DELAY, AutoBackupPolicy.clampDelayMinutes(minutes)).apply()
    }

    fun readStatus(context: Context): AutoBackupStatus {
        val prefs = statusPrefs(context)
        val last = prefs.getLong(STATUS_LAST_BACKUP, 0L)
        return AutoBackupStatus(
            lastBackupMs = last.takeIf { it > 0L },
            lastFile = prefs.getString(STATUS_LAST_FILE, null),
            lastError = prefs.getString(STATUS_LAST_ERROR, null),
            lastHash = prefs.getString(STATUS_LAST_HASH, null),
            pendingDeadlineMs = prefs.getLong(STATUS_PENDING_DEADLINE, 0L),
        )
    }

    fun writeStatus(context: Context, status: AutoBackupStatus) {
        statusPrefs(context).edit()
            .apply {
                if (status.lastBackupMs != null) putLong(STATUS_LAST_BACKUP, status.lastBackupMs) else remove(STATUS_LAST_BACKUP)
                if (status.lastFile != null) putString(STATUS_LAST_FILE, status.lastFile) else remove(STATUS_LAST_FILE)
                if (status.lastError != null) putString(STATUS_LAST_ERROR, status.lastError) else remove(STATUS_LAST_ERROR)
                if (status.lastHash != null) putString(STATUS_LAST_HASH, status.lastHash) else remove(STATUS_LAST_HASH)
                if (status.pendingDeadlineMs > 0L) putLong(STATUS_PENDING_DEADLINE, status.pendingDeadlineMs) else remove(STATUS_PENDING_DEADLINE)
            }
            .apply()
    }

    fun updateStatus(context: Context, transform: (AutoBackupStatus) -> AutoBackupStatus) {
        writeStatus(context, transform(readStatus(context)))
    }
}
