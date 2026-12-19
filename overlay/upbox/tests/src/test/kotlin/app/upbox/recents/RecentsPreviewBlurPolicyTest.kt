package app.upbox.recents

import app.upbox.recents.model.RecentsPreviewBlurPolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecentsPreviewBlurPolicyTest {

    @Test
    fun `master switch off never blurs even when packages are marked`() {
        val marked = setOf("com.example.bank", "com.example.notes")
        assertFalse(
            RecentsPreviewBlurPolicy.shouldBlur(
                masterEnabled = false,
                packageName = "com.example.bank",
                blurredPackages = marked,
            ),
        )
        assertFalse(
            RecentsPreviewBlurPolicy.shouldBlur(
                masterEnabled = false,
                packageName = "com.example.other",
                blurredPackages = marked,
            ),
        )
    }

    @Test
    fun `master switch on blurs only marked packages`() {
        val marked = setOf("com.example.bank", "com.example.notes")
        assertTrue(
            RecentsPreviewBlurPolicy.shouldBlur(
                masterEnabled = true,
                packageName = "com.example.bank",
                blurredPackages = marked,
            ),
        )
        assertFalse(
            RecentsPreviewBlurPolicy.shouldBlur(
                masterEnabled = true,
                packageName = "com.example.other",
                blurredPackages = marked,
            ),
        )
        assertTrue(
            RecentsPreviewBlurPolicy.shouldBlur(
                masterEnabled = true,
                packageName = "  com.example.notes  ",
                blurredPackages = setOf("com.example.notes"),
            ),
        )
    }

    @Test
    fun `toggle add and remove helpers are deterministic and immutable`() {
        val original = setOf("com.example.bank")
        val added = RecentsPreviewBlurPolicy.togglePackage("com.example.notes", original)
        assertEquals(setOf("com.example.bank", "com.example.notes"), added)
        assertEquals(setOf("com.example.bank"), original)
        assertTrue(RecentsPreviewBlurPolicy.isMarked("com.example.notes", added))

        val removed = RecentsPreviewBlurPolicy.togglePackage("com.example.bank", added)
        assertEquals(setOf("com.example.notes"), removed)
        assertEquals(
            setOf("com.example.notes"),
            RecentsPreviewBlurPolicy.removePackage("com.example.bank", setOf("com.example.notes")),
        )
        assertEquals(
            setOf("com.example.notes"),
            RecentsPreviewBlurPolicy.addPackage("com.example.notes", setOf("com.example.notes")),
        )
        assertEquals(
            emptySet(),
            RecentsPreviewBlurPolicy.togglePackage("com.example.notes", setOf("com.example.notes")),
        )
    }

    @Test
    fun `sorted display order uses labels case-insensitively and package tie breakers`() {
        val marked = setOf(
            "org.example.zeta",
            "com.example.bank",
            "com.example.alpha",
            "com.example.blank",
            "com.example.bank",
        )
        assertEquals(
            listOf(
                "com.example.alpha",
                "com.example.bank",
                "com.example.blank",
                "org.example.zeta",
            ),
            RecentsPreviewBlurPolicy.sortedPackages(marked),
        )
        val labels = mapOf(
            "org.example.zeta" to "Zeta",
            "com.example.bank" to "bank",
            "com.example.alpha" to "Alpha",
            "com.example.blank" to "   ",
        )
        assertEquals(
            listOf(
                "com.example.alpha",
                "com.example.bank",
                "com.example.blank",
                "org.example.zeta",
            ),
            RecentsPreviewBlurPolicy.displayOrder(marked, labels),
        )
        val labelSort = mapOf(
            "org.example.zeta" to "Aardvark",
            "com.example.bank" to "Bank",
            "com.example.alpha" to "Camera",
        )
        assertEquals(
            listOf("org.example.zeta", "com.example.bank", "com.example.alpha", "com.example.blank"),
            RecentsPreviewBlurPolicy.displayOrder(marked, labelSort),
        )
    }

    @Test
    fun `marked packages suppress live tile punching only while enabled`() {
        val marked = setOf("com.example.bank")
        assertTrue(
            RecentsPreviewBlurPolicy.shouldSuppressLiveTile(
                masterEnabled = true,
                packageName = "com.example.bank",
                blurredPackages = marked,
            ),
        )
        assertFalse(
            RecentsPreviewBlurPolicy.shouldSuppressLiveTile(
                masterEnabled = false,
                packageName = "com.example.bank",
                blurredPackages = marked,
            ),
        )
        assertFalse(
            RecentsPreviewBlurPolicy.shouldSuppressLiveTile(
                masterEnabled = true,
                packageName = "com.example.other",
                blurredPackages = marked,
            ),
        )
        assertFalse(
            RecentsPreviewBlurPolicy.shouldSuppressLiveTile(
                masterEnabled = true,
                packageName = null,
                blurredPackages = marked,
            ),
        )
    }

    @Test
    fun `blurred cards need an opaque frost cover for live tiles or missing snapshots`() {
        assertTrue(
            RecentsPreviewBlurPolicy.needsFrostedOverlay(
                blurred = true,
                liveTileVisible = true,
                snapshotBitmapDrawn = true,
            ),
        )
        assertTrue(
            RecentsPreviewBlurPolicy.needsFrostedOverlay(
                blurred = true,
                liveTileVisible = false,
                snapshotBitmapDrawn = false,
            ),
        )
        assertFalse(
            RecentsPreviewBlurPolicy.needsFrostedOverlay(
                blurred = true,
                liveTileVisible = false,
                snapshotBitmapDrawn = true,
            ),
        )
        assertFalse(
            RecentsPreviewBlurPolicy.needsFrostedOverlay(
                blurred = false,
                liveTileVisible = true,
                snapshotBitmapDrawn = false,
            ),
        )
        assertEquals(0xFF, RecentsPreviewBlurPolicy.FROSTED_OVERLAY_COLOR ushr 24)
    }

    @Test
    fun `recycle safety ignores blank and null packages and clears cleanly`() {
        val dirty = setOf("", "   ", "com.example.bank")
        assertFalse(
            RecentsPreviewBlurPolicy.shouldBlur(
                masterEnabled = true,
                packageName = null,
                blurredPackages = dirty,
            ),
        )
        assertFalse(
            RecentsPreviewBlurPolicy.shouldBlur(
                masterEnabled = true,
                packageName = "   ",
                blurredPackages = dirty,
            ),
        )
        assertFalse(
            RecentsPreviewBlurPolicy.shouldBlur(
                masterEnabled = false,
                packageName = "com.example.bank",
                blurredPackages = dirty,
            ),
        )
        assertEquals(setOf("com.example.bank"), RecentsPreviewBlurPolicy.normalizePackages(dirty))
        assertEquals(
            setOf("com.example.bank"),
            RecentsPreviewBlurPolicy.addPackage("   ", dirty),
        )
        assertEquals(
            setOf("com.example.bank"),
            RecentsPreviewBlurPolicy.removePackage("", dirty),
        )
        assertEquals(
            setOf("com.example.bank"),
            RecentsPreviewBlurPolicy.togglePackage(null, dirty),
        )
        assertFalse(RecentsPreviewBlurPolicy.isMarked("", dirty))
        assertEquals(emptyList(), RecentsPreviewBlurPolicy.sortedPackages(setOf("", "  ")))
        assertEquals(emptyList(), RecentsPreviewBlurPolicy.displayOrder(emptySet()))
    }
}
