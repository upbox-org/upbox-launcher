/*
 * upbox-launcher SQLite WAL folding helper for backups.
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.upbox.backup.model

import java.io.File

/**
 * SQLite keeps recent commits in `<db>-wal` until a checkpoint. A backup that copies only the
 * main database file would lose them, so every database is checkpointed before it is copied.
 */
object WalFolding {
    fun walFile(dbFile: File): File = File(dbFile.path + "-wal")

    fun shmFile(dbFile: File): File = File(dbFile.path + "-shm")

    /**
     * Runs [checkpoint] for [dbFile] so its WAL is folded into the main file. Returns false when
     * the database does not exist.
     */
    fun fold(dbFile: File, checkpoint: (File) -> Unit): Boolean {
        if (!dbFile.exists()) return false
        checkpoint(dbFile)
        return true
    }
}
