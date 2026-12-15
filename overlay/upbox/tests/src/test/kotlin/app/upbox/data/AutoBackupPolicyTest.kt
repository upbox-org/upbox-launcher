package app.upbox.data

import app.upbox.data.model.AutoBackupPolicy
import java.util.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AutoBackupPolicyTest {
    @Test
    fun `debounce resets the deadline on every change`() {
        val first = AutoBackupPolicy.onChange(nowMs = 1_000, delayMs = 600_000)
        assertTrue(first.pending)
        assertEquals(601_000, first.deadlineMs)
        assertFalse(AutoBackupPolicy.isDue(first, 600_999))
        assertTrue(AutoBackupPolicy.isDue(first, 601_000))

        val second = AutoBackupPolicy.onChange(nowMs = 300_000, delayMs = 600_000)
        assertEquals(900_000, second.deadlineMs)
        assertFalse(AutoBackupPolicy.isDue(second, 601_000))
        assertEquals(600_000, AutoBackupPolicy.remainingMs(second, 300_000))
        assertFalse(AutoBackupPolicy.isDue(AutoBackupPolicy.clear(), 10_000_000))
    }

    @Test
    fun `content hash is stable and depends on names and bytes`() {
        val a = "prefs" to byteArrayOf(1, 2, 3)
        val b = "db" to byteArrayOf(4, 5)
        val first = AutoBackupPolicy.contentHash(listOf(a, b))
        val reordered = AutoBackupPolicy.contentHash(listOf(b, a))
        assertEquals(first, reordered)
        assertTrue(AutoBackupPolicy.shouldWrite(first, null))
        assertFalse(AutoBackupPolicy.shouldWrite(first, first))
        assertTrue(AutoBackupPolicy.shouldWrite(first, "deadbeef"))

        val changedBytes = AutoBackupPolicy.contentHash(
            listOf("prefs" to byteArrayOf(1, 2, 4), b),
        )
        assertTrue(first != changedBytes)
        val changedName = AutoBackupPolicy.contentHash(
            listOf("prefs2" to byteArrayOf(1, 2, 3), b),
        )
        assertTrue(first != changedName)
    }

    @Test
    fun `backup names contain sortable date and time`() {
        val name = AutoBackupPolicy.fileName(
            timestampMs = 1_766_000_000_000,
            timeZone = TimeZone.getTimeZone("UTC"),
        )
        assertTrue(name.startsWith(AutoBackupPolicy.AUTO_PREFIX))
        assertTrue(name.endsWith(AutoBackupPolicy.AUTO_SUFFIX))
        assertTrue(Regex("Wobblechair_Auto_Backup_\\d{4}-\\d{2}-\\d{2}_\\d{2}-\\d{2}-\\d{2}\\.lawnchairbackup").matches(name))
        assertTrue(AutoBackupPolicy.isAutoBackupName(name))
        assertTrue(AutoBackupPolicy.isAutoBackupName("$name.zip"))
        assertFalse(AutoBackupPolicy.isAutoBackupName("Lawnchair_Backup 15.12.2026 10:00.lawnchairbackup"))
        assertTrue(AutoBackupPolicy.isManualBackupName("Lawnchair_Backup 15.12.2026 10:00.lawnchairbackup"))
    }

    @Test
    fun `retention keeps newest auto backups and never touches manual backups`() {
        val names = listOf(
            "Wobblechair_Auto_Backup_2026-12-10_10-00-00.lawnchairbackup",
            "Lawnchair_Backup 2026-12-11 10-00.lawnchairbackup",
            "Wobblechair_Auto_Backup_2026-12-12_10-00-00.lawnchairbackup.zip",
            "Wobblechair_Auto_Backup_2026-12-13_10-00-00.lawnchairbackup",
            "Wobblechair_Auto_Backup_2026-12-14_10-00-00.lawnchairbackup",
            "notes.txt",
        )
        val deleted = AutoBackupPolicy.backupsToDelete(names, keep = 2)
        assertEquals(
            listOf(
                "Wobblechair_Auto_Backup_2026-12-12_10-00-00.lawnchairbackup.zip",
                "Wobblechair_Auto_Backup_2026-12-10_10-00-00.lawnchairbackup",
            ),
            deleted,
        )
        assertFalse(deleted.any { it.startsWith("Lawnchair_Backup") })
        assertEquals(0, AutoBackupPolicy.backupsToDelete(names, keep = 10).size)
        assertEquals(3, AutoBackupPolicy.backupsToDelete(names, keep = 1).size)
        assertEquals(1, AutoBackupPolicy.clampKeep(0))
        assertEquals(100, AutoBackupPolicy.clampKeep(1000))
    }
}
