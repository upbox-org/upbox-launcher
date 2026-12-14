// upbox: Android-free placement and scrolling decision math for ArrowPopup menus.
// Kept in the overlay so the JVM tests can cover screen heights, insets and item counts.
package app.upbox.popup.model;

/**
 * Decides where a Launcher popup goes vertically inside the drag layer and whether its
 * items need a scroll container.
 *
 * <p>All coordinates are drag-layer pixels. {@code contentHeight} is the measured popup
 * height including child margins. {@code extraVerticalSpace} is the gap reserved for the
 * arrow and its vertical padding.
 */
public final class PopupFit {
    public enum Placement {
        /** Popup sits above the target, arrow on its bottom edge. */
        ABOVE,
        /** Popup sits below the target, arrow on its top edge. */
        BELOW,
        /** Popup is centered inside the system-bar inset area, arrow hidden. */
        MIDDLE
    }

    public static final class Result {
        public final Placement placement;
        /** Absolute top of the popup in drag-layer coordinates. */
        public final int top;
        /** Visible popup height: content height, or the available height when scrolling. */
        public final int height;
        public final boolean scrollable;
        public final boolean showArrow;

        Result(Placement placement, int top, int height, boolean scrollable, boolean showArrow) {
            this.placement = placement;
            this.top = top;
            this.height = height;
            this.scrollable = scrollable;
            this.showArrow = showArrow;
        }
    }

    private PopupFit() {
    }

    public static Result fit(
            int dragLayerHeight,
            int insetTop,
            int insetBottom,
            int targetTop,
            int targetBottom,
            int contentHeight,
            int extraVerticalSpace) {
        int topInset = Math.max(0, insetTop);
        int bottomInset = Math.max(0, insetBottom);
        int availableTop = topInset;
        int availableBottom = Math.max(availableTop, dragLayerHeight - bottomInset);
        int availableHeight = availableBottom - availableTop;
        int content = Math.max(0, contentHeight);
        int gap = Math.max(0, extraVerticalSpace);

        if (content > availableHeight) {
            // Keep the full available height instead of snapping to whole item heights so the
            // cut row remains partially visible and signals that the menu scrolls.
            return new Result(Placement.MIDDLE, availableTop, availableHeight, true, false);
        }

        int aboveTop = targetTop - gap - content;
        if (aboveTop >= availableTop && aboveTop + content <= availableBottom) {
            return new Result(Placement.ABOVE, aboveTop, content, false, true);
        }

        int belowTop = targetBottom + gap;
        if (belowTop >= availableTop && belowTop + content <= availableBottom) {
            return new Result(Placement.BELOW, belowTop, content, false, true);
        }

        // Neither side has room although the menu fits: center inside the inset area rather
        // than the full drag layer so the system bars never cover it.
        int middleTop = availableTop + (availableHeight - content) / 2;
        return new Result(Placement.MIDDLE, middleTop, content, false, false);
    }
}
