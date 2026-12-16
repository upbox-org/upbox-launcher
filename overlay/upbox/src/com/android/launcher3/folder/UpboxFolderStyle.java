package com.android.launcher3.folder;

import java.util.WeakHashMap;

import app.upbox.style.StyleRepository;
import app.upbox.style.model.FolderPreviewLayout;
import app.upbox.style.model.FolderPreviewStyle;
import app.upbox.style.model.FolderStyleConfig;
import app.upbox.style.model.PreviewPlacement;

/** upbox: applies the stack and first-app-only preview geometry in the layout rule. */
final class UpboxFolderStyle {
    // Kept separate from PreviewItemDrawingParams.hidden so folder drag/drop transitions can
    // keep using the upstream flag while previews beyond the active count stay skipped.
    private static final WeakHashMap<PreviewItemDrawingParams, Boolean> HIDDEN_PARAMS =
            new WeakHashMap<>();

    private UpboxFolderStyle() {
    }

    static boolean isHidden(PreviewItemDrawingParams params) {
        return Boolean.TRUE.equals(HIDDEN_PARAMS.get(params));
    }

    static boolean applyPreviewLayout(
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
}
