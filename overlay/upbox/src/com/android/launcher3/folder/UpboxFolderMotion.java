package com.android.launcher3.folder;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.util.ArrayMap;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.LinearInterpolator;

import com.android.launcher3.BubbleTextView;
import com.android.launcher3.CellLayout;
import com.android.launcher3.ShortcutAndWidgetContainer;
import com.android.launcher3.Utilities;
import com.android.launcher3.apppairs.AppPairIcon;
import com.android.launcher3.dragndrop.DraggableView;
import com.android.launcher3.graphics.PathWrapper;

import java.util.ArrayList;
import java.util.List;

import app.upbox.style.FolderClip;
import app.upbox.style.StyleHooks;
import app.upbox.style.model.FolderIconTransform;
import app.upbox.style.model.FolderMotion;
import app.upbox.style.model.FolderMotionEasing;
import app.upbox.style.model.FolderPreviewLayout;
import app.upbox.style.model.FolderPreviewStyle;

/**
 * upbox: moves the icons of a folder with the Stack or First app preview while it opens or closes.
 *
 * <p>{@link FolderMotion} decides where every icon is. This class hands it the cells of the icons
 * and writes the result to the icon views, right before each frame is drawn: an opening folder is
 * laid out only after its animation has started, and at that point all other animators of the
 * folder have their values for the frame, whatever their order.
 *
 * <p>Everything is allocated when the animation starts, and the icon views need no extra layer.
 */
public final class UpboxFolderMotion extends AnimatorListenerAdapter
        implements ValueAnimator.AnimatorUpdateListener, ViewTreeObserver.OnPreDrawListener {

    /** Folder progress from which on the background has the shape of the open folder. */
    private static final float OPEN_SHAPE_START = 0.998f;

    private static final ArrayMap<Folder, UpboxFolderMotion> RUNNING = new ArrayMap<>();
    private static final ArrayMap<View, Item> ITEMS = new ArrayMap<>();
    private static final ArrayMap<ViewGroup, int[]> DRAW_ORDERS = new ArrayMap<>();

    private static final Paint BACKDROP_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Rect ICON_BOUNDS = new Rect();

    /** One icon on its way. */
    private static final class Item {
        final View view;
        final BubbleTextView title;
        // Resting pivot of the view in the folder content, and the way from there to its icon.
        float pivotX;
        float pivotY;
        float armX;
        float armY;
        float iconSize;
        /** Label opacity and app badge scale. */
        float detail = 1f;
        /** Opacity of the Stack disc. */
        float backdrop;

        Item(View view) {
            this.view = view;
            title = view instanceof AppPairIcon pair
                    ? pair.getTitleTextView() : (BubbleTextView) view;
        }

        void update(float detail, float backdrop) {
            if (this.detail != detail || this.backdrop != backdrop) {
                this.detail = detail;
                this.backdrop = backdrop;
                view.invalidate();
            }
            BubbleTextView.TEXT_ALPHA_PROPERTY.setValue(title, detail);
        }
    }

    private final Folder mFolder;
    private final FolderPagedView mContent;
    private final FolderMotion mMotion;
    private final FolderClip mClip;
    private final Item[] mItems;
    private final boolean mIsOpening;
    // Way of the folder view from its open position to the closed icon.
    private final float mClosedX;
    private final float mClosedY;

    private final Path mIconClip = new Path();
    private final float[] mUncutPart = new float[4];
    private final List<ShortcutAndWidgetContainer> mOrdered = new ArrayList<>();
    /** Other pages and icons of the first page, which must not show up beside the open page. */
    private final List<View> mHidden = new ArrayList<>();
    private CellLayout mRaisedPage;
    private boolean mPagesClipIcons;
    private boolean mFillsOutline;
    private int mStartScrollX;

    private float mElapsedMs;
    private float mDurationMs;
    private boolean mArranged;
    private ViewTreeObserver mObserver;

    private UpboxFolderMotion(Folder folder, FolderMotion motion, List<View> icons,
            boolean isOpening, float closedX, float closedY) {
        mFolder = folder;
        mContent = folder.getContent();
        mMotion = motion;
        mClip = StyleHooks.folderClip(folder);
        mItems = new Item[icons.size()];
        for (int i = 0; i < mItems.length; i++) {
            mItems[i] = new Item(icons.get(i));
        }
        mIsOpening = isOpening;
        mClosedX = closedX;
        mClosedY = closedY;
    }

    /**
     * Adds the motion of the icons to the open or close animation of a folder.
     *
     * @param closedX translation of the folder view that puts it on the closed icon
     * @param duration time that the icons of the stock Grid would take
     * @return false for Grid, which keeps the stock animation, and for folders without icons
     */
    static boolean animate(Folder folder, AnimatorSet animatorSet, boolean isOpening,
            float closedX, float closedY, long duration, FolderMotionEasing easing) {
        FolderPreviewStyle style = UpboxFolder.previewStyle(folder);
        List<View> preview = UpboxFolder.previewIcons(folder);
        int visible = FolderPreviewLayout.INSTANCE.visibleCount(style, preview.size());
        List<View> icons = new ArrayList<>(preview.subList(0, visible));
        for (View icon : folder.getItemsOnPage(folder.getContent().getCurrentPage())) {
            if (!icons.contains(icon)) {
                icons.add(icon);
            }
        }
        FolderMotion motion = icons.isEmpty() ? null : FolderMotion.create(style, icons.size(),
                preview.size(), Utilities.isRtl(folder.getResources()), isOpening, easing);
        if (motion == null) {
            return false;
        }
        UpboxFolderMotion bridge =
                new UpboxFolderMotion(folder, motion, icons, isOpening, closedX, closedY);
        bridge.readClosedIcon(folder.getFolderIcon());
        ValueAnimator clock = ValueAnimator.ofFloat(0f, 1f).setDuration(duration);
        clock.setInterpolator(new LinearInterpolator());
        clock.addUpdateListener(bridge);
        animatorSet.play(clock);
        animatorSet.addListener(bridge);
        return true;
    }

    /** Remembers where the closed preview is drawn, before the workspace behind it is scaled. */
    private void readClosedIcon(FolderIcon icon) {
        PreviewBackground background = icon.getFolderBackground();
        Rect bounds = new Rect();
        float scale = mFolder.mActivityContext.getDragLayer()
                .getDescendantRectRelativeToSelf(icon, bounds);
        mMotion.setPreview(bounds.left + background.basePreviewOffsetX * scale,
                bounds.top + background.basePreviewOffsetY * scale, background.previewSize * scale);
    }

    @Override
    public void onAnimationStart(Animator animation) {
        if (mObserver != null) {
            return;
        }
        mObserver = mFolder.getViewTreeObserver();
        mObserver.addOnPreDrawListener(this);
        RUNNING.put(mFolder, this);
        for (Item item : mItems) {
            ITEMS.put(item.view, item);
        }
    }

    @Override
    public void onAnimationUpdate(ValueAnimator clock) {
        mDurationMs = clock.getDuration();
        mElapsedMs = clock.getAnimatedFraction() * mDurationMs;
        mFolder.invalidate();
    }

    @Override
    public boolean onPreDraw() {
        float contentScale = mContent.getScaleX();
        if (mFolder.getParent() != null && mFolder.isLaidOut() && contentScale > 0f) {
            float open = mClip.getProgress();
            readCells();
            if (!mArranged) {
                mArranged = true;
                mMotion.arrange();
                arrangePages();
            } else if (mContent.getScrollX() != mStartScrollX) {
                // The user already turns the page, although the folder is still opening.
                showHidden();
            }
            mMotion.update(mElapsedMs, mDurationMs, open, contentScale);
            placeIcons(open, contentScale);
            fillOutline(open < OPEN_SHAPE_START);
            updateClip(open);
        }
        return true;
    }

    /** True while the icon still belongs to this folder; it can be removed while the folder moves. */
    private boolean isBound(View icon) {
        return icon.getParent() instanceof View container
                && container.getParent() instanceof View page && page.getParent() == mContent;
    }

    private void readCells() {
        mMotion.setFolder(
                mFolder.getLeft(), mFolder.getTop(), mFolder.getWidth(), mFolder.getHeight());
        View openPage = mContent.getPageAt(mContent.getCurrentPage());
        float left = mFolder.getLeft() + mContent.getLeft() - mContent.getScrollX();
        float top = mFolder.getTop() + mContent.getTop();
        for (int i = 0; i < mItems.length; i++) {
            Item item = mItems[i];
            View icon = item.view;
            if (!isBound(icon)) {
                continue;
            }
            View container = (View) icon.getParent();
            View page = (View) container.getParent();
            float x = page.getLeft() + container.getLeft() + icon.getLeft();
            float y = page.getTop() + container.getTop() + icon.getTop();
            ((DraggableView) icon).getWorkspaceVisualDragBounds(ICON_BOUNDS);
            item.pivotX = x + icon.getPivotX();
            item.pivotY = y + icon.getPivotY();
            item.armX = ICON_BOUNDS.exactCenterX() - icon.getPivotX();
            item.armY = ICON_BOUNDS.exactCenterY() - icon.getPivotY();
            // Not the width of the bounds: those of an app pair only hold its colored background.
            item.iconSize = item.title.getIconSize();
            // The first page counts as the neighbor of the open page, however far away it is.
            float skipped = page == openPage || openPage == null ? 0f
                    : openPage.getLeft() - page.getLeft()
                            + Math.copySign(mFolder.getWidth(), page.getLeft() - openPage.getLeft());
            mMotion.setCell(i, left + x + skipped + ICON_BOUNDS.exactCenterX(),
                    top + y + ICON_BOUNDS.exactCenterY(), item.iconSize);
        }
    }

    private void placeIcons(float open, float contentScale) {
        // The folder view itself swings with its spring and takes the icons along.
        float originX = mFolder.getLeft() + mClosedX * (1f - open) + mContent.getLeft()
                - mContent.getScrollX() * contentScale;
        float originY = mFolder.getTop() + mClosedY * (1f - open) + mContent.getTop();
        for (int i = 0; i < mItems.length; i++) {
            Item item = mItems[i];
            if (!isBound(item.view) || item.iconSize <= 0f) {
                continue;
            }
            float scale = FolderIconTransform.scale(
                    mMotion.getSize()[i], item.iconSize, contentScale);
            item.view.setScaleX(scale);
            item.view.setScaleY(scale);
            item.view.setTranslationX(FolderIconTransform.translation(mMotion.getCenterX()[i],
                    originX, contentScale, item.pivotX, item.armX, scale));
            item.view.setTranslationY(FolderIconTransform.translation(mMotion.getCenterY()[i],
                    originY, contentScale, item.pivotY, item.armY, scale));
            item.view.setAlpha(mMotion.getAlpha()[i]);
            item.update(mMotion.detail(i), mMotion.backdrop(i));
        }
    }

    /**
     * The background of a folder has the shape of the open folder, which would leave parts of a
     * smaller outline empty. It becomes a plain rectangle as long as the outline shapes it.
     */
    private void fillOutline(boolean fill) {
        if (mFillsOutline != fill) {
            mFillsOutline = fill;
            StyleHooks.setPlainFolderBackground(mFolder, fill);
        }
    }

    /** Clips the icons to the folder outline, except for those parts that must not be cut off. */
    private void updateClip(float open) {
        PathWrapper outline = mClip.getOutline();
        if (outline == null || outline.getPath().isEmpty()) {
            return;
        }
        mIconClip.set(outline.getPath());
        mIconClip.setFillType(Path.FillType.WINDING);
        float originX = mFolder.getLeft() + mClosedX * (1f - open);
        float originY = mFolder.getTop() + mClosedY * (1f - open);
        for (int i = 0; i < mMotion.getVisible(); i++) {
            if (mMotion.uncutPart(i, mUncutPart)) {
                float left = mUncutPart[0] - originX;
                float top = mUncutPart[1] - originY;
                float right = mUncutPart[2] - originX;
                float bottom = mUncutPart[3] - originY;
                // Twice, because one rectangle against the direction of the outline would cut a
                // hole into it instead of being added.
                mIconClip.addRect(left, top, right, bottom, Path.Direction.CW);
                mIconClip.addRect(left, top, right, bottom, Path.Direction.CW);
            }
        }
        if (!mIsOpening) {
            // The outline comes to rest before the last spring does. Without its clip the folder
            // would flash up in full size, with a shadow around it.
            mFolder.setClipPath(outline);
            mFolder.setTranslationZ(-mFolder.getElevation());
        }
    }

    /** Sets the drawing order of the icons and hides everything beside the open page. */
    private void arrangePages() {
        mStartScrollX = mContent.getScrollX();
        CellLayout openPage = mContent.getPageAt(mContent.getCurrentPage());
        for (int i = 0; i < mContent.getPageCount(); i++) {
            CellLayout page = mContent.getPageAt(i);
            if (page == openPage) {
                orderIcons(page.getShortcutsAndWidgets());
            } else if (i == 0) {
                // The icons of the closed preview come from here and pass above the open page.
                orderIcons(page.getShortcutsAndWidgets());
                mRaisedPage = page;
                page.setTranslationZ(1f);
                for (int j = 0; j < page.getShortcutsAndWidgets().getChildCount(); j++) {
                    View icon = page.getShortcutsAndWidgets().getChildAt(j);
                    if (!ITEMS.containsKey(icon)) {
                        hide(icon);
                    }
                }
            } else {
                hide(page);
            }
        }
    }

    private void hide(View view) {
        view.setAlpha(0f);
        mHidden.add(view);
    }

    private void showHidden() {
        for (int i = 0; i < mHidden.size(); i++) {
            mHidden.get(i).setAlpha(1f);
        }
        mHidden.clear();
    }

    private void orderIcons(ShortcutAndWidgetContainer container) {
        int[] order = new int[container.getChildCount()];
        int position = 0;
        for (int i = 0; i < order.length; i++) {
            if (!ITEMS.containsKey(container.getChildAt(i))) {
                order[position++] = i;
            }
        }
        for (int index : mMotion.getDrawOrder()) {
            if (mItems[index].view.getParent() == container) {
                order[position++] = container.indexOfChild(mItems[index].view);
            }
        }
        DRAW_ORDERS.put(container, order);
        mOrdered.add(container);
        container.setOrder(true);
        // The icons of the first page leave their page if another one is open.
        mPagesClipIcons = container.getClipToOutline();
        clipToPage(container, false);
    }

    /** Pages clip their icons unless widgets may overlap; it is one setting for all of them. */
    private static void clipToPage(ShortcutAndWidgetContainer container, boolean clip) {
        container.setClipChildren(clip);
        container.setClipToPadding(clip);
        container.setClipToOutline(clip);
        container.invalidate();
    }

    /**
     * Leaves all views as they are in an open folder. A closed folder is removed from the window in
     * the same step, and its views are used again for the next folder.
     */
    @Override
    public void onAnimationEnd(Animator animation) {
        if (mObserver == null) {
            return;
        }
        (mObserver.isAlive() ? mObserver : mFolder.getViewTreeObserver())
                .removeOnPreDrawListener(this);
        mObserver = null;
        RUNNING.remove(mFolder, this);
        for (Item item : mItems) {
            item.view.setTranslationX(0f);
            item.view.setTranslationY(0f);
            item.view.setScaleX(1f);
            item.view.setScaleY(1f);
            item.view.setAlpha(1f);
            item.update(1f, 0f);
            ITEMS.remove(item.view, item);
        }
        for (ShortcutAndWidgetContainer container : mOrdered) {
            DRAW_ORDERS.remove(container);
            container.setOrder(false);
            clipToPage(container, mPagesClipIcons);
        }
        mOrdered.clear();
        showHidden();
        if (mRaisedPage != null) {
            mRaisedPage.setTranslationZ(0f);
            mRaisedPage = null;
        }
        mArranged = false;
        fillOutline(false);
        if (!mIsOpening) {
            mFolder.setClipPath(null);
        }
    }

    /** Child to draw at {@code position}, counted from the back. */
    public static int childDrawingOrder(ViewGroup container, int childCount, int position) {
        int[] order = DRAW_ORDERS.get(container);
        // The number of icons can change while the folder moves.
        return order == null || order.length != childCount ? position : order[position];
    }

    /** Motion of a folder that clips its parts with {@link #clipPart}, or null. */
    private static UpboxFolderMotion clippingMotion(Folder folder) {
        UpboxFolderMotion motion = RUNNING.get(folder);
        return motion == null || motion.mIconClip.isEmpty() ? null : motion;
    }

    /** True while the parts of the folder are clipped one by one instead of all together. */
    public static boolean clipsParts(Folder folder) {
        return clippingMotion(folder) != null;
    }

    /**
     * Lifts the clip that an opening folder sets for all of its parts.
     *
     * @return false if the folder keeps it
     */
    public static boolean liftClip(Folder folder, Canvas canvas) {
        if (!clipsParts(folder)) {
            return false;
        }
        canvas.restore();
        canvas.save();
        return true;
    }

    /**
     * Keeps the icons, the folder name and the page dots of a moving folder inside its outline.
     *
     * @return canvas state to restore after the part was drawn
     */
    static int clipPart(Folder folder, View part, Canvas canvas) {
        int state = canvas.save();
        UpboxFolderMotion motion = clippingMotion(folder);
        if (motion != null) {
            canvas.clipPath(part == motion.mContent
                    ? motion.mIconClip : motion.mClip.getOutline().getPath());
        }
        return state;
    }

    /** Scale of the app badge on a folder icon that may be on its way. */
    public static float badgeScale(View icon) {
        Item item = ITEMS.get(icon);
        return item == null ? 1f : item.detail;
    }

    /** Draws the disc that the closed Stack preview has behind every icon. */
    public static void drawBackdrop(BubbleTextView icon, Canvas canvas) {
        Item item = ITEMS.get(icon);
        if (item == null || item.backdrop <= 0f) {
            return;
        }
        icon.getIconBounds(ICON_BOUNDS);
        float size = ICON_BOUNDS.width();
        float radius = size * 0.46f;
        BACKDROP_PAINT.setStyle(Paint.Style.FILL);
        BACKDROP_PAINT.setColor(Color.argb(Math.round(0x2E * item.backdrop), 255, 255, 255));
        canvas.drawCircle(
                ICON_BOUNDS.exactCenterX(), ICON_BOUNDS.exactCenterY(), radius, BACKDROP_PAINT);
        BACKDROP_PAINT.setStyle(Paint.Style.STROKE);
        BACKDROP_PAINT.setColor(Color.argb(Math.round(0x1F * item.backdrop), 0, 0, 0));
        BACKDROP_PAINT.setStrokeWidth(Math.max(1f, size * 0.012f));
        canvas.drawCircle(
                ICON_BOUNDS.exactCenterX(), ICON_BOUNDS.exactCenterY(), radius, BACKDROP_PAINT);
    }
}
