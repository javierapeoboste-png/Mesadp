package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream
import kotlin.math.max

object ImageUtils {

    private const val DATA_URI_PREFIX = "data:image/jpeg;base64,"

    fun encodeUriToBase64Jpeg(
        context: Context,
        uri: Uri,
        maxDimensionPx: Int = 440,
        quality: Int = 72
    ): Result<String> {
        return runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            } ?: throw IllegalStateException("No se pudo leer la imagen seleccionada.")

            val rawWidth = boundsOpts.outWidth.coerceAtLeast(1)
            val rawHeight = boundsOpts.outHeight.coerceAtLeast(1)
            var sampleSize = 1
            while (max(rawWidth / sampleSize, rawHeight / sampleSize) > maxDimensionPx * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: throw IllegalStateException("Archivo de imagen inválido.")

            val scale = maxDimensionPx.toFloat() / max(decoded.width, decoded.height).toFloat()
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).toInt().coerceAtLeast(1),
                    (decoded.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                decoded
            }

            val out = ByteArrayOutputStream()
            var q = quality
            scaled.compress(Bitmap.CompressFormat.JPEG, q, out)
            while (out.size() > 110_000 && q > 35) {
                out.reset()
                q -= 10
                scaled.compress(Bitmap.CompressFormat.JPEG, q, out)
            }
            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()

            val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            DATA_URI_PREFIX + encoded
        }
    }

    fun decodeBase64ToBitmap(raw: String?): Bitmap? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val pureBase64 = raw.substringAfter("base64,", raw)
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
