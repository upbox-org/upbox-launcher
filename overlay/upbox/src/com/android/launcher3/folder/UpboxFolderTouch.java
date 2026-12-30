package com.android.launcher3.folder;

import android.graphics.RectF;
import android.os.SystemClock;
import android.view.MotionEvent;

import com.android.launcher3.BubbleTextView;
import com.android.launcher3.graphics.PathWrapper;
import com.android.launcher3.views.BaseDragLayer;

import app.upbox.style.StyleHooks;
import app.upbox.style.model.ClosingFolderTouch;

/** upbox: keeps a closing folder from reacting to touches. */
final class UpboxFolderTouch {

    private static final RectF OUTLINE_BOUNDS = new RectF();

    private UpboxFolderTouch() {
    }

    /** True from the end of {@link Folder#close} until the closing folder is gone. */
    private static boolean isClosing(Folder folder) {
        return !folder.isOpen() && folder.getParent() != null;
    }

    /** What to do with a touch event in folder coordinates. */
    static ClosingFolderTouch classify(Folder folder, MotionEvent event) {
        boolean isClosing = isClosing(folder);
        return ClosingFolderTouch.of(
                isClosing,
                event.getActionMasked() == MotionEvent.ACTION_DOWN,
                event.getActionMasked() == MotionEvent.ACTION_CANCEL,
                isClosing && isOnOutline(folder, event),
                isClosing && isOnIcon(folder, event));
    }

    private static boolean isOnOutline(Folder folder, MotionEvent event) {
        PathWrapper outline = StyleHooks.folderClip(folder).getOutline();
        if (outline == null) {
            return true;
        }
        outline.getPath().computeBounds(OUTLINE_BOUNDS, true);
        return OUTLINE_BOUNDS.contains(event.getX(), event.getY());
    }

    private static boolean isOnIcon(Folder folder, MotionEvent event) {
        FolderIcon icon = folder.getFolderIcon();
        return icon != null && folder.mActivityContext.getDragLayer()
                .isEventOverView(icon, event, folder);
    }

    /**
     * Ends the gesture of a finger that rests on or beside a folder that is about to close, and
     * lets go of pressed icons: their views are used again for the next folder.
     *
     * @param animate true if the icons stay visible for the close animation
     */
    static void release(Folder folder, boolean animate) {
        long now = SystemClock.uptimeMillis();
        MotionEvent cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0);
        folder.dispatchTouchEvent(cancel);
        // A finger beside the folder would close it on its way up, although it is gone by then.
        folder.onControllerTouchEvent(cancel);
        cancel.recycle();
        folder.getContent().iterateOverItems((info, view) -> {
            if (view instanceof BubbleTextView icon) {
                if (animate) {
                    icon.clearPressedBackground();
                } else {
                    icon.clearPressedIconState();
                }
            }
            return false;
        });
    }

    /**
     * Skips the rest of every close animation before a folder opens. Its end would close the same
     * folder again, and would take the dimmed background away from another one.
     */
    static void finishClosing(Folder opening) {
        BaseDragLayer<?> dragLayer = opening.mActivityContext.getDragLayer();
        for (int i = dragLayer.getChildCount() - 1; i >= 0; i--) {
            if (dragLayer.getChildAt(i) instanceof Folder folder && isClosing(folder)) {
                folder.close(true);
            }
        }
    }
}
