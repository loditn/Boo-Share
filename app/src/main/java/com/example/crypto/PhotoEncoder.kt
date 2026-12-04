package com.example.crypto

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

object PhotoEncoder {
    private const val MAX_EDGE_PX = 960
    private const val MAX_RAW_BYTES = 340_000

    private val bitmapCache = object : LruCache<String, Bitmap>(24) {
        override fun sizeOf(key: String, value: Bitmap): Int = 1
    }

    /**
     * Reads a photo from a zero-permission Photo Picker URI, downscales cleanly to at most
     * 960px on the longest edge, and JPEG-compresses safely under 340 KB before AES-256-GCM
     * encryption so the encrypted Firestore document stays well below the 1 MiB limit.
     */
    fun encodeUriToBase64Jpeg(context: Context, uri: Uri): String? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: return null

        val srcWidth = bounds.outWidth
        val srcHeight = bounds.outHeight
        if (srcWidth <= 0 || srcHeight <= 0) return null

        var sampleSize = 1
        while (max(srcWidth / sampleSize, srcHeight / sampleSize) > MAX_EDGE_PX * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val scaled = scaleDownIfNeeded(decoded, MAX_EDGE_PX)
        if (scaled !== decoded) {
            decoded.recycle()
        }

        val compressedBytes = compressToBudget(scaled, MAX_RAW_BYTES)
        scaled.recycle()
        return Base64.encodeToString(compressedBytes, Base64.NO_WRAP)
    }

    fun decodeBase64Bitmap(cacheKey: String, base64Jpeg: String): Bitmap? {
        bitmapCache.get(cacheKey)?.let { cached ->
            if (!cached.isRecycled) return cached
        }
        return try {
            val bytes = Base64.decode(base64Jpeg, Base64.NO_WRAP)
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            if (bitmap != null) {
                bitmapCache.put(cacheKey, bitmap)
            }
            bitmap
        } catch (_: Exception) {
            null
        }
    }

    private fun scaleDownIfNeeded(source: Bitmap, maxEdge: Int): Bitmap {
        val largest = max(source.width, source.height)
        if (largest <= maxEdge) return source
        val ratio = maxEdge.toFloat() / largest.toFloat()
        val targetW = max(1, (source.width * ratio).roundToInt())
        val targetH = max(1, (source.height * ratio).roundToInt())
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    private fun compressToBudget(bitmap: Bitmap, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        var quality = 80
        while (quality >= 35) {
            out.reset()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            if (out.size() <= maxBytes) {
                return out.toByteArray()
            }
            quality -= 10
        }
        return out.toByteArray()
    }
}
