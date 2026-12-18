package app.upbox.recents.model

/**
 * Pure attachment state for the custom Recents background layer.
 *
 * Detaching only resets the layer's own state (listeners, drawable/bitmap and
 * pending work). It deliberately never mutates the parent view hierarchy:
 * onViewDetachedFromWindow can run while a ViewGroup is iterating its children
 * during Activity teardown/relaunch, and removing a child there crashes.
 */
class RecentsBackgroundLifecycle {
    var attached: Boolean = false
        private set
    var listening: Boolean = false
        private set
    var imageViewHosted: Boolean = false
        private set
    var attachGeneration: Long = 0L
        private set

    fun onAttach(): Boolean {
        if (attached) return false
        attached = true
        listening = true
        attachGeneration++
        return true
    }

    fun onDetach(): Boolean {
        if (!attached) return false
        attached = false
        listening = false
        imageViewHosted = false
        return true
    }

    fun onImageViewAttached(): Boolean {
        if (!attached || imageViewHosted) return false
        imageViewHosted = true
        return true
    }

    /** True when an async image load belongs to an older attachment. */
    fun isStaleLoad(loadGeneration: Long): Boolean =
        !attached || loadGeneration != attachGeneration
}
