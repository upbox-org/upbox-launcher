package app.upbox.recents

import app.upbox.recents.model.RecentsBackgroundState
import app.upbox.recents.model.RecentsBackgroundStyle
import app.upbox.recents.model.RecentsBackgroundTransition
import app.upbox.recents.model.RecentsBackgroundTransitionPolicy
import app.upbox.recents.model.RecentsBackgroundTransitionResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecentsBackgroundTransitionPolicyTest {
    private val style = RecentsBackgroundStyle(
        customBackgroundImageEnabled = true,
        imageAvailable = true,
        customBlurEnabled = true,
        blurStrengthPercent = 50,
        customOpacityEnabled = true,
        customOpacity = 0.4f,
    )

    @Test
    fun `transition mapping covers every recents direction`() {
        assertEquals(
            RecentsBackgroundTransition.HOME_TO_RECENTS,
            RecentsBackgroundTransitionPolicy.transitionFor(
                RecentsBackgroundState.HOME,
                RecentsBackgroundState.OVERVIEW,
            ),
        )
        assertEquals(
            RecentsBackgroundTransition.RECENTS_TO_HOME,
            RecentsBackgroundTransitionPolicy.transitionFor(
                RecentsBackgroundState.OVERVIEW,
                RecentsBackgroundState.HOME,
            ),
        )
        assertEquals(
            RecentsBackgroundTransition.APP_TO_RECENTS,
            RecentsBackgroundTransitionPolicy.transitionFor(
                RecentsBackgroundState.BACKGROUND_APP,
                RecentsBackgroundState.OVERVIEW,
            ),
        )
        assertEquals(
            RecentsBackgroundTransition.RECENTS_TO_APP,
            RecentsBackgroundTransitionPolicy.transitionFor(
                RecentsBackgroundState.OVERVIEW,
                RecentsBackgroundState.BACKGROUND_APP,
            ),
        )
        assertEquals(
            RecentsBackgroundTransition.RECENTS,
            RecentsBackgroundTransitionPolicy.transitionFor(
                RecentsBackgroundState.OVERVIEW,
                RecentsBackgroundState.OVERVIEW,
            ),
        )
        assertEquals(
            RecentsBackgroundTransition.INACTIVE,
            RecentsBackgroundTransitionPolicy.transitionFor(
                RecentsBackgroundState.HOME,
                RecentsBackgroundState.ALL_APPS,
            ),
        )
        assertEquals(
            RecentsBackgroundTransition.INACTIVE,
            RecentsBackgroundTransitionPolicy.transitionFor(
                RecentsBackgroundState.ALL_APPS,
                RecentsBackgroundState.OVERVIEW,
            ),
        )
        assertEquals(
            RecentsBackgroundTransition.INACTIVE,
            RecentsBackgroundTransitionPolicy.transitionFor(
                RecentsBackgroundState.OVERVIEW,
                RecentsBackgroundState.OTHER,
            ),
        )
    }

    @Test
    fun `background app to overview is active from frame 1`() {
        for (transition in listOf(
            RecentsBackgroundTransition.APP_TO_RECENTS,
            RecentsBackgroundTransition.LIVE_SWIPE_UP_FROM_APP,
        )) {
            for (progress in listOf(0f, 0.1f, 0.5f, 1f)) {
                val result = RecentsBackgroundTransitionPolicy.resolve(
                    transition = transition,
                    progress = progress,
                    style = style,
                )
                assertTrue(result.active)
                assertEquals(1f, result.intensity)
                assertEquals(1f, result.imageAlpha)
                assertEquals(0.4f, result.scrimOpacityOverride)
                assertEquals(0.5f, result.blurOverride)
            }
        }
    }

    @Test
    fun `home to overview and back track progress smoothly`() {
        val start = RecentsBackgroundTransitionPolicy.resolve(
            RecentsBackgroundTransition.HOME_TO_RECENTS,
            progress = 0f,
            style = style,
        )
        assertFalse(start.active)
        assertEquals(0f, start.imageAlpha)
        assertEquals(0f, start.scrimOpacityOverride)
        assertEquals(0f, start.blurOverride)

        val quarter = RecentsBackgroundTransitionPolicy.resolve(
            RecentsBackgroundTransition.HOME_TO_RECENTS,
            progress = 0.25f,
            style = style,
        )
        assertTrue(quarter.active)
        assertEquals(0.25f, quarter.imageAlpha)
        assertEquals(0.1f, quarter.scrimOpacityOverride)
        assertEquals(0.125f, quarter.blurOverride)

        val half = RecentsBackgroundTransitionPolicy.resolve(
            RecentsBackgroundTransition.HOME_TO_RECENTS,
            progress = 0.5f,
            style = style,
        )
        assertEquals(0.5f, half.imageAlpha)
        assertEquals(0.2f, half.scrimOpacityOverride)
        assertEquals(0.25f, half.blurOverride)

        val leaving = RecentsBackgroundTransitionPolicy.resolve(
            RecentsBackgroundTransition.RECENTS_TO_HOME,
            progress = 0.5f,
            style = style,
        )
        assertEquals(half.imageAlpha, leaving.imageAlpha)
        assertEquals(half.scrimOpacityOverride, leaving.scrimOpacityOverride)
        assertEquals(half.blurOverride, leaving.blurOverride)

        val home = RecentsBackgroundTransitionPolicy.resolve(
            RecentsBackgroundTransition.RECENTS_TO_HOME,
            progress = 0f,
            style = style,
        )
        assertFalse(home.active)
        assertEquals(0f, home.imageAlpha)
        assertEquals(0f, home.scrimOpacityOverride)
        assertEquals(0f, home.blurOverride)
    }

    @Test
    fun `live home swipe tracks overview progress`() {
        val result = RecentsBackgroundTransitionPolicy.resolve(
            RecentsBackgroundTransition.LIVE_SWIPE_UP_FROM_HOME,
            progress = 0.75f,
            style = style,
        )
        assertTrue(result.active)
        assertEquals(0.75f, result.imageAlpha)
        assertEquals(0.3f, result.scrimOpacityOverride)
        assertEquals(0.375f, result.blurOverride)
    }

    @Test
    fun `overview to background app stays active until launch settles`() {
        for (progress in listOf(0f, 0.5f, 1f)) {
            val result = RecentsBackgroundTransitionPolicy.resolve(
                RecentsBackgroundTransition.RECENTS_TO_APP,
                progress = progress,
                style = style,
            )
            assertTrue(result.active)
            assertEquals(1f, result.imageAlpha)
            assertEquals(0.4f, result.scrimOpacityOverride)
            assertEquals(0.5f, result.blurOverride)
        }
        val settled = RecentsBackgroundTransitionPolicy.resolve(
            RecentsBackgroundTransition.INACTIVE,
            progress = 1f,
            style = style,
        )
        assertFalse(settled.active)
        assertEquals(0f, settled.imageAlpha)
        assertNull(settled.scrimOpacityOverride)
        assertNull(settled.blurOverride)
    }

    @Test
    fun `settled recents is active at full target`() {
        val result = RecentsBackgroundTransitionPolicy.resolve(
            RecentsBackgroundTransition.RECENTS,
            style = style,
        )
        assertTrue(result.active)
        assertEquals(1f, result.imageAlpha)
        assertEquals(0.4f, result.scrimOpacityOverride)
        assertEquals(0.5f, result.blurOverride)
    }

    @Test
    fun `inactive states keep stock scrim blur and zero image`() {
        val result = RecentsBackgroundTransitionPolicy.resolve(
            RecentsBackgroundTransition.INACTIVE,
            progress = 1f,
            style = style,
        )
        assertFalse(result.active)
        assertEquals(0f, result.intensity)
        assertEquals(0f, result.imageAlpha)
        assertNull(result.scrimOpacityOverride)
        assertNull(result.blurOverride)
    }

    @Test
    fun `zero percent blur and opacity are explicit overrides`() {
        val zero = style.copy(
            blurStrengthPercent = 0,
            customOpacity = 0f,
        )
        val active = RecentsBackgroundTransitionPolicy.resolve(
            RecentsBackgroundTransition.APP_TO_RECENTS,
            progress = 0f,
            style = zero,
        )
        assertTrue(active.active)
        assertEquals(0f, active.scrimOpacityOverride)
        assertEquals(0f, active.blurOverride)
        assertEquals(1f, active.imageAlpha)

        val half = RecentsBackgroundTransitionPolicy.resolve(
            RecentsBackgroundTransition.HOME_TO_RECENTS,
            progress = 0.5f,
            style = zero,
        )
        assertEquals(0f, half.scrimOpacityOverride)
        assertEquals(0f, half.blurOverride)
    }

    @Test
    fun `disabled options keep stock overrides and missing image stays hidden`() {
        val disabled = RecentsBackgroundStyle(
            customBackgroundImageEnabled = false,
            imageAvailable = true,
            customBlurEnabled = false,
            blurStrengthPercent = 0,
            customOpacityEnabled = false,
            customOpacity = 0f,
        )
        val active = RecentsBackgroundTransitionPolicy.resolve(
            RecentsBackgroundTransition.RECENTS,
            style = disabled,
        )
        assertEquals(0f, active.imageAlpha)
        assertNull(active.scrimOpacityOverride)
        assertNull(active.blurOverride)

        val missing = style.copy(imageAvailable = false)
        val unavailable = RecentsBackgroundTransitionPolicy.resolve(
            RecentsBackgroundTransition.APP_TO_RECENTS,
            style = missing,
        )
        assertEquals(0f, unavailable.imageAlpha)
        assertEquals(0.4f, unavailable.scrimOpacityOverride)
        assertEquals(0.5f, unavailable.blurOverride)
    }

    @Test
    fun `progress is clamped and state transition helper matches resolve`() {
        val resolved = RecentsBackgroundTransitionPolicy.resolveStateTransition(
            RecentsBackgroundState.HOME,
            RecentsBackgroundState.OVERVIEW,
            progress = 2f,
            style = style,
        )
        assertEquals(1f, resolved.imageAlpha)
        assertEquals(0.4f, resolved.scrimOpacityOverride)
        assertEquals(0.5f, resolved.blurOverride)

        val negative = RecentsBackgroundTransitionPolicy.resolve(
            RecentsBackgroundTransition.LIVE_SWIPE_UP_FROM_HOME,
            progress = -1f,
            style = style,
        )
        assertEquals(0f, negative.intensity)
        assertFalse(negative.active)
    }
}
