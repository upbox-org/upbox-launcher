package app.upbox.backup

import app.upbox.backup.model.WalFolding
import java.io.File
import java.nio.file.Files
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WalFoldingTest {
    @Test
    fun foldsWalIntoDatabaseBeforeCopying() {
        val dir = Files.createTempDirectory("upbox-wal").toFile()
        try {
            val source = File(dir, "source.db")
            val fixtureDir = File(dir, "fixture").apply { mkdirs() }
            val fixtureDb = File(fixtureDir, "backup.db")

            // Keep the source connection open while copying: closing it would checkpoint the WAL
            // and remove the sidecar we want to test.
            DriverManager.getConnection("jdbc:sqlite:${source.absolutePath}").use { connection ->
                connection.createStatement().use { statement ->
                    statement.execute("PRAGMA journal_mode=WAL")
                    statement.execute("PRAGMA wal_autocheckpoint=0")
                    statement.execute("CREATE TABLE items (name TEXT NOT NULL)")
                    statement.execute("INSERT INTO items VALUES ('row-only-in-wal')")
                }
                assertTrue(WalFolding.walFile(source).length() > 0)
                source.copyTo(fixtureDb, overwrite = true)
                listOf("-wal", "-shm").forEach { suffix ->
                    val sidecar = File(source.path + suffix)
                    if (sidecar.exists()) sidecar.copyTo(File(fixtureDb.path + suffix), overwrite = true)
                }
            }

            assertTrue(WalFolding.walFile(fixtureDb).exists())
            assertTrue(
                WalFolding.fold(fixtureDb) { dbFile ->
                    DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").use { connection ->
                        connection.createStatement().use { statement ->
                            statement.execute("PRAGMA wal_checkpoint(FULL)")
                        }
                    }
                },
            )

            // Only the main database file is copied into a backup; the WAL row must be in it.
            val copiedDb = File(dir, "copied.db")
            fixtureDb.copyTo(copiedDb, overwrite = true)
            DriverManager.getConnection("jdbc:sqlite:${copiedDb.absolutePath}").use { connection ->
                connection.createStatement().use { statement ->
                    statement.executeQuery("SELECT name FROM items").use { result ->
                        assertTrue(result.next())
                        assertEquals("row-only-in-wal", result.getString(1))
                    }
                }
            }
        } finally {
            dir.deleteRecursively()
        }
    }
}
