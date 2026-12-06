package com.matheush.resizeprint

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import java.io.OutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Pontos de PDF (1/72 pol.) por milímetro. */
private const val PT_PER_MM = 72f / 25.4f

/** Comprimento da linha da régua de teste. */
const val TEST_LINE_MM = 100f

data class PhotoSpec(val uri: Uri, val zoom: Float, val offsetX: Float, val offsetY: Float)

data class PrintSpec(
    val photos: List<PhotoSpec>,
    val cellWidthMm: Float,
    val cellHeightMm: Float,
    val circle: Boolean,
    val template: Template,
    val quantity: Int,
    val calibration: Float,
    val cutLines: Boolean,
) {
    /** Tamanho que vai para o papel, já com o ajuste fino. */
    val printWidthMm get() = cellWidthMm * calibration
    val printHeightMm get() = cellHeightMm * calibration

    fun layoutFor(pageW: Float, pageH: Float) =
        computeLayout(pageW, pageH, printWidthMm, printHeightMm, template, photos.size, quantity)
}

fun loadBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap {
    val source = ImageDecoder.createSource(context.contentResolver, uri)
    return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val w = info.size.width
        val h = info.size.height
        val largest = max(w, h)
        if (largest > maxDim) {
            val f = maxDim.toFloat() / largest
            decoder.setTargetSize((w * f).roundToInt().coerceAtLeast(1), (h * f).roundToInt().coerceAtLeast(1))
        }
    }
}

/** Recorta a foto no enquadramento escolhido, a 300 dpi. */
private fun renderCell(src: Bitmap, cellWmm: Float, cellHmm: Float, p: PhotoSpec): Bitmap {
    var pxW = cellWmm / 25.4f * 300f
    var pxH = cellHmm / 25.4f * 300f
    val f = min(1f, 3500f / max(pxW, pxH))
    pxW *= f
    pxH *= f
    val out = Bitmap.createBitmap(pxW.roundToInt().coerceAtLeast(1), pxH.roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    canvas.drawColor(Color.WHITE)
    val pl = placeImage(src.width, src.height, out.width.toFloat(), out.height.toFloat(), p.zoom, p.offsetX, p.offsetY)
    canvas.drawBitmap(
        src, null,
        RectF(pl.left, pl.top, pl.left + pl.width, pl.top + pl.height),
        Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG),
    )
    return out
}

private fun cutLinePaint() = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeWidth = 0.15f // mm
    color = Color.rgb(150, 150, 150)
}

private fun writePhotoPdf(
    context: Context,
    out: OutputStream,
    spec: PrintSpec,
    pageW: Float,
    pageH: Float,
    cache: MutableMap<Int, Bitmap>,
) {
    val layout = spec.layoutFor(pageW, pageH)
    val cw = spec.printWidthMm
    val ch = spec.printHeightMm
    val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    val linePaint = cutLinePaint()

    fun cell(index: Int): Bitmap = synchronized(cache) {
        cache.getOrPut(index) {
            val p = spec.photos[index]
            val src = loadBitmap(context, p.uri, 4000)
            try {
                renderCell(src, cw, ch, p)
            } finally {
                src.recycle()
            }
        }
    }

    val doc = PdfDocument()
    try {
        layout.pages.forEachIndexed { i, slots ->
            val info = PdfDocument.PageInfo.Builder(
                (pageW * PT_PER_MM).roundToInt(), (pageH * PT_PER_MM).roundToInt(), i + 1,
            ).create()
            val page = doc.startPage(info)
            val c = page.canvas
            c.scale(PT_PER_MM, PT_PER_MM) // a partir daqui tudo é em milímetros
            for (slot in slots) {
                val rect = RectF(slot.xMm, slot.yMm, slot.xMm + cw, slot.yMm + ch)
                c.save()
                if (spec.circle) c.clipPath(Path().apply { addOval(rect, Path.Direction.CW) })
                c.drawBitmap(cell(slot.photoIndex), null, rect, bitmapPaint)
                c.restore()
                if (spec.cutLines) {
                    if (spec.circle) c.drawOval(rect, linePaint) else c.drawRect(rect, linePaint)
                }
            }
            doc.finishPage(page)
        }
        doc.writeTo(out)
    } finally {
        doc.close()
    }
}

private fun writeTestPdf(out: OutputStream, pageW: Float, pageH: Float, spec: PrintSpec) {
    val cal = spec.calibration
    val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 4.5f }
    val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 3.2f }
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK; style = Paint.Style.STROKE; strokeWidth = 0.25f
    }

    val doc = PdfDocument()
    try {
        val info = PdfDocument.PageInfo.Builder(
            (pageW * PT_PER_MM).roundToInt(), (pageH * PT_PER_MM).roundToInt(), 1,
        ).create()
        val page = doc.startPage(info)
        val c = page.canvas
        c.scale(PT_PER_MM, PT_PER_MM)
        val left = (pageW - TEST_LINE_MM * cal) / 2f

        c.drawText("Régua de teste - Foto no Tamanho", left, 20f, text)
        c.drawText("Meça a linha abaixo com uma régua. Ela deve ter 100 mm (10 cm).", left, 28f, small)
        c.drawText("Depois digite no app quanto ela mediu.", left, 33f, small)

        // Régua com marcas de 1 mm
        c.save()
        c.translate(left, 45f)
        c.scale(cal, cal)
        c.drawLine(0f, 0f, TEST_LINE_MM, 0f, line)
        for (mm in 0..TEST_LINE_MM.toInt()) {
            val len = when {
                mm % 10 == 0 -> 6f
                mm % 5 == 0 -> 4f
                else -> 2.5f
            }
            c.drawLine(mm.toFloat(), 0f, mm.toFloat(), len, line)
            if (mm % 10 == 0) c.drawText("${mm / 10}", mm - 0.8f, 10f, small)
        }
        c.restore()
        c.drawText("cm", left + TEST_LINE_MM * cal + 3f, 55f, small)

        // Amostra do tamanho escolhido
        val sw = spec.printWidthMm
        val sh = spec.printHeightMm
        val top = 72f
        if (sw <= pageW - 2 * MARGIN_MM && top + sh <= pageH - MARGIN_MM) {
            val sl = (pageW - sw) / 2f
            val rect = RectF(sl, top, sl + sw, top + sh)
            val label = if (spec.circle) {
                "Este círculo deve medir ${formatMm(spec.cellWidthMm)} mm de diâmetro"
            } else {
                "Este quadro deve medir ${formatMm(spec.cellWidthMm)} × ${formatMm(spec.cellHeightMm)} mm"
            }
            c.drawText(label, sl, top - 3f, small)
            if (spec.circle) c.drawOval(rect, line) else c.drawRect(rect, line)
        }
        doc.finishPage(page)
        doc.writeTo(out)
    } finally {
        doc.close()
    }
}

/** Adaptador genérico: o Android escolhe o papel, a gente desenha o PDF em mm reais. */
private class PdfPrintAdapter(
    private val docName: String,
    private val failMessage: String,
    private val countPages: (Float, Float) -> Int,
    private val writer: (OutputStream, Float, Float) -> Unit,
) : PrintDocumentAdapter() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var pageW = 0f
    private var pageH = 0f

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?,
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }
        val media = newAttributes.mediaSize
        if (media == null) {
            callback.onLayoutFailed("Escolha um papel.")
            return
        }
        val w = media.widthMils * 0.0254f
        val h = media.heightMils * 0.0254f
        val changed = w != pageW || h != pageH
        pageW = w
        pageH = h
        val count = countPages(w, h)
        if (count <= 0) {
            callback.onLayoutFailed(failMessage)
            return
        }
        val info = PrintDocumentInfo.Builder(docName)
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_PHOTO)
            .setPageCount(count)
            .build()
        callback.onLayoutFinished(info, changed)
    }

    override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback,
    ) {
        val w = pageW
        val h = pageH
        val job = scope.launch {
            try {
                withContext(Dispatchers.Default) {
                    val out = FileOutputStream(destination.fileDescriptor)
                    writer(out, w, h)
                    out.flush()
                }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: CancellationException) {
                callback.onWriteCancelled()
            } catch (e: Throwable) {
                callback.onWriteFailed(e.message ?: "Não foi possível preparar a impressão.")
            }
        }
        cancellationSignal?.setOnCancelListener { job.cancel() }
    }

    override fun onFinish() {
        scope.cancel()
    }
}

private fun startPrint(context: Context, jobName: String, adapter: PrintDocumentAdapter, paper: Paper) {
    val manager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
    val attrs = PrintAttributes.Builder()
        .setMediaSize(paper.mediaSize)
        .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
        .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
        .build()
    manager.print(jobName, adapter, attrs)
}

fun printPhotos(context: Context, spec: PrintSpec, paper: Paper) {
    val cache = HashMap<Int, Bitmap>()
    val adapter = PdfPrintAdapter(
        docName = "Foto no Tamanho",
        failMessage = "A foto não cabe nesse papel. Escolha uma folha maior ou diminua o tamanho.",
        countPages = { w, h -> spec.layoutFor(w, h).let { if (it.fits) it.pages.size else 0 } },
        writer = { out, w, h -> writePhotoPdf(context.applicationContext, out, spec, w, h, cache) },
    )
    startPrint(context, "Foto no Tamanho", adapter, paper)
}

fun printTestPage(context: Context, spec: PrintSpec, paper: Paper) {
    val adapter = PdfPrintAdapter(
        docName = "Régua de teste",
        failMessage = "Use papel A4 ou Carta para a régua de teste.",
        countPages = { w, _ -> if (w >= TEST_LINE_MM * spec.calibration + 2 * MARGIN_MM) 1 else 0 },
        writer = { out, w, h -> writeTestPdf(out, w, h, spec) },
    )
    // A régua precisa de 10 cm de largura: em folha de foto pequena usa A4.
    val testPaper = if (paper.widthMm >= 130f) paper else Paper.A4
    startPrint(context, "Régua de teste", adapter, testPaper)
}
