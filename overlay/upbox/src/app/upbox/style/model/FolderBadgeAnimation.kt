package app.upbox.style.model

/** One badge keyframe in animation fraction space: alpha and scale around the badge center. */
data class FolderBadgeKeyframe(
    val fraction: Float,
    val alpha: Float,
    val scale: Float,
)

/**
 * upbox: reveal or fade curve for the notification badge of a folder while it opens or closes.
 * All preview styles share it. Closing reveals the badge smoothly and holds it at full size for the
 * handoff to the folder icon; opening fades it out early while the folder expands.
 */
class FolderBadgeAnimation private constructor(
    private val keyframes: Array<FolderBadgeKeyframe>,
) {
    fun alphaAt(fraction: Float): Float {
        val next = nextKeyframe(fraction)
        if (next == 0) return keyframes[0].alpha
        return mix(keyframes[next - 1].alpha, keyframes[next].alpha, shareBefore(next, fraction))
    }

    fun scaleAt(fraction: Float): Float {
        val next = nextKeyframe(fraction)
        if (next == 0) return keyframes[0].scale
        return mix(keyframes[next - 1].scale, keyframes[next].scale, shareBefore(next, fraction))
    }

    /** Index of the keyframe that ends the segment of [fraction]; 0 before the first keyframe. */
    private fun nextKeyframe(fraction: Float): Int {
        for (i in keyframes.indices) {
            if (fraction <= keyframes[i].fraction) return i
        }
        return keyframes.lastIndex
    }

    private fun shareBefore(next: Int, fraction: Float): Float {
        val start = keyframes[next - 1].fraction
        val span = keyframes[next].fraction - start
        return if (span <= 0f) 1f else ((fraction - start) / span).coerceIn(0f, 1f)
    }

    private fun mix(from: Float, to: Float, share: Float): Float = from + (to - from) * share

    companion object {
        const val BADGE_HIDDEN_SCALE = 0.6f
        const val BADGE_FADE_END_FRACTION = 0.35f
        const val BADGE_REVEAL_START_FRACTION = 0.25f
        const val BADGE_REVEAL_END_FRACTION = 0.75f

        private val OPEN = FolderBadgeAnimation(
            arrayOf(
                FolderBadgeKeyframe(0f, 1f, 1f),
                FolderBadgeKeyframe(BADGE_FADE_END_FRACTION, 0f, BADGE_HIDDEN_SCALE),
                FolderBadgeKeyframe(1f, 0f, BADGE_HIDDEN_SCALE),
            ),
        )

        private val CLOSE = FolderBadgeAnimation(
            arrayOf(
                FolderBadgeKeyframe(0f, 0f, BADGE_HIDDEN_SCALE),
                FolderBadgeKeyframe(BADGE_REVEAL_START_FRACTION, 0f, BADGE_HIDDEN_SCALE),
                FolderBadgeKeyframe(BADGE_REVEAL_END_FRACTION, 1f, 1f),
                FolderBadgeKeyframe(1f, 1f, 1f),
            ),
        )

        @JvmStatic
        fun of(isOpening: Boolean): FolderBadgeAnimation = if (isOpening) OPEN else CLOSE
    }
}
