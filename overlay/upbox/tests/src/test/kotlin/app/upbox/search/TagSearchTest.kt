// upbox: JVM tests for app tag search matching.
package app.upbox.search

import app.upbox.drawer.model.DrawerTagCatalog
import app.upbox.search.model.TagSearch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TagSearchTest {
    private val personalBank = "com.example.bank/.Main#0"
    private val workBank = "com.example.bank/.Main#10"
    private val notes = "com.example.notes/.Main#0"

    private fun catalog(): DrawerTagCatalog =
        DrawerTagCatalog()
            .addTagToApp(personalBank, "bank")
            .addTagToApp(workBank, "work bank")
            .addTagToApp(personalBank, "finance")
            .addTagToApp(notes, "notes")

    @Test
    fun exactAndPartialTagQueriesFindAssignedApps() {
        val catalog = catalog()
        assertEquals(listOf("bank", "work bank"), TagSearch.matchingTags(catalog, "bank"))
        assertEquals(setOf(personalBank, workBank), TagSearch.matchingAppKeys(catalog, "bank"))
        assertEquals(setOf(personalBank), TagSearch.matchingAppKeys(catalog, "fin"))
        assertEquals(setOf(notes), TagSearch.matchingAppKeys(catalog, "#Notes"))
    }

    @Test
    fun exactTagIsOrderedBeforeLongerMatches() {
        val catalog = DrawerTagCatalog()
            .addTagToApp(personalBank, "banking")
            .addTagToApp(workBank, "bank")
        assertEquals(listOf("bank", "banking"), TagSearch.matchingTags(catalog, "bank"))
        assertEquals(setOf(personalBank, workBank), TagSearch.matchingAppKeys(catalog, "bank"))
    }

    @Test
    fun multiWordTagMatchesWhenAllQueryWordsAreTagPrefixes() {
        val catalog = catalog()
        assertEquals(listOf("work bank"), TagSearch.matchingTags(catalog, "work b"))
        assertEquals(setOf(workBank), TagSearch.matchingAppKeys(catalog, "work b"))
        // Work-profile serial stays separate from the personal copy.
        assertEquals(setOf(workBank), TagSearch.matchingAppKeys(catalog, "work"))
    }

    @Test
    fun blankUnknownAndUnassignedTagsMatchNothing() {
        val catalog = catalog().deleteTag("notes")
        assertTrue(TagSearch.matchingAppKeys(catalog, "   ").isEmpty())
        assertTrue(TagSearch.matchingAppKeys(catalog, "unknown").isEmpty())
        assertTrue(TagSearch.matchingAppKeys(catalog, "notes").isEmpty())
    }
}
