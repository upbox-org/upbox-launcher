// upbox: focused-field bring-into-view plus debug-only bounds vs IME trace for sheet evidence.
package app.upbox.drawer

import android.util.Log
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import app.upbox.drawer.model.SheetImeGeometry
import com.android.launcher3.BuildConfig
import kotlin.math.roundToInt

private const val TAG = "UpboxSheet"

/**
 * Keeps the focused text field visible inside a scrollable sheet above the IME and logs its
 * window bounds against the IME top in debug builds.
 */
fun Modifier.upboxSheetFieldProbe(name: String): Modifier = composed {
    val view = LocalView.current
    val density = LocalDensity.current
    val scrollHost = LocalUpboxSheetScrollHost.current
    var focused by remember { mutableStateOf(false) }
    var bounds by remember { mutableStateOf(intArrayOf(0, 0, 0, 0)) }
    var hasBounds by remember { mutableStateOf(false) }
    val imeBottom = WindowInsets.ime.getBottom(density)
    val rootHeight = view.rootView.height
    val imeTop = rootHeight - imeBottom
    val maxScroll = scrollHost?.scrollState?.maxValue ?: 0
    val viewportTop = scrollHost?.viewportTopPx ?: 0
    val viewportBottom = scrollHost?.viewportBottomPx ?: rootHeight

    fun emit() {
        if (!BuildConfig.DEBUG || !focused || !hasBounds) {
            return
        }
        val b = bounds
        val visible = SheetImeGeometry.fieldFullyVisible(b[1], b[3], imeTop)
        Log.d(
            TAG,
            "field=$name focused=true bounds=[${b[0]},${b[1]}][${b[2]},${b[3]}]" +
                " imeTop=$imeTop imeBottom=$imeBottom rootHeight=$rootHeight" +
                " viewportTop=$viewportTop viewportBottom=$viewportBottom" +
                " fieldBottom=${b[3]} onScreen=${b[1] >= 0}" +
                " aboveIme=${b[3] <= imeTop} visible=$visible",
        )
    }

    LaunchedEffect(focused, imeBottom, bounds[1], bounds[3], maxScroll, viewportTop, viewportBottom) {
        val host = scrollHost ?: return@LaunchedEffect
        if (!focused) {
            return@LaunchedEffect
        }
        withFrameNanos {}
        val marginPx = with(density) { 8.dp.roundToPx() }
        val delta = SheetImeGeometry.scrollDeltaForField(
            fieldTopPx = bounds[1],
            fieldBottomPx = bounds[3],
            viewportTopPx = host.viewportTopPx,
            viewportBottomPx = host.viewportBottomPx,
            marginPx = marginPx,
        )
        if (delta != 0) {
            val target = SheetImeGeometry.targetScroll(
                host.scrollState.value,
                delta,
                host.scrollState.maxValue,
            )
            if (target != host.scrollState.value) {
                host.scrollState.scrollTo(target)
            }
        }
    }

    SideEffect { emit() }
    this
        .onFocusChanged {
            focused = it.isFocused
            emit()
        }
        .onGloballyPositioned { coords ->
            val pos = coords.positionInWindow()
            val size = coords.size
            bounds = intArrayOf(
                pos.x.roundToInt(),
                pos.y.roundToInt(),
                (pos.x + size.width).roundToInt(),
                (pos.y + size.height).roundToInt(),
            )
            hasBounds = true
            emit()
        }
}
