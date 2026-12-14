package app.upbox.badge

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.DrawableWrapper
import android.graphics.drawable.InsetDrawable
import androidx.core.content.ContextCompat
import app.upbox.badge.model.BadgeConfig
import app.upbox.badge.model.BadgeImageSizer
import app.upbox.badge.model.BadgeStyle
import com.android.launcher3.R
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * upbox: turns a [BadgeConfig] into the drawable the launcher paints.
 *
 * The art is either one of our own vectors or a PNG/WebP that the settings
 * screen copied into filesDir. The stock style returns null so
 * UserBadgeDrawable keeps its original look.
 */
object BadgeArt {
    const val CUSTOM_IMAGE_FILE = "upbox_badge_custom.png"

    @Volatile
    private var cachedBitmap: Bitmap? = null

    @Volatile
    private var cachedStamp: Long = 0L

    fun foreground(context: Context, config: BadgeConfig): Drawable? = when (config.style) {
        BadgeStyle.STOCK ->
            // The untouched stock style keeps upstream's themed badge path.
            if (isStockDefault(config)) null else vector(context, R.drawable.upbox_badge_stock)
        BadgeStyle.ICON ->
            PixelArtCatalog.find(config.iconName ?: BadgeConfig.DEFAULT_ICON_NAME)
                ?.let { vector(context, it.resId) }
        BadgeStyle.DOT -> vector(context, R.drawable.upbox_badge_dot)
        BadgeStyle.RING -> vector(context, R.drawable.upbox_badge_ring)
        BadgeStyle.CUSTOM -> customDrawable(context, config.customImageName)
    }

    /** True while stock means "exactly what upstream paints", not a recolour. */
    private fun isStockDefault(config: BadgeConfig): Boolean =
        config.foregroundColor == BadgeConfig.DEFAULT_FOREGROUND_COLOR &&
            config.backgroundColor == BadgeConfig.DEFAULT_BACKGROUND_COLOR &&
            config.drawBackground

    /** Null means "do not tint", used by the own-image tint switch. */
    fun tint(config: BadgeConfig): Int? =
        if (config.style == BadgeStyle.CUSTOM && !config.tintCustomImage) {
            null
        } else {
            config.foregroundColor
        }

    fun customFile(context: Context, name: String = CUSTOM_IMAGE_FILE): File =
        File(context.filesDir, name)

    fun deleteCustomImage(context: Context) {
        customFile(context).delete()
        synchronized(this) {
            cachedBitmap = null
            cachedStamp = 0L
        }
    }

    /**
     * Decodes [open], scales it down to at most 128 px on the longer side and
     * stores it as a PNG in filesDir. Returns false for unreadable input.
     */
    fun importCustomImage(context: Context, open: () -> InputStream?): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsStream = open() ?: return false
        try {
            boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
        } catch (_: IOException) {
            return false
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false

        val target = BadgeImageSizer.fit(bounds.outWidth, bounds.outHeight)
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, BadgeImageSizer.MAX_SIZE)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = open()?.use { BitmapFactory.decodeStream(it, null, options) } ?: return false
        val scaled = if (decoded.width == target.width && decoded.height == target.height) {
            decoded
        } else {
            Bitmap.createScaledBitmap(decoded, target.width, target.height, true).also {
                if (it !== decoded) decoded.recycle()
            }
        }

        val destination = customFile(context)
        val temp = File(destination.parentFile, destination.name + ".tmp")
        val written = try {
            FileOutputStream(temp).use { output ->
                scaled.compress(Bitmap.CompressFormat.PNG, 100, output)
            }
        } catch (_: IOException) {
            false
        } finally {
            scaled.recycle()
        }

        if (!written) {
            temp.delete()
            return false
        }
        destination.delete()
        if (!temp.renameTo(destination)) {
            try {
                temp.copyTo(destination, overwrite = true)
            } catch (_: IOException) {
                temp.delete()
                return false
            }
            temp.delete()
        }
        synchronized(this) {
            cachedBitmap = null
            cachedStamp = 0L
        }
        return destination.isFile && destination.length() > 0L
    }

    private fun vector(context: Context, resource: Int): Drawable? =
        ContextCompat.getDrawable(context, resource)?.mutate()

    private fun customDrawable(context: Context, name: String?): Drawable? {
        if (name.isNullOrBlank()) return null
        val bitmap = customBitmap(context, name) ?: return null
        val bitmapDrawable = BitmapDrawable(context.resources, bitmap).apply {
            isFilterBitmap = true
        }
        // Keep the image inside the circle; vectors already carry their own padding.
        return InsetDrawable(AspectFitDrawable(bitmapDrawable), 0.18f)
    }

    private fun customBitmap(context: Context, name: String): Bitmap? {
        val file = customFile(context, name)
        if (!file.isFile) {
            synchronized(this) {
                cachedBitmap = null
                cachedStamp = 0L
            }
            return null
        }
        val stamp = file.lastModified() xor file.length()
        cachedBitmap?.let { bitmap ->
            if (cachedStamp == stamp && !bitmap.isRecycled) return bitmap
        }
        synchronized(this) {
            cachedBitmap?.let { bitmap ->
                if (cachedStamp == stamp && !bitmap.isRecycled) return bitmap
            }
            val decoded = BitmapFactory.decodeFile(file.absolutePath) ?: return null
            cachedBitmap = decoded
            cachedStamp = stamp
            return decoded
        }
    }

    private fun sampleSize(width: Int, height: Int, target: Int): Int {
        var sample = 1
        while (max(width, height) / (sample * 2) >= target) {
            sample *= 2
        }
        return sample
    }

    /** Draws its child scaled to fit the bounds while keeping the aspect ratio. */
    private class AspectFitDrawable(drawable: Drawable) : DrawableWrapper(drawable) {
        override fun draw(canvas: Canvas) {
            val child = drawable ?: return
            val bounds = bounds
            val intrinsicWidth = child.intrinsicWidth
            val intrinsicHeight = child.intrinsicHeight
            if (intrinsicWidth <= 0 || intrinsicHeight <= 0) {
                super.draw(canvas)
                return
            }
            val scale = min(
                bounds.width().toFloat() / intrinsicWidth,
                bounds.height().toFloat() / intrinsicHeight,
            )
            val width = (intrinsicWidth * scale).roundToInt()
            val height = (intrinsicHeight * scale).roundToInt()
            val left = bounds.left + (bounds.width() - width) / 2
            val top = bounds.top + (bounds.height() - height) / 2
            child.setBounds(left, top, left + width, top + height)
            child.draw(canvas)
        }
    }
}
