/*
 * Fugueti Launcher, an Android launcher based on Lawnchair.
 * Copyright (C) 2026 Fugueti Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Ported from Fugueti Launcher (fugueti/launcher) c08f34d1e1c0f4b29f6aa41b438b6c5f230b6005
 * and extended for manual-restore profile mapping.
 */

package app.upbox.backup

import android.content.Context
import android.content.SharedPreferences
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.sqlite.db.SupportSQLiteDatabase
import app.lawnchair.data.AppDatabase
import app.lawnchair.preferences2.PreferenceManager2
import app.upbox.backup.model.BackupArchive
import app.upbox.backup.model.KeyProfileRemap
import app.upbox.backup.model.ProfileMapping
import app.upbox.backup.model.SafeXml
import app.upbox.backup.model.WalFolding
import app.upbox.drawer.model.DrawerOrgStore
import app.upbox.drawer.model.DrawerTagCatalog
import app.upbox.drawer.model.DrawerTabsConfig
import com.android.launcher3.LauncherPrefs
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import org.w3c.dom.Element

/**
 * Backup and restore helpers that work with the running app instead of overwriting its files.
 *
 * Copying a backed up file over a SharedPreferences file, a DataStore or a Room database while the
 * app holds them in memory does not stick: the next write from the app saves its in-memory copy
 * back, and replacing an open SQLite file loses or mixes data. So backups are written after
 * checkpointing their WAL files, and restores apply each part through the live API.
 */
object BackupStore {
    private const val TAG = "UpboxBackup"
    const val FILES_PREFIX = BackupArchive.FILES_PREFIX
    private val EXTRA_DIRS = BackupArchive.EXTRA_DIRS
    private val APP_DB_TABLES = listOf("IconOverride", "Wallpapers", "Folders", "FolderItems")

    // region backup

    /** Makes sure everything is on disk and every -wal is folded before files are copied. */
    suspend fun prepareForBackup(context: Context, launcherDb: File) {
        LauncherPrefs.getPrefs(context).edit().commit()
        runCatching { AppDatabase.INSTANCE.get(context).checkpoint() }
            .onFailure { Log.w(TAG, "Room checkpoint failed", it) }
        runCatching {
            WalFolding.fold(launcherDb) { dbFile -> checkpointDatabase(dbFile) }
        }.onFailure { Log.w(TAG, "Checkpoint of ${launcherDb.name} failed", it) }
    }

    private fun checkpointDatabase(dbFile: File) {
        SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.rawQuery("PRAGMA wal_checkpoint(FULL)", null).use { cursor -> cursor.moveToFirst() }
        }
    }

    /** Extra files to put in the backup, by zip entry name (format 2). */
    fun extraFiles(context: Context): Map<String, File> = EXTRA_DIRS.flatMap { dir ->
        File(context.filesDir, dir).listFiles().orEmpty()
            .filter { it.isFile }
            .map { "$FILES_PREFIX$dir/${it.name}" to it }
    }.toMap()

    /** Writes the extra backed up files directly into the backup zip stream. */
    fun writeExtraFiles(context: Context, out: java.util.zip.ZipOutputStream) {
        extraFiles(context).forEach { (name, file) ->
            out.putNextEntry(java.util.zip.ZipEntry(name))
            file.inputStream().use { input -> input.copyTo(out) }
        }
    }

    // endregion

    // region restore

    /** Writes an extra file entry (`files/<dir>/<name>`) back to the files dir. */
    fun restoreExtraFile(context: Context, entryName: String, input: InputStream) {
        val relative = BackupArchive.extraRelativePath(entryName) ?: return
        val parts = relative.split('/')
        val dir = File(context.filesDir, parts[0]).apply { mkdirs() }
        File(dir, parts[1]).outputStream().use { input.copyTo(it) }
    }

    /** Replaces the launcher's SharedPreferences with the values of a backed up prefs XML. */
    fun applySharedPrefs(context: Context, xmlFile: File, mapping: ProfileMapping) {
        if (!xmlFile.exists()) return
        val editor = LauncherPrefs.getPrefs(context).edit().clear()
        if (putPrefsFromXml(editor, xmlFile, mapping)) editor.commit()
    }

    /** Puts every value of a SharedPreferences XML file into [editor]; false if unreadable. */
    fun putPrefsFromXml(
        editor: SharedPreferences.Editor,
        xmlFile: File,
        mapping: ProfileMapping,
    ): Boolean {
        val root = runCatching {
            SafeXml.parse(xmlFile).documentElement
        }.getOrElse {
            Log.w(TAG, "Unreadable prefs backup", it)
            return false
        }
        val children = root.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i) as? Element ?: continue
            putPref(editor, node, mapping)
        }
        return true
    }

    private fun putPref(editor: SharedPreferences.Editor, node: Element, mapping: ProfileMapping) {
        val name = node.getAttribute("name").takeIf { it.isNotEmpty() } ?: return
        val value = node.getAttribute("value")
        runCatching {
            when (node.tagName) {
                "string" -> {
                    val text = node.textContent ?: ""
                    if (name == KeyProfileRemap.APP_NAME_MAP_KEY) {
                        val result = KeyProfileRemap.remapAppNameMapJson(text, mapping)
                        if (result.dropped > 0) {
                            Log.w(TAG, "Dropped ${result.dropped} app label(s) for unmatched profiles")
                        }
                        editor.putString(name, result.json)
                    } else if (name == DrawerOrgStore.KEY_TAGS) {
                        val remapped = DrawerTagCatalog.fromJson(text)
                            .remapAppKeys { KeyProfileRemap.remapComponentKey(it, mapping) }
                        editor.putString(name, remapped.toJson())
                    } else if (name == DrawerOrgStore.KEY_TABS) {
                        val remapped = DrawerTabsConfig.fromJson(text)
                            .remapAppKeys { KeyProfileRemap.remapComponentKey(it, mapping) }
                        editor.putString(name, remapped.toJson())
                    } else {
                        editor.putString(name, text)
                    }
                }
                "int" -> editor.putInt(name, value.toInt())
                "long" -> editor.putLong(name, value.toLong())
                "float" -> editor.putFloat(name, value.toFloat())
                "boolean" -> editor.putBoolean(name, value.toBoolean())
                "set" -> {
                    val items = node.getElementsByTagName("string")
                    editor.putStringSet(
                        name,
                        (0 until items.length).map { items.item(it).textContent }.toSet(),
                    )
                }
                else -> Unit
            }
        }.onFailure { Log.w(TAG, "Skipping pref $name", it) }
    }

    /**
     * Replaces the DataStore settings with the ones of a backed up `.preferences_pb`.
     * Returns the names of the settings the backup has.
     */
    suspend fun applyDataStore(context: Context, pbFile: File): Set<String> {
        if (!pbFile.exists()) return emptySet()
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        try {
            val restored = PreferenceDataStoreFactory.create(scope = scope, produceFile = { pbFile })
                .data.first()
            PreferenceManager2.getInstance(context).preferencesDataStore.edit { prefs ->
                prefs.clear()
                prefs += restored
            }
            return restored.asMap().keys.map { it.name }.toSet()
        } catch (t: Throwable) {
            Log.w(TAG, "Unreadable settings backup", t)
            return emptySet()
        } finally {
            scope.cancel()
        }
    }

    /**
     * Imports the rows of a backed up [AppDatabase] file into the live one, table by table and
     * only for the columns both have. ComponentKey profile suffixes are remapped to this device's
     * profiles; rows for unmatched profiles are dropped. Saved wallpaper paths are moved into
     * this app's files dir.
     */
    fun importAppDatabase(context: Context, dbFile: File, mapping: ProfileMapping) {
        if (!dbFile.exists()) return
        val db = AppDatabase.INSTANCE.get(context).openHelper.writableDatabase
        runCatching {
            db.execSQL("ATTACH DATABASE ? AS backup", arrayOf(dbFile.path))
        }.onFailure {
            Log.w(TAG, "Unreadable database backup", it)
            return
        }
        try {
            db.beginTransaction()
            try {
                for (table in APP_DB_TABLES) {
                    val columns = columns(db, "main", table).intersect(columns(db, "backup", table).toSet())
                    if (columns.isEmpty()) continue
                    val list = columns.joinToString { "`$it`" }
                    db.execSQL("DELETE FROM main.`$table`")
                    db.execSQL("INSERT INTO main.`$table` ($list) SELECT $list FROM backup.`$table`")
                }
                val marker = "/files/wallpapers/"
                db.execSQL(
                    "UPDATE main.Wallpapers SET imagePath = ? || substr(imagePath, instr(imagePath, ?) + ?) " +
                        "WHERE instr(imagePath, ?) > 0",
                    arrayOf<Any>(
                        File(context.filesDir, "wallpapers").path + "/",
                        marker,
                        marker.length,
                        marker,
                    ),
                )
                remapIconOverrides(db, mapping)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Database import failed", t)
        } finally {
            runCatching { db.execSQL("DETACH DATABASE backup") }
        }
    }

    private fun remapIconOverrides(db: SupportSQLiteDatabase, mapping: ProfileMapping) {
        for ((oldId, newId) in mapping.oldToNew) {
            if (oldId == newId) continue
            val oldSuffix = "#$oldId"
            val newSuffix = "#$newId"
            db.execSQL(
                "UPDATE OR REPLACE main.`IconOverride` " +
                    "SET `target` = substr(`target`, 1, length(`target`) - ?) || ? " +
                    "WHERE `target` LIKE ?",
                arrayOf<Any>(oldSuffix.length, newSuffix, "%$oldSuffix"),
            )
        }
        for (oldId in mapping.droppedProfiles) {
            val oldSuffix = "#$oldId"
            db.execSQL(
                "DELETE FROM main.`IconOverride` WHERE `target` LIKE ?",
                arrayOf<Any>("%$oldSuffix"),
            )
            Log.w(TAG, "Dropped icon overrides for unmatched profileId=$oldId")
        }
    }

    private fun columns(db: SupportSQLiteDatabase, schema: String, table: String): List<String> {
        val result = mutableListOf<String>()
        runCatching {
            db.query("PRAGMA $schema.table_info(`$table`)").use { cursor ->
                val nameIndex = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) result += cursor.getString(nameIndex)
            }
        }
        return result
    }

    // endregion
}
