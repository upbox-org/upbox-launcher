package app.upbox.fallback.model

/**
 * upbox: palette and background style extraction from rendered pack icons.
 *
 * Everything works on ARGB IntArray pixels so the logic is independent of
 * android.graphics and testable on the plain JVM.
 */
enum class PackShape {
    TRANSPARENT,
    CIRCLE,
    ROUNDED_SQUARE,
    SQUARE,
}

data class PackStyle(
    val shape: PackShape = PackShape.TRANSPARENT,
    /** Opaque background colour, 0 when [shape] is TRANSPARENT. */
    val backgroundColor: Int = 0,
)

data class PackAnalysis(
    val palette: List<Int>,
    val style: PackStyle,
)

object FallbackPalette {
    private const val MIN_ALPHA = 128

    /**
     * Extracts the dominant opaque colours, sorted by frequency. Near-duplicate
     * quantised buckets are merged and colours closer than [minDistance] to an
     * already picked colour are skipped so the result is a usable palette.
     */
    fun extractPalette(
        pixels: IntArray,
        maxColors: Int = 6,
        minDistance: Int = 24,
    ): List<Int> {
        if (pixels.isEmpty() || maxColors <= 0) return emptyList()
        data class Bucket(var count: Long = 0, var r: Long = 0, var g: Long = 0, var b: Long = 0)
        val buckets = HashMap<Int, Bucket>()
        for (pixel in pixels) {
            val alpha = (pixel ushr 24) and 0xFF
            if (alpha < MIN_ALPHA) continue
            val r = (pixel ushr 16) and 0xFF
            val g = (pixel ushr 8) and 0xFF
            val b = pixel and 0xFF
            // 4 bits per channel: enough for dominant colours, coarse enough to merge gradients.
            val key = ((r ushr 4) shl 8) or ((g ushr 4) shl 4) or (b ushr 4)
            val bucket = buckets.getOrPut(key) { Bucket() }
            bucket.count++
            bucket.r += r.toLong()
            bucket.g += g.toLong()
            bucket.b += b.toLong()
        }
        if (buckets.isEmpty()) return emptyList()
        val sorted = buckets.values.sortedByDescending { it.count }
        val result = ArrayList<Int>(maxColors)
        for (bucket in sorted) {
            if (bucket.count <= 0L) continue
            val r = (bucket.r / bucket.count).toInt()
            val g = (bucket.g / bucket.count).toInt()
            val b = (bucket.b / bucket.count).toInt()
            val color = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            if (result.any { colorDistance(it, color) < minDistance }) continue
            result.add(color)
            if (result.size >= maxColors) break
        }
        return result
    }

    fun colorDistance(a: Int, b: Int): Int {
        val dr = kotlin.math.abs(((a ushr 16) and 0xFF) - ((b ushr 16) and 0xFF))
        val dg = kotlin.math.abs(((a ushr 8) and 0xFF) - ((b ushr 8) and 0xFF))
        val db = kotlin.math.abs((a and 0xFF) - (b and 0xFF))
        return maxOf(dr, dg, db)
    }

    /**
     * Classifies sampled pack icons as transparent glyphs or as shaped/full
     * solid tiles and picks the typical background colour.
     */
    fun detectPackStyle(iconPixels: List<IntArray>, size: Int): PackStyle {
        if (iconPixels.isEmpty() || size <= 0) return PackStyle()
        var transparentVotes = 0
        val shapeVotes = HashMap<PackShape, Int>()
        val allOpaque = ArrayList<Int>(iconPixels.size * 256)
        val cornerSize = maxOf(1, size / 8)
        for (pixels in iconPixels) {
            if (pixels.size < size * size) continue
            var opaque = 0
            var minX = size
            var minY = size
            var maxX = -1
            var maxY = -1
            for (y in 0 until size) {
                for (x in 0 until size) {
                    val pixel = pixels[y * size + x]
                    if (((pixel ushr 24) and 0xFF) < MIN_ALPHA) continue
                    opaque++
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                    if (allOpaque.size < 65536) allOpaque.add(pixel)
                    // upbox: cap keeps style analysis memory bounded
                }
            }
            if (opaque == 0) continue
            val bboxArea = ((maxX - minX + 1) * (maxY - minY + 1)).coerceAtLeast(1)
            val fillRatio = opaque.toFloat() / bboxArea
            val coverage = opaque.toFloat() / (size * size)
            if (fillRatio < 0.55f || coverage < 0.35f) {
                transparentVotes++
                continue
            }
            val cornerOpaque = cornerOpaqueCount(pixels, size, cornerSize)
            val cornersTotal = 4 * cornerSize * cornerSize
            val cornerRatio = cornerOpaque.toFloat() / cornersTotal
            val shape = when {
                cornerRatio < 0.30f && fillRatio <= 0.83f -> PackShape.CIRCLE
                cornerRatio < 0.55f && fillRatio <= 0.96f -> PackShape.ROUNDED_SQUARE
                else -> PackShape.SQUARE
            }
            shapeVotes[shape] = (shapeVotes[shape] ?: 0) + 1
        }
        val shapedVotes = shapeVotes.values.sum()
        if (transparentVotes >= shapedVotes && transparentVotes > 0) {
            return PackStyle(PackShape.TRANSPARENT, 0)
        }
        if (shapedVotes == 0) return PackStyle()
        val shape = shapeVotes.maxByOrNull { it.value }?.key ?: PackShape.TRANSPARENT
        val background = extractPalette(allOpaque.toIntArray(), 1).firstOrNull()
            ?: 0xFF000000.toInt()
        return PackStyle(shape, background)
    }

    private fun cornerOpaqueCount(pixels: IntArray, size: Int, corner: Int): Int {
        var count = 0
        val offset = size - corner
        for (y in 0 until corner) {
            for (x in 0 until corner) {
                if (isOpaque(pixels[y * size + x])) count++
                if (isOpaque(pixels[y * size + offset + x])) count++
                if (isOpaque(pixels[(offset + y) * size + x])) count++
                if (isOpaque(pixels[(offset + y) * size + offset + x])) count++
            }
        }
        return count
    }

    private fun isOpaque(pixel: Int): Boolean = ((pixel ushr 24) and 0xFF) >= MIN_ALPHA
}

/** upbox: nearest-neighbour downsampling to a 24x24 grid. */
object Pixelator {
    const val GRID = 24

    fun downsample(pixels: IntArray, size: Int, target: Int = GRID): IntArray {
        require(size > 0 && target > 0)
        require(pixels.size >= size * size)
        val result = IntArray(target * target)
        for (y in 0 until target) {
            val sy = (y * size / target).coerceIn(0, size - 1)
            for (x in 0 until target) {
                val sx = (x * size / target).coerceIn(0, size - 1)
                result[y * target + x] = pixels[sy * size + sx]
            }
        }
        return result
    }
}

/** upbox: monogram initials and the optional Pixelarticons pixel font. */
object Monogram {
    fun initials(label: CharSequence, maxLetters: Int = 2): String {
        val words = label.toString()
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.isNotEmpty() }
        if (words.isEmpty()) return "?"
        val letters = if (words.size >= 2) {
            words.take(maxLetters).map { firstLetter(it) }
        } else {
            listOf(firstLetter(words[0]))
        }
        return letters.joinToString("").uppercase(java.util.Locale.ROOT)
    }

    private fun firstLetter(word: String): String {
        val codepoint = word.codePointAt(0)
        return String(Character.toChars(codepoint))
    }

    /** Pixelarticons resource name for A-Z, null for characters without a pixel glyph. */
    fun pixelFontName(letter: Char): String? {
        val lower = letter.lowercaseChar()
        return if (lower in 'a'..'z') "letter-$lower" else null
    }
}
