package com.eveai.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * A photo ready to send: [jpeg] is the downscaled JPEG sent to the server (never stored there), [thumb] a small
 * JPEG kept in the local chat history and shown in the bubble.
 */
class Photo(val jpeg: ByteArray, val thumb: ByteArray) {
    val dataUrl: String get() = "data:image/jpeg;base64," + Base64.encodeToString(jpeg, Base64.NO_WRAP)
    val thumbBase64: String get() = Base64.encodeToString(thumb, Base64.NO_WRAP)
}

/** Pure size maths for [Photos] (unit-tested on the JVM). */
object PhotoSizing {
    /** Largest power of two that keeps the decoded long side at or above [target] (cheap first downscale). */
    fun sampleSize(w: Int, h: Int, target: Int): Int {
        var s = 1
        while (max(w, h) / (s * 2) >= target) s *= 2
        return s
    }

    /** Size that fits [maxSide] on the long side, keeping the aspect ratio; never upscales. */
    fun fit(w: Int, h: Int, maxSide: Int): Pair<Int, Int> {
        val long = max(w, h)
        if (long <= maxSide) return w to h
        val k = maxSide.toFloat() / long
        return max(1, (w * k).roundToInt()) to max(1, (h * k).roundToInt())
    }
}

class PhotoException(val code: String) : Exception(code)

object Photos {
    const val MAX_SIDE = 1280
    const val THUMB_SIDE = 384
    /** Keep well under the server's limit (1.5 M base64 characters). */
    const val MAX_JPEG_BYTES = 1_000_000
    const val DEFAULT_PROMPT = "Explain this image and solve any problems in it."

    /** Reads, rotates (EXIF), downscales and compresses a picked or captured photo. Runs on IO. */
    suspend fun prepare(ctx: Context, uri: Uri): Photo = withContext(Dispatchers.IO) {
        val cr = ctx.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // A bounds-only decode always returns null by design; only a missing stream is a failure.
        val stream = try { cr.openInputStream(uri) } catch (e: Exception) { null } ?: throw PhotoException("photo_unreadable")
        stream.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw PhotoException("photo_unreadable")
        val opts = BitmapFactory.Options().apply { inSampleSize = PhotoSizing.sampleSize(bounds.outWidth, bounds.outHeight, MAX_SIDE) }
        val decoded = try {
            cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        } catch (e: OutOfMemoryError) { null } ?: throw PhotoException("photo_unreadable")
        val rotation = runCatching {
            cr.openInputStream(uri)?.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        }.getOrDefault(0f)
        val bmp = scaled(decoded, MAX_SIDE, rotation)
        if (bmp !== decoded) decoded.recycle()
        try {
            var quality = 80
            var jpeg = compress(bmp, quality)
            while (jpeg.size > MAX_JPEG_BYTES && quality > 50) { quality -= 15; jpeg = compress(bmp, quality) }
            if (jpeg.size > MAX_JPEG_BYTES) {
                val smaller = scaled(bmp, 960, 0f)
                jpeg = compress(smaller, 60)
                if (smaller !== bmp) smaller.recycle()
            }
            if (jpeg.size > MAX_JPEG_BYTES) throw PhotoException("image_too_large")
            val t = scaled(bmp, THUMB_SIDE, 0f)
            val thumb = compress(t, 70)
            if (t !== bmp) t.recycle()
            Photo(jpeg, thumb)
        } finally { bmp.recycle() }
    }

    /** Never recycles [src]; the caller does. */
    private fun scaled(src: Bitmap, maxSide: Int, rotation: Float): Bitmap {
        val (w, h) = PhotoSizing.fit(src.width, src.height, maxSide)
        if (w == src.width && h == src.height && rotation == 0f) return src
        val m = Matrix().apply {
            postScale(w.toFloat() / src.width, h.toFloat() / src.height)
            if (rotation != 0f) postRotate(rotation)
        }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    private fun compress(b: Bitmap, q: Int): ByteArray =
        ByteArrayOutputStream().use { b.compress(Bitmap.CompressFormat.JPEG, q, it); it.toByteArray() }

    /** A file in the app's cache for the camera app to write into (no camera permission needed). */
    fun captureUri(ctx: Context): Uri {
        val dir = File(ctx.cacheDir, "photos").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val f = File(dir, "capture-${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(ctx, "${ctx.packageName}.updates", f)
    }

    /** Removes captured photos from the cache once they have been read. */
    fun clearCaptures(ctx: Context) { File(ctx.cacheDir, "photos").listFiles()?.forEach { it.delete() } }

    private val thumbs = android.util.LruCache<Long, Bitmap>(24)

    /** The decoded thumbnail of a chat message, cached by message id. */
    fun thumbFor(id: Long, b64: String): Bitmap? = thumbs.get(id) ?: decodeThumb(b64)?.also { thumbs.put(id, it) }

    fun decodeThumb(b64: String?): Bitmap? = b64?.let {
        runCatching { Base64.decode(it, Base64.DEFAULT).let { d -> BitmapFactory.decodeByteArray(d, 0, d.size) } }.getOrNull()
    }
}
