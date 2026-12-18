package app.upbox.recents.model

/** Pure gating rules for the Recents action buttons. */
object RecentsActionButtonPolicy {
    const val DISABLED_SCROLLING = 1 shl 0
    const val DISABLED_ROTATED = 1 shl 1
    const val DISABLED_NO_THUMBNAIL = 1 shl 2
    const val THUMBNAIL_ACTION_FLAGS =
        DISABLED_SCROLLING or DISABLED_ROTATED or DISABLED_NO_THUMBNAIL

    @JvmStatic
    fun isThumbnailActionEnabled(disabledFlags: Int): Boolean =
        (disabledFlags and THUMBNAIL_ACTION_FLAGS) == 0

    @JvmStatic
    fun isLockEnabled(hasFocusedTask: Boolean): Boolean = hasFocusedTask

    @JvmStatic
    fun isClearAllEnabled(hasTasks: Boolean): Boolean = hasTasks

    @JvmStatic
    fun clearScrolling(disabledFlags: Int): Int =
        disabledFlags and DISABLED_SCROLLING.inv()

    @JvmStatic
    fun withThumbnail(disabledFlags: Int, hasThumbnail: Boolean): Int =
        if (hasThumbnail) {
            disabledFlags and DISABLED_NO_THUMBNAIL.inv()
        } else {
            disabledFlags or DISABLED_NO_THUMBNAIL
        }

    @JvmStatic
    fun forFocusedTask(
        disabledFlags: Int,
        hasThumbnail: Boolean,
        rotated: Boolean,
        settled: Boolean,
    ): Int {
        var flags = withThumbnail(disabledFlags, hasThumbnail)
        flags = if (rotated) {
            flags or DISABLED_ROTATED
        } else {
            flags and DISABLED_ROTATED.inv()
        }
        if (settled) flags = clearScrolling(flags)
        return flags
    }
}
