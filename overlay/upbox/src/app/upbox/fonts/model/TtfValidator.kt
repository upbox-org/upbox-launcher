package app.upbox.fonts.model

import java.io.File
import java.io.RandomAccessFile

/**
 * Structural check for a TrueType/OpenType font file.
 *
 * Android's Typeface loader is the final authority (the downloader additionally
 * loads every accepted file with Typeface), but a file with a broken sfnt
 * header, a truncated table directory or a head table without its magic number
 * is rejected here before it reaches the platform. This keeps a truncated
 * download from being treated as a cache hit.
 */
object TtfValidator {

    private const val SFNT_TRUETYPE = 0x00010000
    private const val SFNT_TRUE = 0x74727565 // 'true'
    private const val SFNT_OTTO = 0x4F54544F // 'OTTO'
    private const val HEAD_MAGIC = 0x5F0F3CF5

    private val requiredTables = setOf("cmap", "head", "hhea", "hmtx", "maxp", "name", "post")

    fun isValid(file: File): Boolean {
        if (!file.isFile || file.length() < 12) return false
        return runCatching { parse(file) }.getOrDefault(false)
    }

    private fun parse(file: File): Boolean {
        RandomAccessFile(file, "r").use { raf ->
            val length = raf.length()
            val version = raf.readInt()
            if (version != SFNT_TRUETYPE && version != SFNT_TRUE && version != SFNT_OTTO) {
                return false
            }
            val numTables = raf.readUnsignedShort()
            if (numTables !in 1..512) return false
            // searchRange, entrySelector and rangeShift follow numTables.
            raf.seek(12)
            val directoryEnd = 12L + numTables * 16L
            if (directoryEnd > length) return false

            val tables = HashMap<String, LongArray>(numTables)
            repeat(numTables) {
                val tag = readTag(raf) ?: return false
                raf.readInt() // checksum
                val offset = raf.readInt().toLong() and 0xFFFFFFFFL
                val tableLength = raf.readInt().toLong() and 0xFFFFFFFFL
                if (tableLength == 0L || offset + tableLength > length) return false
                tables[tag] = longArrayOf(offset, tableLength)
            }

            if (!tables.keys.containsAll(requiredTables)) return false
            val hasTrueTypeOutlines = tables.containsKey("glyf") && tables.containsKey("loca")
            val hasCffOutlines = tables.containsKey("CFF ")
            if (!hasTrueTypeOutlines && !hasCffOutlines) return false

            val head = tables["head"] ?: return false
            if (head[1] < 54) return false
            raf.seek(head[0] + 12)
            return raf.readInt() == HEAD_MAGIC
        }
    }

    private fun readTag(raf: RandomAccessFile): String? {
        val bytes = ByteArray(4)
        raf.readFully(bytes)
        for (b in bytes) {
            if (b.toInt() and 0xFF !in 0x20..0x7E) return null
        }
        return String(bytes, Charsets.US_ASCII)
    }
}
