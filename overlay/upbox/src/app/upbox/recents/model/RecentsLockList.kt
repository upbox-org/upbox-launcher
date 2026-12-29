package app.upbox.recents.model

/** Stored form of the app locks in Recents: one `{package/class#user}` entry per locked app. */
object RecentsLockList {
    private val ENTRY = Regex("""\{[^{}/#]+/[^{}/#]+#\d+\}""")

    /**
     * An own, changeable copy of the [stored] locks. SharedPreferences may return a read-only
     * set and forbids to change any set it returns. Damaged entries are left out, because the
     * controller takes every entry apart without looking.
     */
    @JvmStatic
    fun copyOf(stored: Set<String>?): MutableSet<String> =
        stored.orEmpty().filterTo(HashSet()) { ENTRY.matches(it) }

    /** The entries of the system setting, which holds them one after the other. */
    @JvmStatic
    fun fromSetting(value: String?): Set<String> =
        ENTRY.findAll(value.orEmpty()).mapTo(LinkedHashSet()) { it.value }
}
