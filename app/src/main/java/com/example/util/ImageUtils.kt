package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

object ImageUtils {

    private const val DATA_URI_PREFIX = "data:image/jpeg;base64,"
    private const val MAX_JPEG_BYTES = 105_000

    suspend fun encodeUriToBase64JpegAsync(
        context: Context,
        uri: Uri,
        maxDimensionPx: Int = 440,
        quality: Int = 78
    ): Result<String> = withContext(Dispatchers.IO) {
        encodeUriToBase64Jpeg(context.applicationContext, uri, maxDimensionPx, quality)
    }

    fun encodeUriToBase64Jpeg(
        context: Context,
        uri: Uri,
        maxDimensionPx: Int = 440,
        quality: Int = 78
    ): Result<String> {
        return runCatching {
            val decoded = decodeScaledBitmap(context, uri, maxDimensionPx)
            val flattened = flattenAlphaToWhite(decoded)
            if (flattened !== decoded) decoded.recycle()

            var working = flattened
            val out = ByteArrayOutputStream()
            var q = quality
            working.compress(Bitmap.CompressFormat.JPEG, q, out)

            while (out.size() > MAX_JPEG_BYTES && q > 38) {
                out.reset()
                q -= 10
                working.compress(Bitmap.CompressFormat.JPEG, q, out)
            }

            var shrinkPass = 0
            while (out.size() > MAX_JPEG_BYTES && shrinkPass < 3 && max(working.width, working.height) > 160) {
                shrinkPass++
                val nextW = (working.width * 0.72f).roundToInt().coerceAtLeast(1)
                val nextH = (working.height * 0.72f).roundToInt().coerceAtLeast(1)
                val smaller = Bitmap.createScaledBitmap(working, nextW, nextH, true)
                if (smaller !== working) working.recycle()
                working = smaller
                out.reset()
                working.compress(Bitmap.CompressFormat.JPEG, 58, out)
            }

            working.recycle()
            val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            DATA_URI_PREFIX + encoded
        }
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri, maxDimensionPx: Int): Bitmap {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val modern = runCatching {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width.coerceAtLeast(1)
                    val h = info.size.height.coerceAtLeast(1)
                    val largest = max(w, h)
                    if (largest > maxDimensionPx) {
                        val scale = maxDimensionPx.toFloat() / largest.toFloat()
                        decoder.setTargetSize(
                            (w * scale).roundToInt().coerceAtLeast(1),
                            (h * scale).roundToInt().coerceAtLeast(1)
                        )
                    }
                }
            }.getOrNull()
            if (modern != null) return modern
        }

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val gotBounds = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
            true
        } ?: false

        val rawWidth = boundsOpts.outWidth.takeIf { gotBounds && it > 0 } ?: 1024
        val rawHeight = boundsOpts.outHeight.takeIf { gotBounds && it > 0 } ?: 1024
        var sampleSize = 1
        while (max(rawWidth / sampleSize, rawHeight / sampleSize) > maxDimensionPx * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor, null, decodeOpts)
        } ?: throw IllegalStateException("No se pudo abrir la imagen seleccionada.")

        val largest = max(decoded.width, decoded.height).coerceAtLeast(1)
        return if (largest > maxDimensionPx) {
            val scale = maxDimensionPx.toFloat() / largest.toFloat()
            val scaled = Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).roundToInt().coerceAtLeast(1),
                (decoded.height * scale).roundToInt().coerceAtLeast(1),
                true
            )
            if (scaled !== decoded) decoded.recycle()
            scaled
        } else {
            decoded
        }
    }

    private fun flattenAlphaToWhite(bitmap: Bitmap): Bitmap {
        if (!bitmap.hasAlpha()) return bitmap
        val out = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(bitmap, 0f, 0f, null)
        return out
    }

    fun decodeBase64ToBitmap(raw: String?): Bitmap? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val pureBase64 = raw.substringAfter("base64,", raw).trim()
            val bytes = Base64.decode(pureBase64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }
}

@Composable
fun rememberBase64ImageBitmap(raw: String?): ImageBitmap? {
    return remember(raw) {
        ImageUtils.decodeBase64ToBitmap(raw)?.asImageBitmap()
    }
}
