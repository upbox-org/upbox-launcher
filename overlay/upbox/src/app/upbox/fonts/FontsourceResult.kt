package app.upbox.fonts

import android.graphics.Typeface

/** Result of resolving one Google font variant through Fontsource. */
sealed interface FontsourceResult {

    data class Loaded(val typeface: Typeface) : FontsourceResult

    /** The family does not exist on Fontsource (HTTP 404). */
    data object Missing : FontsourceResult

    data class Failed(val reason: FailureReason) : FontsourceResult

    val typefaceOrNull: Typeface?
        get() = (this as? Loaded)?.typeface
}

enum class FailureReason {
    NETWORK,
    HTTP,
    METADATA,
    INVALID_FONT,
}
