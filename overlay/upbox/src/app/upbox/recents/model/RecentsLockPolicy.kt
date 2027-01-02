package app.upbox.recents.model

/** What one tap on Lock or Unlock does to the apps of a card. A split pair has two of them. */
object RecentsLockPolicy {
    /** A card is locked as soon as one of its apps is, as its badge and **Clear all** see it. */
    @JvmStatic
    fun isLocked(apps: List<Boolean>): Boolean = apps.any { it }

    /** The lock states after the tap: unlock every app, or lock the first one. */
    @JvmStatic
    fun toggle(apps: List<Boolean>): List<Boolean> =
        if (isLocked(apps)) apps.map { false } else apps.mapIndexed { index, _ -> index == 0 }
}
