package app.upbox.fonts

import app.upbox.fonts.model.FontsourceCache
import app.upbox.fonts.model.FontsourceFile
import app.upbox.fonts.model.FontsourceSelection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class FontsourceCacheTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun selection(version: String = "5.3.2"): FontsourceSelection = FontsourceSelection(
        fontId = "inter",
        version = version,
        weight = 400,
        italic = false,
        files = listOf(
            FontsourceFile("latin", "https://cdn.jsdelivr.net/fontsource/fonts/inter@$version/latin-400-normal.ttf"),
            FontsourceFile("latin-ext", "https://cdn.jsdelivr.net/fontsource/fonts/inter@$version/latin-ext-400-normal.ttf"),
        ),
    )

    private fun cache(): FontsourceCache =
        FontsourceCache(temporaryFolder.newFolder("upbox_fonts")).apply { ensureDirectories() }

    @Test
    fun cacheMissForEmptyDirectory() {
        val cache = cache()
        val selection = selection()
        assertFalse(cache.isUsable(cache.fileFor(selection, "latin")))
        assertFalse(cache.isFullyCached(selection))
        assertEquals(0, cache.usableFiles(selection).size)
    }

    @Test
    fun cacheHitAfterWritingValidFiles() {
        val cache = cache()
        val selection = selection()
        selection.files.forEach { file ->
            cache.writeAtomically(cache.fileFor(selection, file.subset), TestFonts.padded(1024))
        }

        assertTrue(cache.isUsable(cache.fileFor(selection, "latin")))
        assertTrue(cache.isFullyCached(selection))
        assertEquals(
            listOf("inter-400-normal-latin@5.3.2.ttf", "inter-400-normal-latin-ext@5.3.2.ttf"),
            cache.filesFor(selection).map { it.name },
        )
    }

    @Test
    fun corruptFileIsRejectedAndRemoved() {
        val cache = cache()
        val selection = selection()
        val latin = cache.fileFor(selection, "latin")
        latin.writeBytes("this is not a font".toByteArray())

        assertFalse(cache.isUsable(latin))
        assertFalse(cache.isFullyCached(selection))

        cache.deleteCorrupt(latin)
        assertFalse(latin.exists())
    }

    @Test
    fun versionChangeIsACacheMiss() {
        val cache = cache()
        val old = selection("5.3.2")
        cache.writeAtomically(cache.fileFor(old, "latin"), TestFonts.padded(1024))
        cache.writeAtomically(cache.fileFor(old, "latin-ext"), TestFonts.padded(1024))

        assertTrue(cache.isFullyCached(old))
        assertFalse(cache.isFullyCached(selection("6.0.0")))
    }

    @Test
    fun atomicWriteLeavesNoPartFile() {
        val cache = cache()
        val target = cache.fileFor(selection(), "latin")
        cache.writeAtomically(target, TestFonts.padded(512))

        assertTrue(target.isFile)
        assertFalse(target.parentFile.listFiles()!!.any { it.name.endsWith(".part") })
    }

    @Test
    fun metadataRoundTripAndMissingMarker() {
        val cache = cache()
        val json = """{"id":"inter"}"""
        cache.writeMetadata("inter", json, now = 1000L)

        assertEquals(json, cache.readMetadata("inter"))
        assertEquals(0L, cache.metadataAgeMillis("inter", now = 1000L))
        assertFalse(cache.isMarkedMissing("inter"))

        cache.markMissing("inter", now = 2000L)
        assertNull(cache.readMetadata("inter"))
        assertTrue(cache.isMarkedMissing("inter"))
        assertEquals(0L, cache.missingAgeMillis("inter", now = 2000L))

        cache.writeMetadata("inter", json, now = 3000L)
        assertFalse(cache.isMarkedMissing("inter"))
        assertEquals(json, cache.readMetadata("inter"))
    }

    @Test
    fun cleanupDeletesLeastRecentlyUsedFontsAndKeepsNewest() {
        val cache = cache()
        val now = 10_000_000L
        val files = (0 until 4).map { index ->
            val target = cache.fileFor(
                selection().copy(weight = 400 + index),
                "latin",
            )
            cache.writeAtomically(target, TestFonts.padded(4096))
            target.setLastModified(now - index * 1000L)
            target
        }
        files.forEachIndexed { index, file -> cache.touch(listOf(file), now = now - index * 1000L) }

        val deleted = cache.cleanup(maxBytes = 9000, keepRecent = 2, now = now)

        assertEquals(2, deleted)
        assertTrue(files[0].exists())
        assertTrue(files[1].exists())
        assertFalse(files[2].exists())
        assertFalse(files[3].exists())
    }

    @Test
    fun cleanupNeverDeletesTheNewestFiles() {
        val cache = cache()
        val now = 10_000_000L
        val files = (0 until 3).map { index ->
            val target = cache.fileFor(selection().copy(weight = 400 + index), "latin")
            cache.writeAtomically(target, TestFonts.padded(4096))
            target.setLastModified(now - index * 1000L)
            target
        }
        files.forEachIndexed { index, file -> cache.touch(listOf(file), now = now - index * 1000L) }

        val deleted = cache.cleanup(maxBytes = 1, keepRecent = 2, now = now)

        assertEquals(1, deleted)
        assertTrue(files[0].exists())
        assertTrue(files[1].exists())
        assertFalse(files[2].exists())
    }

    @Test
    fun concurrentAtomicWritesStayIntact() {
        val cache = cache()
        val target = cache.fileFor(selection(), "latin")
        val payloads = (0 until 8).map { index -> TestFonts.padded(512 + index) }
        val errors = java.util.concurrent.ConcurrentLinkedQueue<Throwable>()

        val threads = payloads.map { payload ->
            Thread {
                repeat(10) {
                    try {
                        cache.writeAtomically(target, payload)
                    } catch (t: Throwable) {
                        errors += t
                    }
                }
            }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join() }

        assertTrue(errors.isEmpty(), "concurrent writers failed: $errors")
        assertTrue(target.isFile)
        assertTrue(payloads.any { it.contentEquals(target.readBytes()) })
        assertFalse(target.parentFile.listFiles()!!.any { it.name.endsWith(".part") })
    }

    @Test
    fun concurrentTouchKeepsAllEntries() {
        val cache = cache()
        val files = (0 until 8).map { index ->
            cache.fileFor(selection().copy(weight = 400 + index), "latin").apply {
                cache.writeAtomically(this, TestFonts.padded(512))
            }
        }
        val errors = java.util.concurrent.ConcurrentLinkedQueue<Throwable>()
        val threads = files.map { file ->
            Thread {
                try {
                    cache.touch(listOf(file))
                } catch (t: Throwable) {
                    errors += t
                }
            }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join() }

        assertTrue(errors.isEmpty(), "concurrent touch failed: $errors")
        val index = cache.root.resolve("index.json").readText()
        files.forEach { assertTrue(index.contains(it.name), "missing ${it.name} in index") }
    }
}
