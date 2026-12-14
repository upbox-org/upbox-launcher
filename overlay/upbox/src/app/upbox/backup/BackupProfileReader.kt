/*
 * upbox-launcher backup profile id collection.
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.upbox.backup

import android.database.sqlite.SQLiteDatabase
import android.util.Log
import app.upbox.backup.model.BackupArchive
import app.upbox.backup.model.KeyProfileRemap
import app.upbox.backup.model.SafeXml
import java.io.File
import org.json.JSONObject
import org.w3c.dom.Element

data class LauncherDbProfiles(
    val defaultProfileId: Long,
    val profileIds: Set<Long>,
)

/** Reads the old profile ids out of the files staged from a backup. */
object BackupProfileReader {
    private const val TAG = "UpboxBackup"

    fun readLauncherDbProfiles(dbFile: File): LauncherDbProfiles? {
        if (!dbFile.isFile) return null
        return runCatching {
            SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                var defaultProfileId = 0L
                db.rawQuery("PRAGMA table_info(favorites)", null).use { cursor ->
                    val nameIndex = cursor.getColumnIndex("name")
                    val defaultIndex = cursor.getColumnIndex("dflt_value")
                    while (cursor.moveToNext()) {
                        if (nameIndex >= 0 && defaultIndex >= 0 &&
                            cursor.getString(nameIndex) == "profileId"
                        ) {
                            defaultProfileId = cursor.getString(defaultIndex)?.trim()?.toLongOrNull() ?: 0L
                        }
                    }
                }
                val ids = LinkedHashSet<Long>()
                db.rawQuery("SELECT profileId FROM favorites GROUP BY profileId", null).use { cursor ->
                    while (cursor.moveToNext()) ids += cursor.getLong(0)
                }
                LauncherDbProfiles(defaultProfileId, ids)
            }
        }.onFailure { Log.w(TAG, "Could not read profiles from backup launcher database", it) }
            .getOrNull()
    }

    fun readAppDbProfileIds(dbFile: File): Set<Long> {
        if (!dbFile.isFile) return emptySet()
        return runCatching {
            val ids = LinkedHashSet<Long>()
            SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery("SELECT target FROM IconOverride", null).use { cursor ->
                    while (cursor.moveToNext()) {
                        KeyProfileRemap.keyProfileId(cursor.getString(0))?.let { ids += it }
                    }
                }
            }
            ids
        }.onFailure { Log.w(TAG, "Could not read profiles from backup app database", it) }
            .getOrDefault(emptySet())
    }

    fun readPrefsProfileIds(xmlFile: File): Set<Long> {
        if (!xmlFile.isFile) return emptySet()
        return runCatching {
            val ids = LinkedHashSet<Long>()
            val root = SafeXml.parse(xmlFile).documentElement
            val children = root.childNodes
            for (i in 0 until children.length) {
                val node = children.item(i) as? Element ?: continue
                if (node.tagName != "string" || node.getAttribute("name") != KeyProfileRemap.APP_NAME_MAP_KEY) {
                    continue
                }
                val json = node.textContent?.takeIf { it.isNotBlank() } ?: continue
                val keys = JSONObject(json).keys()
                while (keys.hasNext()) {
                    KeyProfileRemap.keyProfileId(keys.next())?.let { ids += it }
                }
            }
            ids
        }.onFailure { Log.w(TAG, "Could not read profiles from backup preferences", it) }
            .getOrDefault(emptySet())
    }

    fun stagedPrefsFile(staging: File) = File(staging, BackupArchive.PREFS_FILE_NAME)
}
