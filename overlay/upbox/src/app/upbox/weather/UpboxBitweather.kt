// upbox: bitweather provider client, permission/settings checks and font/icon caches.
package app.upbox.weather

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.net.Uri
import android.provider.AlarmClock
import android.widget.Toast
import app.upbox.weather.model.BreezyForecastIntents
import app.upbox.weather.model.BreezyForecastTarget
import app.upbox.weather.model.WeatherSnapshotParser
import app.upbox.weather.model.WeatherSnapshotV1
import com.android.launcher3.LauncherFiles
import com.android.launcher3.R
import java.util.concurrent.ConcurrentHashMap

object UpboxBitweather {
    const val PACKAGE_WEATHER = "org.upbox.weatherwidget"
    const val PERMISSION_READ_WEATHER = "org.upbox.weatherwidget.permission.READ_WEATHER"
    const val PREFERENCE_ENABLED = "upbox_bitweather_view_enabled"

    private const val AUTHORITY = "org.upbox.weatherwidget.data"
    private const val BASE_PATH = "content://$AUTHORITY/v1"
    val BASE_URI: Uri = Uri.parse(BASE_PATH)
    val SNAPSHOT_URI: Uri = Uri.parse("$BASE_PATH/snapshot")
    val FONT_URI: Uri = Uri.parse("$BASE_PATH/font")

    private val BREEZY_PACKAGES = listOf("org.breezyweather", "org.breezyweather.debug")
    private val iconCache = ConcurrentHashMap<String, Bitmap>()

    @Volatile
    private var cachedTypeface: Typeface? = null
    private val fontLock = Any()

    @JvmStatic
    fun isEnabled(context: Context): Boolean = prefs(context)
        .getBoolean(PREFERENCE_ENABLED, false)

    @JvmStatic
    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(PREFERENCE_ENABLED, enabled).apply()
    }

    /** Lets attached Smartspace hosts re-evaluate immediately after setting/permission changes. */
    @JvmStatic
    fun notifyChanged(context: Context) {
        UpboxBitweatherSmartspaceHost.refreshAll()
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(
        LauncherFiles.SHARED_PREFERENCES_KEY,
        Context.MODE_PRIVATE,
    )

    @JvmStatic
    fun isInstalled(context: Context): Boolean = isPackageEnabled(context, PACKAGE_WEATHER)

    @JvmStatic
    fun hasPermission(context: Context): Boolean =
        context.checkSelfPermission(PERMISSION_READ_WEATHER) == PackageManager.PERMISSION_GRANTED

    /** True only when the setting is on, bitweather is installed, permission is granted, and a valid snapshot and font exist. */
    @JvmStatic
    fun isActive(context: Context): Boolean {
        if (!isEnabled(context) || !isInstalled(context) || !hasPermission(context)) return false
        readSnapshot(context) ?: return false
        return typeface(context) != null
    }

    /** Reads the v1 snapshot; returns null when unavailable, empty or invalid. Never throws. */
    @JvmStatic
    fun readSnapshot(context: Context): WeatherSnapshotV1? {
        if (!isEnabled(context) || !isInstalled(context) || !hasPermission(context)) return null
        return runCatching {
            context.applicationContext.contentResolver
                .query(SNAPSHOT_URI, null, null, null, null)
                ?.use { cursor ->
                    if (!cursor.moveToFirst()) return@use null
                    val index = cursor.getColumnIndex("json")
                    if (index < 0) null else WeatherSnapshotParser.parse(cursor.getString(index))
                }
        }.getOrNull()
    }

    /** Loads and caches the provider font via Typeface.Builder(FileDescriptor). */
    @JvmStatic
    fun typeface(context: Context): Typeface? {
        cachedTypeface?.let { return it }
        synchronized(fontLock) {
            cachedTypeface?.let { return it }
            cachedTypeface = runCatching {
                context.applicationContext.contentResolver
                    .openFileDescriptor(FONT_URI, "r")
                    ?.use { pfd -> Typeface.Builder(pfd.fileDescriptor).build() }
            }.getOrNull()
            return cachedTypeface
        }
    }

    private fun isPackageEnabled(context: Context, packageName: String): Boolean {
        return runCatching {
            val pm = context.applicationContext.packageManager
            val info = pm.getApplicationInfo(packageName, 0)
            info.enabled
        }.getOrDefault(false)
    }

    /** Loads and caches a 16x16 PNG icon from the provider. */
    @JvmStatic
    fun icon(context: Context, condition: String, variant: String): Bitmap? {
        val key = "$condition/$variant"
        iconCache[key]?.let { return it }
        val uri = Uri.parse("$BASE_PATH/icon/$condition/$variant")
        return runCatching {
            val resolver = context.applicationContext.contentResolver
            resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                val options = BitmapFactory.Options().apply {
                    inScaled = false
                    inDither = false
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor, null, options)
            }
        }.getOrNull()?.also { iconCache[key] = it }
    }

    /** Opens AlarmClock.ACTION_SHOW_ALARMS if resolvable; otherwise does nothing. */
    @JvmStatic
    fun openClock(context: Context) {
        launchResolvable(context, Intent(AlarmClock.ACTION_SHOW_ALARMS))
    }

    /** Opens calendar at the epoch time if resolvable; otherwise does nothing. */
    @JvmStatic
    fun openCalendar(context: Context, nowMillis: Long = System.currentTimeMillis()) {
        launchResolvable(
            context,
            Intent(Intent.ACTION_VIEW, Uri.parse("content://com.android.calendar/time/$nowMillis")),
        )
    }

    /**
     * Builds one PendingIntent for a forecast column: explicit Breezy package/action,
     * DAILY_INDEX mapped from the column date and a distinct request code per column.
     * Returns null when neither org.breezyweather nor org.breezyweather.debug is installed.
     */
    @JvmStatic
    fun createDailyForecastPendingIntent(
        context: Context,
        target: BreezyForecastTarget,
    ): PendingIntent? {
        val packageName = BreezyForecastIntents.resolvePackage { isPackageEnabled(context, it) }
            ?: return null
        val intent = Intent(BreezyForecastIntents.actionFor(packageName)).apply {
            setPackage(packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(BreezyForecastIntents.KEY_DAILY_INDEX, target.dailyIndex)
        }
        return PendingIntent.getActivity(
            context.applicationContext,
            BreezyForecastIntents.requestCodeForColumn(target.column),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /**
     * Sends the column's PendingIntent. If Breezy is missing (or disappeared since it was
     * built) shows the missing toast and does nothing else.
     */
    @JvmStatic
    fun sendDailyForecast(
        context: Context,
        target: BreezyForecastTarget,
        pendingIntent: PendingIntent?,
    ) {
        if (pendingIntent != null) {
            try {
                pendingIntent.send()
                return
            } catch (_: Exception) {
                // Fall through: package state may have changed since the intent was built.
            }
        }
        val fresh = createDailyForecastPendingIntent(context, target)
        if (fresh != null) {
            try {
                fresh.send()
                return
            } catch (_: Exception) {
                // Show the missing-Breezy toast below; nothing else is launched.
            }
        }
        Toast.makeText(
            context.applicationContext,
            R.string.upbox_bitweather_breezy_missing,
            Toast.LENGTH_SHORT,
        ).show()
    }

    /** Opens Breezy if installed, else bitweather; unresolvable intents do nothing. */
    @JvmStatic
    fun openWeather(context: Context) {
        val pm = context.applicationContext.packageManager
        for (pkg in BREEZY_PACKAGES) {
            if (!isPackageEnabled(context, pkg)) continue
            val intent = pm.getLaunchIntentForPackage(pkg) ?: continue
            if (launchResolvable(context, intent)) return
        }
        if (isInstalled(context)) {
            pm.getLaunchIntentForPackage(PACKAGE_WEATHER)?.let { launchResolvable(context, it) }
        }
    }

    private fun launchResolvable(context: Context, intent: Intent): Boolean {
        return try {
            val pm = context.applicationContext.packageManager
            if (intent.resolveActivity(pm) == null) return false
            val launch = Intent(intent)
            if (context !is Activity) launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
            true
        } catch (_: Exception) {
            false
        }
    }
}
