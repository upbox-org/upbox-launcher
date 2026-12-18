package app.upbox.recents.model

/** Pure readiness rules for subtle Screenshot/Share feedback. */
object RecentsActionFeedbackPolicy {
    /** SystemUI's TakeScreenshotService can take ~30s to become ready after boot. */
    const val SCREENSHOT_BOOT_GRACE_MS = 30_000L

    @JvmStatic
    fun isScreenshotServiceReady(proxyActive: Boolean, elapsedRealtimeMs: Long): Boolean =
        proxyActive && elapsedRealtimeMs >= SCREENSHOT_BOOT_GRACE_MS

    @JvmStatic
    fun isPreviewReady(bitmapAvailable: Boolean): Boolean = bitmapAvailable
}
