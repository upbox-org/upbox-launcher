package app.upbox.recents.model

/** Rules for cards whose app picture is not there yet. */
object RecentsThumbnailPolicy {
    /** Pauses before each new request for the picture of a visible card. */
    val RETRY_PAUSES_MS: List<Long> = listOf(150L, 350L, 700L, 1_500L, 3_000L)

    /** From this request on the system may take a new picture if the app is still on screen. */
    const val CAPTURE_FROM_ATTEMPT = 2

    /** Longest time the end of a gesture waits until the card shows the last picture. */
    const val SHOW_LIMIT_MS = 500L

    /** Longest time a reset waits for the end of a gesture. */
    const val RESET_WAIT_MS = 100L
    const val RESET_WAIT_LIMIT = 100

    /** A reset within this time after the last wait counts as the same one, also on a slow phone. */
    const val RESET_MEMORY_MS = 5_000L

    fun mayCapture(attempt: Int): Boolean = attempt >= CAPTURE_FROM_ATTEMPT

    /**
     * Whether a card without a picture gets the plate. Before the first data arrives nobody knows
     * if the card of the running app shows the live app, which must stay visible through it.
     */
    fun needsPlate(
        snapshotShown: Boolean,
        liveTileShown: Boolean,
        backgroundKnown: Boolean,
        runningTask: Boolean,
    ): Boolean = !snapshotShown && !liveTileShown && (backgroundKnown || !runningTask)

    /** The background colour of the app, or the one of the theme if the app has none. */
    fun plateColor(appColor: Int, themeColor: Int): Int =
        (if (appColor != 0) appColor else themeColor) or OPAQUE

    private const val OPAQUE = 0xFF shl 24
}
