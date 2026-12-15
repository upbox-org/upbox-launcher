package app.upbox.fallback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Typeface
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.core.content.ContextCompat
import app.upbox.badge.PixelArtCatalog
import app.upbox.fallback.model.FallbackMode
import app.upbox.fallback.model.Monogram
import app.upbox.fallback.model.PackShape
import app.upbox.fallback.model.PackStyle
import app.upbox.fallback.model.Pixelator

/** upbox: paints tinted, pixelated or monogram fallback icons into ARGB bitmaps. */
object FallbackIconRenderer {
    const val SIZE = 192

    fun render(
        context: Context,
        mode: FallbackMode,
        color: Int,
        style: PackStyle,
        baseIcon: Drawable?,
        label: CharSequence,
    ): Bitmap {
        val full = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(full)
        drawBackground(canvas, style)

        val monochrome = if (mode == FallbackMode.MONOGRAM) {
            null
        } else {
            loadMonochromeMask(baseIcon, SIZE)
        }
        if (monochrome != null) {
            drawTintedMask(canvas, monochrome, color)
            monochrome.recycle()
        } else {
            val initials = Monogram.initials(label)
            val usedPixelFont = mode.pixelated &&
                drawPixelMonogram(context, canvas, initials, color)
            if (!usedPixelFont) {
                drawTextMonogram(canvas, initials, color)
            }
        }

        if (!mode.pixelated) return full
        return pixelate(full)
    }

    private fun drawBackground(canvas: Canvas, style: PackStyle) {
        if (style.shape == PackShape.TRANSPARENT) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = style.backgroundColor }
        when (style.shape) {
            PackShape.CIRCLE -> canvas.drawCircle(
                SIZE / 2f,
                SIZE / 2f,
                SIZE / 2f,
                paint,
            )
            PackShape.ROUNDED_SQUARE -> canvas.drawRoundRect(
                0f,
                0f,
                SIZE.toFloat(),
                SIZE.toFloat(),
                SIZE * 0.22f,
                SIZE * 0.22f,
                paint,
            )
            PackShape.SQUARE -> canvas.drawRect(
                0f,
                0f,
                SIZE.toFloat(),
                SIZE.toFloat(),
                paint,
            )
            PackShape.TRANSPARENT -> Unit
        }
    }

    private fun loadMonochromeMask(baseIcon: Drawable?, size: Int): Bitmap? {
        if (baseIcon == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val adaptive = baseIcon as? AdaptiveIconDrawable ?: return null
        val mono = try {
            adaptive.monochrome
        } catch (_: Throwable) {
            null
        } ?: return null
        val mask = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(mask)
            val copy = mono.mutate()
            copy.setBounds(0, 0, size, size)
            copy.draw(canvas)
            val pixels = IntArray(size * size)
            mask.getPixels(pixels, 0, size, 0, 0, size, size)
            if (pixels.none { ((it ushr 24) and 0xFF) > 8 }) {
                mask.recycle()
                return null
            }
            return mask
        } catch (_: Throwable) {
            mask.recycle()
            return null
        }
    }

    private fun drawTintedMask(canvas: Canvas, mask: Bitmap, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
        }
        canvas.drawBitmap(mask, 0f, 0f, paint)
    }

    private fun drawPixelMonogram(
        context: Context,
        canvas: Canvas,
        initials: String,
        color: Int,
    ): Boolean {
        val names = initials.map { Monogram.pixelFontName(it) }
        if (names.isEmpty() || names.any { it == null }) return false
        val drawables = names.map { name ->
            val icon = PixelArtCatalog.find(name) ?: return false
            ContextCompat.getDrawable(context, icon.resId) ?: return false
        }
        val glyphSize = if (drawables.size == 1) (SIZE * 0.66f).toInt() else (SIZE * 0.42f).toInt()
        val gap = if (drawables.size == 1) 0 else (SIZE * 0.06f).toInt()
        val totalWidth = drawables.size * glyphSize + (drawables.size - 1) * gap
        var x = (SIZE - totalWidth) / 2
        val y = (SIZE - glyphSize) / 2
        for (drawable in drawables) {
            val copy = drawable.mutate()
            copy.setTint(color)
            copy.setBounds(x, y, x + glyphSize, y + glyphSize)
            copy.draw(canvas)
            x += glyphSize + gap
        }
        return true
    }

    private fun drawTextMonogram(canvas: Canvas, initials: String, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val baseSize = if (initials.length > 1) SIZE * 0.42f else SIZE * 0.56f
        paint.textSize = baseSize
        val maxWidth = SIZE * 0.72f
        val measured = paint.measureText(initials)
        if (measured > maxWidth && measured > 0f) {
            paint.textSize = baseSize * maxWidth / measured
        }
        val metrics = paint.fontMetrics
        val baseline = SIZE / 2f - (metrics.ascent + metrics.descent) / 2f
        canvas.drawText(initials, SIZE / 2f, baseline, paint)
    }

    private fun pixelate(source: Bitmap): Bitmap {
        val size = source.width
        val pixels = IntArray(size * size)
        source.getPixels(pixels, 0, size, 0, 0, size, size)
        val grid = Pixelator.downsample(pixels, size, Pixelator.GRID)
        val small = Bitmap.createBitmap(grid, Pixelator.GRID, Pixelator.GRID, Bitmap.Config.ARGB_8888)
        val scaled = Bitmap.createScaledBitmap(small, size, size, false)
        small.recycle()
        source.recycle()
        return scaled
    }
}
