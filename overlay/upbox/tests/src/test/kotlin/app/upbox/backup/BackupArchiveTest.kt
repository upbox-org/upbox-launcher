package app.upbox.backup

import app.upbox.backup.model.BackupArchive
import app.upbox.backup.model.BackupFormat
import app.upbox.backup.model.SafeXml
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BackupArchiveTest {
    private fun createZip(file: File, entries: Map<String, ByteArray>) {
        ZipOutputStream(file.outputStream().buffered()).use { out ->
            entries.forEach { (name, bytes) ->
                out.putNextEntry(ZipEntry(name))
                out.write(bytes)
                out.closeEntry()
            }
        }
    }

    private fun infoVersion(version: Int): ByteArray = byteArrayOf(0x10, version.toByte())

    @Test
    fun parsesFormatOneBackup() {
        val dir = Files.createTempDirectory("upbox-backup-f1").toFile()
        try {
            val zip = File(dir, "format1.lawnchairbackup")
            createZip(
                zip,
                mapOf(
                    "info.pb" to infoVersion(1),
                    "launcher.db" to "synthetic-db".toByteArray(),
                    "com.android.launcher3.prefs.xml" to "<map/>".toByteArray(),
                    "preferences" to "synthetic-prefs".toByteArray(),
                    "preferences.preferences_pb" to ByteArray(0),
                    "wallpaper.png" to ByteArray(0),
                ),
            )

            val parsed = BackupArchive.parse(zip)
            assertEquals(1, parsed.version)
            assertEquals(BackupFormat.FORMAT_1, parsed.format)
            assertTrue(parsed.extraFiles.isEmpty())
            assertTrue(BackupArchive.isStagedEntry("launcher.db"))
            assertTrue(BackupArchive.isStagedEntry("preferences"))
            assertTrue(!BackupArchive.isStagedEntry("files/customFonts/a.ttf"))
            assertEquals(BackupFormat.FORMAT_1, BackupArchive.formatForVersion(1))
            assertEquals(BackupFormat.FORMAT_2, BackupArchive.formatForVersion(2))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun parsesFormatTwoBackupAndKeepsOnlySafeExtraFiles() {
        val dir = Files.createTempDirectory("upbox-backup-f2").toFile()
        try {
            val zip = File(dir, "format2.lawnchairbackup")
            createZip(
                zip,
                mapOf(
                    "info.pb" to infoVersion(2),
                    "launcher.db" to "synthetic-db".toByteArray(),
                    "com.android.launcher3.prefs.xml" to "<map/>".toByteArray(),
                    "preferences" to "synthetic-prefs".toByteArray(),
                    "preferences.preferences_pb" to ByteArray(0),
                    "wallpaper.png" to ByteArray(0),
                    "files/customFonts/Test.ttf" to "font".toByteArray(),
                    "files/wallpapers/w.jpg" to "wallpaper".toByteArray(),
                    "files/customIcons/i.png" to "icon".toByteArray(),
                    "files/../evil.txt" to "x".toByteArray(),
                    "files/unknown/x.bin" to "x".toByteArray(),
                    "files/customFonts/a/b.ttf" to "x".toByteArray(),
                ),
            )

            val parsed = BackupArchive.parse(zip)
            assertEquals(2, parsed.version)
            assertEquals(BackupFormat.FORMAT_2, parsed.format)
            assertEquals(
                listOf(
                    "files/customFonts/Test.ttf",
                    "files/customIcons/i.png",
                    "files/wallpapers/w.jpg",
                ),
                parsed.extraFiles,
            )
            assertEquals("customFonts/Test.ttf", BackupArchive.extraRelativePath("files/customFonts/Test.ttf"))
            assertNull(BackupArchive.extraRelativePath("files/../evil.txt"))
            assertNull(BackupArchive.extraRelativePath("files/unknown/x.bin"))
            assertNull(BackupArchive.extraRelativePath("files/customFonts/a/b.ttf"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun refusesDoctypeInBackupPrefsXml() {
        val dir = Files.createTempDirectory("upbox-backup-xml").toFile()
        try {
            val xml = File(dir, "prefs.xml")
            xml.writeText("<!DOCTYPE map [<!ENTITY x 'y'>]><map/>")
            var failed = false
            try {
                SafeXml.parse(xml)
            } catch (_: IllegalArgumentException) {
                failed = true
            }
            assertTrue(failed)
        } finally {
            dir.deleteRecursively()
        }
    }
}
