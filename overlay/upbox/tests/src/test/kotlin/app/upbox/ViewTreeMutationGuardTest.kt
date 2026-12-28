package app.upbox

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Source guard for the whole attach-time view-tree mutation bug class.
 *
 * Mutating a ViewGroup's child list (or adding attach-state listeners) while
 * onViewAttachedToWindow, onAttachedToWindow, onLayout, onMeasure or a dispatch
 * callback is running can shift an active child iteration and skip attaching
 * sibling views. Every such mutation must be deferred with post and guarded by
 * isAttachedToWindow. Sorting the Recents cards moves children as well, so
 * bringChildToFront and arrangeCards follow the same rule. So does
 * notifyDataSetChanged: a running layout pass drops the request for the next one,
 * and the list keeps cards in their old size.
 */
class ViewTreeMutationGuardTest {
    private val mutationCall = Regex(
        """\b(addView|addViewInLayout|removeView|removeViewInLayout|removeAllViews|removeAllViewsInLayout|addOnAttachStateChangeListener|bringChildToFront|arrangeCards|notifyDataSetChanged)\s*\(""",
    )

    @Test
    fun `overlay attach and dispatch callbacks defer view tree mutations with post`() {
        val sources = workRoot().resolve("upbox/src")
            .walkTopDown()
            .filter { it.isFile && it.extension in setOf("kt", "java") }
            .sortedBy { it.path }
            .toList()
        assertTrue(sources.isNotEmpty(), "no overlay sources found under ${sources.firstOrNull()?.parent}")

        val violations = sources.flatMap { file ->
            findViolations(file.readText()).map { violation ->
                "${file.relativeTo(workRoot()).path}:${violation.line}: " +
                    "${violation.method} calls ${violation.call} without post"
            }
        }
        assertTrue(
            violations.isEmpty(),
            "view tree mutation inside attach/layout/dispatch callback:\n" +
                violations.joinToString("\n"),
        )
    }

    @Test
    fun `guard detects direct mutation and allows post-wrapped mutation`() {
        val direct = """
            override fun onViewAttachedToWindow(v: View) {
                parent.addView(child)
            }
        """.trimIndent()
        val wrapped = """
            override fun onViewAttachedToWindow(v: View) {
                v.post { if (v.isAttachedToWindow) parent.addView(child) }
            }
        """.trimIndent()

        assertTrue(findViolations(direct).size == 1, "direct addView must be reported")
        assertTrue(findViolations(wrapped).isEmpty(), "post-wrapped addView must be allowed")
    }

    @Test
    fun `guard detects cards that are sorted in layout, attach and draw callbacks`() {
        for (callback in listOf("onLayout", "onAttachedToWindow", "onDraw", "dispatchDraw")) {
            val direct = """
                override fun $callback(view: View) {
                    arrangeCards(view)
                }
            """.trimIndent()
            assertTrue(findViolations(direct).size == 1, "$callback must not sort the cards")
        }
    }

    @Test
    fun `guard detects a list that is rebuilt within its own layout listener`() {
        val direct = """
            private fun onLayoutMetricsMaybeChanged() {
                overlayAdapter.notifyDataSetChanged()
            }
        """.trimIndent()
        val wrapped = """
            private fun onLayoutMetricsMaybeChanged() {
                post { overlayAdapter.notifyDataSetChanged() }
            }
        """.trimIndent()

        assertTrue(findViolations(direct).size == 1, "a direct rebuild must be reported")
        assertTrue(findViolations(wrapped).isEmpty(), "a posted rebuild must be allowed")
    }

    @Test
    fun `the Recents cards wait for the end of a layout pass`() {
        val overlay = workRoot().resolve("upbox/src/app/upbox/recents/RecentsAltModeOverlay.kt")
        val code = maskCommentsAndStrings(overlay.readText())
        val moves = Regex("""cardOrder\.arrange\(""").findAll(code).map { it.range.first }.toList()
        assertTrue(moves.size == 1, "the cards must move in one place only, found ${moves.size}")
        val method = code.lastIndexOf("private fun arrangeCards(", moves.single())
        assertTrue(method >= 0, "arrangeCards must be that place")
        assertTrue(
            "view.isInLayout" in code.substring(method, moves.single()),
            "arrangeCards must check for a running layout pass first",
        )
    }

    private data class Violation(
        val method: String,
        val call: String,
        val line: Int,
    )

    private fun findViolations(source: String): List<Violation> {
        val code = maskCommentsAndStrings(source)
        val callbacks = findCallbackBodies(code)
        val violations = ArrayList<Violation>()
        for (callback in callbacks) {
            for (match in mutationCall.findAll(callback.body)) {
                val offsetInBody = match.range.first
                if (isInsidePost(callback.body, offsetInBody)) continue
                val absoluteOffset = callback.bodyStart + offsetInBody
                val line = code.substring(0, absoluteOffset).count { it == '\n' } + 1
                violations += Violation(
                    method = callback.name,
                    call = match.groupValues[1],
                    line = line,
                )
            }
        }
        return violations
    }

    private data class CallbackBody(
        val name: String,
        val body: String,
        val bodyStart: Int,
    )

    private val callbackNames = setOf(
        "onViewAttachedToWindow",
        "onAttachedToWindow",
        "onDetachedFromWindow",
        "onLayout",
        "onLayoutMetricsMaybeChanged",
        "onMeasure",
        "onDraw",
    )

    private fun isCallbackName(name: String): Boolean =
        name in callbackNames || name.startsWith("dispatch")

    private fun findCallbackBodies(code: String): List<CallbackBody> {
        val result = ArrayList<CallbackBody>()
        val methodHead = Regex("""\b(?:fun\s+|void\s+)([A-Za-z_][A-Za-z0-9_]*)\s*\(""")
        for (match in methodHead.findAll(code)) {
            val name = match.groupValues[1]
            if (!isCallbackName(name)) continue
            val openParen = code.indexOf('(', match.range.first + match.value.length - 1)
            val closeParen = matchingDelimiter(code, openParen, '(', ')') ?: continue
            var cursor = closeParen + 1
            // Skip whitespace and an optional Kotlin return type or Java throws clause.
            while (cursor < code.length && code[cursor] != '{' && code[cursor] != '=' && code[cursor] != ';') {
                cursor++
            }
            if (cursor >= code.length || code[cursor] != '{') continue
            val closeBrace = matchingDelimiter(code, cursor, '{', '}') ?: continue
            result += CallbackBody(
                name = name,
                body = code.substring(cursor + 1, closeBrace),
                bodyStart = cursor + 1,
            )
        }
        return result
    }

    private fun matchingDelimiter(
        code: String,
        openIndex: Int,
        open: Char,
        close: Char,
    ): Int? {
        if (openIndex < 0 || openIndex >= code.length || code[openIndex] != open) return null
        var depth = 0
        for (index in openIndex until code.length) {
            when (code[index]) {
                open -> depth++
                close -> {
                    depth--
                    if (depth == 0) return index
                }
            }
        }
        return null
    }

    private fun isInsidePost(body: String, callOffset: Int): Boolean {
        val postCall = Regex("""\bpost\s*(\{|\()""")
        for (match in postCall.findAll(body)) {
            val marker = match.groupValues[1]
            val markerOffset = body.indexOf(marker, match.range.first)
            if (markerOffset < 0) continue
            val end = when (marker) {
                "{" -> matchingDelimiter(body, markerOffset, '{', '}') ?: continue
                "(" -> matchingDelimiter(body, markerOffset, '(', ')') ?: continue
                else -> continue
            }
            if (callOffset in markerOffset..end) return true
        }
        return false
    }

    /** Replaces comments and string/char literals with spaces while preserving offsets. */
    private fun maskCommentsAndStrings(source: String): String {
        val out = StringBuilder(source.length)
        var index = 0
        var inBlockComment = false
        var inLineComment = false
        var stringQuote: Char? = null
        var tripleQuote = false
        while (index < source.length) {
            val c = source[index]
            val next = source.getOrNull(index + 1)
            if (inBlockComment) {
                if (c == '*' && next == '/') {
                    out.append("  ")
                    index += 2
                    inBlockComment = false
                } else {
                    out.append(if (c == '\n') '\n' else ' ')
                    index++
                }
                continue
            }
            if (inLineComment) {
                if (c == '\n') {
                    out.append('\n')
                    inLineComment = false
                } else {
                    out.append(' ')
                }
                index++
                continue
            }
            val quote = stringQuote
            if (quote != null) {
                if (tripleQuote && c == quote && next == quote &&
                    source.getOrNull(index + 2) == quote
                ) {
                    out.append("   ")
                    index += 3
                    stringQuote = null
                    tripleQuote = false
                } else if (!tripleQuote && c == '\\' && next != null) {
                    out.append(if (c == '\n') '\n' else ' ')
                    out.append(if (next == '\n') '\n' else ' ')
                    index += 2
                } else if (!tripleQuote && c == quote) {
                    out.append(' ')
                    stringQuote = null
                    index++
                } else {
                    out.append(if (c == '\n') '\n' else ' ')
                    index++
                }
                continue
            }
            when {
                c == '/' && next == '*' -> {
                    out.append("  ")
                    index += 2
                    inBlockComment = true
                }
                c == '/' && next == '/' -> {
                    out.append("  ")
                    index += 2
                    inLineComment = true
                }
                c == '"' && next == '"' && source.getOrNull(index + 2) == '"' -> {
                    out.append("   ")
                    index += 3
                    stringQuote = '"'
                    tripleQuote = true
                }
                c == '"' || c == '\'' -> {
                    out.append(' ')
                    index++
                    stringQuote = c
                    tripleQuote = false
                }
                else -> {
                    out.append(c)
                    index++
                }
            }
        }
        return out.toString()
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
