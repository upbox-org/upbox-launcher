package app.upbox

import java.io.File
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Source guard for Direct Boot: hooks that run while the launcher process starts before the
 * first unlock must not touch credential encrypted storage directly.
 *
 * Covered hooks:
 * - app.upbox.data.UpboxDataHooks.install
 * - app.upbox.drawer.DrawerSearchBarPreferences.warmUp (and its ensureLegacyMigration worker)
 * - app.upbox.data.AutoBackupManager.install
 * - app.upbox.privacy.UpboxPrivacyHooks.install
 * - app.upbox.badge.UpboxBadgeController.install
 * - app.upbox.style.StyleHooks.install (delegates to StyleRepository.install)
 * - app.upbox.style.StyleRepository.install
 * - com.android.launcher3.allapps.UpboxDrawerOrgHooks.install
 * - app.upbox.debug.UpboxDebugHooks.install
 * - app.upbox.debug.UpboxDebugHooks.deferFileLog
 */
class DirectBootGuardTest {

    private data class Hook(
        val name: String,
        val sourcePath: String,
        val signature: String,
        val mustDefer: Boolean,
        val delegatedHook: String? = null,
    )

    private val hooks = listOf(
        Hook(
            name = "UpboxDataHooks.install",
            sourcePath = "upbox/src/app/upbox/data/UpboxDataHooks.kt",
            signature = """fun\s+install\s*\(\s*context\s*:\s*Context\s*\)""",
            mustDefer = false,
        ),
        Hook(
            name = "AutoBackupManager.install",
            sourcePath = "upbox/src/app/upbox/data/AutoBackupManager.kt",
            signature = """fun\s+install\s*\(\s*context\s*:\s*Context\s*\)""",
            mustDefer = true,
        ),
        Hook(
            name = "UpboxPrivacyHooks.install",
            sourcePath = "upbox/src/app/upbox/privacy/UpboxPrivacyHooks.kt",
            signature = """fun\s+install\s*\(\s*context\s*:\s*Context\s*\)""",
            mustDefer = false,
        ),
        Hook(
            name = "UpboxBadgeController.install",
            sourcePath = "upbox/src/app/upbox/badge/UpboxBadgeController.kt",
            signature = """fun\s+install\s*\(\s*context\s*:\s*Context\s*\)""",
            mustDefer = false,
        ),
        Hook(
            name = "StyleHooks.install",
            sourcePath = "upbox/src/app/upbox/style/StyleHooks.kt",
            signature = """fun\s+install\s*\(\s*context\s*:\s*Context\s*\)""",
            mustDefer = false,
            delegatedHook = "StyleRepository.install(context)",
        ),
        Hook(
            name = "StyleRepository.install",
            sourcePath = "upbox/src/app/upbox/style/StyleRepository.kt",
            signature = """fun\s+install\s*\(\s*context\s*:\s*Context\s*\)""",
            mustDefer = true,
        ),
        Hook(
            name = "UpboxDrawerOrgHooks.install",
            sourcePath = "upbox/src/com/android/launcher3/allapps/UpboxDrawerOrgHooks.java",
            signature = """public\s+static\s+void\s+install\s*\(\s*Context\s+context\s*\)""",
            mustDefer = true,
        ),
        Hook(
            name = "UpboxDebugHooks.install",
            sourcePath = "upbox/src/app/upbox/debug/UpboxDebugHooks.kt",
            signature = """fun\s+install\s*\(\s*context\s*:\s*Context\s*\)""",
            mustDefer = false,
        ),
        Hook(
            name = "UpboxDebugHooks.deferFileLog",
            sourcePath = "upbox/src/app/upbox/debug/UpboxDebugHooks.kt",
            signature = """fun\s+deferFileLog\s*\(\s*context\s*:\s*Context\s*\)""",
            mustDefer = true,
        ),
    )

    private val credentialStorageTokens = listOf(
        "getSharedPreferences",
        "getFilesDir",
        "filesDir",
        "getDatabasePath",
        "openOrCreateDatabase",
        "Room",
        "databaseBuilder",
        "PreferenceManager2",
        "LauncherPrefs",
        "AutoBackupStore",
        "UpboxDrawerOrgPrefs",
        "StyleStore(",
        "DrawerSearchBarStore(",
    )

    @Test
    fun `install hooks defer credential storage until after unlock`() {
        for (hook in hooks) {
            val body = stripComments(functionBody(workSource(hook.sourcePath), hook.signature, hook.name))
            val forbiddenOffsets = credentialStorageTokens.mapNotNull { token ->
                body.indexOf(token).takeIf { it >= 0 }?.let { token to it }
            }
            val deferredAt = body.indexOf("runOnUserUnlocked")

            if (hook.mustDefer) {
                assertTrue(
                    deferredAt >= 0,
                    "${hook.name} must defer credential storage work with " +
                        "LockedUserState.runOnUserUnlocked",
                )
                assertTrue(
                    body.contains("LockedUserState.get("),
                    "${hook.name} must use LockedUserState.get(...).runOnUserUnlocked",
                )
            }
            if (forbiddenOffsets.isNotEmpty()) {
                assertTrue(
                    deferredAt >= 0,
                    "${hook.name} touches credential storage (${forbiddenOffsets.joinToString { it.first }}) " +
                        "without going through runOnUserUnlocked",
                )
                for ((token, offset) in forbiddenOffsets) {
                    assertTrue(
                        offset > deferredAt,
                        "${hook.name} calls $token before runOnUserUnlocked",
                    )
                }
            }
            hook.delegatedHook?.let { delegate ->
                assertTrue(
                    body.contains(delegate),
                    "${hook.name} must delegate to $delegate",
                )
            }
        }
    }

    @Test
    fun `drawer search bar warm up runs after unlock and off the main thread`() {
        val source = stripComments(workSource("upbox/src/app/upbox/drawer/DrawerSearchBarPreferences.kt"))
        val warmUp = functionBody(source, """fun\s+warmUp\s*\(\s*context\s*:\s*Context\s*\)""", "warmUp")
        assertTrue(
            warmUp.contains("LockedUserState.get(") && warmUp.contains("runOnUserUnlocked"),
            "warmUp must wait for LockedUserState.runOnUserUnlocked",
        )
        assertTrue(
            warmUp.contains("ensureLegacyMigration("),
            "warmUp must still start the legacy migration",
        )
        for (token in credentialStorageTokens + "store(context)") {
            assertFalse(
                warmUp.contains(token),
                "warmUp must not touch $token before unlock; delegate to the deferred worker",
            )
        }

        val migration = functionBody(
            source,
            """fun\s+ensureLegacyMigration\s*\(\s*context\s*:\s*Context\s*\)""",
            "ensureLegacyMigration",
        )
        val backgroundAt = migration.indexOf("UI_HELPER_EXECUTOR.execute")
        assertTrue(
            backgroundAt >= 0,
            "ensureLegacyMigration must use Executors.UI_HELPER_EXECUTOR.execute",
        )
        val storeAt = migration.indexOf("store(")
        assertTrue(storeAt >= 0, "ensureLegacyMigration must open the store in the background worker")
        assertTrue(
            storeAt > backgroundAt,
            "the prefs store must be created inside UI_HELPER_EXECUTOR.execute, not on main",
        )
        val getter = functionBody(
            source,
            """fun\s+drawerSearchBarAtBottom\s*\(\s*context\s*:\s*Context\s*\)""",
            "drawerSearchBarAtBottom",
        )
        assertTrue(
            getter.contains("isUserUnlocked"),
            "drawerSearchBarAtBottom must not read credential storage before unlock",
        )
    }

    private fun workSource(relativePath: String): String {
        val file = workRoot().resolve(relativePath)
        assertTrue(file.isFile, "missing ${file.path}")
        return file.readText()
    }

    private fun stripComments(source: String): String =
        source.lines()
            .filterNot {
                val trimmed = it.trimStart()
                trimmed.startsWith("//") || trimmed.startsWith("*") ||
                    trimmed.startsWith("/*") || trimmed.startsWith("*/")
            }
            .joinToString("\n")

    private fun functionBody(source: String, signatureRegex: String, name: String): String {
        val match = Regex(signatureRegex).find(source) ?: fail("missing signature for $name")
        val open = source.indexOf('{', match.range.last + 1)
        assertTrue(open >= 0, "missing body for $name")
        var depth = 0
        for (i in open until source.length) {
            when (source[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return source.substring(open, i + 1)
                }
            }
        }
        fail("unbalanced body for $name")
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
