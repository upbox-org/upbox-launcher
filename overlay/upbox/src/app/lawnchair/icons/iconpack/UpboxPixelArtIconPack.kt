package app.lawnchair.icons.iconpack

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.core.content.ContextCompat
import app.lawnchair.icons.ClockMetadata
import app.lawnchair.icons.ExtendedBitmapDrawable
import app.lawnchair.icons.picker.IconEntry
import app.lawnchair.icons.picker.IconPickerCategory
import app.lawnchair.icons.picker.IconPickerItem
import app.lawnchair.icons.picker.IconType
import app.upbox.badge.PixelArtCatalog
import app.upbox.badge.model.PixelIconSearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/**
 * upbox: picker-only icon pack backed by the bundled Pixelarticons vectors.
 * Overrides picked here store this pseudo package name in IconOverride and are
 * rendered through IconPackProvider like any other pack icon.
 */
class UpboxPixelArtIconPack(context: Context) : IconPack(context, PACKAGE) {

    override val label: String = "Pixelarticons"

    init {
        startLoad()
    }

    override fun getIcon(componentName: ComponentName): IconEntry? = null
    override fun getCalendar(componentName: ComponentName): IconEntry? = null
    override fun getClock(entry: IconEntry): ClockMetadata? = null
    override fun getCalendars(): MutableSet<ComponentName> = mutableSetOf()
    override fun getClocks(): MutableSet<ComponentName> = mutableSetOf()
    override fun loadInternal() = Unit

    override fun getIcon(iconEntry: IconEntry, iconDpi: Int): Drawable? {
        val icon = PixelArtCatalog.find(iconEntry.name) ?: return null
        val drawable = ContextCompat.getDrawable(context, icon.resId) ?: return null
        val size = 192
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val copy = drawable.mutate()
        copy.setTint(0xFF4C6FFF.toInt())
        val inset = size / 8
        copy.setBounds(inset, inset, size - inset, size - inset)
        copy.draw(canvas)
        return ExtendedBitmapDrawable(context.resources, bitmap, true).apply {
            isFilterBitmap = true
        }
    }

    override fun getAllIcons(): Flow<List<IconPickerCategory>> = flow {
        val items = PixelArtCatalog.all.map { icon ->
            IconPickerItem(
                packPackageName = PACKAGE,
                drawableName = icon.name,
                label = PixelIconSearch.displayName(icon.name),
                type = IconType.Normal,
            )
        }.sortedBy { it.label.lowercase() }
        val categories = items
            .chunked(120)
            .mapIndexed { index, chunk ->
                val title = chunk.firstOrNull()?.label?.take(1)?.uppercase().orEmpty()
                    .ifEmpty { "Pixelarticons" }
                IconPickerCategory("$title (${index + 1})", chunk)
            }
        emit(categories)
    }.flowOn(Dispatchers.IO)

    companion object {
        const val PACKAGE = "app.upbox.pixelarticons"
    }
}
