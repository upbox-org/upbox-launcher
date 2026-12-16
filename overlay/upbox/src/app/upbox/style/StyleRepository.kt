package app.upbox.style

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.ColorUtils
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.lawnchair.LawnchairApp
import app.lawnchair.LawnchairLauncher
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.preferences2.firstCached
import app.lawnchair.util.getCustomFolderColor
import app.lawnchair.util.getFolderBackgroundAlpha
import app.lawnchair.util.getFolderPreviewAlpha
import app.upbox.style.model.BadgeContentMigration
import app.upbox.style.model.BadgeMode
import app.upbox.style.model.FolderPreviewStyle
import app.upbox.style.model.StyleConfig
import app.upbox.style.model.StyleKeyValue
import app.upbox.style.model.StyleStore
import com.android.launcher3.BubbleTextView
import com.android.launcher3.LauncherFiles
import com.android.launcher3.folder.Folder
import com.android.launcher3.folder.FolderIcon
import com.android.launcher3.util.LockedUserState

/** upbox: SharedPreferences adapter for the plain-Kotlin [StyleStore]. */
private class SharedPreferencesStyleKeyValue(context: Context) : StyleKeyValue {
    private val prefs = context.getSharedPreferences(
        LauncherFiles.SHARED_PREFERENCES_KEY,
        Context.MODE_PRIVATE,
    )

    override fun contains(key: String): Boolean = prefs.contains(key)
    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun getInt(key: String, defaultValue: Int): Int = prefs.getInt(key, defaultValue)
    override fun getFloat(key: String, defaultValue: Float): Float = prefs.getFloat(key, defaultValue)
    override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
        prefs.getBoolean(key, defaultValue)

    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    override fun putInt(key: String, value: Int) {
        prefs.edit().putInt(key, value).apply()
    }

    override fun putFloat(key: String, value: Float) {
        prefs.edit().putFloat(key, value).apply()
    }

    override fun putBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }
}

/**
 * upbox: access to the backed-up style settings. The config is cached because badges and folder
 * icons read it while drawing; writes update the cache and refresh the launcher views at once.
 */
object StyleRepository {
    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var cached: StyleConfig? = null

    @Volatile
    private var listenerInstalled = false

    @Volatile
    private var legacyBadgeContentChecked = false

    @Volatile
    private var legacyFolderStyleChecked = false

    @JvmStatic
    fun install(context: Context) {
        val application = context.applicationContext
        appContext = application
        if (!listenerInstalled) {
            listenerInstalled = true
            // Direct Boot: the backed-up preferences are in credential encrypted storage.
            LockedUserState.get(application).runOnUserUnlocked(Runnable {
                application.getSharedPreferences(
                    LauncherFiles.SHARED_PREFERENCES_KEY,
                    Context.MODE_PRIVATE,
                ).registerOnSharedPreferenceChangeListener { _, _ -> cached = null }
            })
        }
    }

    private fun requireContext(context: Context?): Context =
        context?.applicationContext ?: appContext ?: LawnchairApp.instance.applicationContext

    /**
     * Migrates the old Lawnchair counter switch and the old upbox badge mode key once, before
     * the first style read. Lawnchair's own preference stays untouched in its DataStore.
     */
    private fun ensureLegacyBadgeContentMigrated(context: Context) {
        if (legacyBadgeContentChecked) return
        synchronized(this) {
            if (legacyBadgeContentChecked) return
            val legacyLawnchairShowCount: Boolean? = try {
                val dataPrefs = PreferenceManager2.getInstance(context).getCachedPreferences()
                val key = booleanPreferencesKey(
                    BadgeContentMigration.LEGACY_LAWNCHAIR_COUNT_KEY,
                )
                if (dataPrefs.contains(key)) dataPrefs[key] else null
            } catch (t: Throwable) {
                // PreferenceManager2 is not ready yet; retry on the next read.
                return
            }
            val migrated = store(context).migrateBadgeContent(legacyLawnchairShowCount)
            if (migrated) cached = null
            legacyBadgeContentChecked = true
        }
    }

    /**
     * Migrates the old Wobblechair folder shape and Lawnchair's folder shape/color/opacity
     * preferences once into the consolidated folder style keys. Lawnchair's own keys stay
     * untouched in DataStore.
     */
    private fun ensureLegacyFolderStyleMigrated(context: Context) {
        if (legacyFolderStyleChecked) return
        synchronized(this) {
            if (legacyFolderStyleChecked) return
            val prefs2 = try {
                PreferenceManager2.getInstance(context)
            } catch (t: Throwable) {
                return
            }
            val dataPrefs = try {
                prefs2.getCachedPreferences()
            } catch (t: Throwable) {
                return
            }
            val legacyShape = if (dataPrefs.contains(stringPreferencesKey("folder_shape"))) {
                try {
                    prefs2.folderShape.firstCached(prefs2).toString()
                } catch (t: Throwable) {
                    return
                }
            } else {
                null
            }
            var legacyIconColor: Int? = null
            var legacyOpenColor: Int? = null
            if (dataPrefs.contains(stringPreferencesKey("folder_color"))) {
                val custom = try {
                    getCustomFolderColor(context)
                } catch (t: Throwable) {
                    return
                }
                if (custom != 0) {
                    legacyIconColor = ColorUtils.setAlphaComponent(
                        custom,
                        getFolderPreviewAlpha(context),
                    )
                    legacyOpenColor = ColorUtils.setAlphaComponent(
                        custom,
                        getFolderBackgroundAlpha(context),
                    )
                }
            }
            val migrated = store(context).migrateFolderStyle(
                legacyLawnchairShape = legacyShape,
                legacyLawnchairIconColor = legacyIconColor,
                legacyLawnchairOpenColor = legacyOpenColor,
            )
            if (migrated) cached = null
            legacyFolderStyleChecked = true
        }
    }

    @JvmStatic
    fun config(context: Context): StyleConfig {
        install(context)
        return current()
    }

    @JvmStatic
    fun current(): StyleConfig {
        cached?.let { return it }
        val context = requireContext(null)
        ensureLegacyBadgeContentMigrated(context)
        ensureLegacyFolderStyleMigrated(context)
        val loaded = store(context).read()
        cached = loaded
        return loaded
    }

    fun store(context: Context): StyleStore =
        StyleStore(SharedPreferencesStyleKeyValue(requireContext(context)))

    fun write(context: Context, config: StyleConfig) {
        install(context)
        store(context).write(config)
        cached = config
        UpboxStyleReloader.reload(context)
    }

    fun update(context: Context, transform: (StyleConfig) -> StyleConfig) {
        write(context, transform(config(context)))
    }

    fun setFolderLabelHidden(context: Context, folderId: Int, hidden: Boolean) {
        install(context)
        store(context).setFolderLabelHidden(folderId, hidden)
        cached = null
        UpboxStyleReloader.reload(context)
    }

    fun isFolderLabelHidden(context: Context, folderId: Int): Boolean =
        folderId in config(context).labels.hiddenFolderIds

    /** Sets a per-folder preview style; null restores the global style. */
    fun setFolderPreviewStyle(context: Context, folderId: Int, style: FolderPreviewStyle?) {
        update(context) { config ->
            config.copy(
                folder = config.folder.withPreviewStyle(folderId, style),
            )
        }
    }

    fun folderPreviewStyle(context: Context, folderId: Int): FolderPreviewStyle =
        config(context).folder.previewStyleFor(folderId)

    /** True when notification badges show a number; drives the DotRenderer count setup too. */
    @JvmStatic
    fun showNotificationCount(context: Context): Boolean =
        config(context).badge.mode == BadgeMode.NUMBER

    fun reset(context: Context) {
        install(context)
        ensureLegacyBadgeContentMigrated(context)
        store(context).reset()
        cached = StyleConfig.DEFAULT
        UpboxStyleReloader.reload(context)
    }
}

/** upbox: refreshes open workspace/hotseat/folder views after a style change, without restart. */
object UpboxStyleReloader {
    @JvmStatic
    fun reload(context: Context) {
        val action = Runnable {
            val launcher = LawnchairLauncher.instance ?: return@Runnable
            val root = launcher.dragLayer
            refreshTree(root)
            root.invalidate()
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action.run()
        } else {
            Handler(Looper.getMainLooper()).post(action)
        }
    }

    private fun refreshTree(view: View) {
        when (view) {
            is FolderIcon -> {
                view.setTextVisible(true)
                // Rebuild cached preview item params so preview style/shape changes apply at once.
                view.onItemsChanged(false)
                view.invalidate()
            }
            is BubbleTextView -> {
                view.setTextVisibility(view.shouldTextBeVisible())
                view.invalidate()
            }
            is Folder -> {
                (view.background as? GradientDrawable)?.let {
                    StyleHooks.applyOpenFolderBackground(view.context, it)
                }
                view.invalidate()
            }
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                refreshTree(view.getChildAt(i))
            }
        }
    }
}
