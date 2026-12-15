// upbox: Android-free policy for automatic backups (debounce, hashing, naming and retention).
package app.upbox.data.model

import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class BackupDebounceState(
    val pending: Boolean = false,
    val deadlineMs: Long = 0L,
)

object AutoBackupPolicy {
    const val DEFAULT_KEEP = 10
    const val MIN_KEEP = 1
    const val MAX_KEEP = 100
    const val DEFAULT_DELAY_MINUTES = 10
    const val MIN_DELAY_MINUTES = 1
    const val MAX_DELAY_MINUTES = 1440
    const val AUTO_PREFIX = "Wobblechair_Auto_Backup_"
    const val AUTO_SUFFIX = ".lawnchairbackup"
    const val MANUAL_PREFIX = "Lawnchair_Backup "
    val KEEP_OPTIONS = listOf(3, 5, 10, 20, 50)
    val DELAY_OPTIONS_MINUTES = listOf(1, 5, 10, 30, 60)

    fun clampKeep(value: Int): Int = value.coerceIn(MIN_KEEP, MAX_KEEP)

    fun clampDelayMinutes(value: Int): Int = value.coerceIn(MIN_DELAY_MINUTES, MAX_DELAY_MINUTES)

    /** Sortable local date and time in an automatic backup file name. */
    fun fileName(
        timestampMs: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        locale: Locale = Locale.US,
    ): String {
        val format = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", locale)
        format.timeZone = timeZone
        return "$AUTO_PREFIX${format.format(Date(timestampMs))}$AUTO_SUFFIX"
    }

    fun isAutoBackupName(name: String): Boolean {
        if (!name.startsWith(AUTO_PREFIX)) return false
        val suffix = when {
            name.endsWith("$AUTO_SUFFIX.zip") -> "$AUTO_SUFFIX.zip"
            name.endsWith(AUTO_SUFFIX) -> AUTO_SUFFIX
            else -> return false
        }
        return name.length > AUTO_PREFIX.length + suffix.length
    }

    fun isManualBackupName(name: String): Boolean =
        name.startsWith(MANUAL_PREFIX) ||
            ((name.endsWith(AUTO_SUFFIX) || name.endsWith("$AUTO_SUFFIX.zip")) && !isAutoBackupName(name))

    /** Auto backups whose name sorts before the newest [keep] entries. Manual files are never returned. */
    fun backupsToDelete(names: Collection<String>, keep: Int): List<String> {
        val limit = clampKeep(keep)
        return names.filter(::isAutoBackupName)
            .sortedDescending()
            .drop(limit)
    }

    /** A new change always moves the deadline to [nowMs] + [delayMs], debouncing earlier changes. */
    fun onChange(nowMs: Long, delayMs: Long): BackupDebounceState =
        BackupDebounceState(pending = true, deadlineMs = nowMs + delayMs.coerceAtLeast(0L))

    fun isDue(state: BackupDebounceState, nowMs: Long): Boolean =
        state.pending && nowMs >= state.deadlineMs

    fun remainingMs(state: BackupDebounceState, nowMs: Long): Long =
        if (!state.pending) 0L else (state.deadlineMs - nowMs).coerceAtLeast(0L)

    fun clear(): BackupDebounceState = BackupDebounceState()

    fun shouldWrite(newHash: String?, lastHash: String?): Boolean =
        !newHash.isNullOrEmpty() && !newHash.equals(lastHash, ignoreCase = true)

    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    /** Stable content hash of named byte blobs, independent of iteration order. */
    fun contentHash(entries: List<Pair<String, ByteArray>>): String {
        val digest = MessageDigest.getInstance("SHA-256")
        entries.sortedBy { it.first }.forEach { (name, bytes) ->
            val nameBytes = name.toByteArray(Charsets.UTF_8)
            digest.update(nameBytes.size.toString().toByteArray(Charsets.UTF_8))
            digest.update(0)
            digest.update(nameBytes)
            digest.update(0)
            digest.update(bytes.size.toString().toByteArray(Charsets.UTF_8))
            digest.update(0)
            digest.update(bytes)
            digest.update(0)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
