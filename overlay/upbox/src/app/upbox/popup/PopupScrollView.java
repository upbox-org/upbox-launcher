// upbox: vertical scroll container for popups taller than the available screen area.
package app.upbox.popup;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.TypedValue;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.ScrollView;

import com.android.launcher3.R;

/** ScrollView with a permanently visible scrollbar and fades on the cut edges. */
public class PopupScrollView extends ScrollView {
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mRect = new RectF();
    private final int mFadeHeight;
    private final int mFadeColor;
    private final int mScrollbarWidth;
    private final int mScrollbarMargin;
    private final int mScrollbarMinThumb;
    private final int mScrollbarThumbColor;
    private final int mScrollbarTrackColor;
    private final float mScrollbarRadius;

    public PopupScrollView(Context context, int fadeColor) {
        super(context);
        float density = context.getResources().getDisplayMetrics().density;
        mFadeColor = fadeColor;
        mFadeHeight = Math.max(1, Math.round(16f * density));
        mScrollbarWidth = Math.max(1, Math.round(4f * density));
        mScrollbarMargin = Math.max(1, Math.round(3f * density));
        mScrollbarMinThumb = Math.max(1, Math.round(24f * density));
        mScrollbarRadius = mScrollbarWidth / 2f;

        TypedValue tv = new TypedValue();
        int rgb = 0x000000;
        if (context.getTheme().resolveAttribute(R.attr.popupTextColor, tv, true)
                && tv.type >= TypedValue.TYPE_FIRST_COLOR_INT
                && tv.type <= TypedValue.TYPE_LAST_COLOR_INT) {
            rgb = tv.data & 0x00ffffff;
        }
        mScrollbarTrackColor = rgb | 0x1f000000;
        mScrollbarThumbColor = rgb | 0x88000000;

        setFillViewport(false);
        // Draw the scrollbar in dispatchDraw so elevated item views cannot cover it.
        setVerticalScrollBarEnabled(false);
        setHorizontalScrollBarEnabled(false);
        setClipChildren(true);
        setClipToPadding(true);
        setFocusable(false);
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setScrollable(canScrollVertically(-1) || canScrollVertically(1));
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        int height = getHeight();
        int width = getWidth();
        if (height <= 0 || width <= 0) {
            super.dispatchDraw(canvas);
            return;
        }
        // The canvas is already translated by this View's scroll offset, so viewport coordinates
        // start at (scrollX, scrollY) inside dispatchDraw.
        int left = getScrollX();
        int top = getScrollY();
        int save = canvas.save();
        canvas.clipRect(left, top, left + width, top + height);
        super.dispatchDraw(canvas);
        canvas.restoreToCount(save);

        if (canScrollVertically(-1)) {
            drawFade(canvas, left, top, width, height, true);
        }
        if (canScrollVertically(1)) {
            drawFade(canvas, left, top, width, height, false);
        }
        drawScrollbar(canvas, left, top, width, height);
    }

    private void drawFade(Canvas canvas, int left, int top, int width, int height, boolean atTop) {
        int fade = Math.min(mFadeHeight, height);
        int start = top + (atTop ? 0 : height - fade);
        int end = top + (atTop ? fade : height);
        int transparent = mFadeColor & 0x00ffffff;
        mPaint.setShader(new LinearGradient(
                0, start, 0, end,
                atTop ? new int[]{mFadeColor, transparent} : new int[]{transparent, mFadeColor},
                null,
                Shader.TileMode.CLAMP));
        canvas.drawRect(left, start, left + width, end, mPaint);
    }

    private void drawScrollbar(Canvas canvas, int left, int top, int width, int height) {
        int range = computeVerticalScrollRange();
        int extent = computeVerticalScrollExtent();
        if (range <= extent || range <= 0 || extent <= 0) {
            return;
        }
        int barLeft = left + width - mScrollbarMargin - mScrollbarWidth;
        int barRight = barLeft + mScrollbarWidth;
        mPaint.setShader(null);

        mPaint.setColor(mScrollbarTrackColor);
        mRect.set(barLeft, top, barRight, top + height);
        canvas.drawRoundRect(mRect, mScrollbarRadius, mScrollbarRadius, mPaint);

        int thumbHeight = Math.min(height,
                Math.max(mScrollbarMinThumb, Math.round(height * (extent / (float) range))));
        int maxScroll = range - extent;
        int offset = Math.max(0, Math.min(maxScroll, computeVerticalScrollOffset()));
        int travel = height - thumbHeight;
        int thumbTop = top + (maxScroll > 0 && travel > 0
                ? Math.round(travel * (offset / (float) maxScroll))
                : 0);
        mPaint.setColor(mScrollbarThumbColor);
        mRect.set(barLeft, thumbTop, barRight, thumbTop + thumbHeight);
        canvas.drawRoundRect(mRect, mScrollbarRadius, mScrollbarRadius, mPaint);
    }
}
