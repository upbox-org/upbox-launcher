// upbox: bridge for Java call sites where a local variable named "app" shadows the root package.
package com.android.launcher3.backup;

import android.content.Context;

import app.upbox.backup.UpboxBackupHooks;
import com.android.launcher3.LauncherPrefs;
import com.android.launcher3.model.ModelDbController;

public final class UpboxBackupBridge {
    private UpboxBackupBridge() {
    }

    public static void onDatabaseOpened(Context context, ModelDbController controller,
            String dbFile, LauncherPrefs prefs) {
        UpboxBackupHooks.onDatabaseOpened(context, controller, dbFile, prefs);
    }
}
