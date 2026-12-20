// upbox: SystemUiProxy screenshot failure reporting helper.
package com.android.quickstep;

import android.util.Log;

import com.android.internal.util.ScreenshotRequest;
import com.android.systemui.shared.recents.ISystemUiProxy;

public final class UpboxSystemUiHooks {
    private UpboxSystemUiHooks() {
    }

    public static boolean takeScreenshot(
            ISystemUiProxy proxy,
            ScreenshotRequest request,
            String tag) {
        if (proxy == null) {
            return false;
        }
        try {
            proxy.takeScreenshot(request);
            return true;
        } catch (Throwable error) {
            Log.w(tag, "Failed call takeScreenshot", error);
            return false;
        }
    }
}
