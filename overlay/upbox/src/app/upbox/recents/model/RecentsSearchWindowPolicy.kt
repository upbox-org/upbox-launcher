package app.upbox.recents.model

/** Where the Recents search field is hosted. */
enum class RecentsSearchHost {
    OVERLAY_WINDOW,
    IN_OVERLAY,
}

/**
 * Saved window flags for the detached Recents search window.
 *
 * While the search field is active the overlay window must be allowed to
 * receive IME focus. Its original flags are saved once and restored on blur,
 * exit, launch, Home and rotation.
 */
data class RecentsSearchWindowFlagState(
    val savedFlags: Int? = null,
) {
    val isActive: Boolean
        get() = savedFlags != null
}

/**
 * Pure flag transitions for the Recents search overlay window, kept free of
 * Android imports so the JVM tests can verify every save/restore path.
 *
 * The flag values mirror android.view.WindowManager.LayoutParams on every
 * supported API level.
 */
object RecentsSearchWindowPolicy {
    const val FLAG_NOT_FOCUSABLE = 0x00000008
    const val FLAG_NOT_TOUCH_MODAL = 0x00000020
    const val FLAG_LAYOUT_IN_SCREEN = 0x00000100
    const val FLAG_ALT_FOCUSABLE_IM = 0x00020000
    const val FLAG_HARDWARE_ACCELERATED = 0x01000000

    const val FOCUS_BLOCKING_MASK = FLAG_NOT_FOCUSABLE or FLAG_ALT_FOCUSABLE_IM

    /** Overlay window flags before the search field is activated. */
    const val INITIAL_OVERLAY_FLAGS = FLAG_NOT_FOCUSABLE or
        FLAG_NOT_TOUCH_MODAL or
        FLAG_LAYOUT_IN_SCREEN or
        FLAG_HARDWARE_ACCELERATED

    /** Clears the IME-blocking flags, saving the original flags on first use. */
    fun activate(
        currentFlags: Int,
        state: RecentsSearchWindowFlagState = RecentsSearchWindowFlagState(),
    ): Pair<Int, RecentsSearchWindowFlagState> {
        val nextState = state.takeIf { it.isActive }
            ?: RecentsSearchWindowFlagState(savedFlags = currentFlags)
        val nextFlags = currentFlags and FOCUS_BLOCKING_MASK.inv()
        return nextFlags to nextState
    }

    /** Returns the exact saved flags, or null when nothing was saved. */
    fun restore(state: RecentsSearchWindowFlagState): Int? = state.savedFlags

    /** Falls back to the in-overlay search field when the overlay window cannot be added. */
    fun hostForAddResult(addSucceeded: Boolean): RecentsSearchHost =
        if (addSucceeded) RecentsSearchHost.OVERLAY_WINDOW else RecentsSearchHost.IN_OVERLAY

    fun isImeFocusable(flags: Int): Boolean =
        (flags and FOCUS_BLOCKING_MASK) == 0

    fun hasNotFocusable(flags: Int): Boolean =
        (flags and FLAG_NOT_FOCUSABLE) != 0

    fun hasAltFocusableIm(flags: Int): Boolean =
        (flags and FLAG_ALT_FOCUSABLE_IM) != 0
}
