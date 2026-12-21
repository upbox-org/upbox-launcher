// upbox: bottom app drawer search bar background hook called from Compose.
package app.upbox.drawer

import android.content.Context
import app.upbox.drawer.model.DrawerSearchBarBackgroundPolicy

object DrawerSearchBar {
    @JvmStatic
    fun alpha(
        context: Context,
        atBottom: Boolean,
        focused: Boolean,
        queryEmpty: Boolean,
    ): Int = DrawerSearchBarBackgroundPolicy.alpha(
        atBottom = atBottom,
        focused = focused,
        queryEmpty = queryEmpty,
        background = DrawerSearchBarPreferences.drawerSearchBarBackground(context),
    )
}
