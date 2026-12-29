package app.upbox

import java.io.File
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Source guards for behaviour restored after the patch refactor in the remaining
 * ranges (build, fonts, popup, backup, nogoogle, styling, actions, search,
 * fallback icons, data, branding and direct boot).
 */
class RefactorAuditOtherRangesTest {

    @Test
    fun `both folder animations hand stack and first app icons to their own motion`() {
        // FolderMotionTest checks that this motion starts and ends exactly on the preview slots.
        val springs = workSource("src/com/android/launcher3/folder/FolderSpringAnimatorSet.kt")
        val springHook = springs.indexOf(
            "val iconAnimData = UpboxFolder.stockIcons(folder, animatorSet, folderAnimData, iconAnimData)",
        )
        assertTrue(springHook >= 0, "spring animation must ask the overlay which icons stay stock")
        assertTrue(
            springs.indexOf("iconAnimData.forEach { addContentIconAnimators(") > springHook,
            "stock icon springs must only get the icons that the overlay leaves to them",
        )
        val legacy = workSource("src/com/android/launcher3/folder/FolderAnimationManager.java")
        val legacyHook = legacy.indexOf(
            "if (UpboxFolder.animateLegacy(mFolder, a, mIsOpening, mDuration, xDistance, yDistance, " +
                "mFolderOpenInterpolator)) return a;",
        )
        assertTrue(legacyHook >= 0, "animation without springs must ask the overlay as well")
        assertTrue(
            legacy.indexOf("addPreviewItemAnimators(a, ") > legacyHook,
            "stock icon animators must be skipped for icons with their own motion",
        )
    }

    @Test
    fun `stock grid keeps the upstream icon springs`() {
        val source = workSource("src/com/android/launcher3/folder/IconAnimationData.kt")
        assertFalse(source.contains("upbox", ignoreCase = true), "Grid icon data must stay upstream")
        assertTrue(source.contains("layoutRule.scaleForItem(numItemsOnPage, page)"))
    }

    @Test
    fun `asi compatibility check runs inside the caller executor task`() {
        val source = workSource("upbox/src/app/upbox/nogoogle/AsiSearchGuard.kt")
        val takeover = functionBody(
            source,
            """fun\s+takeOverAndCheckCompatibility\s*\(\s*context\s*:\s*Context\s*\)\s*:\s*Boolean""",
        )
        assertFalse(
            takeover.contains("Executors.UI_HELPER_EXECUTOR.execute"),
            "takeOverAndCheckCompatibility must not post another task from the caller executor",
        )
        assertFalse(
            takeover.contains("checkCompatibility(context)"),
            "takeOverAndCheckCompatibility must run the check inline instead of re-posting it",
        )
        assertTrue(
            takeover.contains("runCompatibilityCheck(context)"),
            "takeOverAndCheckCompatibility must run the compatibility check in the current task",
        )
        assertTrue(
            source.contains("runCatching {"),
            "compatibility failures must still be caught and mark ASI unavailable",
        )
    }

    @Test
    fun `about view model leaves upstream link lists empty`() {
        val source = workSource("lawnchair/src/app/lawnchair/ui/preferences/about/AboutViewModel.kt")
        assertFalse(
            source.contains("topLinks = topLinks"),
            "AboutUiState must not populate upstream top links",
        )
        assertFalse(
            source.contains("bottomLinks = bottomLinks"),
            "AboutUiState must not populate upstream community and donation links",
        )
    }

    @Test
    fun `device profile reads unified badge setting directly`() {
        val source = workSource("src/com/android/launcher3/DeviceProfile.java")
        assertTrue(
            source.contains(
                "boolean showNotificationCount = app.upbox.style.StyleHooks.showNotificationCount(context);",
            ),
            "DeviceProfile must use the unified badge content setting",
        )
        assertFalse(
            source.contains("firstCached(preferenceManager2.getShowNotificationCount())"),
            "DeviceProfile must not read the legacy notification count preference",
        )
    }

    private fun workSource(relativePath: String): String {
        val file = workRoot().resolve(relativePath)
        assertTrue(file.isFile, "missing ${file.path}")
        return file.readText()
    }

    private fun functionBody(source: String, signatureRegex: String): String {
        val match = Regex(signatureRegex).find(source) ?: fail("missing signature $signatureRegex")
        val open = source.indexOf('{', match.range.last + 1)
        assertTrue(open >= 0, "missing body")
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
        fail("unbalanced body")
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
