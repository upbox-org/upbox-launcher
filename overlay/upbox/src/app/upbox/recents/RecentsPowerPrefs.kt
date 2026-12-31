package app.upbox.recents

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import app.upbox.recents.model.RecentsInfoBarStyle
import app.upbox.recents.model.RecentsStripBadgeMode
import app.upbox.recents.model.RecentsStripBadgeSize
import app.upbox.recents.model.RecentsLongPressPolicy
import app.upbox.recents.model.RecentsLongPressTip
import com.android.launcher3.LauncherFiles
import java.util.concurrent.CopyOnWriteArrayList

/** Immutable Recents power-tools preferences snapshot. */
data class RecentsPowerSnapshot(
    val showInfoBar: Boolean = false,
    val infoBarStyle: RecentsInfoBarStyle = RecentsInfoBarStyle.MINIMAL,
    val showCpuLoad: Boolean = false,
    val showGpuLoad: Boolean = false,
    val showIconStrip: Boolean = false,
    val iconStripBadgeMode: RecentsStripBadgeMode = RecentsStripBadgeMode.DEFAULT,
    val iconStripBadgeSize: RecentsStripBadgeSize = RecentsStripBadgeSize.DEFAULT,
    val tipSeenClearAll: Boolean = false,
    val tipSeenLock: Boolean = false,
    val tipSeenScreenshot: Boolean = false,
    val tipSeenShare: Boolean = false,
) {
    fun isTipSeen(tip: RecentsLongPressTip): Boolean = when (tip) {
        RecentsLongPressTip.CLEAR_ALL -> tipSeenClearAll
        RecentsLongPressTip.LOCK -> tipSeenLock
        RecentsLongPressTip.SCREENSHOT -> tipSeenScreenshot
        RecentsLongPressTip.SHARE -> tipSeenShare
    }
}

/** Listener for Recents power-tools preference changes. */
fun interface RecentsPowerListener {
    fun onRecentsPowerChanged(snapshot: RecentsPowerSnapshot)
}

/**
 * Self-contained store for the optional Recents memory/app-count pill and
 * one-time long-press tips.
 *
 * Values live in the backed-up main launcher SharedPreferences under upbox
 * keys. PreferenceManager and PreferenceManager2 stay untouched.
 */
class RecentsPowerPrefs private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences = appContext.getSharedPreferences(
        LauncherFiles.SHARED_PREFERENCES_KEY,
        Context.MODE_PRIVATE,
    )
    private val listeners = CopyOnWriteArrayList<RecentsPowerListener>()
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var current: RecentsPowerSnapshot = read()

    private val preferenceListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key in PREF_KEYS) publish()
        }

    init {
        prefs.registerOnSharedPreferenceChangeListener(preferenceListener)
    }

    fun snapshot(): RecentsPowerSnapshot = read()

    fun addListener(listener: RecentsPowerListener) {
        listeners.addIfAbsent(listener)
        listener.onRecentsPowerChanged(current)
    }

    fun removeListener(listener: RecentsPowerListener) {
        listeners.remove(listener)
    }

    fun setShowInfoBar(enabled: Boolean) {
        edit { putBoolean(KEY_SHOW_INFO_BAR, enabled) }
    }

    fun setInfoBarStyle(style: RecentsInfoBarStyle) {
        edit { putString(KEY_INFO_BAR_STYLE, style.storageKey) }
    }

    fun setShowCpuLoad(enabled: Boolean) {
        edit { putBoolean(KEY_SHOW_CPU_LOAD, enabled) }
    }

    fun setShowGpuLoad(enabled: Boolean) {
        edit { putBoolean(KEY_SHOW_GPU_LOAD, enabled) }
    }

    fun setShowIconStrip(enabled: Boolean) {
        edit { putBoolean(KEY_SHOW_ICON_STRIP, enabled) }
    }

    fun setIconStripBadgeMode(mode: RecentsStripBadgeMode) {
        edit { putString(KEY_ICON_STRIP_BADGES, mode.storageKey) }
    }

    fun setIconStripBadgeSize(size: RecentsStripBadgeSize) {
        edit { putString(KEY_ICON_STRIP_BADGE_SIZE, size.storageKey) }
    }

    fun isTipSeen(tip: RecentsLongPressTip): Boolean =
        prefs.getBoolean(tipKey(tip), false)

    /**
     * Marks a long-press tip as seen and returns true only when it was not seen
     * before, so the caller shows the one-time Toast exactly once.
     */
    @Synchronized
    fun markTipSeen(tip: RecentsLongPressTip): Boolean {
        val key = tipKey(tip)
        val seen = prefs.getBoolean(key, false)
        if (!RecentsLongPressPolicy.shouldShowTip(seen)) return false
        edit { putBoolean(key, true) }
        return true
    }

    private fun read(): RecentsPowerSnapshot = RecentsPowerSnapshot(
        showInfoBar = prefs.getBoolean(KEY_SHOW_INFO_BAR, false),
        infoBarStyle = RecentsInfoBarStyle.fromStorageKey(
            prefs.getString(KEY_INFO_BAR_STYLE, null),
        ),
        showCpuLoad = prefs.getBoolean(KEY_SHOW_CPU_LOAD, false),
        showGpuLoad = prefs.getBoolean(KEY_SHOW_GPU_LOAD, false),
        showIconStrip = prefs.getBoolean(KEY_SHOW_ICON_STRIP, false),
        iconStripBadgeMode = RecentsStripBadgeMode.fromStorageKey(
            prefs.getString(KEY_ICON_STRIP_BADGES, null),
        ),
        iconStripBadgeSize = RecentsStripBadgeSize.fromStorageKey(
            prefs.getString(KEY_ICON_STRIP_BADGE_SIZE, null),
        ),
        tipSeenClearAll = prefs.getBoolean(KEY_TIP_CLEAR_ALL, false),
        tipSeenLock = prefs.getBoolean(KEY_TIP_LOCK, false),
        tipSeenScreenshot = prefs.getBoolean(KEY_TIP_SCREENSHOT, false),
        tipSeenShare = prefs.getBoolean(KEY_TIP_SHARE, false),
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
        listeners.forEach { it.onRecentsPowerChanged(next) }
    }

    companion object {
        const val KEY_SHOW_INFO_BAR = "upbox_recents_show_info_bar"
        const val KEY_INFO_BAR_STYLE = "upbox_recents_info_bar_style"
        const val KEY_SHOW_CPU_LOAD = "upbox_recents_show_cpu_load"
        const val KEY_SHOW_GPU_LOAD = "upbox_recents_show_gpu_load"
        const val KEY_SHOW_ICON_STRIP = "upbox_recents_show_icon_strip"
        const val KEY_ICON_STRIP_BADGES = "upbox_recents_icon_strip_badges"
        const val KEY_ICON_STRIP_BADGE_SIZE = "upbox_recents_icon_strip_badge_size"
        const val KEY_TIP_CLEAR_ALL = "upbox_recents_tip_clear_all"
        const val KEY_TIP_LOCK = "upbox_recents_tip_lock"
        const val KEY_TIP_SCREENSHOT = "upbox_recents_tip_screenshot"
        const val KEY_TIP_SHARE = "upbox_recents_tip_share"

        private val PREF_KEYS = setOf(
            KEY_SHOW_INFO_BAR,
            KEY_INFO_BAR_STYLE,
            KEY_SHOW_CPU_LOAD,
            KEY_SHOW_GPU_LOAD,
            KEY_SHOW_ICON_STRIP,
            KEY_ICON_STRIP_BADGES,
            KEY_ICON_STRIP_BADGE_SIZE,
            KEY_TIP_CLEAR_ALL,
            KEY_TIP_LOCK,
            KEY_TIP_SCREENSHOT,
            KEY_TIP_SHARE,
        )

        fun tipKey(tip: RecentsLongPressTip): String = when (tip) {
            RecentsLongPressTip.CLEAR_ALL -> KEY_TIP_CLEAR_ALL
            RecentsLongPressTip.LOCK -> KEY_TIP_LOCK
            RecentsLongPressTip.SCREENSHOT -> KEY_TIP_SCREENSHOT
            RecentsLongPressTip.SHARE -> KEY_TIP_SHARE
        }

        @Volatile
        private var instance: RecentsPowerPrefs? = null

        @JvmStatic
        fun get(context: Context): RecentsPowerPrefs {
            instance?.let { return it }
            return synchronized(this) {
                instance ?: RecentsPowerPrefs(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }
}
