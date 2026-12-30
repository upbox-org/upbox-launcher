package app.upbox.recents.model

/** What the info bar shows for one optional load metric. */
sealed interface RecentsLoadDisplay {
    /** No part at all (setting off, or this device has no readable node). */
    data object Hidden : RecentsLoadDisplay

    /** A neutral placeholder in the same place, without an invented number. */
    data object Placeholder : RecentsLoadDisplay

    data class Value(val percent: Int) : RecentsLoadDisplay
}

/**
 * Remembers one load metric across Recents visits.
 *
 * A metric that was never readable in this process stays hidden. Once a
 * readable sample exists, a missing value yet shows a placeholder; after a
 * known value, short read failures keep the last value and repeated failures
 * for about [staleAfterMs] show a placeholder instead. Closing and reopening
 * Recents keeps the current display until the next sample arrives.
 */
class RecentsLoadTracker(
    private val staleAfterMs: Long = RecentsInfoBarPolicy.LOAD_STALE_AFTER_MS,
) {
    var display: RecentsLoadDisplay = RecentsLoadDisplay.Hidden
        private set

    private var supported = false
    private var unavailable = false
    private var lastValue: Int? = null
    private var lastReadableAtMs: Long? = null
    private var stale = false

    val isSupported: Boolean
        get() = supported

    val isUnsupported: Boolean
        get() = !supported && unavailable

    /** A readable sample; [percent] is null when readable before a delta exists. */
    fun onReadable(percent: Int?, nowMs: Long) {
        supported = true
        unavailable = false
        lastReadableAtMs = nowMs
        if (percent != null) {
            lastValue = percent.coerceIn(0, 100)
            stale = false
        }
        display = if (lastValue != null && !stale) {
            RecentsLoadDisplay.Value(lastValue as Int)
        } else {
            RecentsLoadDisplay.Placeholder
        }
    }

    /** A failed or malformed sample. */
    fun onUnreadable(nowMs: Long) {
        if (!supported) {
            unavailable = true
            display = RecentsLoadDisplay.Hidden
            return
        }
        val lastAt = lastReadableAtMs
        if (lastValue == null || lastAt == null || nowMs - lastAt >= staleAfterMs) {
            stale = true
        }
        display = if (stale || lastValue == null) {
            RecentsLoadDisplay.Placeholder
        } else {
            RecentsLoadDisplay.Value(lastValue as Int)
        }
    }

    /** Forgets everything, for example after the user turns the metric off. */
    fun reset() {
        supported = false
        unavailable = false
        lastValue = null
        lastReadableAtMs = null
        stale = false
        display = RecentsLoadDisplay.Hidden
    }
}
