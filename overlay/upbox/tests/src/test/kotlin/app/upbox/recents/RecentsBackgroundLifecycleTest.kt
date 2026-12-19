package app.upbox.recents

import app.upbox.recents.model.RecentsBackgroundLifecycle
import java.io.File
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

class RecentsBackgroundLifecycleTest {

    @Test
    fun `detach clears layer state and reattach starts a fresh generation`() {
        val lifecycle = RecentsBackgroundLifecycle()
        assertFalse(lifecycle.attached)
        assertFalse(lifecycle.onDetach())

        assertTrue(lifecycle.onAttach())
        assertTrue(lifecycle.attached)
        assertTrue(lifecycle.listening)
        assertTrue(lifecycle.onImageViewAttached())
        assertFalse(lifecycle.onImageViewAttached())
        val firstGeneration = lifecycle.attachGeneration
        assertFalse(lifecycle.onAttach())

        assertTrue(lifecycle.onDetach())
        assertFalse(lifecycle.attached)
        assertFalse(lifecycle.listening)
        assertFalse(lifecycle.imageViewHosted)
        assertTrue(lifecycle.isStaleLoad(firstGeneration))

        assertFalse(lifecycle.onDetach())
        assertTrue(lifecycle.onAttach())
        assertTrue(lifecycle.listening)
        assertTrue(lifecycle.attachGeneration > firstGeneration)
        assertTrue(lifecycle.isStaleLoad(firstGeneration))
        assertFalse(lifecycle.isStaleLoad(lifecycle.attachGeneration))
        assertTrue(lifecycle.onImageViewAttached())
    }

    @Test
    fun `repeated recreate attach detach cycles stay safe`() {
        val lifecycle = RecentsBackgroundLifecycle()
        repeat(50) {
            assertTrue(lifecycle.onAttach())
            assertTrue(lifecycle.onImageViewAttached())
            assertTrue(lifecycle.onDetach())
            assertFalse(lifecycle.attached)
            assertFalse(lifecycle.imageViewHosted)
        }
    }

    @Test
    fun `recents detach and rebind components never remove child views`() {
        val files = listOf(
            "RecentsBackgroundLayer.kt",
            "RecentsInfoBar.kt",
            "RecentsIconStrip.kt",
            "RecentsAltModeOverlay.kt",
        )
        for (name in files) {
            val source = File(workRoot(), "upbox/src/app/upbox/recents/$name")
            assertTrue(source.isFile, "missing ${source.path}")
            val code = source.readText()
                .lines()
                .filterNot { it.trimStart().startsWith("//") }
                .joinToString("\n")
            assertFalse(
                code.contains("removeView"),
                "$name must not remove children during detach, unbind or rebind",
            )
            assertFalse(
                code.contains("removeAllViews"),
                "$name must not clear children during detach, unbind or rebind",
            )
        }
    }

    @Test
    fun `background layer detach never removes the image view from its parent`() {
        val source = File(workRoot(), "upbox/src/app/upbox/recents/RecentsBackgroundLayer.kt")
        assertTrue(source.isFile, "missing ${source.path}")
        val text = source.readText()
        val start = text.indexOf("override fun onViewDetachedFromWindow")
        assertTrue(start >= 0, "onViewDetachedFromWindow not found")
        val next = text.indexOf("\n    override fun", start + 1)
            .takeIf { it > start }
            ?: text.indexOf("\n    override", start + 1)
        val body = text.substring(start, if (next > start) next else text.length)
            .lines()
            .filterNot { it.trim().startsWith("//") }
            .joinToString("\n")
        assertFalse(body.contains("removeView"), "detach must not remove its image view")
        assertTrue(body.contains("lifecycle.onDetach()"))
        assertTrue(body.contains("setImageDrawable(null)"))
    }

    private fun workRoot(): File {
        var current = File(System.getProperty("user.dir")).absoluteFile
        while (current.parentFile != null) {
            if (current.resolve("upbox/src/app/upbox/recents").isDirectory &&
                current.resolve("quickstep/src/com/android/quickstep").isDirectory
            ) {
                return current
            }
            current = current.parentFile
        }
        fail("could not locate the applied work/ checkout from ${System.getProperty("user.dir")}")
    }
}
