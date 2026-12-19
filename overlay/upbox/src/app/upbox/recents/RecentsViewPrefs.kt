package app.upbox.recents

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import app.upbox.recents.model.RecentsGridLayoutPolicy
import app.upbox.recents.model.RecentsSortOrder
import app.upbox.recents.model.RecentsViewConfig
import app.upbox.recents.model.RecentsViewMode
import com.android.launcher3.LauncherFiles
import java.util.concurrent.CopyOnWriteArrayList

/** Listener for Recents layout, grid and search/sort preference changes. */
fun interface RecentsViewListener {
    fun onRecentsViewChanged(config: RecentsViewConfig)
}

/**
 * Self-contained store for Recents layout styles, miniature grid geometry and
 * live search/sort options.
 *
 * Values live in the backed-up main launcher SharedPreferences under upbox
 * keys. PreferenceManager and PreferenceManager2 stay untouched.
 */
class RecentsViewPrefs private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences = appContext.getSharedPreferences(
        LauncherFiles.SHARED_PREFERENCES_KEY,
        Context.MODE_PRIVATE,
    )
    private val listeners = CopyOnWriteArrayList<RecentsViewListener>()
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var current: RecentsViewConfig = read()

    private val preferenceListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key in PREF_KEYS) publish()
        }

    init {
        prefs.registerOnSharedPreferenceChangeListener(preferenceListener)
    }

    fun snapshot(): RecentsViewConfig = read()

    fun addListener(listener: RecentsViewListener) {
        listeners.addIfAbsent(listener)
        listener.onRecentsViewChanged(current)
    }

    fun removeListener(listener: RecentsViewListener) {
        listeners.remove(listener)
    }

    fun setViewMode(mode: RecentsViewMode) {
        edit { putString(KEY_VIEW_MODE, mode.storageKey) }
    }

    fun setMiniGridColumns(columns: Int) {
        edit {
            putInt(KEY_MINI_GRID_COLUMNS, RecentsGridLayoutPolicy.clampColumns(columns))
        }
    }

    fun setMiniGridRows(rows: Int) {
        edit { putInt(KEY_MINI_GRID_ROWS, RecentsGridLayoutPolicy.clampRows(rows)) }
    }

    fun setMiniGridCardScalePct(scalePct: Int) {
        edit {
            putInt(
                KEY_MINI_GRID_CARD_SCALE_PCT,
                RecentsGridLayoutPolicy.clampCardScalePct(scalePct),
            )
        }
    }

    fun setShowSearchAndSort(enabled: Boolean) {
        edit { putBoolean(KEY_SHOW_SEARCH_AND_SORT, enabled) }
    }

    fun setDefaultSortOrder(order: RecentsSortOrder) {
        edit { putString(KEY_DEFAULT_SORT_ORDER, order.storageKey) }
    }

    private fun read(): RecentsViewConfig = RecentsViewConfig(
        viewMode = RecentsViewMode.fromStorageKey(
            prefs.getString(KEY_VIEW_MODE, null),
        ),
        miniGridColumns = RecentsGridLayoutPolicy.clampColumns(
            prefs.getInt(
                KEY_MINI_GRID_COLUMNS,
                RecentsGridLayoutPolicy.DEFAULT_COLUMNS,
            ),
        ),
        miniGridRows = RecentsGridLayoutPolicy.clampRows(
            prefs.getInt(
                KEY_MINI_GRID_ROWS,
                RecentsGridLayoutPolicy.DEFAULT_ROWS,
            ),
        ),
        miniGridCardScalePct = RecentsGridLayoutPolicy.clampCardScalePct(
            prefs.getInt(
                KEY_MINI_GRID_CARD_SCALE_PCT,
                RecentsGridLayoutPolicy.DEFAULT_CARD_SCALE_PCT,
            ),
        ),
        showSearchAndSort = prefs.getBoolean(KEY_SHOW_SEARCH_AND_SORT, false),
        defaultSortOrder = RecentsSortOrder.fromStorageKey(
            prefs.getString(KEY_DEFAULT_SORT_ORDER, null),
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
        listeners.forEach { it.onRecentsViewChanged(next) }
    }

    companion object {
        const val KEY_VIEW_MODE = "upbox_recents_view_mode"
        const val KEY_MINI_GRID_COLUMNS = "upbox_recents_mini_grid_columns"
        const val KEY_MINI_GRID_ROWS = "upbox_recents_mini_grid_rows"
        const val KEY_MINI_GRID_CARD_SCALE_PCT = "upbox_recents_mini_grid_card_scale_pct"
        const val KEY_SHOW_SEARCH_AND_SORT = "upbox_recents_show_search_and_sort"
        const val KEY_DEFAULT_SORT_ORDER = "upbox_recents_default_sort_order"

        private val PREF_KEYS = setOf(
            KEY_VIEW_MODE,
            KEY_MINI_GRID_COLUMNS,
            KEY_MINI_GRID_ROWS,
            KEY_MINI_GRID_CARD_SCALE_PCT,
            KEY_SHOW_SEARCH_AND_SORT,
            KEY_DEFAULT_SORT_ORDER,
        )

        @Volatile
        private var instance: RecentsViewPrefs? = null

        @JvmStatic
        fun get(context: Context): RecentsViewPrefs {
            instance?.let { return it }
            return synchronized(this) {
                instance ?: RecentsViewPrefs(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }
}
