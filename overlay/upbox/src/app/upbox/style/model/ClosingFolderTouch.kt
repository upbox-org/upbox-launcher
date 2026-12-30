package app.upbox.style.model

/**
 * upbox: what happens to a touch on a folder view.
 *
 * A closing folder is gone for the launcher, but its view stays on screen until the animation ends,
 * and it still covers the whole area of the open folder.
 */
enum class ClosingFolderTouch {
    /** The folder handles the touch as usual. */
    DELIVER,

    /** The folder is not there for this gesture; it goes to what lies below. */
    PASS_BELOW,

    /** The gesture ends here. */
    IGNORE;

    /** True if the folder and its icons get the event. */
    val delivers get() = this == DELIVER

    /** The answer to the parent view for an event that is not delivered. */
    val consumes get() = this == IGNORE

    companion object {
        /**
         * @param isDown true for the first event of a gesture
         * @param isCancel true for the event that takes a gesture away from the folder
         * @param isOnOutline true if the finger is on the part of the folder that is still visible
         * @param isOnIcon true if the finger is on the closed folder icon
         */
        @JvmStatic
        fun of(
            isClosing: Boolean,
            isDown: Boolean,
            isCancel: Boolean,
            isOnOutline: Boolean,
            isOnIcon: Boolean,
        ): ClosingFolderTouch = when {
            !isClosing || isCancel -> DELIVER
            // A tap on the folder icon opens the folder again, even if the folder still covers it.
            isDown && (isOnIcon || !isOnOutline) -> PASS_BELOW
            else -> IGNORE
        }
    }
}
