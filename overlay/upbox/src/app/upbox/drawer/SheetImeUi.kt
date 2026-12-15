// upbox: Compose helpers for keeping bottom sheets on screen above the keyboard.
package app.upbox.drawer

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import app.upbox.drawer.model.SheetImeGeometry

data class UpboxSheetMetrics(
    val windowHeightPx: Int,
    val imeBottomPx: Int,
    val topInsetPx: Int,
    val paddingTopPx: Int,
    val paddingBottomPx: Int,
) {
    val maxSurfaceHeightPx: Int = SheetImeGeometry.maxSurfaceHeight(
        windowHeightPx = windowHeightPx,
        imeBottomPx = imeBottomPx,
        topInsetPx = topInsetPx,
        paddingTopPx = paddingTopPx,
        paddingBottomPx = paddingBottomPx,
    )
    val imeShiftPx: Int = SheetImeGeometry.imeShiftPx(imeBottomPx, paddingBottomPx)
    val viewportTopPx: Int = topInsetPx + paddingTopPx
    val viewportBottomPx: Int = windowHeightPx - maxOf(imeBottomPx, paddingBottomPx)
}

@Composable
fun rememberUpboxSheetMetrics(contentPaddings: PaddingValues): UpboxSheetMetrics {
    val density = LocalDensity.current
    val view = LocalView.current
    val configuration = LocalConfiguration.current
    val windowHeightPx = view.rootView.height.takeIf { it > 0 }
        ?: with(density) { configuration.screenHeightDp.dp.roundToPx() }
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val topInsetPx = maxOf(
        WindowInsets.statusBars.getTop(density),
        WindowInsets.displayCutout.getTop(density),
    )
    val paddingTopPx = with(density) { contentPaddings.calculateTopPadding().toPx().toInt() }
    val paddingBottomPx = with(density) {
        contentPaddings.calculateBottomPadding().toPx().toInt()
    }
    return UpboxSheetMetrics(
        windowHeightPx = windowHeightPx,
        imeBottomPx = imeBottomPx,
        topInsetPx = topInsetPx,
        paddingTopPx = paddingTopPx,
        paddingBottomPx = paddingBottomPx,
    )
}

/** Caps the sheet surface height between the top inset and the IME / bottom padding. */
@Composable
fun Modifier.upboxSheetIme(
    contentPaddings: PaddingValues,
    onShift: (Float) -> Unit,
): Modifier {
    val density = LocalDensity.current
    val metrics = rememberUpboxSheetMetrics(contentPaddings)
    onShift(metrics.imeShiftPx.toFloat())
    return this.heightIn(max = with(density) { metrics.maxSurfaceHeightPx.toDp() })
}

class UpboxSheetScrollHost(val scrollState: ScrollState) {
    var viewportTopPx: Int = 0
    var viewportBottomPx: Int = 0
}

val LocalUpboxSheetScrollHost = staticCompositionLocalOf<UpboxSheetScrollHost?> { null }

/** Makes the sheet content vertically scrollable and exposes its viewport to focused fields. */
@Composable
fun UpboxSheetScrollableContent(
    contentPaddings: PaddingValues,
    content: @Composable () -> Unit,
) {
    val metrics = rememberUpboxSheetMetrics(contentPaddings)
    val scrollState = rememberScrollState()
    val host = remember { UpboxSheetScrollHost(scrollState) }
    host.viewportTopPx = metrics.viewportTopPx
    host.viewportBottomPx = metrics.viewportBottomPx
    CompositionLocalProvider(LocalUpboxSheetScrollHost provides host) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState),
        ) {
            content()
        }
    }
}
