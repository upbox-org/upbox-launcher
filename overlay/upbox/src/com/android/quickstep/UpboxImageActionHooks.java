// upbox: ImageActionsApi feedback and failure propagation helpers.
package com.android.quickstep;

import android.graphics.Bitmap;
import android.graphics.Insets;
import android.graphics.Rect;

import app.upbox.recents.RecentsActionFeedback;
import com.android.quickstep.util.ImageActionUtils;
import com.android.systemui.shared.recents.model.Task;

public final class UpboxImageActionHooks {
    private UpboxImageActionHooks() {
    }

    public static void onShareFailed(ImageActionsApi api, Runnable exceptionCallback) {
        RecentsActionFeedback.shareFailed(api.mContext, exceptionCallback);
    }

    public static void saveScreenshot(
            ImageActionsApi api,
            Bitmap screenshot,
            Rect screenshotBounds,
            Insets visibleInsets,
            Task.TaskKey task) {
        if (!ImageActionUtils.saveScreenshot(
                api.mSystemUiProxy, screenshot, screenshotBounds, visibleInsets, task)) {
            RecentsActionFeedback.showScreenshotNotReady(api.mContext);
        }
    }
}
