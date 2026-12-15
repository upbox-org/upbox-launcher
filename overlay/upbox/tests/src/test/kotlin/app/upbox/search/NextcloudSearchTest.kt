// upbox: JVM tests for Nextcloud Login Flow v2 and OCS unified search parsing.
package app.upbox.search

import app.upbox.search.model.NextcloudJson
import app.upbox.search.model.NextcloudUrls
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NextcloudSearchTest {
    private fun fixture(name: String): String =
        javaClass.getResourceAsStream("/nextcloud/$name")!!.use { it.readBytes().decodeToString() }

    @Test
    fun normalizesSelfHostedServerUrls() {
        assertEquals("https://cloud.example.test", NextcloudUrls.normalizeServer(" cloud.example.test/ "))
        assertEquals("https://cloud.example.test", NextcloudUrls.normalizeServer("https://cloud.example.test/"))
        assertEquals("http://10.0.2.2:18080", NextcloudUrls.normalizeServer("http://10.0.2.2:18080"))
        assertEquals(
            "https://cloud.example.test/nextcloud",
            NextcloudUrls.normalizeServer("https://cloud.example.test/nextcloud/"),
        )
        assertNull(NextcloudUrls.normalizeServer(""))
        assertNull(NextcloudUrls.normalizeServer("ftp://cloud.example.test"))
        assertNull(NextcloudUrls.normalizeServer("https://user:pass@cloud.example.test"))
        assertNull(NextcloudUrls.normalizeServer("https://cloud.example.test/?token=1"))
    }

    @Test
    fun buildsLoginFlowAndSearchUrls() {
        assertEquals(
            "https://cloud.example.test/index.php/login/v2",
            NextcloudUrls.loginFlowStartUrl("https://cloud.example.test/"),
        )
        assertEquals(
            "https://cloud.example.test/ocs/v2.php/search/providers/files/search" +
                "?term=quarterly%20report&from=0&limit=5&format=json",
            NextcloudUrls.searchFilesUrl(
                "https://cloud.example.test",
                "quarterly report",
                5,
            ),
        )
        assertNull(NextcloudUrls.searchFilesUrl("", "report", 5))
    }

    @Test
    fun parsesLoginFlowStartAndResult() {
        val start = assertNotNull(
            NextcloudJson.parseLoginFlowStart(
                """{"poll":{"token":"abc123","endpoint":"https://cloud.example.test/login/v2/poll"},"login":"https://cloud.example.test/login/v2/flow/abc123"}""",
            ),
        )
        assertEquals("https://cloud.example.test/login/v2/flow/abc123", start.loginUrl)
        assertEquals("abc123", start.pollToken)
        assertEquals("https://cloud.example.test/login/v2/poll", start.pollEndpoint)
        assertNull(NextcloudJson.parseLoginFlowStart("""{"poll":{}}"""))

        val credentials = assertNotNull(
            NextcloudJson.parseLoginFlowResult(
                """{"server":"https://cloud.example.test/","loginName":"alice","appPassword":"app-password-123"}""",
                "https://fallback.example.test",
            ),
        )
        assertEquals("https://cloud.example.test", credentials.server)
        assertEquals("alice", credentials.loginName)
        assertEquals("app-password-123", credentials.appPassword)

        val fallback = assertNotNull(
            NextcloudJson.parseLoginFlowResult(
                """{"loginName":"alice","appPassword":"app-password-123"}""",
                "https://fallback.example.test/",
            ),
        )
        assertEquals("https://fallback.example.test", fallback.server)
        assertNull(NextcloudJson.parseLoginFlowResult("""{"loginName":"alice"}"""))
    }

    @Test
    fun parsesRecordedOcsFilesSearchFixture() {
        val entries = NextcloudJson.parseSearchResponse(fixture("ocs_files_search.json"))
        assertEquals(2, entries.size)
        val first = entries[0]
        assertEquals("4821", first.id)
        assertEquals("quarterly-report.pdf", first.title)
        assertEquals("/Reports", first.subline)
        assertEquals("https://cloud.example.test/index.php/f/4821", first.resourceUrl)
        assertEquals("Reports/quarterly-report.pdf", first.path)
        assertEquals("meeting-notes.txt", entries[1].title)
        assertEquals("4822", entries[1].id)
    }

    @Test
    fun rejectsOcsErrorsAndMalformedResponses() {
        assertTrue(NextcloudJson.parseSearchResponse("").isEmpty())
        assertTrue(NextcloudJson.parseSearchResponse("{not json").isEmpty())
        assertTrue(
            NextcloudJson.parseSearchResponse(
                """{"ocs":{"meta":{"status":"failure","statuscode":403},"data":{"entries":[{"title":"x","resourceUrl":"https://x"}]}}}""",
            ).isEmpty(),
        )
        assertTrue(
            NextcloudJson.parseSearchResponse(
                """{"ocs":{"meta":{"statuscode":200},"data":{"entries":[{"title":"no url"}]}}}""",
            ).isEmpty(),
        )
    }
}
