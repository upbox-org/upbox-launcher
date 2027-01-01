package app.upbox.recents

import app.upbox.recents.model.RecentsQueryItem
import app.upbox.recents.model.RecentsQueryPolicy
import app.upbox.recents.model.RecentsSortOrder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecentsQueryPolicyTest {

    private val items = listOf(
        RecentsQueryItem(1, "Maps", "com.google.maps", isLocked = false, recencyRank = 0),
        RecentsQueryItem(2, "alpha", "com.example.alpha", isLocked = true, recencyRank = 1),
        RecentsQueryItem(3, "Beta", "org.example.beta", isLocked = false, recencyRank = 2),
        RecentsQueryItem(4, "Camera", "com.vendor.camera", isLocked = true, recencyRank = 3),
        RecentsQueryItem(5, "alpha", "com.other.alpha", isLocked = false, recencyRank = 4),
    )

    @Test
    fun `filter matches label and package case-insensitively and ignores blank queries`() {
        assertEquals(items, RecentsQueryPolicy.filter(items, ""))
        assertEquals(items, RecentsQueryPolicy.filter(items, "   "))
        assertEquals(
            listOf(2, 5),
            RecentsQueryPolicy.filter(items, "ALPHA").map { it.taskId },
        )
        assertEquals(
            listOf(4),
            RecentsQueryPolicy.filter(items, "  Vendor.CAMERA ").map { it.taskId },
        )
        assertEquals(
            listOf(1),
            RecentsQueryPolicy.filter(items, "maps").map { it.taskId },
        )
        assertTrue(RecentsQueryPolicy.filter(items, "missing").isEmpty())
        assertTrue(RecentsQueryPolicy.matches(items[1], " example "))
        assertFalse(RecentsQueryPolicy.matches(items[1], "beta"))
    }

    @Test
    fun `recent sort preserves recency rank and input order for ties`() {
        val tied = listOf(
            RecentsQueryItem(10, "Ten", "pkg.ten", recencyRank = 1),
            RecentsQueryItem(11, "Eleven", "pkg.eleven", recencyRank = 1),
            RecentsQueryItem(12, "Twelve", "pkg.twelve", recencyRank = 0),
        )
        assertEquals(
            listOf(12, 10, 11),
            RecentsQueryPolicy.sort(tied, RecentsSortOrder.RECENT).map { it.taskId },
        )
        assertEquals(
            listOf(1, 2, 3, 4, 5),
            RecentsQueryPolicy.sort(items, RecentsSortOrder.RECENT).map { it.taskId },
        )
        assertEquals(
            listOf(5, 4, 3, 2, 1),
            RecentsQueryPolicy.sort(items, RecentsSortOrder.OLDEST_FIRST).map { it.taskId },
        )
        assertEquals(
            listOf(11, 10, 12),
            RecentsQueryPolicy.sort(tied, RecentsSortOrder.OLDEST_FIRST).map { it.taskId },
        )
    }

    @Test
    fun `alpha sort is case-insensitive and deterministic with recency ties`() {
        assertEquals(
            listOf(2, 5, 3, 4, 1),
            RecentsQueryPolicy.sort(items, RecentsSortOrder.ALPHA_ASC).map { it.taskId },
        )
        val repeated = listOf(
            RecentsQueryItem(9, "same", "b.pkg", recencyRank = 2),
            RecentsQueryItem(8, "SAME", "a.pkg", recencyRank = 1),
            RecentsQueryItem(7, "same", "a.pkg", recencyRank = 0),
        )
        assertEquals(
            listOf(7, 8, 9),
            RecentsQueryPolicy.sort(repeated, RecentsSortOrder.ALPHA_ASC).map { it.taskId },
        )
        // From Z to A only the names turn around, not the apps with the same name.
        assertEquals(
            listOf(1, 4, 3, 2, 5),
            RecentsQueryPolicy.sort(items, RecentsSortOrder.ALPHA_DESC).map { it.taskId },
        )
        assertEquals(
            listOf(7, 8, 9),
            RecentsQueryPolicy.sort(repeated, RecentsSortOrder.ALPHA_DESC).map { it.taskId },
        )
    }

    @Test
    fun `alpha sort keeps umlauts and accents next to their base letter`() {
        val german = listOf("YouTube", "Übersetzer", "Uhr", "Öffi", "Notizen", "Éditeur", "Fotos")
            .mapIndexed { rank, label -> RecentsQueryItem(rank, label, "pkg.$rank", recencyRank = rank) }
        assertEquals(
            listOf("Éditeur", "Fotos", "Notizen", "Öffi", "Übersetzer", "Uhr", "YouTube"),
            RecentsQueryPolicy.sort(german, RecentsSortOrder.ALPHA_ASC).map { it.label },
        )
        assertEquals(
            listOf("YouTube", "Uhr", "Übersetzer", "Öffi", "Notizen", "Fotos", "Éditeur"),
            RecentsQueryPolicy.sort(german, RecentsSortOrder.ALPHA_DESC).map { it.label },
        )
    }

    @Test
    fun `locked first keeps locked tasks ahead and recency as tie breaker`() {
        assertEquals(
            listOf(2, 4, 1, 3, 5),
            RecentsQueryPolicy.sort(items, RecentsSortOrder.LOCKED_FIRST).map { it.taskId },
        )
        val tied = listOf(
            RecentsQueryItem(20, "Locked old", "pkg.old", isLocked = true, recencyRank = 2),
            RecentsQueryItem(21, "Unlocked new", "pkg.new", isLocked = false, recencyRank = 0),
            RecentsQueryItem(22, "Locked new", "pkg.ln", isLocked = true, recencyRank = 1),
            RecentsQueryItem(23, "Unlocked old", "pkg.uo", isLocked = false, recencyRank = 3),
        )
        assertEquals(
            listOf(22, 20, 21, 23),
            RecentsQueryPolicy.sort(tied, RecentsSortOrder.LOCKED_FIRST).map { it.taskId },
        )
        assertEquals(
            listOf(21, 23, 22, 20),
            RecentsQueryPolicy.sort(tied, RecentsSortOrder.LOCKED_LAST).map { it.taskId },
        )
    }

    @Test
    fun `query combines filtering and deterministic sorting`() {
        assertEquals(
            listOf(2, 5),
            RecentsQueryPolicy.query(items, "alpha", RecentsSortOrder.LOCKED_FIRST)
                .map { it.taskId },
        )
        assertEquals(
            listOf(2, 5),
            RecentsQueryPolicy.query(items, "alpha", RecentsSortOrder.ALPHA_ASC)
                .map { it.taskId },
        )
        assertEquals(
            listOf(1, 2, 3, 4, 5),
            RecentsQueryPolicy.query(items, "", RecentsSortOrder.RECENT).map { it.taskId },
        )
    }
}
