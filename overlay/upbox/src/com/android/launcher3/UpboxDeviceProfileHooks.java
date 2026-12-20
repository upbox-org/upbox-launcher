// upbox: DeviceProfile taskbar enablement helper.
package com.android.launcher3;

import app.lawnchair.preferences2.PreferenceCacheExtensionsKt;
import app.lawnchair.preferences2.PreferenceManager2;

public final class UpboxDeviceProfileHooks {
    private UpboxDeviceProfileHooks() {
    }

    public static boolean isTaskbarEnabled(
            boolean isPhone,
            PreferenceManager2 preferenceManager2) {
        return !isPhone && PreferenceCacheExtensionsKt.firstCached(
                preferenceManager2.getEnableTaskbarOnPhone());
    }
}
