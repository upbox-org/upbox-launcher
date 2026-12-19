package app.upbox.recents

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import app.upbox.recents.model.RecentsPreviewBlurPolicy
import com.android.launcher3.LauncherFiles
import java.util.concurrent.CopyOnWriteArrayList

/** Immutable per-app Recents preview blur snapshot. */
data class RecentsPreviewBlurConfig(
    val blurPreviewsEnabled: Boolean = false,
    val blurredPackages: Set<String> = emptySet(),
)

/** Listener for Recents preview blur preference changes. */
fun interface RecentsPreviewBlurListener {
    fun onRecentsPreviewBlurChanged(config: RecentsPreviewBlurConfig)
}

/**
 * Self-contained store for per-app Recents preview blur.
 *
 * Values live in the backed-up main launcher SharedPreferences under upbox
 * keys. PreferenceManager and PreferenceManager2 stay untouched.
 */
class RecentsPreviewBlurPrefs private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences = appContext.getSharedPreferences(
        LauncherFiles.SHARED_PREFERENCES_KEY,
        Context.MODE_PRIVATE,
    )
    private val listeners = CopyOnWriteArrayList<RecentsPreviewBlurListener>()
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var current: RecentsPreviewBlurConfig = read()

    private val preferenceListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key in PREF_KEYS) publish()
        }

    init {
        prefs.registerOnSharedPreferenceChangeListener(preferenceListener)
    }

    fun snapshot(): RecentsPreviewBlurConfig = read()

    fun addListener(listener: RecentsPreviewBlurListener) {
        listeners.addIfAbsent(listener)
        listener.onRecentsPreviewBlurChanged(current)
    }

    fun removeListener(listener: RecentsPreviewBlurListener) {
        listeners.remove(listener)
    }

    fun setBlurPreviewsEnabled(enabled: Boolean) {
        edit { putBoolean(KEY_BLUR_PREVIEWS_ENABLED, enabled) }
    }

    fun setBlurredPackages(packages: Set<String>) {
        val normalized = RecentsPreviewBlurPolicy.normalizePackages(packages)
        edit { putStringSet(KEY_BLURRED_PACKAGES, normalized) }
    }

    @Synchronized
    fun addPackage(packageName: String?) {
        val pkg = RecentsPreviewBlurPolicy.normalizePackage(packageName)
        if (pkg.isEmpty()) return
        val next = RecentsPreviewBlurPolicy.addPackage(pkg, read().blurredPackages)
        edit { putStringSet(KEY_BLURRED_PACKAGES, next) }
    }

    @Synchronized
    fun removePackage(packageName: String?) {
        val pkg = RecentsPreviewBlurPolicy.normalizePackage(packageName)
        if (pkg.isEmpty()) return
        val next = RecentsPreviewBlurPolicy.removePackage(pkg, read().blurredPackages)
        edit { putStringSet(KEY_BLURRED_PACKAGES, next) }
    }

    /**
     * Toggles the package mark and returns whether the card is now blurred
     * with the current master switch state.
     */
    @Synchronized
    fun togglePackage(packageName: String?): Boolean {
        val pkg = RecentsPreviewBlurPolicy.normalizePackage(packageName)
        if (pkg.isEmpty()) return false
        val snapshot = read()
        val next = RecentsPreviewBlurPolicy.togglePackage(pkg, snapshot.blurredPackages)
        edit { putStringSet(KEY_BLURRED_PACKAGES, next) }
        return RecentsPreviewBlurPolicy.shouldBlur(
            snapshot.blurPreviewsEnabled,
            pkg,
            next,
        )
    }

    private fun read(): RecentsPreviewBlurConfig {
        val stored = runCatching {
            prefs.getStringSet(KEY_BLURRED_PACKAGES, emptySet()).orEmpty()
        }.getOrDefault(emptySet())
        return RecentsPreviewBlurConfig(
            blurPreviewsEnabled = prefs.getBoolean(KEY_BLUR_PREVIEWS_ENABLED, false),
            blurredPackages = RecentsPreviewBlurPolicy.normalizePackages(stored),
        )
    }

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
        listeners.forEach { it.onRecentsPreviewBlurChanged(next) }
    }

    companion object {
        const val KEY_BLUR_PREVIEWS_ENABLED = "upbox_recents_blur_previews_enabled"
        const val KEY_BLURRED_PACKAGES = "upbox_recents_blurred_packages"

        private val PREF_KEYS = setOf(
            KEY_BLUR_PREVIEWS_ENABLED,
            KEY_BLURRED_PACKAGES,
        )

        @Volatile
        private var instance: RecentsPreviewBlurPrefs? = null

        @JvmStatic
        fun get(context: Context): RecentsPreviewBlurPrefs {
            instance?.let { return it }
            return synchronized(this) {
                instance ?: RecentsPreviewBlurPrefs(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }
}
