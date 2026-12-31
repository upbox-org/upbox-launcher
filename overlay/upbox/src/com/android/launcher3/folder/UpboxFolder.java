package com.android.launcher3.folder;

import static androidx.dynamicanimation.animation.DynamicAnimation.MIN_VISIBLE_CHANGE_PIXELS;
import static androidx.dynamicanimation.animation.DynamicAnimation.MIN_VISIBLE_CHANGE_SCALE;

import android.animation.AnimatorSet;
import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.View;

import com.android.launcher3.anim.SpringAnimationBuilder;
import com.android.launcher3.graphics.PathWrapper;
import com.android.launcher3.graphics.ShapeDelegate;
import com.android.launcher3.icons.DotRenderer;
import com.android.launcher3.dot.DotInfo;
import com.android.launcher3.dot.FolderDotInfo;
import com.android.launcher3.model.data.FolderInfo;

import java.util.Collections;
import java.util.List;
import java.util.WeakHashMap;

import app.upbox.style.StyleHooks;
import app.upbox.style.StyleRepository;
import app.upbox.style.model.FolderPreviewLayout;
import app.upbox.style.model.FolderPreviewStyle;
import app.upbox.style.model.FolderSpringEasing;
import app.upbox.style.model.FolderStyleConfig;
import app.upbox.style.model.PreviewPlacement;

/** upbox: folder preview layout, animation and badge bridge for upstream hooks. */
public final class UpboxFolder {
    // Kept separate from PreviewItemDrawingParams.hidden so folder drag/drop transitions can
    // keep using the upstream flag while previews beyond the active count stay skipped.
    private static final WeakHashMap<PreviewItemDrawingParams, Boolean> HIDDEN_PARAMS =
            new WeakHashMap<>();

    private UpboxFolder() {
    }

    static boolean isHidden(PreviewItemDrawingParams params) {
        return Boolean.TRUE.equals(HIDDEN_PARAMS.get(params));
    }

    static boolean apply(
            int folderId,
            int index,
            int curNumItems,
            PreviewItemDrawingParams params,
            float availableSpace,
            float intrinsicIconSize,
            float baselineScale,
            boolean rtl) {
        if (index < 0) {
            // Enter/exit transition items keep their stock layout-rule positions.
            return false;
        }
        FolderStyleConfig folder = StyleRepository.current().getFolder();
        FolderPreviewStyle style = folder.previewStyleFor(folderId);
        if (style == FolderPreviewStyle.GRID) {
            HIDDEN_PARAMS.remove(params);
            return false;
        }
        PreviewPlacement placement = FolderPreviewLayout.INSTANCE.placement(
                style, index, curNumItems, availableSpace, intrinsicIconSize, rtl);
        if (placement == null) {
            HIDDEN_PARAMS.remove(params);
            return false;
        }
        params.update(placement.getTransX(), placement.getTransY(), placement.getScale());
        if (placement.getHidden()) {
            HIDDEN_PARAMS.put(params, Boolean.TRUE);
        } else {
            HIDDEN_PARAMS.remove(params);
        }
        return true;
    }

    static FolderPreviewStyle previewStyle(Folder folder) {
        int folderId = folder.mInfo != null ? folder.mInfo.id : -1;
        return StyleRepository.current().getFolder().previewStyleFor(folderId);
    }

    /** Icons of the first page that belong to the closed preview, front item first. */
    static List<View> previewIcons(Folder folder) {
        return FolderGridOrganizer
                .createFolderGridOrganizer(folder.mActivityContext.getDeviceProfile())
                .setFolderInfo(folder.mInfo)
                .previewItemsForPage(0, folder.getIconsInReadingOrder());
    }

    /**
     * Adds the folder badge and, for the Stack and First app previews, the motion of the icons to a
     * folder animation.
     *
     * @return the icons that get the stock springs: all for Grid, none if they have their own motion
     */
    static List<IconAnimationData> stockIcons(Folder folder, AnimatorSet animatorSet,
            FolderAnimationData folderData, List<IconAnimationData> icons) {
        boolean isGrid = previewStyle(folder) == FolderPreviewStyle.GRID;
        if (isGrid && icons.isEmpty()) {
            return icons;
        }
        boolean isOpening = folderData.isOpening();
        UpboxFolderBadge.animate(folder, animatorSet, isOpening);
        if (isGrid) {
            return icons;
        }
        boolean moved = UpboxFolderMotion.animate(folder, animatorSet, isOpening,
                folderData.getXDistance(), folderData.getYDistance(),
                stockDuration(folder.getContext(), folderData, icons),
                FolderSpringEasing.INSTANCE);
        return moved ? Collections.emptyList() : icons;
    }

    /**
     * Same as {@link #stockIcons} for the animation without springs.
     *
     * @return true if the icons have their own motion
     */
    static boolean animateLegacy(Folder folder, AnimatorSet animatorSet, boolean isOpening,
            int duration, float closedX, float closedY, TimeInterpolator interpolator) {
        UpboxFolderBadge.animate(folder, animatorSet, isOpening);
        return UpboxFolderMotion.animate(folder, animatorSet, isOpening, closedX, closedY,
                duration, interpolator::getInterpolation);
    }

    /** Time until the last stock icon spring rests, so that all preview styles take equally long. */
    private static long stockDuration(Context context, FolderAnimationData folderData,
            List<IconAnimationData> icons) {
        if (icons.isEmpty()) {
            // A dragged item can open the folder on a page that is still empty. The icons of the
            // preview then keep up with the folder itself.
            return travelDuration(context, folderData.getXDistance(), folderData.getYDistance(),
                    folderData.getInitialFolderScale());
        }
        long longest = 0;
        for (IconAnimationData icon : icons) {
            longest = Math.max(longest, icon.getIconDelay() + travelDuration(context,
                    icon.getXDistance(), icon.getYDistance(), icon.getInitialIconScale()));
        }
        return longest;
    }

    /** Time that the springs for the way and the scale of one view need, at least 1 ms. */
    private static long travelDuration(Context context, float x, float y, float scale) {
        return Math.max(1, Math.max(
                springDuration(context, scale, 1f, MIN_VISIBLE_CHANGE_SCALE), Math.max(
                        springDuration(context, x, 0f, MIN_VISIBLE_CHANGE_PIXELS),
                        springDuration(context, y, 0f, MIN_VISIBLE_CHANGE_PIXELS))));
    }

    private static long springDuration(Context context, float from, float to, float minChange) {
        return new SpringAnimationBuilder(context)
                .setStiffness(FolderSpringEasing.STIFFNESS)
                .setDampingRatio(FolderSpringEasing.DAMPING_RATIO)
                .setStartValue(from)
                .setEndValue(to)
                .setMinimumVisibleChange(minChange)
                .computeParams()
                .getDuration();
    }

    static void drawCoverBadge(FolderIcon icon, Canvas canvas, DotRenderer renderer,
            DotRenderer.DrawParams params, DotInfo info, int iconSize, int color) {
        int count = info == null ? 0 : info.getNotificationCount();
        StyleHooks.drawNotificationBadge(icon.getContext(), canvas, renderer, params, count,
                iconSize, color);
    }

    static void drawFolderBadge(FolderIcon icon, Canvas canvas, DotRenderer renderer,
            DotRenderer.DrawParams params, FolderDotInfo dotInfo, int iconSize,
            FolderInfo folderInfo) {
        StyleHooks.drawFolderNotificationBadge(icon.getContext(), canvas, renderer, params,
                dotInfo.getNotificationCount(), iconSize, folderInfo);
    }

    static boolean drawBorder(Context context, ShapeDelegate shape, Canvas canvas,
            float offsetX, float offsetY, float radius, Paint paint) {
        return StyleHooks.drawFolderBorder(context, shape, canvas, offsetX, offsetY, radius,
                paint);
    }

    static void updateStyle(Folder folder, boolean isOpen, Runnable center) {
        StyleHooks.updateOpenFolderStyle(folder);
        if (isOpen) {
            center.run();
        }
    }

    static void drawAnimBadge(Folder folder, Canvas canvas, PathWrapper clipPath) {
        StyleHooks.drawFolderAnimationBadge(folder, canvas,
                clipPath != null ? clipPath.getPath() : null);
    }

    static boolean consumeBadgeReveal(Folder folder) {
        return UpboxFolderBadge.consumeCloseReveal(folder);
    }

    /** upbox: device profile of a folder for opened-shape geometry. */
    public static com.android.launcher3.DeviceProfile deviceProfile(Folder folder) {
        return folder.mActivityContext.getDeviceProfile();
    }

    /** upbox: usable bounds for an opened folder, including stock screen edge margins. */
    public static Rect openFolderBounds(Folder folder) {
        return folder.mActivityContext.getDeviceProfile().getAbsoluteOpenFolderBounds(false);
    }

    static void drawDot(FolderIcon icon, Canvas canvas, float alpha) {
        StyleHooks.setFolderAnimationBadgeAlpha(alpha);
        try {
            icon.drawDot(canvas);
        } finally {
            StyleHooks.setFolderAnimationBadgeAlpha(1f);
        }
    }

    static ValueAnimator reveal(Context context, Folder folder, ShapeDelegate shape,
            Rect start, Rect end, float radius, boolean reversed) {
        return StyleHooks.createOpenFolderRevealAnimator(context, folder, shape, start, end,
                radius, reversed);
    }

    static ValueAnimator revealContent(Context context, Folder folder, ShapeDelegate shape,
            Rect start, Rect end, float radius, boolean reversed) {
        if (previewStyle(folder) != FolderPreviewStyle.GRID) {
            // UpboxFolderMotion clips its icons itself; the stock clip is narrower than the folder.
            return ValueAnimator.ofFloat(0f, 1f).setDuration(1);
        }
        return StyleHooks.createOpenFolderRevealAnimator(context, folder, folder.getContent(),
                shape, start, end, radius, reversed);
    }

    static ValueAnimator revealBackground(Folder folder, ShapeDelegate shape, Rect start,
            Rect end, float radius, boolean reversed) {
        return reveal(folder.getContext(), folder, shape, start, end, radius, reversed);
    }

    static ValueAnimator revealContent(Folder folder, ShapeDelegate shape, Rect start,
            Rect end, float radius, boolean reversed) {
        return revealContent(folder.getContext(), folder, shape, start, end, radius, reversed);
    }
}
