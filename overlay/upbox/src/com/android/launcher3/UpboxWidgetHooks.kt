// upbox: size of widgets bound through the permission dialog, and queued widgets.
package com.android.launcher3

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Bundle
import android.util.Log
import androidx.annotation.WorkerThread
import com.android.launcher3.LauncherConstants.ActivityCodes
import com.android.launcher3.LauncherSettings.Favorites
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.util.IntSet
import com.android.launcher3.util.PendingRequestArgs
import com.android.launcher3.util.PersistedItemArray
import com.android.launcher3.widget.util.WidgetSizes

object UpboxWidgetHooks {
    private const val TAG = "UpboxWidgetHooks"

    /** The file of ItemInstallQueue (its APPS_PENDING_INSTALL). */
    private const val INSTALL_QUEUE = "apps_to_install"

    /** The size options a widget gets when Android binds it without asking first. */
    @JvmStatic
    fun sizeOptions(context: Context, info: AppWidgetProviderInfo, item: ItemInfo): Bundle? =
        WidgetSizes.getWidgetSizeOptions(context, info.provider, item.spanX, item.spanY)

    /**
     * Stores [options] for a bound widget, unless it has them already: every change wakes up the
     * app of the widget. Called after the permission dialog, which may ignore the options that
     * it got in its intent.
     */
    @JvmStatic
    fun applySize(context: Context, widgetId: Int, options: Bundle?) {
        if (options == null) return
        try {
            val manager = AppWidgetManager.getInstance(context)
            val current = manager.getAppWidgetOptions(widgetId)
            @Suppress("DEPRECATION")
            if (options.keySet().any { options.get(it) != current.get(it) }) {
                manager.updateAppWidgetOptions(widgetId, options)
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "No size for widget $widgetId", e)
        }
    }

    /**
     * The permission dialog returned to the home screen, for a widget from the picker or a restored
     * one. A canceled dialog returns no widget id, so the id that was meant for it is freed here.
     * A restored widget keeps its id and can be set up later.
     */
    @JvmStatic
    fun onBindResult(launcher: Launcher, requestCode: Int, resultCode: Int, args: PendingRequestArgs) {
        val picked = requestCode == ActivityCodes.REQUEST_BIND_APPWIDGET
        if (!picked && requestCode != ActivityCodes.REQUEST_BIND_PENDING_APPWIDGET) return
        if (resultCode == Activity.RESULT_OK) {
            val info = args.widgetHandler?.getProviderInfo(launcher) ?: return
            applySize(launcher, args.widgetId, sizeOptions(launcher, info, args))
        } else if (picked) {
            launcher.appWidgetHolder.deleteAppWidgetId(args.widgetId)
        }
    }

    /**
     * Adds the ids of all widgets that wait in ItemInstallQueue for the home screen to [validIds].
     * They are not in the database yet, and the loader deletes every id it does not know. The queue
     * changes its file together with its list, and both run on the thread of the loader.
     */
    @JvmStatic
    @WorkerThread
    fun addQueuedWidgets(context: Context, validIds: IntSet) {
        PersistedItemArray<ItemInfo>(INSTALL_QUEUE).read(context) { itemType, _, intent ->
            if (itemType == Favorites.ITEM_TYPE_APPWIDGET) {
                validIds.add(
                    intent.getIntExtra(
                        AppWidgetManager.EXTRA_APPWIDGET_ID,
                        AppWidgetManager.INVALID_APPWIDGET_ID,
                    ),
                )
            }
            null
        }
    }
}
