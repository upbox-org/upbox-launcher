package app.upbox.recents

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import app.upbox.recents.model.RecentsErgonomicsConfig
import app.upbox.recents.model.RecentsOneHandedMode
import app.upbox.recents.model.RecentsOneHandedPolicy
import app.upbox.recents.model.RecentsSwipeDownAction
import com.android.launcher3.LauncherFiles
import java.util.concurrent.CopyOnWriteArrayList

/** Listener for Recents ergonomics preference changes. */
fun interface RecentsErgonomicsListener {
    fun onRecentsErgonomicsChanged(config: RecentsErgonomicsConfig)
}

/**
 * Self-contained store for One-handed reach and swipe-down card gestures.
 *
 * Values live in the backed-up main launcher SharedPreferences under upbox
 * keys. PreferenceManager and PreferenceManager2 stay untouched.
 */
class RecentsErgonomicsPrefs private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences = appContext.getSharedPreferences(
        LauncherFiles.SHARED_PREFERENCES_KEY,
        Context.MODE_PRIVATE,
    )
    private val listeners = CopyOnWriteArrayList<RecentsErgonomicsListener>()
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var current: RecentsErgonomicsConfig = read()

    private val preferenceListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key in PREF_KEYS) publish()
        }

    init {
        prefs.registerOnSharedPreferenceChangeListener(preferenceListener)
    }

    fun snapshot(): RecentsErgonomicsConfig = read()

    fun addListener(listener: RecentsErgonomicsListener) {
        listeners.addIfAbsent(listener)
        listener.onRecentsErgonomicsChanged(current)
    }

    fun removeListener(listener: RecentsErgonomicsListener) {
        listeners.remove(listener)
    }

    fun setOneHandedMode(mode: RecentsOneHandedMode) {
        edit { putString(KEY_ONE_HANDED_MODE, mode.storageKey) }
    }

    fun setOneHandedOffsetDp(offsetDp: Int) {
        edit {
            putInt(
                KEY_ONE_HANDED_OFFSET_DP,
                RecentsOneHandedPolicy.clampOffsetDp(offsetDp),
            )
        }
    }

    fun setSwipeDownAction(action: RecentsSwipeDownAction) {
        edit { putString(KEY_SWIPE_DOWN_ACTION, action.storageKey) }
    }

    private fun read(): RecentsErgonomicsConfig = RecentsErgonomicsConfig(
        oneHandedMode = RecentsOneHandedMode.fromStorageKey(
            prefs.getString(KEY_ONE_HANDED_MODE, null),
        ),
        oneHandedOffsetDp = RecentsOneHandedPolicy.clampOffsetDp(
            prefs.getInt(KEY_ONE_HANDED_OFFSET_DP, RecentsOneHandedPolicy.DEFAULT_OFFSET_DP),
        ),
        swipeDownAction = RecentsSwipeDownAction.fromStorageKey(
            prefs.getString(KEY_SWIPE_DOWN_ACTION, null),
        ),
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
        listeners.forEach { it.onRecentsErgonomicsChanged(next) }
    }

    companion object {
        const val KEY_ONE_HANDED_MODE = "upbox_recents_one_handed_mode"
        const val KEY_ONE_HANDED_OFFSET_DP = "upbox_recents_one_handed_offset_dp"
        const val KEY_SWIPE_DOWN_ACTION = "upbox_recents_swipe_down_action"

        private val PREF_KEYS = setOf(
            KEY_ONE_HANDED_MODE,
            KEY_ONE_HANDED_OFFSET_DP,
            KEY_SWIPE_DOWN_ACTION,
        )

        @Volatile
        private var instance: RecentsErgonomicsPrefs? = null

        @JvmStatic
        fun get(context: Context): RecentsErgonomicsPrefs {
            instance?.let { return it }
            return synchronized(this) {
                instance ?: RecentsErgonomicsPrefs(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }
}
