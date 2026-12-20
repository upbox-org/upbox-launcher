/*
 * upbox-launcher backup restore hooks.
 * Backup/restore flow ported from Fugueti Launcher (fugueti/launcher)
 * c08f34d1e1c0f4b29f6aa41b438b6c5f230b6005; profile mapping added for manual restores.
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.upbox.backup

import android.app.WallpaperManager
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Process
import android.util.Log
import app.lawnchair.DeviceProfileOverrides
import app.lawnchair.LawnchairProto
import app.lawnchair.LawnchairProto.BackupInfo
import app.lawnchair.backup.LawnchairBackup
import app.lawnchair.preferences.PreferenceManager
import app.lawnchair.util.hasFlag
import app.upbox.backup.model.BackupArchive
import app.upbox.backup.model.BackupFormat
import app.upbox.backup.model.ProfileMapper
import app.upbox.backup.model.ProfileMapping
import com.android.launcher3.ConstantItem
import com.android.launcher3.EncryptionType
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.LauncherFiles
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.model.DeviceGridState
import com.android.launcher3.model.ModelDbController
import com.android.launcher3.provider.RestoreDbTask
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.Collections
import java.util.IdentityHashMap
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Entry points called from the small upstream hooks. */
object UpboxBackupHooks {
    private const val TAG = "UpboxBackup"
    private const val RESTORED_DB_OWNER_FILE_NAME = "restored.db.owner"
    private const val EMPTY_DATABASE_CREATED = "EMPTY_DATABASE_CREATED"
    private val pendingRestores = Collections.newSetFromMap(IdentityHashMap<ModelDbController, Boolean>())

    /** Always lets the overlay handle backup restores. */
    fun handlesRestore(): Boolean = true

    /** Restores through the overlay and reports whether it handled the request. */
    suspend fun handleRestore(
        context: Context,
        uri: Uri,
        info: BackupInfo,
        selectedContents: Int,
    ): Boolean {
        if (!handlesRestore()) return false
        restore(context, uri, info, selectedContents)
        return true
    }

    /** Opens the backup's grid database and makes grid state and DB_FILE agree. */
    @JvmStatic
    fun prepareRestoredDbToOpen(
        context: Context,
        idp: InvariantDeviceProfile,
        prefs: LauncherPrefs,
        currentDbFile: String,
    ): String {
        if (!hasRestoredDbToTake(context)) return currentDbFile
        val dbFile = idp.dbFile
        DeviceGridState(idp).writeToPrefs(context, true)
        prefs.putSync(LauncherPrefs.DB_FILE.to(dbFile))
        return dbFile
    }

    private fun emptyDbCreatedKey(dbName: String): ConstantItem<Boolean> {
        val key = if (dbName == LauncherFiles.LAUNCHER_DB) {
            EMPTY_DATABASE_CREATED
        } else {
            "$EMPTY_DATABASE_CREATED@$dbName"
        }
        return LauncherPrefs.backedUpItem(key, false, EncryptionType.ENCRYPTED)
    }

    /** Moves a staged restored database in place and records the pending restore. */
    @JvmStatic
    fun onDatabaseOpened(
        context: Context,
        controller: ModelDbController,
        dbFile: String,
        prefs: LauncherPrefs,
    ) {
        if (renameRestoredDb(context, dbFile)) {
            prefs.removeSync(emptyDbCreatedKey(dbFile))
            synchronized(pendingRestores) { pendingRestores.add(controller) }
        }
    }

    /** Runs RestoreDbTask when the database currently being opened came from a backup. */
    @JvmStatic
    fun finishPendingRestore(context: Context, controller: ModelDbController) {
        val pending = synchronized(pendingRestores) { pendingRestores.remove(controller) }
        if (pending) {
            RestoreDbTask.performRestore(context, controller)
        }
    }

    /** Deletes other grid databases except the active grid and the open one. */
    @JvmStatic
    fun cleanUpDatabases(context: Context, openDbName: String?) {
        val dbName = InvariantDeviceProfile.INSTANCE.get(context).dbFile
        val dbFile = context.getDatabasePath(dbName)
        dbFile?.parentFile?.listFiles()?.forEach { file ->
            val name = file.name
            if (name.startsWith("launcher") && !name.startsWith(dbName) &&
                (openDbName == null || !name.startsWith(openDbName))
            ) {
                file.delete()
            }
        }
    }

    suspend fun restore(context: Context, uri: Uri, info: BackupInfo, selectedContents: Int) {
        val contents = selectedContents and info.contents
        val format = BackupArchive.formatForVersion(info.backupVersion)
        val staging = File(context.cacheDir, "upbox_restore_${System.currentTimeMillis()}")
            .apply { mkdirs() }
        try {
            readZipEntries(context, uri) { name, input ->
                when {
                    name.startsWith(BackupArchive.FILES_PREFIX) -> {
                        if (contents.hasFlag(LawnchairBackup.INCLUDE_LAYOUT_AND_SETTINGS) &&
                            format == BackupFormat.FORMAT_2
                        ) {
                            BackupStore.restoreExtraFile(context, name, input)
                        }
                    }
                    BackupArchive.isStagedEntry(name) -> {
                        File(staging, name).outputStream().use { input.copyTo(it) }
                    }
                }
            }

            if (contents.hasFlag(LawnchairBackup.INCLUDE_LAYOUT_AND_SETTINGS)) {
                // Home screen: staged as restored.db. The databases the running launcher has open
                // are left alone; after the restart ModelDbController moves restored.db in place of
                // the grid's database and runs RestoreDbTask on it before anything else reads it.
                deleteRestoredDbFiles(context)
                val stagedDb = File(staging, BackupArchive.LAUNCHER_DB_FILE_NAME)
                if (stagedDb.exists()) {
                    val restoredDb = context.getDatabasePath(LawnchairBackup.RESTORED_DB_FILE_NAME)
                    restoredDb.parentFile?.mkdirs()
                    // Owner first: this process restarts right after and must not take it.
                    context.getDatabasePath(RESTORED_DB_OWNER_FILE_NAME)
                        .writeText(Process.myPid().toString())
                    stagedDb.copyTo(restoredDb, overwrite = true)
                }
                val mapping = buildProfileMapping(context, staging)
                BackupStore.applySharedPrefs(
                    context,
                    File(staging, BackupArchive.PREFS_FILE_NAME),
                    mapping,
                )
                BackupStore.applyDataStore(
                    context,
                    File(staging, BackupArchive.PREFS_DATASTORE_FILE_NAME),
                )
                BackupStore.importAppDatabase(
                    context,
                    File(staging, BackupArchive.PREFS_DB_FILE_NAME),
                    mapping,
                )
            }
            if (contents.hasFlag(LawnchairBackup.INCLUDE_WALLPAPER)) {
                val wallpaperFile = File(staging, BackupArchive.WALLPAPER_FILE_NAME)
                if (wallpaperFile.exists()) {
                    WallpaperManager.getInstance(context)
                        .setBitmap(BitmapFactory.decodeFile(wallpaperFile.path))
                }
            }
            if (contents.hasFlag(LawnchairBackup.INCLUDE_LAYOUT_AND_SETTINGS)) {
                // After the preferences: they are now the live values, so this no longer undoes them.
                DeviceGridState(info.gridState).writeToPrefs(context, true)
                val backupGrid = applyBackupGrid(context, info.gridState)
                val dbFile = (backupGrid ?: DeviceProfileOverrides.DBGridInfo(
                    PreferenceManager.getInstance(context),
                )).dbFile
                LauncherPrefs.get(context).putSync(LauncherPrefs.DB_FILE.to(dbFile))
            }
        } catch (t: Throwable) {
            // A failed restore must not leave restored.db to be applied at a later start.
            deleteRestoredDbFiles(context)
            throw t
        } finally {
            staging.deleteRecursively()
        }
    }

    private fun deleteRestoredDbFiles(context: Context) {
        context.getDatabasePath(BackupArchive.LAUNCHER_DB_FILE_NAME).parentFile?.listFiles()
            ?.filter { it.name.startsWith(LawnchairBackup.RESTORED_DB_FILE_NAME) }
            ?.forEach { it.delete() }
    }

    private fun buildProfileMapping(context: Context, staging: File): ProfileMapping {
        val launcherProfiles = BackupProfileReader.readLauncherDbProfiles(
            File(staging, BackupArchive.LAUNCHER_DB_FILE_NAME),
        )
        val oldMain = launcherProfiles?.defaultProfileId ?: 0L
        val oldNonMain = LinkedHashSet<Long>()
        launcherProfiles?.profileIds?.let { oldNonMain.addAll(it) }
        oldNonMain.addAll(
            BackupProfileReader.readAppDbProfileIds(File(staging, BackupArchive.PREFS_DB_FILE_NAME)),
        )
        oldNonMain.addAll(
            BackupProfileReader.readPrefsProfileIds(File(staging, BackupArchive.PREFS_FILE_NAME)),
        )
        oldNonMain.remove(oldMain)
        val mapping = ProfileMapper.resolve(oldMain, oldNonMain, DeviceProfiles.current(context))
        Log.i(
            TAG,
            "Restore profile mapping: main ${mapping.oldMainProfileId}->${mapping.newMainProfileId}, " +
                "mapped=${mapping.oldToNew}, dropped=${mapping.droppedProfiles}",
        )
        return mapping
    }

    private fun applyBackupGrid(
        context: Context,
        gridState: LawnchairProto.GridState,
    ): DeviceProfileOverrides.DBGridInfo? {
        val size = gridState.gridSize.split(",").mapNotNull { it.trim().toIntOrNull() }
        if (size.size != 2 || gridState.hotseatCount <= 0) return null
        val prefs = PreferenceManager.getInstance(context)
        prefs.sp.edit()
            .putInt(prefs.workspaceColumns.key, size[0])
            .putInt(prefs.workspaceRows.key, size[1])
            .putInt(prefs.hotseatColumns.key, gridState.hotseatCount)
            .commit()
        return DeviceProfileOverrides.DBGridInfo(
            numHotseatColumns = gridState.hotseatCount,
            numRows = size[1],
            numColumns = size[0],
        )
    }

    private suspend fun readZipEntries(
        context: Context,
        uri: Uri,
        handler: suspend (String, InputStream) -> Unit,
    ) {
        withContext(Dispatchers.IO) {
            val pfd = context.contentResolver.openFileDescriptor(uri, "r")!!
            pfd.use {
                FileInputStream(it.fileDescriptor).use { inStream ->
                    ZipInputStream(inStream).use { zipIs ->
                        while (true) {
                            val entry: ZipEntry = zipIs.nextEntry ?: break
                            if (entry.isDirectory || entry.name.contains("..") ||
                                entry.name.startsWith("/")
                            ) {
                                continue
                            }
                            handler(entry.name, zipIs)
                        }
                    }
                }
            }
        }
    }

    /** Whether there is a staged restored database this process may take (see Fugueti). */
    @JvmStatic
    fun hasRestoredDbToTake(context: Context): Boolean {
        if (!context.getDatabasePath(LawnchairBackup.RESTORED_DB_FILE_NAME).exists()) return false
        val ownerPid = readOwnerPid(context)
        return ownerPid == null || ownerPid != Process.myPid()
    }

    /**
     * Moves a restored database in place of [dbName]. Returns true when it came from a backup
     * restore staged for the next process (it has an owner file); a Nova import without an owner
     * file is still renamed but handled by its own restore call.
     */
    @JvmStatic
    fun renameRestoredDb(context: Context, dbName: String): Boolean {
        val restoredDbFile = context.getDatabasePath(LawnchairBackup.RESTORED_DB_FILE_NAME)
        if (!restoredDbFile.exists()) return false
        val ownerFile = context.getDatabasePath(RESTORED_DB_OWNER_FILE_NAME)
        val ownerPid = readOwnerPid(context)
        if (ownerPid == Process.myPid()) return false
        val hadOwner = ownerFile.exists()
        ownerFile.delete()
        val dbFile = context.getDatabasePath(dbName)
        listOf("", "-journal", "-wal", "-shm").forEach { File(dbFile.path + it).delete() }
        val renamed = restoredDbFile.renameTo(dbFile)
        return renamed && hadOwner
    }

    private fun readOwnerPid(context: Context): Int? = runCatching {
        context.getDatabasePath(RESTORED_DB_OWNER_FILE_NAME).readText().trim().toInt()
    }.getOrNull()

    /** Maps one old managed-profile id of a restored database to an existing device profile. */
    @JvmStatic
    fun mapManagedProfile(
        context: Context,
        controller: ModelDbController,
        oldMainProfileId: Long,
        oldManagedProfileId: Long,
        ancestralProfileId: Long,
    ): Long {
        val ancestral = if (ancestralProfileId >= 0) {
            mapOf(oldManagedProfileId to ancestralProfileId)
        } else {
            emptyMap()
        }
        val mapping = ProfileMapper.resolve(
            oldMainProfileId = oldMainProfileId,
            oldNonMainProfileIds = listOf(oldManagedProfileId),
            existingProfiles = DeviceProfiles.current(context),
            ancestralMatches = ancestral,
        )
        return mapping.oldToNew[oldManagedProfileId] ?: -1L
    }
}
