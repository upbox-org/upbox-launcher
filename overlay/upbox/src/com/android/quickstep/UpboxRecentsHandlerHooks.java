// upbox: AbsSwipeUpHandler invisibility flag and card order helpers.
package com.android.quickstep;

import static com.android.launcher3.BaseActivity.INVISIBLE_BY_STATE_HANDLER;
import static com.android.launcher3.BaseActivity.STATE_HANDLER_INVISIBILITY_FLAGS;
import static com.android.quickstep.GestureState.GestureEndTarget.HOME;

import app.upbox.recents.RecentsAltModeOverlay;
import app.upbox.recents.model.RecentsLiveTileRecoveryPolicy;
import com.android.quickstep.views.RecentsView;

public final class UpboxRecentsHandlerHooks {
    private UpboxRecentsHandlerHooks() {
    }

    public static void clearInvisibilityBeforeStart(AbsSwipeUpHandler<?, ?, ?> handler) {
        if (!handler.mStateCallback.hasStates(AbsSwipeUpHandler.STATE_LAUNCHER_STARTED)
                && handler.mContainer != null) {
            handler.mContainer.clearForceInvisibleFlag(STATE_HANDLER_INVISIBILITY_FLAGS);
        }
    }

    public static void clearPendingInvisibility(AbsSwipeUpHandler<?, ?, ?> handler) {
        if (handler.mContainer == null) {
            return;
        }
        boolean keep = RecentsLiveTileRecoveryPolicy.shouldKeepPendingInvisibilityFlag(
                handler.mStateCallback.hasStates(AbsSwipeUpHandler.STATE_LAUNCHER_STARTED),
                handler.mGestureState.getEndTarget() == HOME);
        handler.mContainer.clearForceInvisibleFlag(
                keep ? INVISIBLE_BY_STATE_HANDLER : STATE_HANDLER_INVISIBILITY_FLAGS);
    }

    /** Sorts the cards once Recents is the target, before the other cards slide in. */
    static void sortCards(RecentsView<?, ?> view, GestureState gesture, boolean paused,
            BaseContainerInterface.AnimationFactory animation) {
        if (view != null) {
            // The Recents key is no swipe that could still end elsewhere.
            RecentsAltModeOverlay.onSwipe(view, gesture.getEndTarget(),
                    paused || gesture.isHandlingAtomicEvent(),
                    animation.hasRecentsEverAttachedToAppWindow());
        }
    }
}
