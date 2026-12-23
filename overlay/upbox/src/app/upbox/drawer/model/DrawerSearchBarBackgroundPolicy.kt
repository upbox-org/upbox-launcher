// upbox: pure policy for the bottom app drawer search bar background.
package app.upbox.drawer.model

/** Background style for the bottom app drawer search bar. */
enum class DrawerSearchBarBackground(val storageKey: String) {
    TRANSPARENT("transparent"),
    PILL("pill"),
    ;

    companion object {
        fun fromStorageKey(key: String?): DrawerSearchBarBackground =
            entries.firstOrNull { it.storageKey == key } ?: PILL
    }
}

/**
 * Returns the Compose QSB background alpha (0 transparent, 100 opaque pill).
 *
 * The top search bar keeps the stock rule: transparent while focused or while
 * a query is shown, pill when idle. At the bottom the default is Pill, matching
 * release v0.2.0; Pill keeps the opaque pill surface at all times so it stays
 * visible above the gesture bar and the keyboard, Transparent draws no surface.
 */
object DrawerSearchBarBackgroundPolicy {
    const val ALPHA_TRANSPARENT = 0
    const val ALPHA_PILL = 100

    @JvmStatic
    fun alpha(
        atBottom: Boolean,
        focused: Boolean,
        queryEmpty: Boolean,
        background: DrawerSearchBarBackground,
    ): Int {
        if (!atBottom) {
            return if (focused || !queryEmpty) ALPHA_TRANSPARENT else ALPHA_PILL
        }
        return when (background) {
            DrawerSearchBarBackground.TRANSPARENT -> ALPHA_TRANSPARENT
            DrawerSearchBarBackground.PILL -> ALPHA_PILL
        }
    }
}
