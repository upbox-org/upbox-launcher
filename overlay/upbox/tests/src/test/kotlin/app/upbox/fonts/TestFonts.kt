package app.upbox.fonts

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Builds small structurally valid TrueType files for validator and cache tests. */
object TestFonts {

    private val defaultTables = listOf(
        "cmap" to 12,
        "head" to 54,
        "hhea" to 36,
        "hmtx" to 4,
        "maxp" to 6,
        "name" to 8,
        "post" to 32,
        "glyf" to 8,
        "loca" to 8,
    )

    fun ttf(
        tables: List<Pair<String, Int>> = defaultTables,
        version: Int = 0x00010000,
        headMagic: Int = 0x5F0F3CF5,
    ): ByteArray {
        val numTables = tables.size
        val headerSize = 12 + numTables * 16
        val offsets = ArrayList<Int>(numTables)
        var offset = headerSize
        for ((_, length) in tables) {
            offsets += offset
            offset += align4(length)
        }
        val fileSize = offset

        val buffer = ByteBuffer.allocate(fileSize).order(ByteOrder.BIG_ENDIAN)
        buffer.putInt(version)
        buffer.putShort(numTables.toShort())
        buffer.putShort(0)
        buffer.putShort(0)
        buffer.putShort(0)
        tables.forEachIndexed { index, (tag, length) ->
            buffer.put(tag.toByteArray(Charsets.US_ASCII))
            buffer.putInt(0)
            buffer.putInt(offsets[index])
            buffer.putInt(length)
        }
        tables.forEachIndexed { index, (tag, length) ->
            if (tag == "head" && length >= 16) {
                buffer.position(offsets[index] + 12)
                buffer.putInt(headMagic)
            }
        }
        return buffer.array()
    }

    fun padded(size: Int): ByteArray {
        val base = ttf()
        return base.copyOf(size)
    }

    fun corruptTableOffset(file: ByteArray): ByteArray {
        val copy = file.copyOf()
        val buffer = ByteBuffer.wrap(copy).order(ByteOrder.BIG_ENDIAN)
        buffer.position(12 + 8) // first table record, offset field
        buffer.putInt(file.size + 16)
        return copy
    }

    private fun align4(value: Int): Int = (value + 3) / 4 * 4
}
