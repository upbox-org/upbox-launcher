package app.upbox.recents

import app.upbox.recents.model.RecentsProviderEvaluator
import app.upbox.recents.model.RecentsProviderState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecentsProviderEvaluatorTest {
    private val pkg = "app.lawnchair.upbox"
    private val component = "$pkg/com.android.quickstep.RecentsActivity"

    @Test
    fun allChecksGreenIsActive() {
        val status = RecentsProviderEvaluator.evaluate(
            configuredComponentName = component,
            packageName = pkg,
            permissionGranted = true,
            recentsEnabled = true,
        )

        assertEquals(RecentsProviderState.ACTIVE, status.state)
        assertTrue(status.state.isActive)
        assertEquals(component, status.configuredComponentName)
        assertTrue(status.permissionGranted)
        assertTrue(status.recentsEnabled)
    }

    @Test
    fun otherPackageOrMissingResourceIsOverlayMissing() {
        listOf(
            "com.android.launcher3/com.android.quickstep.RecentsActivity",
            "com.google.android.apps.nexuslauncher/.NexusLauncherActivity",
            null,
            "",
        ).forEach { configured ->
            val status = RecentsProviderEvaluator.evaluate(
                configuredComponentName = configured,
                packageName = pkg,
                permissionGranted = true,
                recentsEnabled = true,
            )

            assertEquals(RecentsProviderState.OVERLAY_MISSING, status.state, "configured=$configured")
            assertEquals(configured?.takeIf { it.isNotBlank() }, status.configuredComponentName)
        }
    }

    @Test
    fun overlayMatchesButPermissionMissingIsPermissionMissing() {
        val status = RecentsProviderEvaluator.evaluate(
            configuredComponentName = component,
            packageName = pkg,
            permissionGranted = false,
            recentsEnabled = true,
        )

        assertEquals(RecentsProviderState.PERMISSION_MISSING, status.state)
        assertEquals(component, status.configuredComponentName)
        assertEquals(false, status.permissionGranted)
        assertEquals(true, status.recentsEnabled)
    }

    @Test
    fun overlayAndPermissionOkButQuickstepDisabledIsServiceInactive() {
        val status = RecentsProviderEvaluator.evaluate(
            configuredComponentName = component,
            packageName = pkg,
            permissionGranted = true,
            recentsEnabled = false,
        )

        assertEquals(RecentsProviderState.SERVICE_INACTIVE, status.state)
        assertEquals(component, status.configuredComponentName)
        assertEquals(true, status.permissionGranted)
        assertEquals(false, status.recentsEnabled)
    }

    @Test
    fun malformedAndEmptyComponentStringsAreOverlayMissing() {
        val malformed = listOf(
            null,
            "",
            "   ",
            "not-a-component",
            "/",
            "/com.android.quickstep.RecentsActivity",
            "$pkg/",
            "$pkg/.",
            "$pkg/..",
            "$pkg/class/extra",
            " $component",
            "$component ",
            "app.lawnchair.upbox/com.android.quickstep.Recents Activity",
            "app..lawnchair/com.android.quickstep.RecentsActivity",
            "app.lawnchair.upbox/com..android.quickstep.RecentsActivity",
        )

        malformed.forEach { configured ->
            assertNull(RecentsProviderEvaluator.parseComponent(configured), "parsed=$configured")
            val status = RecentsProviderEvaluator.evaluate(
                configuredComponentName = configured,
                packageName = pkg,
                permissionGranted = true,
                recentsEnabled = true,
            )
            assertEquals(
                RecentsProviderState.OVERLAY_MISSING,
                status.state,
                "configured=$configured",
            )
        }
    }

    @Test
    fun shortClassComponentAndPriorityOrderWork() {
        val short = RecentsProviderEvaluator.parseComponent("$pkg/.RecentsActivity")
        assertEquals(
            app.upbox.recents.model.ConfiguredRecentsComponent(
                pkg,
                "$pkg.RecentsActivity",
            ),
            short,
        )

        val overlayWinsOverPermissionAndService = RecentsProviderEvaluator.evaluate(
            configuredComponentName = "other.pkg/com.android.quickstep.RecentsActivity",
            packageName = pkg,
            permissionGranted = false,
            recentsEnabled = false,
        )
        assertEquals(RecentsProviderState.OVERLAY_MISSING, overlayWinsOverPermissionAndService.state)

        val permissionWinsOverService = RecentsProviderEvaluator.evaluate(
            configuredComponentName = component,
            packageName = pkg,
            permissionGranted = false,
            recentsEnabled = false,
        )
        assertEquals(RecentsProviderState.PERMISSION_MISSING, permissionWinsOverService.state)
    }
}
