package app.upbox.recents

import app.upbox.recents.model.RecentsLauncherTaskPolicy
import app.upbox.recents.model.RecentsLauncherTaskPolicy.Task
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RecentsLauncherTaskPolicyTest {
    private val launcher = "app.lawnchair.LawnchairLauncher"

    private fun leftovers(vararg tasks: Task) =
        RecentsLauncherTaskPolicy.leftovers(homeTaskId = 528, launcher = launcher, tasks = tasks.toList())

    @Test
    fun `the launcher as an ordinary app is removed once it is the home app`() {
        assertEquals(listOf(527), leftovers(Task(527, launcher, false), Task(528, launcher, true)))
    }

    @Test
    fun `home tasks and other screens of the app stay`() {
        val settings = Task(530, "app.lawnchair.ui.preferences.PreferenceActivity", false)
        val otherHome = Task(531, launcher, true)
        assertEquals(
            emptyList(),
            leftovers(Task(528, launcher, false), settings, otherHome, Task(532, null, false)),
        )
    }

    @Test
    fun `the cleaner is installed at app start and talks to Android off the main thread`() {
        val hooks = source("data/UpboxDataHooks.kt")
        assertTrue(hooks.contains("RecentsLauncherTaskCleaner.install(context)"))
        val cleaner = source("recents/RecentsLauncherTaskCleaner.kt")
        assertTrue(cleaner.contains("UI_HELPER_EXECUTOR.execute { removeLeftovers("))
    }

    private fun source(path: String) = File("../src/app/upbox/$path").readText()
}
