package app.upbox.fallback

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.core.content.pm.PackageInfoCompat
import app.lawnchair.icons.iconpack.IconPackProvider
import app.lawnchair.icons.picker.IconPickerItem
import app.upbox.fallback.model.FallbackPalette
import app.upbox.fallback.model.PackAnalysis
import app.upbox.fallback.model.PackStyle
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/** upbox: samples installed pack icons for the palette and typical background style. */
object PackAnalysisCache {
    private const val SAMPLE_COUNT = 16
    private const val SAMPLE_SIZE = 64

    val DEFAULT_PALETTE = listOf(0xFF4C6FFF.toInt(), 0xFFFFFFFF.toInt(), 0xFF202124.toInt())

    private val cache = ConcurrentHashMap<String, PackAnalysis>()

    fun packStamp(context: Context, packPackage: String): String {
        if (packPackage.isBlank()) return "none"
        return try {
            val info = context.packageManager.getPackageInfo(packPackage, 0)
            "${PackageInfoCompat.getLongVersionCode(info)}:${info.lastUpdateTime}"
        } catch (_: PackageManager.NameNotFoundException) {
            "missing"
        }
    }

    fun peek(packPackage: String?, stamp: String?): PackAnalysis? {
        if (packPackage.isNullOrBlank() || stamp == null) return null
        return cache["$packPackage:$stamp"]
    }

    fun get(context: Context, packPackage: String?): PackAnalysis? {
        if (packPackage.isNullOrBlank()) return null
        val appContext = context.applicationContext
        val stamp = packStamp(appContext, packPackage)
        val key = "$packPackage:$stamp"
        cache[key]?.let { return it }
        synchronized(this) {
            cache[key]?.let { return it }
            val analyzed = analyze(appContext, packPackage)
            cache[key] = analyzed
            return analyzed
        }
    }

    private fun analyze(context: Context, packPackage: String): PackAnalysis {
        val pack = try {
            IconPackProvider.INSTANCE.get(context).getIconPack(packPackage)
        } catch (_: Throwable) {
            null
        } ?: return PackAnalysis(DEFAULT_PALETTE, PackStyle())
        try {
            pack.loadBlocking()
        } catch (_: Throwable) {
        }
        val items = ArrayList<IconPickerItem>(SAMPLE_COUNT)
        try {
            runBlocking {
                withTimeoutOrNull(5000) {
                    pack.getAllIcons().collect { categories ->
                        for (category in categories) {
                            for (item in category.items) {
                                if (items.size < SAMPLE_COUNT) items.add(item)
                            }
                        }
                        if (items.size >= SAMPLE_COUNT) throw StopSampling()
                    }
                }
            }
        } catch (_: StopSampling) {
        } catch (_: Throwable) {
        }
        val iconPixels = ArrayList<IntArray>()
        for (item in items) {
            val drawable = try {
                pack.getIcon(item.toIconEntry(), SAMPLE_SIZE * 2)
            } catch (_: Throwable) {
                null
            } ?: continue
            val pixels = renderSample(drawable) ?: continue
            iconPixels.add(pixels)
        }
        if (iconPixels.isEmpty()) return PackAnalysis(DEFAULT_PALETTE, PackStyle())
        val all = IntArray(iconPixels.size * SAMPLE_SIZE * SAMPLE_SIZE)
        var offset = 0
        for (pixels in iconPixels) {
            pixels.copyInto(all, offset)
            offset += pixels.size
        }
        val palette = FallbackPalette.extractPalette(all, 8).ifEmpty { DEFAULT_PALETTE }
        val style = FallbackPalette.detectPackStyle(iconPixels, SAMPLE_SIZE)
        return PackAnalysis(palette, style)
    }

    private fun renderSample(drawable: Drawable): IntArray? {
        val bitmap = Bitmap.createBitmap(SAMPLE_SIZE, SAMPLE_SIZE, Bitmap.Config.ARGB_8888)
        return try {
            val canvas = Canvas(bitmap)
            val copy = drawable.mutate()
            copy.setBounds(0, 0, SAMPLE_SIZE, SAMPLE_SIZE)
            copy.draw(canvas)
            val pixels = IntArray(SAMPLE_SIZE * SAMPLE_SIZE)
            bitmap.getPixels(pixels, 0, SAMPLE_SIZE, 0, 0, SAMPLE_SIZE, SAMPLE_SIZE)
            if (pixels.none { ((it ushr 24) and 0xFF) > 16 }) null else pixels
        } catch (_: Throwable) {
            null
        } finally {
            bitmap.recycle()
        }
    }

    private class StopSampling : RuntimeException(null, null, false, false)
}
