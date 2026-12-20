package app.upbox.recents

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import app.upbox.recents.model.RecentsBackgroundPolicy
import com.android.launcher3.util.Executors
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream

/** Imports, caches, evicts and deletes the internal Recents background image file. */
object RecentsBackgroundImage {
    private data class CachedBitmap(val key: String, val bitmap: Bitmap)

    private val mainHandler = Handler(Looper.getMainLooper())
    private var cached: CachedBitmap? = null

    /** Cache key based on the file path plus lastModified and size. */
    @Synchronized
    fun cacheKey(file: File): String =
        "${file.absolutePath}:${file.lastModified()}:${file.length()}"

    /**
     * Returns the decoded WebP bitmap synchronously from the in-memory cache, decoding and
     * caching it on a miss. Keeps frame 1 of the Recents transition free of async pop-in.
     */
    @Synchronized
    fun loadBitmap(file: File): Bitmap? {
        if (!file.isFile || file.length() <= 0L) {
            cached = null
            return null
        }
        val key = cacheKey(file)
        val current = cached
        if (current != null && current.key == key && !current.bitmap.isRecycled) {
            return current.bitmap
        }
        val decoded = runCatching {
            BitmapFactory.decodeFile(file.absolutePath)
        }.getOrNull()?.takeIf { it.width > 0 && it.height > 0 }
        cached = decoded?.let { CachedBitmap(key, it) }
        return decoded
    }

    /**
     * Loads the bitmap on the shared background executor and delivers it on the
     * main thread. Main-thread callers must use this instead of [loadBitmap] so
     * file stats and decoding never run on the UI thread.
     */
    fun loadBitmapAsync(file: File, onResult: (Bitmap?) -> Unit) {
        Executors.UI_HELPER_EXECUTOR.execute {
            val bitmap = runCatching { loadBitmap(file) }.getOrNull()
            mainHandler.post { onResult(bitmap) }
        }
    }

    /** Returns the cached bitmap without decoding when the file key is unchanged. */
    @Synchronized
    fun cachedBitmap(file: File): Bitmap? {
        if (!file.isFile || file.length() <= 0L) {
            cached = null
            return null
        }
        val current = cached ?: return null
        if (current.key != cacheKey(file)) {
            cached = null
            return null
        }
        return current.bitmap.takeIf { !it.isRecycled }
    }

    /** Drops the cached decoded bitmap for [file] (or the current entry when null). */
    @Synchronized
    fun evict(file: File? = null) {
        val current = cached ?: return
        if (file == null || current.key.startsWith("${file.absolutePath}:")) {
            cached = null
        }
    }

    /**
     * Reads [uri] on a background thread, downsamples it to at most
     * [RecentsBackgroundPolicy.MAX_IMAGE_SIDE] px on the longer side, applies
     * EXIF orientation and atomically saves it as WebP into filesDir.
     *
     * Returns the original display name on success and null for unreadable or
     * corrupt input. The previous image stays intact when an import fails.
     */
    fun importFromUri(context: Context, uri: Uri): String? {
        val appContext = context.applicationContext
        val displayName = readDisplayName(appContext, uri)
        val destination = File(appContext.filesDir, RecentsBackgroundPolicy.IMAGE_FILE_NAME)
        val temp = File(appContext.filesDir, RecentsBackgroundPolicy.IMAGE_FILE_NAME + ".tmp")
        var bitmap: Bitmap? = null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val boundsStream = openStream(context, uri) ?: return null
            boundsStream.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val options = BitmapFactory.Options().apply {
                inSampleSize = RecentsBackgroundPolicy.inSampleSize(
                    bounds.outWidth,
                    bounds.outHeight,
                    RecentsBackgroundPolicy.MAX_IMAGE_SIDE,
                )
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = openStream(context, uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            } ?: return null
            var current = applyOrientation(context, uri, decoded)
            bitmap = current

            val target = RecentsBackgroundPolicy.fitWithinMaxSide(
                current.width,
                current.height,
                RecentsBackgroundPolicy.MAX_IMAGE_SIDE,
            )
            if (target.width <= 0 || target.height <= 0) return null
            if (current.width != target.width || current.height != target.height) {
                val scaled = Bitmap.createScaledBitmap(current, target.width, target.height, true)
                if (scaled !== current) current.recycle()
                current = scaled
                bitmap = scaled
            }

            val written = try {
                FileOutputStream(temp).use { output ->
                    current.compress(webpFormat(), 90, output)
                }
            } catch (_: IOException) {
                false
            }
            if (!written) {
                temp.delete()
                return null
            }
            if (!temp.renameTo(destination)) {
                destination.delete()
                val copied = try {
                    temp.copyTo(destination, overwrite = true)
                    true
                } catch (_: IOException) {
                    false
                }
                temp.delete()
                if (!copied) return null
            }
            val savedName = if (destination.isFile && destination.length() > 0L) displayName else null
            if (savedName != null) {
                bitmap.takeIf { !it.isRecycled }?.recycle()
                bitmap = null
                loadBitmap(destination)
            }
            savedName
        } catch (_: Throwable) {
            temp.delete()
            null
        } finally {
            bitmap?.takeIf { !it.isRecycled }?.recycle()
        }
    }

    fun delete(context: Context) {
        runCatching {
            val file = File(context.applicationContext.filesDir, RecentsBackgroundPolicy.IMAGE_FILE_NAME)
            file.delete()
            evict(file)
        }
    }

    private fun openStream(context: Context, uri: Uri): InputStream? =
        runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()

    private fun applyOrientation(context: Context, uri: Uri, decoded: Bitmap): Bitmap {
        val orientation = runCatching {
            openStream(context, uri)?.use {
                ExifInterface(it).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                matrix.setRotate(180f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
            else -> return decoded
        }
        return try {
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                .also { if (it !== decoded) decoded.recycle() }
        } catch (_: Throwable) {
            decoded
        }
    }

    @Suppress("DEPRECATION")
    private fun webpFormat(): Bitmap.CompressFormat =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            Bitmap.CompressFormat.WEBP
        }

    private fun readDisplayName(context: Context, uri: Uri): String {
        val queried = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) cursor.getString(index) else null
                } else {
                    null
                }
            }
        }.getOrNull()
        return queried?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: RecentsBackgroundPolicy.IMAGE_FILE_NAME
    }
}
