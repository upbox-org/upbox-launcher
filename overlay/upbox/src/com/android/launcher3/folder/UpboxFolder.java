package com.android.launcher3.folder;

import android.animation.AnimatorSet;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;

import com.android.launcher3.graphics.PathWrapper;
import com.android.launcher3.graphics.ShapeDelegate;
import com.android.launcher3.icons.DotRenderer;
import com.android.launcher3.dot.DotInfo;
import com.android.launcher3.dot.FolderDotInfo;
import com.android.launcher3.model.data.FolderInfo;

import java.util.WeakHashMap;
import java.util.function.Consumer;

import app.upbox.style.StyleHooks;
import app.upbox.style.StyleRepository;
import app.upbox.style.model.FolderPreviewLayout;
import app.upbox.style.model.FolderPreviewStyle;
import app.upbox.style.model.FolderStyleConfig;
import app.upbox.style.model.PreviewPlacement;

/** upbox: folder preview layout, animation and badge bridge for upstream hooks. */
final class UpboxFolder {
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
        PreviewPlacement placement = FolderPreviewLayout.INSTANCE.animationAnchor(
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

    static void computeSpringParams(
            ClippedFolderIconLayoutRule rule,
            int index,
            int numItemsOnPage,
            int page,
            PreviewItemDrawingParams params) {
        int pageLayoutCount =
                numItemsOnPage < ClippedFolderIconLayoutRule.MAX_NUM_ITEMS_IN_PREVIEW && page > 0
                        ? ClippedFolderIconLayoutRule.MAX_NUM_ITEMS_IN_PREVIEW
                        : numItemsOnPage;
        rule.computeSpringAnimationItemParams(index, pageLayoutCount, page, params);
    }

    static int order(ViewGroup container, int childCount, int i) {
        return StyleHooks.folderChildDrawingOrder(container, childCount, i);
    }

    static float[] fit(FolderAnimationData data, FolderIcon folderIcon, View icon, int index,
            int itemCount, float defaultX, float defaultY, float defaultScale) {
        return UpboxFolderCloseAnimation.alignIconOrDefault(data, folderIcon, icon, index,
                itemCount, defaultX, defaultY, defaultScale);
    }

    static float[] fitLegacy(Folder folder, FolderIcon folderIcon, View icon, int index,
            int itemCount, float defaultX, float defaultY, float defaultScale) {
        return UpboxFolderCloseAnimation.alignLegacyIconOrDefault(folder, folderIcon, icon, index,
                itemCount, defaultX, defaultY, defaultScale);
    }

    static boolean addAnimators(Context context, AnimatorSet animatorSet, IconAnimationData data) {
        return UpboxFolderCloseAnimation.addIconAnimators(context, animatorSet, data);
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

    static float badge(Canvas canvas, float alpha, float previousScale,
            Consumer<Canvas> drawDot) {
        StyleHooks.setFolderAnimationBadgeAlpha(alpha);
        try {
            drawDot.accept(canvas);
        } finally {
            StyleHooks.setFolderAnimationBadgeAlpha(1f);
        }
        return previousScale;
    }

    static ValueAnimator reveal(Context context, Folder folder, ShapeDelegate shape,
            Rect start, Rect end, float radius, boolean reversed) {
        return StyleHooks.createOpenFolderRevealAnimator(context, folder, shape, start, end,
                radius, reversed);
    }

    static ValueAnimator revealContent(Context context, Folder folder, ShapeDelegate shape,
            Rect start, Rect end, float radius, boolean reversed) {
        return StyleHooks.createOpenFolderRevealAnimator(context, folder, folder.getContent(),
                shape, start, end, radius, reversed);
    }

    static ValueAnimator revealBackground(Folder folder, ShapeDelegate shape, Rect start,
            Rect end, float radius, boolean reversed) {
        return StyleHooks.createOpenFolderRevealAnimator(folder.getContext(), folder, shape,
                start, end, radius, reversed);
    }

    static ValueAnimator revealContent(Folder folder, ShapeDelegate shape, Rect start,
            Rect end, float radius, boolean reversed) {
        return StyleHooks.createOpenFolderRevealAnimator(folder.getContext(), folder,
                folder.getContent(), shape, start, end, radius, reversed);
    }
}
