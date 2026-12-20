// upbox: transaction bridge for the RecentsAnimationListenerStub hook.
package com.android.quickstep;

import android.os.Build;
import android.os.Parcel;
import android.os.RemoteException;

import app.lawnchair.util.CompatibilityKt;
import app.upbox.recents.RecentsAnimationStartCompat;
import com.android.wm.shell.recents.IRecentsAnimationRunner;

public final class UpboxRecentsAnimationHooks {
    private UpboxRecentsAnimationHooks() {
    }

    public static boolean handleOnAnimationStart(
            int code,
            int expectedCode,
            Parcel data,
            IRecentsAnimationRunner runner) throws RemoteException {
        if (Build.VERSION.SDK_INT < 36 || code != expectedCode) {
            return false;
        }
        RecentsAnimationStartCompat.Args parsed = RecentsAnimationStartCompat.parse(
                data, CompatibilityKt.getUsesCompactRecentsAnimationStartParcel());
        runner.onAnimationStart(
                parsed.getController(),
                parsed.getApps(),
                parsed.getWallpapers(),
                parsed.getHomeContentInsets(),
                parsed.getMinimizedHomeBounds(),
                parsed.getExtras(),
                parsed.getTransitionInfo());
        return true;
    }
}
