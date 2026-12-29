package app.upbox.style

import com.android.launcher3.graphics.PathWrapper

/** upbox: outline that a folder was clipped to in the last frame of its open or close animation. */
class FolderClip {
    /** 0 is the outline of the closed icon, 1 that of the open folder. */
    var progress = 1f
        internal set

    /** Outline in folder coordinates; null before the first animation. */
    var outline: PathWrapper? = null
        internal set
}
