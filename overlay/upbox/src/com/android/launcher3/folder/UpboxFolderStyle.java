package com.android.launcher3.folder;

import app.upbox.style.StyleRepository;
import app.upbox.style.model.FolderPreviewLayout;
import app.upbox.style.model.FolderPreviewStyle;
import app.upbox.style.model.PreviewPlacement;

/** upbox: applies the stack and first-app-only preview geometry in the layout rule. */
final class UpboxFolderStyle {
    private UpboxFolderStyle() {
    }

    static boolean applyPreviewLayout(
            int index,
            int curNumItems,
            PreviewItemDrawingParams params,
            float availableSpace,
            float intrinsicIconSize,
            float baselineScale,
            boolean rtl) {
        FolderPreviewStyle style = StyleRepository.current().getFolder().getPreviewStyle();
        if (style == FolderPreviewStyle.GRID) {
            return false;
        }
        PreviewPlacement placement = FolderPreviewLayout.INSTANCE.placement(
                style, index, curNumItems, availableSpace, intrinsicIconSize, rtl);
        if (placement == null) {
            return false;
        }
        params.update(placement.getTransX(), placement.getTransY(), placement.getScale());
        return true;
    }
}
