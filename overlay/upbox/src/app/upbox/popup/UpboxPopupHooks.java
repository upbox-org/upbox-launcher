// upbox: ArrowPopup fit/scroll adapter. Declared in ArrowPopup's package so the upstream
// hook stays a single call while all policy lives here and in the popup overlay classes.
package com.android.launcher3.popup;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Rect;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import com.android.launcher3.R;
import com.android.launcher3.views.BaseDragLayer;

import java.util.ArrayList;
import java.util.List;

import app.upbox.popup.PopupScrollView;
import app.upbox.popup.model.PopupFit;

public final class UpboxPopupHooks {
    private UpboxPopupHooks() {
    }

    /** Repositions the popup inside the system-bar insets and scrolls it if still too tall. */
    public static void prepare(ArrowPopup<?> popup) {
        BaseDragLayer dragLayer = popup.getPopupContainer();
        if (dragLayer == null || dragLayer.getHeight() <= 0) {
            return;
        }
        // OptionsPopupView sets its row margins after ArrowPopup's measuring pass, so measure
        // again here to get the real content height including all child margins.
        popup.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int contentWidth = popup.getMeasuredWidth();
        int contentHeight = popup.getMeasuredHeight();
        if (contentWidth <= 0 || contentHeight <= 0) {
            return;
        }

        Rect insets = dragLayer.getInsets();
        Rect target = new Rect();
        popup.getTargetObjectLocation(target);
        int extra = popup.mArrowHeight + popup.mArrowOffsetVertical
                + popup.getExtraVerticalOffset();
        PopupFit.Result fit = PopupFit.fit(
                dragLayer.getHeight(), insets.top, insets.bottom,
                target.top, target.bottom, contentHeight, extra);

        if (fit.scrollable) {
            int fadeColor = popup.mColors != null && popup.mColors.length > 0
                    && popup.mColors[0] != Color.TRANSPARENT
                    ? popup.mColors[0]
                    : popup.mArrowColor;
            wrapInScroll(popup, contentWidth, fit.height, fadeColor);
        }
        applyPlacement(popup, fit, dragLayer, insets, target);
        popup.requestLayout();
    }

    /** True when the item container of this popup is currently scrollable. */
    public static boolean hasScrollingContainer(ArrowPopup<?> popup) {
        return popup.getChildCount() == 1
                && popup.getChildAt(0) instanceof PopupScrollView;
    }

    /** Keeps accessibility initial focus on the first menu item instead of the scroll wrapper. */
    public static View initialFocusView(ArrowPopup<?> popup) {
        View first = popup.getChildCount() > 0 ? popup.getChildAt(0) : null;
        if (first == null) {
            return popup;
        }
        if (first instanceof PopupScrollView && ((PopupScrollView) first).getChildCount() > 0) {
            View content = ((PopupScrollView) first).getChildAt(0);
            if (content instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) content;
                for (int i = 0; i < group.getChildCount(); i++) {
                    View child = group.getChildAt(i);
                    if (child.getVisibility() == View.VISIBLE) {
                        return child;
                    }
                }
                if (group.getChildCount() > 0) {
                    return group.getChildAt(0);
                }
            }
        }
        return first;
    }

    private static void wrapInScroll(
            ArrowPopup<?> popup, int width, int height, int fadeColor) {
        if (hasScrollingContainer(popup)) {
            return;
        }
        Context context = popup.getContext();
        String containerTag = context.getString(R.string.popup_container_iterate_children);

        PopupScrollView scroll = new PopupScrollView(context, fadeColor);
        // Tagging both wrapper levels makes ArrowPopup's stock fade-in walk through to the
        // original item views instead of fading only the two new containers.
        scroll.setTag(containerTag);
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setTag(containerTag);

        List<View> children = new ArrayList<>();
        for (int i = 0; i < popup.getChildCount(); i++) {
            children.add(popup.getChildAt(i));
        }
        popup.removeAllViews();
        for (View child : children) {
            content.addView(child, linearParams(child.getLayoutParams()));
        }

        FrameLayout.LayoutParams contentParams =
                new FrameLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        scroll.addView(content, contentParams);
        LinearLayout.LayoutParams scrollParams =
                new LinearLayout.LayoutParams(width, height);
        popup.addView(scroll, scrollParams);
        popup.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
    }

    private static LinearLayout.LayoutParams linearParams(ViewGroup.LayoutParams params) {
        if (params instanceof LinearLayout.LayoutParams) {
            return (LinearLayout.LayoutParams) params;
        }
        LinearLayout.LayoutParams out = params != null
                ? new LinearLayout.LayoutParams(params.width, params.height)
                : new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        if (params instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams margins = (ViewGroup.MarginLayoutParams) params;
            out.setMargins(margins.leftMargin, margins.topMargin,
                    margins.rightMargin, margins.bottomMargin);
        }
        return out;
    }

    private static void applyPlacement(
            ArrowPopup<?> popup, PopupFit.Result fit, BaseDragLayer dragLayer,
            Rect insets, Rect target) {
        popup.mGravity = 0;
        boolean above = fit.placement == PopupFit.Placement.ABOVE;
        if (fit.placement == PopupFit.Placement.MIDDLE) {
            // Pivot the open animation from the side nearest the original touch.
            above = target.centerY() > dragLayer.getHeight() / 2;
        }
        popup.mIsAboveIcon = above;

        if (popup.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) popup.getLayoutParams();
            lp.gravity = Gravity.TOP;
            lp.topMargin = fit.top;
            lp.bottomMargin = 0;
        }

        View arrow = popup.mArrow;
        if (arrow.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams arrowLp =
                    (FrameLayout.LayoutParams) arrow.getLayoutParams();
            arrowLp.gravity = Gravity.TOP;
            arrowLp.bottomMargin = 0;
            if (fit.showArrow) {
                int arrowTop = above
                        ? fit.top + fit.height + popup.mArrowOffsetVertical
                        : fit.top - popup.mArrowHeight - popup.mArrowOffsetVertical;
                // The drag layer adds system-bar insets to a newly added child's margins.
                arrowLp.topMargin = arrowTop - insets.top;
            } else {
                arrowLp.topMargin = fit.top - insets.top;
            }
        }
        arrow.setVisibility(fit.showArrow ? View.VISIBLE : View.INVISIBLE);
    }
}
