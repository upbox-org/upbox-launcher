// upbox: bottom search bar IME tracking for AllAppsSearchInput.
package app.upbox.drawer

import android.view.View
import android.view.WindowInsets
import androidx.core.view.WindowInsetsAnimationCompat
import androidx.core.view.WindowInsetsCompat
import com.android.launcher3.R

class DrawerSearchInsetsHooks(
    private val host: View,
    private val atBottom: () -> Boolean,
) {
    private var imeInset = 0
    private var navBarInset = 0
    private val barGap = host.resources.getDimensionPixelSize(R.dimen.upbox_drawer_search_bar_gap)

    val callback: WindowInsetsAnimationCompat.Callback =
        object : WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
            override fun onProgress(
                insets: WindowInsetsCompat,
                runningAnimations: MutableList<WindowInsetsAnimationCompat>,
            ): WindowInsetsCompat {
                if (runningAnimations.any { (it.typeMask and WindowInsetsCompat.Type.ime()) != 0 }) {
                    imeInset = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
                    updateKeyboardOffset()
                }
                return insets
            }

            override fun onEnd(animation: WindowInsetsAnimationCompat) {
                val root = host.rootWindowInsets ?: return
                imeInset = imeInsetOf(WindowInsetsCompat.toWindowInsetsCompat(root, host))
                updateKeyboardOffset()
            }
        }

    fun atBottom(): Boolean = atBottom.invoke()

    fun bottomMargin(insetsBottom: Int): Int =
        if (atBottom()) insetsBottom + barGap else 0

    fun onInsets(bottomInset: Int) {
        navBarInset = bottomInset
        updateKeyboardOffset()
    }

    fun onApplyWindowInsets(insets: WindowInsets) {
        imeInset = imeInsetOf(WindowInsetsCompat.toWindowInsetsCompat(insets, host))
        updateKeyboardOffset()
    }

    fun wrapInsets(insets: WindowInsets, superCall: (WindowInsets) -> WindowInsets): WindowInsets {
        onApplyWindowInsets(insets)
        superCall(insets)
        return insets
    }

    private fun updateKeyboardOffset() {
        host.translationY = if (atBottom()) {
            DrawerGeometry.searchBarTranslationY(true, imeInset, navBarInset).toFloat()
        } else {
            0f
        }
    }

    private fun imeInsetOf(insets: WindowInsetsCompat): Int = if (
        insets.isVisible(WindowInsetsCompat.Type.ime())
    ) {
        insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
    } else {
        0
    }
}
