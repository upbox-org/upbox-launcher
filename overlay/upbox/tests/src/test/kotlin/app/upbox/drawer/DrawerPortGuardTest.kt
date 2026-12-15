// upbox: guard against porting the rest of Fugueti's drawer code. The gestures task allowed only
// gesture names; this task adds the bottom search bar and therefore allows isSearchBarAtBottom and
// drawerSearchBarAtBottom. Pull to search and the Nova importer stay forbidden.
package app.upbox.drawer

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail

class DrawerPortGuardTest {
    private val allowed = listOf("isSearchBarAtBottom", "drawerSearchBarAtBottom")
    private val forbidden = listOf("PullToSearch", "NovaSettingsImporter")

    @Test
    fun onlyTheBottomSearchBarIsPorted() {
        val root = workRoot()
        val sources = listOf(
            root.resolve("upbox/src"),
            root.resolve("lawnchair/src/app/lawnchair/allapps"),
            root.resolve("src/com/android/launcher3/allapps"),
        )
        val text = sources
            .flatMap { source -> source.walkTopDown().filter { it.isFile }.toList() }
            .filter { it.extension in setOf("java", "kt", "xml") }
            .joinToString("\n") { it.readText() }

        forbidden.forEach { name ->
            assertTrue(!text.contains(name), "forbidden Fugueti drawer code found: $name")
        }
        allowed.forEach { name ->
            if (!text.contains(name)) {
                fail("expected the ported drawer symbol: $name")
            }
        }
    }

    private fun workRoot(): File {
        var current = File(System.getProperty("user.dir")).absoluteFile
        while (current.parentFile != null) {
            // The applied work/ root has both the upstream allapps sources and upbox/src; the
            // overlay's mirrored package directory alone must not stop the search early.
            if (current.resolve("src/com/android/launcher3/allapps").isDirectory &&
                current.resolve("upbox/src").isDirectory
            ) {
                return current
            }
            current = current.parentFile
        }
        fail("could not locate the applied work/ checkout from ${System.getProperty("user.dir")}")
    }
}
