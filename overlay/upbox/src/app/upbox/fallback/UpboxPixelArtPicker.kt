package app.upbox.fallback

import android.content.Context
import androidx.core.content.ContextCompat
import app.lawnchair.icons.CustomAdaptiveIconDrawable
import app.lawnchair.icons.iconpack.UpboxPixelArtIconPack
import app.lawnchair.ui.preferences.destinations.icons.IconPackInfo
import com.android.launcher3.R

/** upbox: adds the bundled Pixelarticons to the existing per-app icon picker. */
object UpboxPixelArtPicker {
    @JvmStatic
    fun entries(context: Context): List<IconPackInfo> {
        val icon = ContextCompat.getDrawable(context, R.drawable.pixelart_pixelarticons)
            ?.mutate()
            ?: return emptyList()
        icon.setTint(0xFF4C6FFF.toInt())
        return listOf(
            IconPackInfo(
                name = "Pixelarticons",
                packageName = UpboxPixelArtIconPack.PACKAGE,
                icon = CustomAdaptiveIconDrawable.wrapNonNull(icon),
            ),
        )
    }
}
