package app.upbox.recents

import app.upbox.recents.model.CpuStatSample
import app.upbox.recents.model.KgslGpuBusyReading
import app.upbox.recents.model.RamPressureTier
import app.upbox.recents.model.RecentsInfoBarPolicy
import app.upbox.recents.model.RecentsInfoBarStyle
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecentsInfoBarPolicyTest {

    private val gib = RecentsInfoBarPolicy.BYTES_PER_GIB

    @Test
    fun `formats free and total RAM in gigabytes`() {
        assertEquals("3.8", RecentsInfoBarPolicy.formatGigabytes((3.8 * gib).toLong()))
        assertEquals("8.0", RecentsInfoBarPolicy.formatGigabytes(8 * gib))
        assertEquals("0.0", RecentsInfoBarPolicy.formatGigabytes(-1))
        assertEquals(
            "3.8" to "8.0",
            RecentsInfoBarPolicy.formatFreeAndTotal((3.8 * gib).toLong(), 8 * gib),
        )
        assertEquals(
            "8.0" to "8.0",
            RecentsInfoBarPolicy.formatFreeAndTotal(9 * gib, 8 * gib),
        )
        assertEquals(
            "3,8" to "8,0",
            RecentsInfoBarPolicy.formatFreeAndTotal(
                (3.8 * gib).toLong(),
                8 * gib,
                Locale.GERMAN,
            ),
        )
    }

    @Test
    fun `formats open and locked app counts`() {
        assertEquals("7 apps", RecentsInfoBarPolicy.appCountLabel(7, 0))
        assertEquals("1 app", RecentsInfoBarPolicy.appCountLabel(1, 0))
        assertEquals("0 apps", RecentsInfoBarPolicy.appCountLabel(-3, 0))
        assertEquals("7 apps \u00b7 2 locked", RecentsInfoBarPolicy.appCountLabel(7, 2))
        assertEquals("2 apps \u00b7 2 locked", RecentsInfoBarPolicy.appCountLabel(2, 9))
        assertEquals(
            "3.8 / 8.0 GB free \u00b7 7 apps",
            RecentsInfoBarPolicy.summary((3.8 * gib).toLong(), 8 * gib, 7, 0),
        )
        assertEquals(
            "3.8 / 8.0 GB free \u00b7 7 apps \u00b7 2 locked",
            RecentsInfoBarPolicy.summary((3.8 * gib).toLong(), 8 * gib, 7, 2),
        )
    }

    @Test
    fun `info bar fades with overview progress and hides when disabled`() {
        assertEquals(0f, RecentsInfoBarPolicy.fadeAlpha(false, 1f))
        assertEquals(0f, RecentsInfoBarPolicy.fadeAlpha(true, -0.5f))
        assertEquals(0.4f, RecentsInfoBarPolicy.fadeAlpha(true, 0.4f))
        assertEquals(1f, RecentsInfoBarPolicy.fadeAlpha(true, 2f))
        assertEquals(5 to 2, RecentsInfoBarPolicy.clampedCounts(5, 2))
        assertEquals(0 to 0, RecentsInfoBarPolicy.clampedCounts(-4, 9))
    }

    @Test
    fun `all four info bar styles resolve and keep pure policies`() {
        assertEquals(
            listOf("minimal", "icons_pill", "bar_meter", "dashboard_mini"),
            RecentsInfoBarStyle.entries.map { it.storageKey },
        )
        for (style in RecentsInfoBarStyle.entries) {
            assertEquals(style, RecentsInfoBarStyle.fromStorageKey(style.storageKey))
            assertTrue(RecentsInfoBarPolicy.preferredHeightDp(style) in 20..64)
            assertTrue(RecentsInfoBarPolicy.supportsLoadMetrics(style))
        }
        assertEquals(RecentsInfoBarStyle.MINIMAL, RecentsInfoBarStyle.fromStorageKey(null))
        assertEquals(RecentsInfoBarStyle.MINIMAL, RecentsInfoBarStyle.fromStorageKey(""))
        assertEquals(RecentsInfoBarStyle.MINIMAL, RecentsInfoBarStyle.fromStorageKey("unknown"))

        assertTrue(RecentsInfoBarPolicy.usesMinimalText(RecentsInfoBarStyle.MINIMAL))
        assertTrue(RecentsInfoBarPolicy.usesIcons(RecentsInfoBarStyle.ICONS_PILL))
        assertTrue(
            RecentsInfoBarPolicy.usesInlineRamBar(RecentsInfoBarStyle.BAR_METER),
        )
        assertTrue(
            RecentsInfoBarPolicy.usesDashboardRings(RecentsInfoBarStyle.DASHBOARD_MINI),
        )
        assertEquals(1, RecentsInfoBarStyle.entries.count {
            RecentsInfoBarPolicy.usesMinimalText(it)
        })
        assertEquals(1, RecentsInfoBarStyle.entries.count {
            RecentsInfoBarPolicy.usesIcons(it)
        })
        assertEquals(1, RecentsInfoBarStyle.entries.count {
            RecentsInfoBarPolicy.usesInlineRamBar(it)
        })
        assertEquals(1, RecentsInfoBarStyle.entries.count {
            RecentsInfoBarPolicy.usesDashboardRings(it)
        })
        assertTrue(
            RecentsInfoBarPolicy.preferredHeightDp(RecentsInfoBarStyle.DASHBOARD_MINI) >
                RecentsInfoBarPolicy.preferredHeightDp(RecentsInfoBarStyle.MINIMAL),
        )
    }

    @Test
    fun `RAM usage fraction and pressure tiers cover all thresholds`() {
        assertEquals(0f, RecentsInfoBarPolicy.ramUsedFraction(100, 0))
        assertEquals(0f, RecentsInfoBarPolicy.ramUsedFraction(120, 100))
        assertEquals(1f, RecentsInfoBarPolicy.ramUsedFraction(-5, 100))
        assertEquals(0.5f, RecentsInfoBarPolicy.ramUsedFraction(50, 100))
        assertEquals(50, RecentsInfoBarPolicy.ramUsedPercent(50, 100))
        assertEquals(0, RecentsInfoBarPolicy.ramUsedPercent(100, 100))
        assertEquals(100, RecentsInfoBarPolicy.ramUsedPercent(0, 100))
        assertEquals(0, RecentsInfoBarPolicy.ramUsedPercent(0, 0))

        val total = 1000 * gib
        assertEquals(
            RamPressureTier.NORMAL,
            RecentsInfoBarPolicy.ramPressure(500 * gib, total),
        )
        assertEquals(
            RamPressureTier.NORMAL,
            RecentsInfoBarPolicy.ramPressure(301 * gib, total),
        )
        assertEquals(
            RamPressureTier.ELEVATED,
            RecentsInfoBarPolicy.ramPressure(300 * gib, total),
        )
        assertEquals(
            RamPressureTier.ELEVATED,
            RecentsInfoBarPolicy.ramPressure(151 * gib, total),
        )
        assertEquals(
            RamPressureTier.HIGH,
            RecentsInfoBarPolicy.ramPressure(150 * gib, total),
        )
        assertEquals(
            RamPressureTier.HIGH,
            RecentsInfoBarPolicy.ramPressure(0, total),
        )
        assertEquals(
            RamPressureTier.NORMAL,
            RecentsInfoBarPolicy.ramPressure(0, 0),
        )
    }

    @Test
    fun `RAM pressure color tiers differ for dark and light overview`() {
        val normalDark = RecentsInfoBarPolicy.ramAccentColor(RamPressureTier.NORMAL, true)
        val elevatedDark = RecentsInfoBarPolicy.ramAccentColor(RamPressureTier.ELEVATED, true)
        val highDark = RecentsInfoBarPolicy.ramAccentColor(RamPressureTier.HIGH, true)
        assertEquals(0xFF66BB6A.toInt(), normalDark)
        assertEquals(0xFFFFB74D.toInt(), elevatedDark)
        assertEquals(0xFFEF5350.toInt(), highDark)
        assertNotEquals(normalDark, elevatedDark)
        assertNotEquals(elevatedDark, highDark)
        assertNotEquals(normalDark, highDark)

        val normalLight = RecentsInfoBarPolicy.ramAccentColor(RamPressureTier.NORMAL, false)
        val elevatedLight = RecentsInfoBarPolicy.ramAccentColor(RamPressureTier.ELEVATED, false)
        val highLight = RecentsInfoBarPolicy.ramAccentColor(RamPressureTier.HIGH, false)
        assertEquals(0xFF2E7D32.toInt(), normalLight)
        assertEquals(0xFFEF6C00.toInt(), elevatedLight)
        assertEquals(0xFFC62828.toInt(), highLight)
        assertNotEquals(normalLight, elevatedLight)
        assertNotEquals(elevatedLight, highLight)
        assertNotEquals(normalLight, highLight)
        assertNotEquals(normalDark, normalLight)

        assertNotEquals(
            RecentsInfoBarPolicy.pillBackgroundColor(true),
            RecentsInfoBarPolicy.pillBackgroundColor(false),
        )
        assertNotEquals(
            RecentsInfoBarPolicy.pillTextColor(true),
            RecentsInfoBarPolicy.pillTextColor(false),
        )
        assertTrue(RecentsInfoBarPolicy.cpuAccentColor(true) != RecentsInfoBarPolicy.gpuAccentColor(true))
        assertTrue(RecentsInfoBarPolicy.cpuAccentColor(false) != RecentsInfoBarPolicy.gpuAccentColor(false))
        assertEquals("42%", RecentsInfoBarPolicy.formatPercent(42))
        assertEquals("100%", RecentsInfoBarPolicy.formatPercent(140))
        assertEquals("0%", RecentsInfoBarPolicy.formatPercent(-2))
    }

    @Test
    fun `proc stat parser reads aggregate ticks and ignores guest time`() {
        val sample = RecentsInfoBarPolicy.parseProcStat(
            "cpu  100 20 30 850 50 10 5 5 900 900\n",
        )
        assertEquals(CpuStatSample(totalTicks = 1070, idleTicks = 900), sample)
        // Only the cpu line is used, even when per-core lines follow.
        val withCores = RecentsInfoBarPolicy.parseProcStat(
            "\ncpu 10 0 10 80 5 0 0 0 0 0\ncpu0 1 1 1 1\n",
        )
        assertEquals(CpuStatSample(totalTicks = 105, idleTicks = 85), withCores)
        val minimum = RecentsInfoBarPolicy.parseProcStat("cpu 1 2 3 4")
        assertEquals(CpuStatSample(totalTicks = 10, idleTicks = 4), minimum)
    }

    @Test
    fun `proc stat parser rejects malformed and unreadable input`() {
        val bad = listOf(
            null,
            "",
            "   \n\t",
            "cpu",
            "cpu 1 2 3",
            "cpu 1 2 3 4 5 x",
            "cpu -1 2 3 4",
            "cpu 0 0 0 0",
            "intr 1 2 3 4",
            "cpu0 1 2 3 4",
            "cpu 1.5 2 3 4",
            "cpu 999999999999999999999999 2 3 4",
        )
        for (input in bad) {
            assertNull(RecentsInfoBarPolicy.parseProcStat(input), "expected null for $input")
        }
    }

    @Test
    fun `cpu load delta computes percentages and rejects bad deltas`() {
        val previous = CpuStatSample(totalTicks = 1000, idleTicks = 850)
        assertEquals(
            75,
            RecentsInfoBarPolicy.cpuLoadPercent(
                previous,
                CpuStatSample(totalTicks = 1200, idleTicks = 900),
            ),
        )
        assertEquals(
            100,
            RecentsInfoBarPolicy.cpuLoadPercent(
                previous,
                CpuStatSample(totalTicks = 1100, idleTicks = 850),
            ),
        )
        assertEquals(
            0,
            RecentsInfoBarPolicy.cpuLoadPercent(
                previous,
                CpuStatSample(totalTicks = 1100, idleTicks = 950),
            ),
        )
        assertEquals(
            67,
            RecentsInfoBarPolicy.cpuLoadPercent(
                CpuStatSample(totalTicks = 10, idleTicks = 5),
                CpuStatSample(totalTicks = 13, idleTicks = 6),
            ),
        )
        assertNull(RecentsInfoBarPolicy.cpuLoadPercent(null, previous))
        assertNull(RecentsInfoBarPolicy.cpuLoadPercent(previous, null))
        assertNull(RecentsInfoBarPolicy.cpuLoadPercent(previous, previous))
        assertNull(
            RecentsInfoBarPolicy.cpuLoadPercent(
                previous,
                CpuStatSample(totalTicks = 900, idleTicks = 700),
            ),
        )
        assertNull(
            RecentsInfoBarPolicy.cpuLoadPercent(
                previous,
                CpuStatSample(totalTicks = 1100, idleTicks = 840),
            ),
        )
        assertNull(
            RecentsInfoBarPolicy.cpuLoadPercent(
                previous,
                CpuStatSample(totalTicks = 1100, idleTicks = 1000),
            ),
        )
        assertEquals(
            50,
            RecentsInfoBarPolicy.cpuLoadPercent(
                RecentsInfoBarPolicy.parseProcStat("cpu 10 0 0 10"),
                RecentsInfoBarPolicy.parseProcStat("cpu 15 0 0 15"),
            ),
        )
        assertNull(
            RecentsInfoBarPolicy.cpuLoadPercent(
                RecentsInfoBarPolicy.parseProcStat("not readable"),
                RecentsInfoBarPolicy.parseProcStat("cpu 15 0 0 15"),
            ),
        )
    }

    @Test
    fun `kgsl gpubusy parser handles readable and malformed nodes`() {
        assertEquals(50, RecentsInfoBarPolicy.parseKgslGpuBusy("500 1000"))
        assertEquals(0, RecentsInfoBarPolicy.parseKgslGpuBusy("0 1000\n"))
        assertEquals(0, RecentsInfoBarPolicy.parseKgslGpuBusy("0 0"))
        assertEquals(100, RecentsInfoBarPolicy.parseKgslGpuBusy("1000 1000"))
        assertEquals(33, RecentsInfoBarPolicy.parseKgslGpuBusy("1 3"))
        assertEquals(100, RecentsInfoBarPolicy.parseKgslGpuBusy("101 100"))
        assertEquals(KgslGpuBusyReading.Idle, RecentsInfoBarPolicy.parseKgslGpuBusyReading("0 0"))
        assertEquals(KgslGpuBusyReading.Unreadable, RecentsInfoBarPolicy.parseKgslGpuBusyReading("1 0"))
        assertEquals(
            18,
            RecentsInfoBarPolicy.parseKgslGpuBusy("  12345\t67890  \n"),
        )
        val bad = listOf(
            null,
            "",
            "   ",
            "123",
            "abc def",
            "0 0x10",
            "1 0",
            "-1 100",
            "1 -2",
            "1 2 3",
            "1.5 2",
            "999999999999999999999999 2",
        )
        for (input in bad) {
            assertNull(RecentsInfoBarPolicy.parseKgslGpuBusy(input), "expected null for $input")
        }
    }
}
