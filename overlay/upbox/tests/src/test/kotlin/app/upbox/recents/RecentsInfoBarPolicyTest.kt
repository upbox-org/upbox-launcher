package app.upbox.recents

import app.upbox.recents.model.RecentsInfoBarPolicy
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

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
}
