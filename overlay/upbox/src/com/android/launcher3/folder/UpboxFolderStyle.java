package com.android.launcher3.folder;

import app.upbox.style.StyleRepository;
import app.upbox.style.model.FolderPreviewLayout;
import app.upbox.style.model.FolderPreviewStyle;
import app.upbox.style.model.FolderStyleConfig;
import app.upbox.style.model.PreviewPlacement;

/** upbox: applies the stack and first-app-only preview geometry in the layout rule. */
final class UpboxFolderStyle {
    private UpboxFolderStyle() {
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
        FolderStyleConfig folder = StyleRepository.current().getFolder();
        FolderPreviewStyle style = folder.previewStyleFor(folderId);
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
