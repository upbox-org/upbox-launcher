/*
 * Copyright 2026, upbox
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.launcher3.icons;

import android.content.Context;
import android.graphics.drawable.Drawable;

import androidx.annotation.ColorInt;
import androidx.annotation.Nullable;

/**
 * upbox: small bridge from iconloaderlib to the launcher's badge preferences.
 *
 * <p>iconloaderlib is a separate Gradle module and cannot see app code. The app registers one
 * {@link Badge} in UpboxBadgeController.install(); {@link UserBadgeDrawable} asks it before it
 * falls back to the stock badge. A null provider or a null foreground keeps stock behaviour.
 */
public final class UpboxBadgeOverride {

    /** Supplies the look of a user badge. All methods are called from the UI thread. */
    public interface Badge {

        /** True when this provider wants to replace the badge with resource id badgeRes. */
        boolean appliesTo(Context context, int badgeRes);

        /** Foreground glyph; null falls back to the stock badge. */
        @Nullable
        Drawable getForeground(Context context);

        /** Tint for the foreground, or null to keep the drawable's own colors. */
        @Nullable
        Integer getForegroundTint(Context context);

        /** Background color, including alpha. */
        @ColorInt
        int getBackgroundColor(Context context);

        /** Whether to draw the background circle behind the foreground. */
        boolean shouldDrawBackground(Context context);
    }

    private static volatile Badge sBadge;

    /** Resolved custom badge values for one drawable construction. */
    public static final class Override {
        public final Drawable foreground;
        @Nullable public final Integer tint;
        @ColorInt public final int backgroundColor;
        public final boolean drawBackground;
        @ColorInt public final int baseColor;
        public final boolean tintEnabled;

        Override(Drawable foreground, @Nullable Integer tint, int backgroundColor,
                boolean drawBackground, int baseColor, boolean tintEnabled) {
            this.foreground = foreground;
            this.tint = tint;
            this.backgroundColor = backgroundColor;
            this.drawBackground = drawBackground;
            this.baseColor = baseColor;
            this.tintEnabled = tintEnabled;
        }
    }

    /** Returns the registered badge override when it applies to this badge resource. */
    @Nullable
    public static Override resolve(Context context, int badgeRes) {
        Badge badge = sBadge;
        if (badge == null || !badge.appliesTo(context, badgeRes)) {
            return null;
        }
        Drawable foreground = badge.getForeground(context);
        if (foreground == null) {
            return null;
        }
        Integer tint = badge.getForegroundTint(context);
        return new Override(
                foreground,
                tint,
                badge.getBackgroundColor(context),
                badge.shouldDrawBackground(context),
                tint != null ? tint : android.graphics.Color.WHITE,
                tint != null);
    }

    public static void setBadge(@Nullable Badge badge) {
        sBadge = badge;
    }

    @Nullable
    public static Badge getBadge() {
        return sBadge;
    }

    private UpboxBadgeOverride() {
    }
}
