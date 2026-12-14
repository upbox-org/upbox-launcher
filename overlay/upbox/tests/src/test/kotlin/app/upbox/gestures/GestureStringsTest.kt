/*
 * upbox-launcher. Ported gesture strings keep Fugueti's English texts and gain a German
 * translation in upbox/res, never in Lawnchair's own strings files.
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.upbox.gestures

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class GestureStringsTest {

    private fun readStrings(path: String): Map<String, String> {
        val file = File(path)
        assertTrue(file.isFile, "missing $path")
        val text = file.readText()
        return Regex("""<string name="([^"]+)">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(text)
            .associate { it.groupValues[1] to it.groupValues[2] }
            .filterKeys { it.startsWith("fg_") }
    }

    private val english by lazy { readStrings("../res/values/strings.xml") }
    private val german by lazy { readStrings("../res/values-de/strings.xml") }

    /** Strings that are the same in both languages: placeholders and symbols only. */
    private val languageNeutral = setOf("fg_action_open_intent_config", "fg_test_pad_result", "fg_intent_label")

    @Test
    fun everyGestureStringHasAGermanTranslation() {
        assertTrue(english.size > 40, "expected the full gesture string set, got ${english.size}")
        assertEquals(english.keys, german.keys)
    }

    @Test
    fun germanStringsAreActuallyTranslated() {
        for ((name, value) in english) {
            if (name in languageNeutral) continue
            assertNotEquals(value, german.getValue(name), "$name is still English")
        }
    }

    @Test
    fun allThirteenGesturesAreGrouped() {
        assertEquals(13, app.upbox.gestures.engine.GestureKind.entries.size)
        val multiTouch = app.upbox.gestures.engine.GestureKind.entries.filter { it.isMultiTouch }
        assertEquals(6, multiTouch.size)
        assertTrue(multiTouch.all { it.fingers == 2 })
    }
}
