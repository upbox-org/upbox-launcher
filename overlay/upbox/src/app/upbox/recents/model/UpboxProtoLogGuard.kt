package app.upbox.recents.model

object UpboxProtoLogGuard {
    @Volatile
    private var warned = false

    @JvmStatic
    fun shouldLog(isInitialized: Boolean): Boolean = isInitialized

    @JvmStatic
    fun shouldWarnOnce(isInitialized: Boolean): Boolean {
        if (isInitialized) {
            warned = false
            return false
        }
        if (warned) return false
        warned = true
        return true
    }

    @JvmStatic
    fun resetForTests() {
        warned = false
    }
}
