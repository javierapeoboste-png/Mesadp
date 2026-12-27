package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.example.geo.DeliveryZoneEngine
import com.example.model.Order
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

object BoletaHelper {

    fun resolveFolio(order: Order): String =
        order.receiptFolio.ifBlank { "BOL-${order.id.take(8).uppercase()}" }

    fun resolveNetClp(order: Order): Int =
        if (order.netAmountClp > 0) order.netAmountClp else (order.totalClp / 1.19).roundToInt()

    fun resolveIvaClp(order: Order): Int =
        if (order.ivaClp > 0 || order.totalClp == 0) order.ivaClp else (order.totalClp - resolveNetClp(order)).coerceAtLeast(0)

    fun formatOrderDate(order: Order): String {
        val date = order.createdAt?.toDate() ?: Date()
        val clLocale = Locale.Builder().setLanguage("es").setRegion("CL").build()
        return SimpleDateFormat("dd/MM/yyyy HH:mm", clLocale).format(date)
    }

    fun paymentLabel(code: String): String = when (code) {
        "WEBPAY_PLUS" -> "Webpay Plus (Transbank)"
        "MERCADO_PAGO_CL" -> "Mercado Pago Chile"
        "FLOW_CL" -> "Flow Chile"
        "TRANSFERENCIA" -> "Transferencia Bancaria"
        "EFECTIVO" -> "Efectivo contra entrega"
        else -> code
    }

    private fun drawBoletaPdf(pdf: PdfDocument, order: Order) {
        val pageWidth = 595
        val pageHeight = 842
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = pdf.startPage(pageInfo)
        val canvas: Canvas = page.canvas

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6D28D9")
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#374151")
            textSize = 12f
        }
        val rightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 12f
            textAlign = Paint.Align.RIGHT
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#D1D5DB")
            strokeWidth = 1.5f
        }

        val folio = resolveFolio(order)
        var y = 48f

        canvas.drawText("BOLETA ELECTRÓNICA · MESA GO", 42f, y, titlePaint)
        y += 22f
        canvas.drawText("Folio N°: $folio", 42f, y, boldPaint)
        canvas.drawText("Fecha: ${formatOrderDate(order)}", pageWidth - 42f, y, rightPaint)
        y += 16f
        canvas.drawLine(42f, y, pageWidth - 42f, y, linePaint)
        y += 22f

        canvas.drawText("Emisor / Local: ${order.restaurantName}", 42f, y, boldPaint)
        y += 18f
        canvas.drawText("Cliente: ${order.customerName}${if (order.customerRut.isNotBlank()) " · RUT ${order.customerRut}" else ""}", 42f, y, textPaint)
        y += 18f
        canvas.drawText("Dirección de entrega: ${order.deliveryAddress}", 42f, y, textPaint)
        y += 18f
        canvas.drawText("Zona: ${order.zoneName} · Medio de pago: ${paymentLabel(order.paymentMethod)}", 42f, y, textPaint)
        y += 16f
        canvas.drawLine(42f, y, pageWidth - 42f, y, linePaint)
        y += 22f

        canvas.drawText("Detalle del Pedido", 42f, y, boldPaint)
        canvas.drawText("Subtotal", pageWidth - 42f, y, rightPaint)
        y += 20f

        order.items.forEach { item ->
            if (y < pageHeight - 200) {
                canvas.drawText("${item.quantity}x ${item.name}", 42f, y, textPaint)
                canvas.drawText(
                    DeliveryZoneEngine.formatClp(item.unitPriceClp * item.quantity),
                    pageWidth - 42f,
                    y,
                    rightPaint
                )
                y += 18f
            }
        }

        canvas.drawText("Delivery (${order.zoneName})", 42f, y, textPaint)
        canvas.drawText(DeliveryZoneEngine.formatClp(order.deliveryFeeClp), pageWidth - 42f, y, rightPaint)
        y += 16f
        canvas.drawLine(42f, y, pageWidth - 42f, y, linePaint)
        y += 22f

        val net = resolveNetClp(order)
        val iva = resolveIvaClp(order)

        canvas.drawText("Monto Neto:", 42f, y, textPaint)
        canvas.drawText(DeliveryZoneEngine.formatClp(net), pageWidth - 42f, y, rightPaint)
        y += 18f
        canvas.drawText("IVA (19%):", 42f, y, textPaint)
        canvas.drawText(DeliveryZoneEngine.formatClp(iva), pageWidth - 42f, y, rightPaint)
        y += 22f

        val totalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6D28D9")
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val totalRightPaint = Paint(totalPaint).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText("TOTAL PAGADO:", 42f, y, totalPaint)
        canvas.drawText(DeliveryZoneEngine.formatClp(order.totalClp), pageWidth - 42f, y, totalRightPaint)
        y += 28f

        val qrBmp = QrCodeHelper.generateQrBitmap(
            "MESAGO|FOLIO:$folio|ORDER:${order.id}|TOTAL:${order.totalClp}",
            140
        )
        if (qrBmp != null) {
            canvas.drawBitmap(qrBmp, 42f, y, null)
            canvas.drawText("Timbre digital de verificación MESA GO", 196f, y + 40f, boldPaint)
            canvas.drawText("Pedido #${order.id.take(10).uppercase()} · Estado: ${order.status}", 196f, y + 62f, textPaint)
            qrBmp.recycle()
        }

        pdf.finishPage(page)
    }

    fun exportAndShareBoletaPdf(context: Context, order: Order): Result<Unit> {
        return runCatching {
            val folio = resolveFolio(order)
            val dir = File(context.cacheDir, "boletas").apply { mkdirs() }
            val pdfFile = File(dir, "boleta_${folio}.pdf")
            val pdf = PdfDocument()
            drawBoletaPdf(pdf, order)
            FileOutputStream(pdfFile).use { fos -> pdf.writeTo(fos) }
            pdf.close()

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                pdfFile
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Boleta $folio - ${order.restaurantName}")
                putExtra(
                    Intent.EXTRA_TEXT,
                    "Adjunto boleta $folio por ${DeliveryZoneEngine.formatClp(order.totalClp)} emitida por ${order.restaurantName}."
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Compartir Boleta PDF"))
        }
    }

    fun printBoleta(context: Context, order: Order) {
        val printManager = context.getSystemService(PrintManager::class.java) ?: return
        val folio = resolveFolio(order)
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder("Boleta_$folio.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(1)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?
            ) {
                if (destination == null) {
                    callback?.onWriteFailed("Destino de impresión inválido")
                    return
                }
                val pdf = PdfDocument()
                try {
                    drawBoletaPdf(pdf, order)
                    FileOutputStream(destination.fileDescriptor).use { out ->
                        pdf.writeTo(out)
                    }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.message)
                } finally {
                    pdf.close()
                }
            }
        }
        printManager.print("Boleta_$folio", adapter, PrintAttributes.Builder().build())
    }
}
