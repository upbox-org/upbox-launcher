package com.android.launcher3.folder;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.Keyframe;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.Property;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import com.android.launcher3.BubbleTextView;
import com.android.launcher3.CellLayout;
import com.android.launcher3.ShortcutAndWidgetContainer;
import com.android.launcher3.Utilities;
import com.android.launcher3.apppairs.AppPairIcon;
import com.android.launcher3.celllayout.CellLayoutLayoutParams;
import com.android.launcher3.views.ActivityContext;
import com.android.launcher3.views.BaseDragLayer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.WeakHashMap;

import app.lawnchair.util.LawnchairUtilsKt;
import app.upbox.style.StyleRepository;
import app.upbox.style.model.FolderAlphaAnimation;
import app.upbox.style.model.FolderBadgeAnimation;
import app.upbox.style.model.FolderAlphaKeyframe;
import app.upbox.style.model.FolderCloseAnimation;
import app.upbox.style.model.FolderFinalIconGeometry;
import app.upbox.style.model.FolderPreviewStyle;

/**
 * upbox: folder open/close animation coordination for the custom preview styles.
 *
 * It aligns the animated content icons with the exact closed preview target, fades hidden items
 * out early on close and in late on open, draws the Stack circular backdrops during the
 * animation and keeps the preview front-to-back z-order.
 */
public final class UpboxFolderCloseAnimation {

    private static final WeakHashMap<View, Float> BACKDROP_ALPHA = new WeakHashMap<>();
    private static final WeakHashMap<ViewGroup, DrawOrderState> DRAW_ORDER = new WeakHashMap<>();
    private static final WeakHashMap<AnimatorSet, Session> SESSIONS = new WeakHashMap<>();

    private static final Paint BACKDROP_FILL = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint BACKDROP_RING = new Paint(Paint.ANTI_ALIAS_FLAG);

    private static final WeakHashMap<Folder, BadgeState> BADGE_STATES = new WeakHashMap<>();
    private static final WeakHashMap<Folder, Boolean> SKIP_STOCK_BADGE_REVEAL =
            new WeakHashMap<>();

    private static final class BadgeState {
        final boolean isOpening;
        float fraction;

        BadgeState(boolean isOpening) {
            this.isOpening = isOpening;
        }
    }

    private static final Property<Folder, Float> BADGE_FRACTION_PROPERTY =
            new Property<Folder, Float>(Float.class, "upboxFolderBadgeFraction") {
                @Override
                public Float get(Folder folder) {
                    BadgeState state = BADGE_STATES.get(folder);
                    return state == null ? 0f : state.fraction;
                }

                @Override
                public void set(Folder folder, Float value) {
                    BadgeState state = BADGE_STATES.get(folder);
                    if (state == null) {
                        return;
                    }
                    float fraction = value == null ? 0f : Math.max(0f, Math.min(1f, value));
                    state.fraction = fraction;
                    folder.invalidate();
                }
            };

    private static final Property<View, Float> BACKDROP_PROPERTY =
            new Property<View, Float>(Float.class, "upboxFolderBackdropAlpha") {
                @Override
                public Float get(View view) {
                    Float alpha = BACKDROP_ALPHA.get(view);
                    return alpha == null ? 0f : alpha;
                }

                @Override
                public void set(View view, Float value) {
                    float alpha = value == null ? 0f : Math.max(0f, Math.min(1f, value));
                    if (alpha <= 0f) {
                        BACKDROP_ALPHA.remove(view);
                    } else {
                        BACKDROP_ALPHA.put(view, alpha);
                    }
                    view.invalidate();
                }
            };

    private UpboxFolderCloseAnimation() {
    }

    private static final class Session {
        final Folder folder;
        final boolean isOpening;
        final List<View> icons = new ArrayList<>();
        boolean cancelled;
        boolean badgeAdded;

        Session(Folder folder, boolean isOpening) {
            this.folder = folder;
            this.isOpening = isOpening;
        }
    }

    private static final class DrawOrderState {
        final Folder folder;
        final FolderPreviewStyle style;
        final int count;
        final boolean previousEnabled;
        int[] order;

        DrawOrderState(Folder folder, FolderPreviewStyle style, int count, boolean previousEnabled) {
            this.folder = folder;
            this.style = style;
            this.count = count;
            this.previousEnabled = previousEnabled;
        }
    }

    private static Folder findFolder(View view) {
        ViewParent parent = view.getParent();
        while (parent instanceof View) {
            if (parent instanceof Folder folder) {
                return folder;
            }
            parent = parent.getParent();
        }
        return null;
    }

    private static FolderPreviewStyle previewStyle(Folder folder) {
        int folderId = folder.mInfo != null ? folder.mInfo.id : -1;
        return StyleRepository.current().getFolder().previewStyleFor(folderId);
    }

    private static ArrayList<View> previewItems(Folder folder) {
        return FolderGridOrganizer.createFolderGridOrganizer(
                        ActivityContext.lookupContext(folder.getContext()).getDeviceProfile())
                .setFolderInfo(folder.mInfo)
                .previewItemsForPage(0, folder.getIconsInReadingOrder());
    }

    private static int iconSize(View icon) {
        BubbleTextView textView = icon instanceof AppPairIcon pair
                ? pair.getTitleTextView() : (BubbleTextView) icon;
        android.graphics.drawable.Drawable drawable = textView.getIcon();
        if (drawable != null) {
            Rect bounds = drawable.getBounds();
            if (bounds.width() > 0 && bounds.height() > 0) {
                return Math.min(bounds.width(), bounds.height());
            }
        }
        return textView.getIconSize();
    }

    private static int animationDuration(Context context) {
        return Math.max(120, LawnchairUtilsKt.getFolderAnimDuration(context));
    }

    private static Session ensureSession(AnimatorSet animatorSet, Folder folder, boolean isOpening) {
        Session session = SESSIONS.get(animatorSet);
        if (session != null) {
            return session;
        }
        final Session created = new Session(folder, isOpening);
        SESSIONS.put(animatorSet, created);
        animatorSet.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationCancel(Animator animation) {
                created.cancelled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                cleanupSession(animatorSet, created);
            }
        });
        return created;
    }

    private static void cleanupSession(AnimatorSet animatorSet, Session session) {
        for (View icon : session.icons) {
            BACKDROP_ALPHA.remove(icon);
            if (session.isOpening || session.cancelled) {
                icon.setAlpha(1f);
            }
        }
        if (BADGE_STATES.remove(session.folder) != null) {
            session.folder.invalidate();
        }
        if (session.cancelled) {
            SKIP_STOCK_BADGE_REVEAL.remove(session.folder);
        }
        List<ViewGroup> containers = new ArrayList<>();
        for (ViewGroup container : DRAW_ORDER.keySet()) {
            DrawOrderState state = DRAW_ORDER.get(container);
            if (state != null && state.folder == session.folder) {
                containers.add(container);
            }
        }
        for (ViewGroup container : containers) {
            DrawOrderState state = DRAW_ORDER.remove(container);
            if (state != null && container instanceof ShortcutAndWidgetContainer shortcuts) {
                shortcuts.setUpboxDrawingOrderEnabled(state.previousEnabled);
            }
        }
        SESSIONS.remove(animatorSet);
    }

    private static void registerDrawOrder(Folder folder, View icon, FolderPreviewStyle style,
            int count) {
        if (!(icon.getParent() instanceof ShortcutAndWidgetContainer container)) {
            return;
        }
        DrawOrderState existing = DRAW_ORDER.get(container);
        if (existing != null) {
            existing.order = null;
            return;
        }
        boolean previous = container.isUpboxDrawingOrderEnabled();
        DRAW_ORDER.put(container, new DrawOrderState(folder, style, count, previous));
        container.setUpboxDrawingOrderEnabled(true);
    }

    public static int childDrawingOrder(ViewGroup container, int childCount, int i) {
        DrawOrderState state = DRAW_ORDER.get(container);
        if (state == null) {
            return i;
        }
        int[] order = state.order;
        if (order == null || order.length != childCount) {
            order = buildDrawingOrder(container, state, childCount);
            state.order = order;
        }
        return i >= 0 && i < order.length ? order[i] : i;
    }

    private static int[] buildDrawingOrder(ViewGroup container, DrawOrderState state,
            int childCount) {
        List<View> previewIcons = previewItems(state.folder);
        Integer[] indexes = new Integer[childCount];
        final int[] priorities = new int[childCount];
        for (int i = 0; i < childCount; i++) {
            indexes[i] = i;
            View child = container.getChildAt(i);
            int slot = previewIcons.indexOf(child);
            Object priority = slot < 0
                    ? Integer.valueOf(0)
                    : FolderCloseAnimation.INSTANCE.drawPriority(state.style, slot, state.count);
            priorities[i] = priority instanceof Integer p ? p : 0;
        }
        java.util.Arrays.sort(indexes, new Comparator<Integer>() {
            @Override
            public int compare(Integer a, Integer b) {
                int pa = priorities[a];
                int pb = priorities[b];
                if (pa != pb) {
                    return Integer.compare(pa, pb);
                }
                return Integer.compare(a, b);
            }
        });
        int[] result = new int[childCount];
        for (int i = 0; i < childCount; i++) {
            result[i] = indexes[i];
        }
        return result;
    }

    private static ObjectAnimator alphaAnimator(View icon, FolderAlphaAnimation spec,
            int duration) {
        List<FolderAlphaKeyframe> frames = spec.getKeyframes();
        Keyframe[] keyframes = new Keyframe[frames.size()];
        for (int i = 0; i < frames.size(); i++) {
            FolderAlphaKeyframe frame = frames.get(i);
            keyframes[i] = Keyframe.ofFloat(frame.getFraction(), frame.getAlpha());
        }
        PropertyValuesHolder holder = PropertyValuesHolder.ofKeyframe(View.ALPHA, keyframes);
        ObjectAnimator animator = ObjectAnimator.ofPropertyValuesHolder(icon, holder);
        animator.setDuration(duration);
        return animator;
    }

    private static ObjectAnimator backdropAnimator(View icon, FolderAlphaAnimation spec,
            int duration) {
        List<FolderAlphaKeyframe> frames = spec.getKeyframes();
        Keyframe[] keyframes = new Keyframe[frames.size()];
        for (int i = 0; i < frames.size(); i++) {
            FolderAlphaKeyframe frame = frames.get(i);
            keyframes[i] = Keyframe.ofFloat(frame.getFraction(), frame.getAlpha());
        }
        PropertyValuesHolder holder =
                PropertyValuesHolder.ofKeyframe(BACKDROP_PROPERTY, keyframes);
        ObjectAnimator animator = ObjectAnimator.ofPropertyValuesHolder(icon, holder);
        animator.setDuration(duration);
        return animator;
    }

    private static void ensureBadgeAnimation(Context context, AnimatorSet animatorSet,
            Folder folder, boolean isOpening) {
        FolderIcon icon = folder.getFolderIcon();
        if (icon != null && icon.isUpboxCoverMode()) {
            return;
        }
        Session session = ensureSession(animatorSet, folder, isOpening);
        if (session.badgeAdded) {
            return;
        }
        session.badgeAdded = true;
        if (isOpening) {
            SKIP_STOCK_BADGE_REVEAL.remove(folder);
        } else {
            SKIP_STOCK_BADGE_REVEAL.put(folder, Boolean.TRUE);
        }
        BADGE_STATES.put(folder, new BadgeState(isOpening));
        ObjectAnimator animator = ObjectAnimator.ofFloat(
                folder, BADGE_FRACTION_PROPERTY, 0f, 1f);
        animator.setDuration(animationDuration(context));
        animatorSet.play(animator);
    }

    /** True when the badge reveal already happened during the folder close animation. */
    public static boolean consumeBadgeCloseReveal(Folder folder) {
        return SKIP_STOCK_BADGE_REVEAL.remove(folder) != null;
    }

    private static void configureCustomIcon(Context context, AnimatorSet animatorSet,
            Folder folder, View icon, int index, int count, FolderPreviewStyle style,
            boolean isOpening) {
        Session session = ensureSession(animatorSet, folder, isOpening);
        if (!session.icons.contains(icon)) {
            session.icons.add(icon);
        }
        registerDrawOrder(folder, icon, style, count);
        int duration = animationDuration(context);

        FolderAlphaAnimation alphaSpec = FolderCloseAnimation.INSTANCE.alphaAnimation(
                style, index, count, isOpening);
        if (alphaSpec == null) {
            icon.setAlpha(1f);
        } else {
            icon.setAlpha(FolderCloseAnimation.INSTANCE.initialAlpha(
                    style, index, count, isOpening));
            animatorSet.play(alphaAnimator(icon, alphaSpec, duration));
        }

        FolderAlphaAnimation backdropSpec = FolderCloseAnimation.INSTANCE.backdropAnimation(
                style, index, count, isOpening);
        if (backdropSpec != null) {
            float initial = backdropSpec.getKeyframes().get(0).getAlpha();
            BACKDROP_PROPERTY.set(icon, initial);
            animatorSet.play(backdropAnimator(icon, backdropSpec, duration));
        } else {
            BACKDROP_ALPHA.remove(icon);
        }
    }

    /**
     * Registers one spring-path content icon. Returns true for custom preview styles, where the
     * stock alpha block must be skipped; Grid returns false and keeps stock behavior.
     */
    public static boolean addIconAnimators(Context context, AnimatorSet animatorSet,
            IconAnimationData data) {
        View icon = data.getIcon();
        Folder folder = findFolder(icon);
        if (folder == null) {
            return false;
        }
        ensureBadgeAnimation(context, animatorSet, folder, data.isOpening());
        FolderPreviewStyle style = previewStyle(folder);
        if (style == FolderPreviewStyle.GRID) {
            return false;
        }
        ArrayList<View> previewIcons = previewItems(folder);
        int previewCount = previewIcons.size();
        int previewIndex = previewIcons.indexOf(icon);
        int index = previewIndex < 0 ? previewCount : previewIndex;
        configureCustomIcon(context, animatorSet, folder, icon, index, previewCount, style,
                data.isOpening());
        return true;
    }

    /**
     * Registers one fallback FolderAnimationManager content icon. Returns true for custom preview
     * styles.
     */
    public static boolean addLegacyIconAnimators(Context context, AnimatorSet animatorSet,
            Folder folder, View icon, int index, int count, boolean isOpening) {
        ensureBadgeAnimation(context, animatorSet, folder, isOpening);
        FolderPreviewStyle style = previewStyle(folder);
        if (style == FolderPreviewStyle.GRID) {
            return false;
        }
        configureCustomIcon(context, animatorSet, folder, icon, index, count, style, isOpening);
        return true;
    }

    /**
     * Computes the exact final-frame translation and scale for a spring-path content icon.
     * Returns null for Grid or when the icon cannot be resolved.
     */
    public static float[] alignIcon(FolderAnimationData data, FolderIcon folderIcon, View icon,
            int index, int itemCount, float defaultX, float defaultY, float defaultScale) {
        Folder folder = findFolder(icon);
        if (folder == null || folderIcon == null) {
            return null;
        }
        if (previewStyle(folder) == FolderPreviewStyle.GRID) {
            return null;
        }
        BaseDragLayer.LayoutParams lp = (BaseDragLayer.LayoutParams) folder.getLayoutParams();
        float folderDragLeft = lp.x + data.getXDistance();
        float folderDragTop = lp.y + data.getYDistance();
        return alignWithFolderTranslation(folder, folderIcon, icon, index, itemCount,
                folderDragLeft, folderDragTop, data.getInitialFolderScale());
    }

    /**
     * Like {@link #alignIcon} but returns the stock geometry when no custom placement applies.
     */
    public static float[] alignIconOrDefault(FolderAnimationData data, FolderIcon folderIcon,
            View icon, int index, int itemCount, float defaultX, float defaultY,
            float defaultScale) {
        float[] aligned = alignIcon(data, folderIcon, icon, index, itemCount, defaultX,
                defaultY, defaultScale);
        return aligned != null ? aligned : new float[] {defaultX, defaultY, defaultScale};
    }

    /**
     * Like {@link #alignLegacyIcon} but returns the stock geometry for Grid and missing views.
     */
    public static float[] alignLegacyIconOrDefault(Folder folder, FolderIcon folderIcon,
            View icon, int index, int itemCount, float defaultX, float defaultY,
            float defaultScale) {
        float[] aligned = alignLegacyIcon(folder, folderIcon, icon, index, itemCount);
        return aligned != null ? aligned : new float[] {defaultX, defaultY, defaultScale};
    }

    /**
     * Computes the exact final-frame translation and scale for a fallback FolderAnimationManager
     * content icon. Returns null for Grid or when the icon cannot be resolved.
     */
    public static float[] alignLegacyIcon(Folder folder, FolderIcon folderIcon, View icon,
            int index, int itemCount) {
        if (folder == null || folderIcon == null) {
            return null;
        }
        FolderPreviewStyle style = previewStyle(folder);
        if (style == FolderPreviewStyle.GRID) {
            return null;
        }
        PreviewBackground background = folderIcon.getFolderBackground();
        ClippedFolderIconLayoutRule rule = folderIcon.getLayoutRule();
        Rect folderIconPos = new Rect();
        float scaleRel = ActivityContext.lookupContext(folder.getContext()).getDragLayer()
                .getDescendantRectRelativeToSelf(folderIcon, folderIconPos);
        BaseDragLayer.LayoutParams lp = (BaseDragLayer.LayoutParams) folder.getLayoutParams();
        FolderPagedView content = folder.getContent();
        List<View> firstPage = folder.getItemsOnPage(0);
        int previewCount = Math.min(firstPage.size(),
                ClippedFolderIconLayoutRule.MAX_NUM_ITEMS_IN_PREVIEW);
        float previewScale = rule.scaleForItem(previewCount, 0);
        float previewSize = rule.getIconSize() * previewScale;
        float baseIconSize = firstPage.isEmpty() ? iconSize(icon) : iconSize(firstPage.get(0));
        float contentScale = previewSize / baseIconSize * scaleRel;
        int scaledRadius = background.getScaledRadius();
        float initialSize = (scaledRadius * 2) * scaleRel;
        float previewItemOffsetX = Utilities.isRtl(folder.getResources())
                ? lp.width * contentScale - initialSize : 0f;
        int paddingOffsetX = (int) (content.getPaddingLeft() * contentScale);
        int paddingOffsetY = (int) (content.getPaddingTop() * contentScale);
        int initialX = folderIconPos.left + folder.getPaddingLeft()
                + Math.round(background.getOffsetX() * scaleRel)
                - paddingOffsetX - Math.round(previewItemOffsetX);
        int initialY = folderIconPos.top + folder.getPaddingTop()
                + Math.round(background.getOffsetY() * scaleRel) - paddingOffsetY;
        return alignWithFolderTranslation(folder, folderIcon, icon, index, itemCount,
                initialX, initialY, contentScale);
    }

    /**
     * Computes the exact final-frame translation and scale for a fallback FolderAnimationManager
     * content icon with explicit folder translation and content scale.
     */
    public static float[] alignLegacyIcon(Folder folder, FolderIcon folderIcon, View icon,
            int index, int itemCount, float folderDragLeft, float folderDragTop,
            float contentScale) {
        if (folder == null || folderIcon == null) {
            return null;
        }
        if (previewStyle(folder) == FolderPreviewStyle.GRID) {
            return null;
        }
        return alignWithFolderTranslation(folder, folderIcon, icon, index, itemCount,
                folderDragLeft, folderDragTop, contentScale);
    }

    private static float[] alignWithFolderTranslation(Folder folder, FolderIcon folderIcon,
            View icon, int index, int itemCount, float folderDragLeft, float folderDragTop,
            float contentScale) {
        FolderPreviewStyle style = previewStyle(folder);
        if (style == FolderPreviewStyle.GRID || contentScale <= 0f) {
            return null;
        }
        PreviewBackground background = folderIcon.getFolderBackground();
        ClippedFolderIconLayoutRule rule = folderIcon.getLayoutRule();
        Rect folderIconRect = new Rect();
        float scaleRel = ActivityContext.lookupContext(folder.getContext()).getDragLayer()
                .getDescendantRectRelativeToSelf(folderIcon, folderIconRect);

        View content = folder.getContent();
        float contentOriginLeft = folderDragLeft + content.getLeft();
        float contentOriginTop = folderDragTop + content.getTop();
        View container = (View) icon.getParent();
        View page = (View) container.getParent();
        float viewLeftInContent = page.getLeft() + container.getLeft() + icon.getLeft();
        float viewTopInContent = page.getTop() + container.getTop() + icon.getTop();
        CellLayoutLayoutParams iconLp = (CellLayoutLayoutParams) icon.getLayoutParams();
        float viewWidth = icon.getWidth() > 0 ? icon.getWidth() : iconLp.width;
        ArrayList<View> previewIcons = previewItems(folder);
        int previewCount = previewIcons.size();
        int previewIndex = previewIcons.indexOf(icon);
        int layoutIndex = previewIndex < 0 ? previewCount : previewIndex;

        FolderFinalIconGeometry geometry = FolderCloseAnimation.INSTANCE.finalIconTransform(
                style,
                layoutIndex,
                previewCount,
                background.previewSize,
                Utilities.isRtl(folder.getResources()),
                background.basePreviewOffsetX,
                background.basePreviewOffsetY,
                rule.getIconSize(),
                folderIconRect.left,
                folderIconRect.top,
                scaleRel,
                contentOriginLeft,
                contentOriginTop,
                contentScale,
                viewLeftInContent,
                viewTopInContent,
                viewWidth,
                icon.getPivotX(),
                icon.getPivotY(),
                icon.getPaddingTop(),
                iconSize(icon));
        if (geometry == null) {
            return null;
        }
        return new float[] {
                geometry.getXDistance(),
                geometry.getYDistance(),
                geometry.getIconScale(),
        };
    }

    /** Draws the folder notification badge over the animated folder during open and close. */
    public static void drawFolderBadge(Folder folder, Canvas canvas, Path clipPath) {
        BadgeState state = BADGE_STATES.get(folder);
        if (state == null || clipPath == null) {
            return;
        }
        FolderIcon icon = folder.getFolderIcon();
        if (icon == null || !icon.hasDot()) {
            return;
        }
        FolderBadgeAnimation spec =
                FolderCloseAnimation.INSTANCE.badgeAnimation(state.isOpening);
        float alpha = spec.alphaAt(state.fraction);
        float scale = spec.scaleAt(state.fraction);
        if (alpha <= 0f || scale <= 0f) {
            return;
        }
        PreviewBackground background = icon.getFolderBackground();
        if (background == null || background.previewSize <= 0) {
            return;
        }
        RectF bounds = new RectF();
        clipPath.computeBounds(bounds, true);
        if (bounds.width() <= 0f || bounds.height() <= 0f) {
            return;
        }
        // The closed folder clip box is (scaledRadius * 2) wide (an even, integer radius),
        // while the static FolderIcon badge is scaled from previewSize. Map the preview box by
        // the clip growth factor so the last animated frame lands on the exact static box.
        float baseSize = Math.max(1f, background.getScaledRadius() * 2f);
        float clipScaleX = bounds.width() / baseSize;
        float clipScaleY = bounds.height() / baseSize;
        int save = canvas.save();
        canvas.translate(bounds.left, bounds.top);
        canvas.scale(clipScaleX, clipScaleY);
        canvas.translate(-background.basePreviewOffsetX, -background.basePreviewOffsetY);
        icon.drawUpboxBadge(canvas, scale, alpha);
        canvas.restoreToCount(save);
    }

    /** Clears per-view animation state before a folder view is recycled. */
    public static void resetView(View view) {
        BACKDROP_ALPHA.remove(view);
        view.setAlpha(1f);
    }

    /** Draws the animated Stack circular backdrop behind a BubbleTextView icon. */
    public static void drawPreviewBackdrop(View view, Canvas canvas) {
        Float value = BACKDROP_ALPHA.get(view);
        if (value == null || value <= 0f || !(view instanceof BubbleTextView icon)) {
            return;
        }
        float alpha = value;
        Rect bounds = new Rect();
        icon.getIconBounds(bounds);
        float cx = bounds.exactCenterX();
        float cy = bounds.exactCenterY();
        float size = bounds.width();
        if (size <= 0f) {
            return;
        }
        float radius = size * 0.46f;
        BACKDROP_FILL.setStyle(Paint.Style.FILL);
        BACKDROP_FILL.setColor(Color.argb(Math.round(0x2E * alpha), 255, 255, 255));
        canvas.drawCircle(cx, cy, radius, BACKDROP_FILL);
        BACKDROP_RING.setStyle(Paint.Style.STROKE);
        BACKDROP_RING.setColor(Color.argb(Math.round(0x1F * alpha), 0, 0, 0));
        BACKDROP_RING.setStrokeWidth(Math.max(1f, size * 0.012f));
        canvas.drawCircle(cx, cy, radius, BACKDROP_RING);
    }
}
