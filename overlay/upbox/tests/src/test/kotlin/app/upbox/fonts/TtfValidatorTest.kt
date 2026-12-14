package app.upbox.fonts

import app.upbox.fonts.model.TtfValidator
import java.io.File
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class TtfValidatorTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun file(bytes: ByteArray): File =
        temporaryFolder.newFile().apply { writeBytes(bytes) }

    @Test
    fun acceptsStructuralTrueTypeFile() {
        assertTrue(TtfValidator.isValid(file(TestFonts.ttf())))
    }

    @Test
    fun rejectsTruncatedFile() {
        assertFalse(TtfValidator.isValid(file(TestFonts.ttf().copyOf(10))))
    }

    @Test
    fun rejectsWrongSfntVersion() {
        assertFalse(TtfValidator.isValid(file(TestFonts.ttf(version = 0xDEADBEEF.toInt()))))
    }

    @Test
    fun rejectsBrokenHeadMagic() {
        assertFalse(TtfValidator.isValid(file(TestFonts.ttf(headMagic = 0))))
    }

    @Test
    fun rejectsTableBeyondEndOfFile() {
        val corrupt = TestFonts.corruptTableOffset(TestFonts.ttf())
        assertFalse(TtfValidator.isValid(file(corrupt)))
    }

    @Test
    fun rejectsFileWithoutGlyphOutlines() {
        val tables = listOf(
            "cmap" to 12,
            "head" to 54,
            "hhea" to 36,
            "hmtx" to 4,
            "maxp" to 6,
            "name" to 8,
            "post" to 32,
        )
        assertFalse(TtfValidator.isValid(file(TestFonts.ttf(tables = tables))))
    }

    @Test
    fun rejectsEmptyAndMissingFiles() {
        assertFalse(TtfValidator.isValid(File(temporaryFolder.root, "missing.ttf")))
        assertFalse(TtfValidator.isValid(file(ByteArray(0))))
    }
}
