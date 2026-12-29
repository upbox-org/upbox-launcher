package app.upbox.recents.model

/** Scale between Home and taskbar icons for the animation that aligns them. */
object TaskbarIconScale {
    /**
     * On a large screen the launcher also creates a taskbar window when its taskbar is off, and
     * that one has icons of size 0. A ratio with 0 is Infinity or NaN, which no View accepts, so
     * there the icons keep their size.
     */
    @JvmStatic
    fun usable(ratio: Float): Float = if (ratio.isFinite()) ratio else 1f
}
