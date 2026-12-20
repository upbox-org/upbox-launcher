package app.upbox.recents

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import app.upbox.recents.model.RecentsBackgroundConfig
import app.upbox.recents.model.RecentsBackgroundPolicy
import com.android.launcher3.LauncherFiles
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/** Listener for Recents background preference changes. */
fun interface RecentsBackgroundListener {
    fun onRecentsBackgroundChanged(config: RecentsBackgroundConfig)
}

/**
 * Self-contained Recents background preference store.
 *
 * Values live in the backed-up main launcher SharedPreferences under upbox
 * keys. Observers are notified on every change, including external preference
 * restores. The custom background image lives in [imageFile] and is keyed by
 * [RecentsBackgroundConfig.imageVersion] for clean cache invalidation.
 */
class RecentsBackgroundPrefs private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences = appContext.getSharedPreferences(
        LauncherFiles.SHARED_PREFERENCES_KEY,
        Context.MODE_PRIVATE,
    )
    private val listeners = CopyOnWriteArrayList<RecentsBackgroundListener>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val filesDir = File(appContext.applicationInfo.dataDir, "files")

    @Volatile
    private var current: RecentsBackgroundConfig = read()

    private val preferenceListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key in PREF_KEYS) publish()
        }

    init {
        prefs.registerOnSharedPreferenceChangeListener(preferenceListener)
    }

    fun snapshot(): RecentsBackgroundConfig = read()

    fun imageFile(): File = File(filesDir, RecentsBackgroundPolicy.IMAGE_FILE_NAME)

    fun hasImageFile(): Boolean {
        val file = imageFile()
        return file.isFile && file.length() > 0L
    }

    fun addListener(listener: RecentsBackgroundListener) {
        listeners.addIfAbsent(listener)
        listener.onRecentsBackgroundChanged(current)
    }

    fun removeListener(listener: RecentsBackgroundListener) {
        listeners.remove(listener)
    }

    fun setCustomBlurEnabled(enabled: Boolean) {
        edit { putBoolean(KEY_CUSTOM_BLUR_ENABLED, enabled) }
    }

    fun setBlurStrength(strengthPercent: Int) {
        edit {
            putInt(
                KEY_BLUR_STRENGTH,
                RecentsBackgroundPolicy.clampBlurStrength(strengthPercent),
            )
        }
    }

    fun setCustomBackgroundImageEnabled(enabled: Boolean) {
        edit { putBoolean(KEY_IMAGE_ENABLED, enabled) }
    }

    fun setBackgroundImage(fileName: String?) {
        val nextVersion = prefs.getLong(KEY_IMAGE_VERSION, 0L) + 1L
        edit {
            putBoolean(KEY_IMAGE_ENABLED, true)
            putLong(KEY_IMAGE_VERSION, nextVersion)
            if (fileName.isNullOrBlank()) {
                remove(KEY_IMAGE_FILENAME)
            } else {
                putString(KEY_IMAGE_FILENAME, fileName)
            }
        }
    }

    fun removeBackgroundImage() {
        runCatching { imageFile().delete() }
        val nextVersion = prefs.getLong(KEY_IMAGE_VERSION, 0L) + 1L
        edit {
            putBoolean(KEY_IMAGE_ENABLED, false)
            putLong(KEY_IMAGE_VERSION, nextVersion)
            remove(KEY_IMAGE_FILENAME)
        }
    }

    private fun read(): RecentsBackgroundConfig = RecentsBackgroundConfig(
        customBlurEnabled = prefs.getBoolean(KEY_CUSTOM_BLUR_ENABLED, false),
        blurStrength = RecentsBackgroundPolicy.clampBlurStrength(
            prefs.getInt(KEY_BLUR_STRENGTH, RecentsBackgroundPolicy.DEFAULT_BLUR_STRENGTH),
        ),
        customBackgroundImageEnabled = prefs.getBoolean(KEY_IMAGE_ENABLED, false),
        imageVersion = prefs.getLong(KEY_IMAGE_VERSION, 0L),
        imageFileName = prefs.getString(KEY_IMAGE_FILENAME, null),
    )

    private fun edit(block: SharedPreferences.Editor.() -> Unit) {
        val editor = prefs.edit()
        editor.block()
        editor.apply()
        publish()
    }

    private fun publish() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { publish() }
            return
        }
        val next = read()
        if (next == current) return
        current = next
        listeners.forEach { it.onRecentsBackgroundChanged(next) }
    }

    companion object {
        const val KEY_CUSTOM_BLUR_ENABLED = "upbox_recents_custom_blur_enabled"
        const val KEY_BLUR_STRENGTH = "upbox_recents_blur_strength"
        const val KEY_IMAGE_ENABLED = "upbox_recents_custom_image_enabled"
        const val KEY_IMAGE_FILENAME = "upbox_recents_bg_filename"
        const val KEY_IMAGE_VERSION = "upbox_recents_bg_version"

        private val PREF_KEYS = setOf(
            KEY_CUSTOM_BLUR_ENABLED,
            KEY_BLUR_STRENGTH,
            KEY_IMAGE_ENABLED,
            KEY_IMAGE_FILENAME,
            KEY_IMAGE_VERSION,
        )

        @Volatile
        private var instance: RecentsBackgroundPrefs? = null

        @JvmStatic
        fun get(context: Context): RecentsBackgroundPrefs {
            instance?.let { return it }
            return synchronized(this) {
                instance ?: RecentsBackgroundPrefs(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }
}
