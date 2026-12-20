package app.upbox

import java.io.File
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Source guards for StrictMode fixes that must not regress:
 * - Recents background images are decoded off the main thread.
 * - Preference writes and legacy-file probes do not block the UI thread.
 * - Debug StrictMode stays log-only and release can strip the hook.
 */
class MainThreadIoGuardTest {

    @Test
    fun `recents background layer decodes images off the main thread`() {
        val layer = upboxSource("recents/RecentsBackgroundLayer.kt")
        val code = stripComments(layer.readText())
        assertTrue(code.contains("RecentsBackgroundImage.loadBitmapAsync("))
        assertFalse(
            Regex("""RecentsBackgroundImage\.loadBitmap\s*\(""").containsMatchIn(code),
            "RecentsBackgroundLayer must not call synchronous loadBitmap on main",
        )
        assertFalse(
            code.contains("BitmapFactory.decode"),
            "RecentsBackgroundLayer must not decode bitmaps on main",
        )

        val image = stripComments(upboxSource("recents/RecentsBackgroundImage.kt").readText())
        assertTrue(
            Regex("""fun loadBitmapAsync\s*\(""").containsMatchIn(image),
            "RecentsBackgroundImage needs the async loader",
        )
        assertTrue(
            image.contains("Executors.UI_HELPER_EXECUTOR.execute"),
            "async image decode must use the shared background executor",
        )
    }

    @Test
    fun `settings screens do not stat or decode images on the main thread`() {
        val recents = stripComments(
            upboxSource("recents/ui/RecentsBackgroundPreferences.kt").readText(),
        )
        assertTrue(recents.contains("withContext(Dispatchers.IO) { prefs.hasImageFile() }"))
        assertFalse(
            Regex("""=\s*remember\([^)]*\)\s*\{\s*prefs\.hasImageFile\(\)\s*\}""")
                .containsMatchIn(recents),
            "hasImageFile must not run synchronously in composition",
        )

        val badge = stripComments(
            upboxSource("badge/WorkBadgePreferences.kt").readText(),
        )
        assertTrue(badge.contains("Dispatchers.IO"))
        assertTrue(
            Regex("""withContext\(Dispatchers\.IO\)\s*\{[\s\S]{0,240}BadgeArt\.importCustomImage""")
                .containsMatchIn(badge),
            "badge image import must run on Dispatchers.IO",
        )
    }

    @Test
    fun `startup hooks and recents image paths avoid filesDir disk probes on main`() {
        val prefs = stripComments(upboxSource("recents/RecentsBackgroundPrefs.kt").readText())
        assertFalse(
            prefs.contains("appContext.filesDir"),
            "RecentsBackgroundPrefs.imageFile must not call Context.filesDir on main",
        )
        assertTrue(prefs.contains("applicationInfo.dataDir"))

        val drawer = stripComments(
            upboxSource("drawer/DrawerSearchBarPreferences.kt").readText(),
        )
        assertFalse(
            Regex("""store\(context\)\.(read|write)\s*\(""").containsMatchIn(drawer),
            "drawer search bar reads must not probe the legacy file on main",
        )
        assertTrue(drawer.contains("UI_HELPER_EXECUTOR.execute"))
        assertTrue(
            stripComments(upboxSource("data/UpboxDataHooks.kt").readText())
                .contains("DrawerSearchBarPreferences.warmUp(context)"),
        )

        val backup = stripComments(upboxSource("data/AutoBackupManager.kt").readText())
        assertTrue(
            Regex(
                """fun install\([\s\S]{0,400}runOnUserUnlocked\(Runnable \{[\s\S]{0,400}scope\.launch \{""",
            ).containsMatchIn(backup),
            "AutoBackupManager install must move storage setup off the main thread",
        )
        assertTrue(
            backup.contains("AutoBackupStore.readStatus(app)"),
            "AutoBackupManager must preload the status preferences on IO",
        )
        val store = stripComments(upboxSource("data/AutoBackupStore.kt").readText())
        assertTrue(
            store.contains("statusPrefsCache"),
            "AutoBackupStore must cache the status SharedPreferences instance",
        )
        val dataPrefs = stripComments(
            upboxSource("data/ui/UpboxDataPreferences.kt").readText(),
        )
        assertTrue(
            dataPrefs.contains("withContext(Dispatchers.IO) {\n            AutoBackupStore.readStatus"),
            "UpboxDataPreferences must load backup status off the main thread",
        )

        val brave = stripComments(upboxSource("nogoogle/BraveWebSearchProvider.kt").readText())
        assertTrue(
            brave.contains("private val client by lazy { OkHttpClient() }"),
            "Brave OkHttp client must be initialized off the main thread",
        )
    }

    @Test
    fun `preference writes use apply instead of blocking commit on main`() {
        for (path in listOf(
            "drawer/DrawerSearchBarPreferences.kt",
            "drawer/DrawerOrgPreferences.kt",
        )) {
            val code = stripComments(upboxSource(path).readText())
            assertFalse(
                code.contains(".commit()"),
                "$path must not synchronously commit preferences on main",
            )
        }
    }

    @Test
    fun `debug strict mode is log only and guarded by BuildConfig DEBUG`() {
        val hooks = stripComments(upboxSource("debug/UpboxDebugHooks.kt").readText())
        for (required in listOf(
            "detectDiskReads()",
            "detectDiskWrites()",
            "detectNetwork()",
            "detectCustomSlowCalls()",
            "detectLeakedClosableObjects()",
            "detectLeakedRegistrationObjects()",
            "penaltyLog()",
        )) {
            assertTrue(hooks.contains(required), "UpboxDebugHooks missing $required")
        }
        assertFalse(
            hooks.contains("penaltyDeath"),
            "debug StrictMode must never terminate the process",
        )

        val initializer = workRoot()
            .resolve("src/com/android/launcher3/MainProcessInitializer.java")
            .readText()
        assertTrue(
            Regex(
                """if \(BuildConfig\.DEBUG\) \{\s*app\.upbox\.debug\.UpboxDebugHooks\.install\(context\);""",
            ).containsMatchIn(initializer),
            "StrictMode hook must be debug-only so R8 strips it from release",
        )
    }

    private fun stripComments(source: String): String =
        source.lines()
            .filterNot { it.trimStart().startsWith("//") || it.trimStart().startsWith("*") }
            .joinToString("\n")

    private fun upboxSource(relativePath: String): File =
        workRoot().resolve("upbox/src/app/upbox/$relativePath").also {
            assertTrue(it.isFile, "missing ${it.path}")
        }

    private fun workRoot(): File {
        var current = File(System.getProperty("user.dir")).absoluteFile
        while (current.parentFile != null) {
            if (current.resolve("upbox/src").isDirectory &&
                current.resolve("quickstep/src/com/android/quickstep").isDirectory
            ) {
                return current
            }
            current = current.parentFile
        }
        fail("could not locate the applied work/ checkout from ${System.getProperty("user.dir")}")
    }
}
