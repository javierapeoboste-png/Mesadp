package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.example.model.Restaurant
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.io.File
import java.io.FileOutputStream

object QrCodeHelper {

    fun buildAppDeepLink(restaurantId: String): String =
        "mesago://tienda/$restaurantId"

    fun buildCatalogWebLink(restaurantId: String): String =
        "https://mesago.app/tienda/$restaurantId"

    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
        return runCatching {
            val hints = mapOf(
                EncodeHintType.MARGIN to 1,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            for (x in 0 until sizePx) {
                for (y in 0 until sizePx) {
                    bitmap.setPixel(x, y, if (matrix.get(x, y)) Color.parseColor("#1E1B4B") else Color.WHITE)
                }
            }
            bitmap
        }.getOrNull()
    }

    fun generateShareablePosterBitmap(restaurant: Restaurant): Bitmap {
        val width = 900
        val height = 1180
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Branded purple card background
        canvas.drawColor(Color.parseColor("#F5F3FF"))

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6D28D9")
        }
        canvas.drawRoundRect(RectF(40f, 40f, width - 40f, 250f), 36f, 36f, headerPaint)

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 46f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("MESA GO · Catálogo Digital", width / 2f, 118f, brandPaint)

        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#EDE9FE")
            textSize = 38f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(restaurant.name.take(30), width / 2f, 185f, namePaint)

        // White QR Card container
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawRoundRect(RectF(80f, 290f, width - 80f, 980f), 40f, 40f, cardPaint)

        val qrContent = buildAppDeepLink(restaurant.id)
        val qr = generateQrBitmap(qrContent, 600)
        if (qr != null) {
            canvas.drawBitmap(qr, (width - 600) / 2f, 330f, null)
            qr.recycle()
        }

        val scanHintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E1B4B")
            textSize = 34f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Escanea para ver el menú y pedir online", width / 2f, 1045f, scanHintPaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4B5563")
            textSize = 26f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("${restaurant.category} · ${restaurant.commune}", width / 2f, 1095f, subPaint)
        canvas.drawText("Código tienda: ${restaurant.id}", width / 2f, 1135f, subPaint)

        return bitmap
    }

    fun shareCatalogText(context: Context, restaurant: Restaurant) {
        val deepLink = buildAppDeepLink(restaurant.id)
        val webLink = buildCatalogWebLink(restaurant.id)
        val shareBody = """
            ¡Pide online en ${restaurant.name} (${restaurant.commune})!
            Catálogo en MESA GO:
            $deepLink
            Web: $webLink
            Código de tienda: ${restaurant.id}
        """.trimIndent()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Catálogo Online - ${restaurant.name}")
            putExtra(Intent.EXTRA_TEXT, shareBody)
        }
        context.startActivity(Intent.createChooser(intent, "Compartir catálogo online"))
    }

    fun shareQrPosterImage(context: Context, restaurant: Restaurant): Result<Unit> {
        return runCatching {
            val sharedDir = File(context.cacheDir, "shared").apply { mkdirs() }
            val outFile = File(sharedDir, "qr_${restaurant.id}.png")
            val poster = generateShareablePosterBitmap(restaurant)
            FileOutputStream(outFile).use { fos ->
                poster.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
            poster.recycle()

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(
                    Intent.EXTRA_TEXT,
                    "Escanea este QR para ver el catálogo online de ${restaurant.name} (${buildAppDeepLink(restaurant.id)})"
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Compartir QR de ${restaurant.name}"))
        }
    }
}
