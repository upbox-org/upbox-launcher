package app.upbox.fonts.model

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import org.json.JSONObject

/**
 * Disk layout of the Fontsource cache below the app's files directory:
 *
 * ```
 * upbox_fonts/
 *   index.json                 last use per cached TTF
 *   meta/<id>.json             API response for one family
 *   meta/<id>.missing          remembered 404, expires after a week
 *   <id>-<weight>-<style>-<subset>@<version>.ttf
 * ```
 *
 * The version is part of every file name, so a Fontsource update is a cache
 * miss instead of silently serving an old font. Files are written to a `.part`
 * sibling first and renamed into place only after validation.
 */
class FontsourceCache(val root: File) {

    private val metadataDir = File(root, "meta")
    private val indexFile = File(root, "index.json")
    private val indexLock = Any()

    fun ensureDirectories() {
        root.mkdirs()
        metadataDir.mkdirs()
    }

    fun metadataFile(fontId: String): File = File(metadataDir, "${safe(fontId)}.json")

    fun missingMarker(fontId: String): File = File(metadataDir, "${safe(fontId)}.missing")

    /** Raw API response, or null when this family has not been resolved yet. */
    fun readMetadata(fontId: String): String? {
        val file = metadataFile(fontId)
        return if (file.isFile) file.readText() else null
    }

    fun metadataAgeMillis(fontId: String, now: Long = System.currentTimeMillis()): Long? {
        val file = metadataFile(fontId)
        if (!file.isFile) return null
        return (now - file.lastModified()).coerceAtLeast(0)
    }

    fun writeMetadata(fontId: String, json: String, now: Long = System.currentTimeMillis()) {
        ensureDirectories()
        writeAtomically(metadataFile(fontId), json.toByteArray(Charsets.UTF_8))
        metadataFile(fontId).setLastModified(now)
        missingMarker(fontId).delete()
    }

    fun isMarkedMissing(fontId: String): Boolean = missingMarker(fontId).isFile

    fun missingAgeMillis(fontId: String, now: Long = System.currentTimeMillis()): Long? {
        val file = missingMarker(fontId)
        if (!file.isFile) return null
        return (now - file.lastModified()).coerceAtLeast(0)
    }

    fun markMissing(fontId: String, now: Long = System.currentTimeMillis()) {
        ensureDirectories()
        writeAtomically(missingMarker(fontId), ByteArray(0))
        missingMarker(fontId).setLastModified(now)
        metadataFile(fontId).delete()
    }

    fun fileFor(selection: FontsourceSelection, subset: String): File {
        val style = if (selection.italic) "italic" else "normal"
        val name = "${safe(selection.fontId)}-${selection.weight}-$style-" +
            "${safe(subset)}@${safe(selection.version)}.ttf"
        return File(root, name)
    }

    fun filesFor(selection: FontsourceSelection): List<File> =
        selection.files.map { fileFor(selection, it.subset) }

    fun isUsable(file: File): Boolean = TtfValidator.isValid(file)

    /** Files that are already present and structurally valid. */
    fun usableFiles(selection: FontsourceSelection): List<File> =
        filesFor(selection).filter { isUsable(it) }

    fun isFullyCached(selection: FontsourceSelection): Boolean =
        usableFiles(selection).size == selection.files.size

    fun deleteCorrupt(file: File) {
        if (file.exists()) file.delete()
    }

    fun touch(files: Collection<File>, now: Long = System.currentTimeMillis()) {
        if (files.isEmpty()) return
        ensureDirectories()
        synchronized(indexLock) {
            val index = readIndex()
            files.forEach { index[it.name] = now }
            index.entries.removeAll { (name, _) -> !File(root, name).isFile }
            writeIndex(index)
        }
    }

    /**
     * Removes least recently used fonts until the directory is below [maxBytes].
     * The [keepRecent] newest files are never removed, so a font that is used by
     * the launcher stays on disk even when the limit is very small.
     *
     * @return number of deleted files
     */
    fun cleanup(maxBytes: Long, keepRecent: Int = 24, now: Long = System.currentTimeMillis()): Int {
        synchronized(indexLock) {
            val index = readIndex()
            val fonts = root.listFiles { file -> file.isFile && file.extension == "ttf" }
                ?.sortedByDescending { index[it.name] ?: it.lastModified() }
                ?: return 0

            var total = fonts.sumOf { it.length() }
            if (total <= maxBytes) return 0

            var deleted = 0
            for (file in fonts.drop(keepRecent)) {
                if (total <= maxBytes) break
                val length = file.length()
                if (file.delete()) {
                    total -= length
                    index.remove(file.name)
                    deleted++
                }
            }
            if (deleted > 0) writeIndex(index)
            cleanupStaleParts(now)
            return deleted
        }
    }

    private fun cleanupStaleParts(now: Long) {
        val oneDay = 24L * 60 * 60 * 1000
        listOf(root, metadataDir).forEach { dir ->
            dir.listFiles { file -> file.isFile && file.name.endsWith(".part") }
                ?.filter { now - it.lastModified() > oneDay }
                ?.forEach { it.delete() }
        }
    }

    fun writeAtomically(target: File, bytes: ByteArray) {
        target.parentFile?.mkdirs()
        // A unique .part name keeps concurrent writers (metadata for several
        // variants of one family, or the index) from clobbering each other.
        val part = File.createTempFile("${target.name}.", ".part", target.parentFile)
        try {
            FileOutputStream(part).use { output ->
                output.write(bytes)
                output.fd.sync()
            }
            if (!part.renameTo(target)) {
                // Some file systems refuse to replace an existing file.
                target.delete()
                if (!part.renameTo(target)) throw IOException("cannot move ${part.name} into place")
            }
        } finally {
            if (part.exists()) part.delete()
        }
    }

    private fun readIndex(): MutableMap<String, Long> {
        val result = LinkedHashMap<String, Long>()
        if (!indexFile.isFile) return result
        runCatching {
            val json = JSONObject(indexFile.readText())
            val files = json.optJSONObject("files") ?: return@runCatching
            for (name in files.keys()) result[name] = files.optLong(name)
        }
        return result
    }

    private fun writeIndex(index: Map<String, Long>) {
        val files = JSONObject()
        index.forEach { (name, lastUsed) -> files.put(name, lastUsed) }
        val rootJson = JSONObject().put("files", files)
        ensureDirectories()
        writeAtomically(indexFile, rootJson.toString().toByteArray(Charsets.UTF_8))
    }

    private fun safe(value: String): String =
        value.lowercase().replace(Regex("[^a-z0-9.-]"), "-")
}
