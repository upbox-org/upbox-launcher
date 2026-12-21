// upbox: Android adapter for the app drawer search bar preference. The value lives in the
// launcher's main backed-up preferences; the old upbox_drawer file is migrated and deleted.
package app.upbox.drawer

import android.content.Context
import android.os.Handler
import android.os.Looper
import app.lawnchair.LawnchairLauncher
import app.upbox.drawer.model.DrawerSearchBarBackground
import app.upbox.drawer.model.DrawerSearchBarPrefs
import app.upbox.drawer.model.DrawerSearchBarStore
import com.android.launcher3.LauncherFiles
import com.android.launcher3.util.Executors
import com.android.launcher3.util.LockedUserState
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

private const val LEGACY_PREFERENCES_NAME = "upbox_drawer"

private class SharedPreferencesDrawerSearchBarPrefs(context: Context) : DrawerSearchBarPrefs {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(
        LauncherFiles.SHARED_PREFERENCES_KEY,
        Context.MODE_PRIVATE,
    )
    private val legacyFile = File(
        appContext.applicationInfo.dataDir,
        "shared_prefs/$LEGACY_PREFERENCES_NAME.xml",
    )

    override fun contains(key: String): Boolean = prefs.contains(key)

    override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
        prefs.getBoolean(key, defaultValue)

    override fun putBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }

    override fun getString(key: String, defaultValue: String?): String? =
        prefs.getString(key, defaultValue)

    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    override fun legacyFileExists(): Boolean = legacyFile.exists()

    override fun legacyContains(key: String): Boolean = legacyPrefs().contains(key)

    override fun legacyGetBoolean(key: String, defaultValue: Boolean): Boolean =
        legacyPrefs().getBoolean(key, defaultValue)

    override fun deleteLegacyFile() {
        appContext.deleteSharedPreferences(LEGACY_PREFERENCES_NAME)
    }

    private fun legacyPrefs() =
        appContext.getSharedPreferences(LEGACY_PREFERENCES_NAME, Context.MODE_PRIVATE)
}

object DrawerSearchBarPreferences {
    @Volatile
    private var cachedStore: DrawerSearchBarStore? = null
    private val migrationStarted = AtomicBoolean(false)

    /**
     * Starts the one-time legacy file probe on a background thread after the first unlock.
     * The preferences and legacy XML live in credential encrypted storage.
     */
    @JvmStatic
    fun warmUp(context: Context) {
        val appContext = context.applicationContext
        LockedUserState.get(appContext).runOnUserUnlocked {
            ensureLegacyMigration(appContext)
        }
    }

    /** The value from the launcher's backed-up preferences without touching the legacy file. */
    @JvmStatic
    fun drawerSearchBarAtBottom(context: Context): Boolean {
        if (!LockedUserState.get(context).isUserUnlocked) return false
        ensureLegacyMigration(context)
        return store(context).readCurrent()
    }

    @JvmStatic
    fun setSearchBarAtBottom(context: Context, atBottom: Boolean) {
        ensureLegacyMigration(context)
        store(context).writeCurrent(atBottom)
    }

    @JvmStatic
    fun drawerSearchBarBackground(context: Context): DrawerSearchBarBackground {
        if (!LockedUserState.get(context).isUserUnlocked) {
            return DrawerSearchBarBackground.TRANSPARENT
        }
        ensureLegacyMigration(context)
        return store(context).readBackgroundCurrent()
    }

    @JvmStatic
    fun setSearchBarBackground(
        context: Context,
        background: DrawerSearchBarBackground,
    ) {
        ensureLegacyMigration(context)
        store(context).writeBackgroundCurrent(background)
    }

    private fun ensureLegacyMigration(context: Context) {
        if (!migrationStarted.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        Executors.UI_HELPER_EXECUTOR.execute {
            val current = store(appContext)
            val before = current.readCurrent()
            val migrated = runCatching { current.migrateLegacy() }.getOrDefault(false)
            if (migrated && current.readCurrent() != before) {
                Handler(Looper.getMainLooper()).post {
                    LawnchairLauncher.instance?.recreateIfNotScheduled()
                }
            }
        }
    }

    private fun store(context: Context): DrawerSearchBarStore =
        cachedStore ?: synchronized(this) {
            cachedStore ?: DrawerSearchBarStore(
                SharedPreferencesDrawerSearchBarPrefs(context.applicationContext),
            ).also { cachedStore = it }
        }
}
