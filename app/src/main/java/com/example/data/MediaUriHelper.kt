package com.example.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.InputStream
import kotlin.math.max

object MediaUriHelper {

    fun decodeAndCompressImageUri(
        contentResolver: ContentResolver,
        uri: Uri,
        maxDim: Int = 1080,
        jpegQuality: Int = 80
    ): ByteArray? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decoded = runCatching {
                val source = ImageDecoder.createSource(contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    val largest = max(w, h)
                    if (largest > maxDim && w > 0 && h > 0) {
                        val scale = maxDim.toFloat() / largest.toFloat()
                        decoder.setTargetSize(
                            (w * scale).toInt().coerceAtLeast(1),
                            (h * scale).toInt().coerceAtLeast(1)
                        )
                    }
                }
            }.getOrNull()

            if (decoded != null) {
                return compressBitmapToJpeg(decoded, maxDim, jpegQuality)
            }
        }

        val rawBytes = readUriBytesCapped(contentResolver, uri, 25 * 1024 * 1024)
        if (rawBytes.isEmpty()) return null
        return compressImageBytes(rawBytes, maxDim, jpegQuality)
    }

    fun compressImageBytes(
        rawBytes: ByteArray,
        maxDim: Int = 1080,
        jpegQuality: Int = 80
    ): ByteArray? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

        var sampleSize = 1
        while (boundsOpts.outWidth / sampleSize > maxDim * 2 ||
            boundsOpts.outHeight / sampleSize > maxDim * 2
        ) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts) ?: return null
        return compressBitmapToJpeg(decoded, maxDim, jpegQuality)
    }

    private fun compressBitmapToJpeg(
        bitmap: Bitmap,
        maxDim: Int,
        jpegQuality: Int
    ): ByteArray {
        val scaled = if (bitmap.width > maxDim || bitmap.height > maxDim) {
            val scale = maxDim.toFloat() / max(bitmap.width, bitmap.height).toFloat()
            val targetW = (bitmap.width * scale).toInt().coerceAtLeast(1)
            val targetH = (bitmap.height * scale).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        } else {
            bitmap
        }
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, jpegQuality, out)
        return out.toByteArray()
    }

    fun encodeImageUriAsDataUrl(
        contentResolver: ContentResolver,
        uri: Uri,
        maxDim: Int = 512,
        jpegQuality: Int = 82
    ): String? {
        val bytes = decodeAndCompressImageUri(contentResolver, uri, maxDim, jpegQuality) ?: return null
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        return "data:image/jpeg;base64,$b64"
    }

    fun readUriBytesCapped(
        contentResolver: ContentResolver,
        uri: Uri,
        maxBytes: Int
    ): ByteArray {
        val stream: InputStream? = runCatching { contentResolver.openInputStream(uri) }.getOrNull()
            ?: runCatching { contentResolver.openAssetFileDescriptor(uri, "r")?.createInputStream() }.getOrNull()
        if (stream == null) return ByteArray(0)
        return stream.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) error("TOO_LARGE")
                out.write(buf, 0, read)
            }
            out.toByteArray()
        }
    }
}
