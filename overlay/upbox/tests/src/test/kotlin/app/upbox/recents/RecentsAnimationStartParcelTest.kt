package app.upbox.recents

import app.upbox.recents.model.RecentsAnimationStartLayout
import app.upbox.recents.model.RecentsAnimationStartParcel
import kotlin.test.Test
import kotlin.test.assertEquals

class RecentsAnimationStartParcelTest {
    @Test
    fun android16InitialUsesLegacyLayoutWithMinimizedHomeBounds() {
        assertEquals(
            RecentsAnimationStartLayout.WITH_MINIMIZED_HOME_BOUNDS,
            RecentsAnimationStartParcel.primaryLayout(36, 3_600_000),
        )
        assertEquals(
            listOf(
                "controller",
                "apps",
                "wallpapers",
                "homeContentInsets",
                "minimizedHomeBounds",
                "extras",
                "transitionInfo",
            ),
            RecentsAnimationStartLayout.WITH_MINIMIZED_HOME_BOUNDS.fields,
        )
        assertEquals(
            listOf(
                RecentsAnimationStartLayout.WITH_MINIMIZED_HOME_BOUNDS,
                RecentsAnimationStartLayout.WITHOUT_MINIMIZED_HOME_BOUNDS,
            ),
            RecentsAnimationStartParcel.layoutAttempts(36, 3_600_000),
        )
    }

    @Test
    fun android16Qpr361UsesCompactLayoutWithoutMinimizedHomeBounds() {
        assertEquals(
            RecentsAnimationStartLayout.WITHOUT_MINIMIZED_HOME_BOUNDS,
            RecentsAnimationStartParcel.primaryLayout(36, 3_600_001),
        )
        assertEquals(
            listOf(
                "controller",
                "apps",
                "wallpapers",
                "homeContentInsets",
                "extras",
                "transitionInfo",
            ),
            RecentsAnimationStartLayout.WITHOUT_MINIMIZED_HOME_BOUNDS.fields,
        )
        assertEquals(
            listOf(
                RecentsAnimationStartLayout.WITHOUT_MINIMIZED_HOME_BOUNDS,
                RecentsAnimationStartLayout.WITH_MINIMIZED_HOME_BOUNDS,
            ),
            RecentsAnimationStartParcel.layoutAttempts(36, 3_600_001),
        )
    }

    @Test
    fun android16QprFallsBackToRoBuildVersionSdkFullProperty() {
        assertEquals(
            RecentsAnimationStartLayout.WITHOUT_MINIMIZED_HOME_BOUNDS,
            RecentsAnimationStartParcel.primaryLayout(36, 0, "36.1"),
        )
        assertEquals(
            RecentsAnimationStartLayout.WITH_MINIMIZED_HOME_BOUNDS,
            RecentsAnimationStartParcel.primaryLayout(36, 0, "36.0"),
        )
    }

    @Test
    fun android17UsesCompactLayout() {
        assertEquals(
            RecentsAnimationStartLayout.WITHOUT_MINIMIZED_HOME_BOUNDS,
            RecentsAnimationStartParcel.primaryLayout(37, 3_700_000),
        )
        assertEquals(
            RecentsAnimationStartLayout.WITHOUT_MINIMIZED_HOME_BOUNDS,
            RecentsAnimationStartParcel.primaryLayout(37, 0, ""),
        )
    }

    @Test
    fun olderAndroidUsesLegacyLayout() {
        assertEquals(
            RecentsAnimationStartLayout.WITH_MINIMIZED_HOME_BOUNDS,
            RecentsAnimationStartParcel.primaryLayout(35, 0),
        )
    }
}
