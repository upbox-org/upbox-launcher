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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.dp
import android.os.SystemClock
import android.view.WindowInsets as AndroidWindowInsets
import android.util.Log
import android.view.View
import android.view.ViewTreeObserver
import com.android.launcher3.BuildConfig
import kotlin.math.roundToInt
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
    val view = LocalView.current
    val metrics = rememberUpboxSheetMetrics(contentPaddings)
    onShift(metrics.imeShiftPx.toFloat())
    val trace = remember { if (BuildConfig.DEBUG) SheetFrameTrace() else null }
    if (trace != null) {
        trace.metrics = metrics
        trace.view = view
        trace.navBottom = WindowInsets.navigationBars.getBottom(density)
        trace.navStableBottom = WindowInsets.navigationBarsIgnoringVisibility.getBottom(density)
        trace.cutoutBottom = WindowInsets.displayCutout.getBottom(density)
        DisposableEffect(view, trace) {
            val listener = ViewTreeObserver.OnPreDrawListener {
                trace.log()
                true
            }
            view.viewTreeObserver.addOnPreDrawListener(listener)
            onDispose { view.viewTreeObserver.removeOnPreDrawListener(listener) }
        }
    }
    return this
        .onGloballyPositioned { if (trace != null) trace.coords = it }
        .heightIn(max = with(density) { metrics.maxSurfaceHeightPx.toDp() })
}

private const val TAG_TRACE = "UpboxSheetTrace"

/** Debug-only per-frame trace of the sheet surface vs. the IME, for monotonic motion checks. */
private class SheetFrameTrace {
    var view: View? = null
    var metrics: UpboxSheetMetrics? = null
    var coords: androidx.compose.ui.layout.LayoutCoordinates? = null
    var navBottom: Int = -1
    var navStableBottom: Int = -1
    var cutoutBottom: Int = -1
    private var frame = 0L
    private var lastValues = ""

    fun log() {
        val m = metrics ?: return
        val v = view ?: return
        val c = coords ?: return
        if (!c.isAttached) return
        frame++
        val pos = c.positionInWindow()
        val top = pos.y.roundToInt()
        val bottom = top + c.size.height
        val imeTop = m.windowHeightPx - m.imeBottomPx
        val location = IntArray(2)
        v.getLocationInWindow(location)
        val root = v.rootWindowInsets
        val platformIme = root?.getInsets(AndroidWindowInsets.Type.ime())?.bottom ?: -1
        val platformNav = root?.getInsets(AndroidWindowInsets.Type.navigationBars())?.bottom ?: -1
        val platformNavIgnoring = root?.getInsetsIgnoringVisibility(
            AndroidWindowInsets.Type.navigationBars(),
        )?.bottom ?: -1
        val platformVisible = root?.isVisible(AndroidWindowInsets.Type.ime()) ?: false
        val values = "sheetTop=$top sheetBottom=$bottom sheetHeight=${c.size.height}" +
            " imeTop=$imeTop imeBottom=${m.imeBottomPx} windowHeight=${m.windowHeightPx}" +
            " topInset=${m.topInsetPx} maxSurfaceHeight=${m.maxSurfaceHeightPx}" +
            " shift=${m.imeShiftPx} viewportTop=${m.viewportTopPx}" +
            " viewportBottom=${m.viewportBottomPx} composeTop=${location[1]}" +
            " composeHeight=${v.height} navBottom=$navBottom navStable=$navStableBottom" +
            " cutoutBottom=$cutoutBottom platformIme=$platformIme platformNav=$platformNav" +
            " platformNavIgnoring=$platformNavIgnoring" +
            " platformVisible=$platformVisible"
        if (values != lastValues) {
            lastValues = values
            Log.d(
                TAG_TRACE,
                "frame=$frame t=${SystemClock.uptimeMillis()} $values",
            )
        }
    }
}

/**
 * Content padding that uses the stable navigation-bar inset instead of the animated one.
 * During IME animations Compose's [WindowInsets.navigationBars] temporarily reports 0 and
 * returns to the bar height afterwards; inside a bottom-aligned, wrap-content sheet that changes
 * the content height and makes the sheet top jump by the bar height.
 */
@Composable
fun Modifier.upboxSheetContentPadding(): Modifier {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val navBars = WindowInsets.navigationBarsIgnoringVisibility
    val cutout = WindowInsets.displayCutout
    val left = maxOf(
        navBars.getLeft(density, layoutDirection),
        cutout.getLeft(density, layoutDirection),
    )
    val right = maxOf(
        navBars.getRight(density, layoutDirection),
        cutout.getRight(density, layoutDirection),
    )
    val bottom = cutout.getBottom(density)
    return padding(
        start = with(density) { left.toDp() },
        end = with(density) { right.toDp() },
        bottom = with(density) { bottom.toDp() },
    )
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
