// upbox: JVM tests for the app tag model.
package app.upbox.drawer

import app.upbox.drawer.model.DrawerTagCatalog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DrawerTagsTest {
    private val personalBank = "com.example.bank/.MainActivity#0"
    private val workBank = "com.example.bank/.MainActivity#10"
    private val tools = "com.example.tools/.MainActivity#0"

    @Test
    fun anAppCanHaveAnyNumberOfTagsAndWorkAppsKeepTheirSerial() {
        var catalog = DrawerTagCatalog()
        catalog = catalog.addTagToApp(personalBank, "bank")
        catalog = catalog.addTagToApp(personalBank, " Finance ")
        catalog = catalog.addTagToApp(personalBank, "#finance")
        catalog = catalog.addTagToApp(workBank, "work-bank")
        catalog = catalog.addTagToApp(tools, "tools")

        assertEquals(setOf("bank", "finance"), catalog.tagsFor(personalBank))
        assertEquals(setOf("work-bank"), catalog.tagsFor(workBank))
        assertEquals(setOf("tools"), catalog.tagsFor(tools))
        assertEquals(listOf("bank", "finance", "work-bank", "tools"), catalog.tags)
        assertEquals(1, catalog.appCount("bank"))
        assertEquals(listOf(workBank), catalog.appsWithTag("work-bank"))
    }

    @Test
    fun removingTheLastTagDropsTheEmptyAssignment() {
        val catalog = DrawerTagCatalog()
            .addTagToApp(personalBank, "bank")
            .removeTagFromApp(personalBank, "bank")

        assertTrue(catalog.tagsFor(personalBank).isEmpty())
        assertFalse(catalog.assignments.containsKey(personalBank))
        // The tag definition stays available for tabs and reuse until explicitly deleted.
        assertEquals(listOf("bank"), catalog.tags)
    }

    @Test
    fun renameMovesAllAssignmentsIncludingWorkProfileApps() {
        val catalog = DrawerTagCatalog()
            .addTagToApp(personalBank, "bank")
            .addTagToApp(workBank, "bank")
            .addTagToApp(personalBank, "finance")
            .renameTag("bank", "Money")

        assertEquals(setOf("money", "finance"), catalog.tagsFor(personalBank))
        assertEquals(setOf("money"), catalog.tagsFor(workBank))
        assertEquals(listOf("money", "finance"), catalog.tags)
        assertTrue("bank" !in catalog.tags)
    }

    @Test
    fun deleteRemovesTagFromEveryAppAndCatalog() {
        val catalog = DrawerTagCatalog()
            .addTagToApp(personalBank, "bank")
            .addTagToApp(workBank, "bank")
            .addTagToApp(tools, "bank")
            .addTagToApp(tools, "tools")
            .deleteTag("bank")

        assertEquals(setOf("tools"), catalog.tagsFor(tools))
        assertTrue(catalog.tagsFor(personalBank).isEmpty())
        assertTrue(catalog.tagsFor(workBank).isEmpty())
        assertFalse("bank" in catalog.tags)
    }

    @Test
    fun mergeCombinesAssignmentsAndRemovesSource() {
        val catalog = DrawerTagCatalog()
            .addTagToApp(personalBank, "bank")
            .addTagToApp(workBank, "work-bank")
            .addTagToApp(tools, "finance")
            .mergeTag("bank", "finance")

        assertEquals(setOf("finance"), catalog.tagsFor(personalBank))
        assertEquals(setOf("work-bank"), catalog.tagsFor(workBank))
        assertEquals(setOf("finance"), catalog.tagsFor(tools))
        assertEquals(listOf("work-bank", "finance"), catalog.tags)
        assertEquals(2, catalog.appCount("finance"))
    }

    @Test
    fun mergeIntoAnExistingTagKeepsOtherTagsOfTheApp() {
        val catalog = DrawerTagCatalog()
            .addTagToApp(personalBank, "bank")
            .addTagToApp(personalBank, "finance")
            .addTagToApp(personalBank, "tools")
            .mergeTag("bank", "finance")

        assertEquals(setOf("finance", "tools"), catalog.tagsFor(personalBank))
    }

    @Test
    fun jsonRoundTripKeepsTagsAndWorkProfileAssignments() {
        val catalog = DrawerTagCatalog()
            .addTagToApp(personalBank, "bank")
            .addTagToApp(workBank, "work-bank")
            .addTagToApp(tools, "tools")

        val restored = DrawerTagCatalog.fromJson(catalog.toJson())

        assertEquals(catalog, restored)
    }

    @Test
    fun malformedJsonFallsBackToNoTags() {
        assertEquals(DrawerTagCatalog(), DrawerTagCatalog.fromJson("{not json"))
        assertEquals(DrawerTagCatalog(), DrawerTagCatalog.fromJson(null))
    }
}
