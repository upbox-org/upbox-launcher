package app.upbox.recents.model

/** One active notification as reported by the launcher notification listener. */
data class RecentsStripNotification(
    val packageName: String,
    val userId: Int,
    val notificationKey: String,
    val count: Int = 1,
)

/**
 * Notification counts for the quick strip, kept per app and profile.
 *
 * The notification listener reports keys plus their badge count (for example a stacked
 * notification with count 3). Summing them matches DotInfo on the home screen, including the
 * 999 cap. Everything is plain Kotlin so profile separation and live updates are testable.
 */
class RecentsStripNotifications {
    private val keys = HashMap<PackageUser, LinkedHashMap<String, Int>>()

    @Synchronized
    fun post(notification: RecentsStripNotification) {
        if (notification.packageName.isEmpty() || notification.notificationKey.isEmpty()) return
        val bucket = keys.getOrPut(PackageUser(notification.packageName, notification.userId)) {
            LinkedHashMap()
        }
        bucket[notification.notificationKey] = notification.count.coerceAtLeast(1)
    }

    @Synchronized
    fun remove(packageName: String, userId: Int, notificationKey: String) {
        val key = PackageUser(packageName, userId)
        val bucket = keys[key] ?: return
        bucket.remove(notificationKey)
        if (bucket.isEmpty()) keys.remove(key)
    }

    @Synchronized
    fun replaceAll(notifications: List<RecentsStripNotification>) {
        keys.clear()
        notifications.forEach(::post)
    }

    @Synchronized
    fun count(packageName: String, userId: Int): Int {
        val bucket = keys[PackageUser(packageName, userId)] ?: return 0
        val total = bucket.values.sum().coerceAtMost(MAX_COUNT)
        return total
    }

    @Synchronized
    fun total(): Int = keys.values.sumOf { bucket -> bucket.values.sum() }

    @Synchronized
    fun clear() {
        keys.clear()
    }

    private data class PackageUser(val packageName: String, val userId: Int)

    companion object {
        const val MAX_COUNT = 999
    }
}
