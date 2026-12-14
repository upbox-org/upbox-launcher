/*
 * upbox-launcher backup archive format parsing.
 * Format 2 follows Fugueti Launcher (fugueti/launcher)
 * c08f34d1e1c0f4b29f6aa41b438b6c5f230b6005.
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.upbox.backup.model

import java.io.File
import java.util.zip.ZipFile

enum class BackupFormat {
    /** Lawnchair format 1: database, preferences, DataStore, wallpaper, preview. */
    FORMAT_1,

    /** Fugueti format 2: format 1 plus `files/` (custom fonts, saved wallpapers, custom icons). */
    FORMAT_2,
}

data class ParsedBackup(
    val version: Int,
    val format: BackupFormat,
    val entries: Set<String>,
    val extraFiles: List<String>,
)

/** Pure parsing helpers for `.lawnchairbackup` zips. */
object BackupArchive {
    const val INFO_FILE_NAME = "info.pb"
    const val FILES_PREFIX = "files/"
    const val LAUNCHER_DB_FILE_NAME = "launcher.db"
    const val PREFS_FILE_NAME = "com.android.launcher3.prefs.xml"
    const val PREFS_DB_FILE_NAME = "preferences"
    const val PREFS_DATASTORE_FILE_NAME = "preferences.preferences_pb"
    const val WALLPAPER_FILE_NAME = "wallpaper.png"
    const val SCREENSHOT_FILE_NAME = "screenshot.png"

    val EXTRA_DIRS = listOf("customFonts", "wallpapers", "customIcons")

    val STAGED_ENTRIES = setOf(
        LAUNCHER_DB_FILE_NAME,
        PREFS_FILE_NAME,
        PREFS_DB_FILE_NAME,
        PREFS_DATASTORE_FILE_NAME,
        WALLPAPER_FILE_NAME,
    )

    fun formatForVersion(version: Int): BackupFormat =
        if (version <= 1) BackupFormat.FORMAT_1 else BackupFormat.FORMAT_2

    fun isStagedEntry(entryName: String): Boolean = entryName in STAGED_ENTRIES

    /**
     * Returns the safe relative path below the files dir for a `files/<dir>/<name>` entry,
     * or null for unknown folders and path tricks.
     */
    fun extraRelativePath(entryName: String): String? {
        if (!entryName.startsWith(FILES_PREFIX)) return null
        val parts = entryName.removePrefix(FILES_PREFIX).split('/')
        if (parts.size != 2) return null
        val dir = parts[0]
        val name = parts[1]
        if (dir !in EXTRA_DIRS) return null
        if (name.isEmpty() || name == "." || name == "..") return null
        if (name.indexOf('\\') >= 0 || name.indexOf('\u0000') >= 0) return null
        return "$dir/$name"
    }

    fun parse(zipFile: File): ParsedBackup {
        ZipFile(zipFile).use { zip ->
            val entries = zip.entries().asSequence()
                .filter { !it.isDirectory }
                .map { it.name }
                .toSet()
            val infoEntry = zip.getEntry(INFO_FILE_NAME)
                ?: throw IllegalArgumentException("Missing $INFO_FILE_NAME")
            val infoBytes = zip.getInputStream(infoEntry).use { it.readBytes() }
            val version = readBackupVersion(infoBytes)
            val format = formatForVersion(version)
            val extraFiles = if (format == BackupFormat.FORMAT_2) {
                entries.filter { extraRelativePath(it) != null }.sorted()
            } else {
                emptyList()
            }
            return ParsedBackup(version, format, entries, extraFiles)
        }
    }

    /** Reads `BackupInfo.backup_version` (protobuf field 2) from the raw info.pb bytes. */
    fun readBackupVersion(bytes: ByteArray): Int {
        var index = 0
        var version = 0
        while (index < bytes.size) {
            val (tag, afterTag) = readVarint(bytes, index) ?: break
            index = afterTag
            val field = (tag ushr 3).toInt()
            when ((tag and 0x7).toInt()) {
                0 -> {
                    val (value, afterValue) = readVarint(bytes, index) ?: break
                    index = afterValue
                    if (field == 2) version = value.toInt()
                }
                1 -> index += 8
                2 -> {
                    val (length, afterLength) = readVarint(bytes, index) ?: break
                    index = afterLength + length.toInt()
                }
                5 -> index += 4
                else -> break
            }
        }
        return version
    }

    private fun readVarint(bytes: ByteArray, start: Int): Pair<Long, Int>? {
        var result = 0L
        var shift = 0
        var index = start
        while (index < bytes.size && shift < 64) {
            val b = bytes[index++].toInt() and 0xff
            result = result or ((b and 0x7f).toLong() shl shift)
            if ((b and 0x80) == 0) return result to index
            shift += 7
        }
        return null
    }
}
