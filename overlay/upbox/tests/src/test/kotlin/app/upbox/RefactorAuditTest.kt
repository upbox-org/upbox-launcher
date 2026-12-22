package app.upbox

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Source guards for behaviour restored after the patch refactor (dc2db13, 68c3bc2).
 * Each test fails on the refactored version and passes on the restored hooks.
 */
class RefactorAuditTest {

    @Test
    fun `customize sheet keeps app tags inside the preference group`() {
        val source = workSource("lawnchair/src/app/lawnchair/override/CustomizeDialog.kt")
        val snippet = "            // upbox: begin - app tags in the customize sheet\n" +
            "            app.upbox.drawer.ui.UpboxAppTagsSection(componentKey)\n" +
            "            // upbox: end\n" +
            "        }"
        assertTrue(
            source.contains(snippet),
            "UpboxAppTagsSection must stay inside the CustomizeDialog PreferenceGroup",
        )
    }

    @Test
    fun `recents dismiss captures focused task ids before async delete`() {
        val source = workSource("quickstep/src/com/android/quickstep/views/RecentsDismissUtils.kt")
        val capture = "val keepTaskIds = keepTaskView?.taskIds?.toSet() ?: emptySet()"
        val captureIndex = source.indexOf(capture)
        assertTrue(captureIndex >= 0, "clearUnlockedRecentTasksGlobally must snapshot keepTaskView.taskIds")
        val asyncIndex = source.indexOf(
            "RecentsModel.INSTANCE.get(recentsView.context).getTasks(RecentsFilterState.EMPTY_FILTER)",
        )
        assertTrue(asyncIndex > captureIndex, "keepTaskIds must be captured before the async getTasks call")
        assertTrue(
            source.contains("if (groupTask.tasks.any { it.key.id in keepTaskIds }) return@forEach"),
            "async callback must filter with the captured keepTaskIds set",
        )
        assertTrue(
            !source.contains("in keepTaskView.taskIds"),
            "async callback must not read mutable TaskView.taskIds after views may be recycled",
        )
    }

    @Test
    fun `overview progress calls icon strip before one handed hook`() {
        val source = workSource("quickstep/src/com/android/quickstep/views/RecentsView.java")
        val info = source.indexOf(
            "RecentsInfoBar.onOverviewProgress(mActionsView, mContentAlpha)",
        )
        val oneHanded = source.indexOf(
            "RecentsOneHanded.onOverviewProgress(this, mContentAlpha)",
        )
        val iconStrip = source.indexOf(
            "RecentsIconStrip.onOverviewProgress(this, mContentAlpha)",
        )
        assertTrue(info >= 0 && oneHanded >= 0 && iconStrip >= 0, "missing overview progress hook")
        assertTrue(
            info < iconStrip && iconStrip < oneHanded,
            "baseline order must be RecentsInfoBar, RecentsIconStrip, RecentsOneHanded",
        )
    }

    @Test
    fun `header applyVerticalMove logs per frame bounds`() {
        val source = workSource("src/com/android/launcher3/allapps/FloatingHeaderView.java")
        val body = functionBody(source, "void\\s+applyVerticalMove\\s*\\(\\s*\\)")
        assertTrue(
            body.contains("DrawerLayoutHooks.logHeaderState(this, \"frame\")"),
            "applyVerticalMove must keep the debug frame bounds trace",
        )
    }

    private fun workSource(relativePath: String): String {
        val file = workRoot().resolve(relativePath)
        assertTrue(file.isFile, "missing ${file.path}")
        return file.readText()
    }

    private fun functionBody(source: String, signatureRegex: String): String {
        val match = Regex(signatureRegex).find(source) ?: fail("missing signature $signatureRegex")
        val open = source.indexOf('{', match.range.last + 1)
        assertTrue(open >= 0, "missing body")
        var depth = 0
        for (i in open until source.length) {
            when (source[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return source.substring(open, i + 1)
                }
            }
        }
        fail("unbalanced body")
    }

    private fun workRoot(): File {
        var current = File(System.getProperty("user.dir")).absoluteFile
        while (current.parentFile != null) {
            if (current.resolve("upbox/src").isDirectory &&
                current.resolve("quickstep/src/com/android/quickstep").isDirectory
            ) {
                return current
            }
            current = current.parentFile
        }
        fail("could not locate the applied work/ checkout from ${System.getProperty("user.dir")}")
    }
}
