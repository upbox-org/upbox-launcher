// upbox: own preference store for the app drawer search bar position. Fugueti kept this in
// PreferenceManager2 (drawerSearchBarAtBottom); upbox keeps it in its own file so the upstream
// preference manager stays untouched.
package app.upbox.drawer

import android.content.Context

object DrawerSearchBarPreferences {
    const val PREFERENCES_NAME = "upbox_drawer"
    const val KEY_SEARCH_BAR_AT_BOTTOM = "search_bar_at_bottom"

    /** Fugueti's drawerSearchBarAtBottom, stored in upbox_drawer. Default: top. */
    @JvmStatic
    fun drawerSearchBarAtBottom(context: Context): Boolean = context
        .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
        .getBoolean(KEY_SEARCH_BAR_AT_BOTTOM, false)

    @JvmStatic
    fun setSearchBarAtBottom(context: Context, atBottom: Boolean) {
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SEARCH_BAR_AT_BOTTOM, atBottom)
            .apply()
    }
}
