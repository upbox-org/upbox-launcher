package app.upbox

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Source guard for Parcelables that SystemUI sends by class name. Every class of the shared Shell
 * library that the launcher reads this way needs a keep rule and a place in
 * scripts/check-r8-names.py, which looks into the finished APK.
 */
class ParcelableNamesGuardTest {
    private val work = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { it.resolve("wmshell/shared/src").isDirectory }
    private val shared = work.resolve("wmshell/shared/src")

    private fun sources(root: File) =
        root.walk().filter { it.isFile && it.extension in setOf("java", "kt") }

    private fun packageOf(source: String) =
        Regex("""^package ([\w.]+)""", RegexOption.MULTILINE).find(source)!!.groupValues[1]

    private val sharedClasses = sources(shared)
        .map { packageOf(it.readText()) + "." + it.nameWithoutExtension }.toSet()

    /** The full name of [type] in [source]: imported, or from the same package. */
    private fun fullName(source: String, type: String) =
        Regex("""^import ([\w.]+\.$type)\b""", RegexOption.MULTILINE).find(source)?.groupValues?.get(1)
            ?: (packageOf(source) + "." + type)

    /** The text between the bracket at [open] and the one that closes it. */
    private fun arguments(source: String, open: Int): String {
        var depth = 0
        for (index in open until source.length) {
            when (source[index]) {
                '(' -> depth++
                ')' -> if (--depth == 0) return source.substring(open, index)
            }
        }
        return ""
    }

    private val readByName: Set<String> = run {
        val call = Regex("""\b(?:read|get)Parcelable\w*\(""")
        val type = Regex("""\b(\w+)(?:::class\.java|\.class)\b""")
        (sources(shared) + sources(work.resolve("quickstep/src")))
            .map { it.readText() }
            .flatMap { source ->
                call.findAll(source)
                    .flatMap { type.findAll(arguments(source, it.range.last)) }
                    .map { fullName(source, it.groupValues[1]) }
            }
            .filter { it in sharedClasses }
            .toSortedSet()
    }

    @Test
    fun `the search finds the classes known to crash`() {
        val names = readByName.map { it.substringAfterLast('.') }
        assertTrue("SplitBounds" in names, "found only $names")
        assertTrue("BubbleBarUpdate" in names, "found only $names")
        assertTrue("RemovedBubble" in names, "found only $names")
    }

    @Test
    fun `every class read by name has a keep rule and nothing else has one`() {
        val rules = Regex("""^-keep class (\S+) \{ public static final \*\* CREATOR; \}$""", RegexOption.MULTILINE)
            .findAll(work.resolve("upbox/proguard-upbox.pro").readText())
            .map { it.groupValues[1] }.toSortedSet()
        assertEquals(readByName.toList(), rules.toList())
    }

    @Test
    fun `the APK check covers the same classes`() {
        val script = work.resolveSibling("scripts/check-r8-names.py").readText()
        val listed = Regex("""SHARED \+ "([\w.]+)":""").findAll(script)
            .map { "com.android.wm.shell.shared." + it.groupValues[1] }.toSortedSet()
        assertEquals(readByName.toList(), listed.toList())
    }

    @Test
    fun `the release build uses the keep rules`() {
        val gradle = work.resolve("upbox/build.gradle").readText()
        assertTrue(Regex("""release\s*\{\s*proguardFiles 'upbox/proguard-upbox\.pro'""").containsMatchIn(gradle))
    }
}
