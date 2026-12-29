package com.android.launcher3.folder;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.FloatProperty;

import java.util.WeakHashMap;

import app.lawnchair.util.LawnchairUtilsKt;
import app.upbox.style.model.FolderBadgeAnimation;
import app.upbox.style.model.FolderPreviewStyle;

/**
 * upbox: fades the notification badge of a folder while the folder opens or closes, for all preview
 * styles. The badge sits on the moving folder outline and ends exactly on the badge of the closed
 * folder icon.
 */
public final class UpboxFolderBadge {

    private static final int MIN_DURATION_MS = 120;

    private static final WeakHashMap<Folder, State> STATES = new WeakHashMap<>();
    private static final WeakHashMap<Folder, Boolean> SKIP_STOCK_REVEAL = new WeakHashMap<>();
    private static final RectF OUTLINE_BOUNDS = new RectF();

    private static final class State {
        final FolderBadgeAnimation curve;
        float fraction;

        State(boolean isOpening) {
            curve = FolderBadgeAnimation.of(isOpening);
        }
    }

    private static final FloatProperty<Folder> FRACTION =
            new FloatProperty<Folder>("upboxFolderBadgeFraction") {
                @Override
                public Float get(Folder folder) {
                    State state = STATES.get(folder);
                    return state == null ? 0f : state.fraction;
                }

                @Override
                public void setValue(Folder folder, float value) {
                    State state = STATES.get(folder);
                    if (state != null) {
                        state.fraction = Math.max(0f, Math.min(1f, value));
                        folder.invalidate();
                    }
                }
            };

    private UpboxFolderBadge() {
    }

    /** Adds the badge animation to the open or close animation of a folder. */
    static void animate(Folder folder, AnimatorSet animatorSet, boolean isOpening) {
        FolderIcon icon = folder.getFolderIcon();
        if (icon != null && icon.isUpboxCoverMode()) {
            return;
        }
        if (isOpening) {
            SKIP_STOCK_REVEAL.remove(folder);
        } else {
            SKIP_STOCK_REVEAL.put(folder, Boolean.TRUE);
        }
        State state = new State(isOpening);
        STATES.put(folder, state);
        // An ObjectAnimator, because the folder speed setting is already part of this duration.
        ObjectAnimator animator = ObjectAnimator.ofFloat(folder, FRACTION, 0f, 1f);
        animator.setDuration(Math.max(MIN_DURATION_MS,
                LawnchairUtilsKt.getFolderAnimDuration(folder.getContext())));
        animatorSet.play(animator);
        animatorSet.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationCancel(Animator animation) {
                SKIP_STOCK_REVEAL.remove(folder);
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                if (STATES.remove(folder, state)) {
                    folder.invalidate();
                }
            }
        });
    }

    /** True when the badge was already revealed while the folder closed. */
    static boolean consumeCloseReveal(Folder folder) {
        return SKIP_STOCK_REVEAL.remove(folder) != null;
    }

    /** Draws the badge over a folder that opens or closes. */
    public static void draw(Folder folder, Canvas canvas, Path outline) {
        State state = STATES.get(folder);
        if (state == null || outline == null) {
            return;
        }
        FolderIcon icon = folder.getFolderIcon();
        if (icon == null || !icon.hasDot()) {
            return;
        }
        float alpha = state.curve.alphaAt(state.fraction);
        float scale = state.curve.scaleAt(state.fraction);
        if (alpha <= 0f || scale <= 0f) {
            return;
        }
        PreviewBackground background = icon.getFolderBackground();
        if (background == null || background.previewSize <= 0) {
            return;
        }
        outline.computeBounds(OUTLINE_BOUNDS, true);
        if (OUTLINE_BOUNDS.width() <= 0f || OUTLINE_BOUNDS.height() <= 0f) {
            return;
        }
        // The outline of the closed folder is (scaledRadius * 2) wide (an even, integer radius),
        // while the static FolderIcon badge is scaled from previewSize. Map the preview box by
        // the growth of the outline so the last animated frame lands on the exact static box.
        float baseSize = Math.max(1f, background.getScaledRadius() * 2f);
        float scaleX = OUTLINE_BOUNDS.width() / baseSize;
        // Grid keeps its badge, which gets stretched with the folder. The others stay round.
        float scaleY = UpboxFolder.previewStyle(folder) == FolderPreviewStyle.GRID
                ? OUTLINE_BOUNDS.height() / baseSize : scaleX;
        int save = canvas.save();
        canvas.translate(OUTLINE_BOUNDS.left, OUTLINE_BOUNDS.top);
        canvas.scale(scaleX, scaleY);
        canvas.translate(-background.basePreviewOffsetX, -background.basePreviewOffsetY);
        icon.drawBadge(canvas, scale, alpha);
        canvas.restoreToCount(save);
    }
}
