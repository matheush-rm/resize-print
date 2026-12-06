package com.matheush.resizeprint

import android.print.PrintAttributes
import kotlin.math.floor
import kotlin.math.max

/** Margem mínima em volta da folha e espaço entre as fotos (mm). */
const val MARGIN_MM = 5f
const val GAP_MM = 3f

enum class Template(val title: String, val description: String) {
    SINGLE("Foto única", "Cada foto escolhida sai uma vez, no tamanho exato."),
    SQUARES("Várias quadradas", "Repete a foto em quadrados, lado a lado, na folha."),
    CIRCLES("Vários círculos", "Repete a foto em círculos, ótimo para adesivos e topos de bolo."),
}

enum class Paper(
    val title: String,
    val dimensions: String,
    val widthMm: Float,
    val heightMm: Float,
    val mediaSize: PrintAttributes.MediaSize,
) {
    A4("A4", "21 × 29,7 cm", 210f, 297f, PrintAttributes.MediaSize.ISO_A4),
    A3("A3", "29,7 × 42 cm", 297f, 420f, PrintAttributes.MediaSize.ISO_A3),
    A5("A5", "14,8 × 21 cm", 148f, 210f, PrintAttributes.MediaSize.ISO_A5),
    LETTER("Carta", "21,6 × 27,9 cm", 215.9f, 279.4f, PrintAttributes.MediaSize.NA_LETTER),
    LEGAL("Ofício", "21,6 × 35,6 cm", 215.9f, 355.6f, PrintAttributes.MediaSize.NA_LEGAL),
    PHOTO_9X13(
        "Foto 9×13", "8,9 × 12,7 cm", 88.9f, 127f,
        PrintAttributes.MediaSize("PHOTO_3_5X5", "Foto 9x13 (3,5x5\")", 3500, 5000),
    ),
    PHOTO_10X15("Foto 10×15", "10,2 × 15,2 cm", 101.6f, 152.4f, PrintAttributes.MediaSize.NA_INDEX_4X6),
    PHOTO_13X18(
        "Foto 13×18", "12,7 × 17,8 cm", 127f, 177.8f,
        PrintAttributes.MediaSize("PHOTO_5X7", "Foto 13x18 (5x7\")", 5000, 7000),
    ),
}

/** Onde a foto fica dentro da célula, em unidades da própria célula. */
data class Placement(val left: Float, val top: Float, val width: Float, val height: Float)

/**
 * Quanto a foto pode ser deslocada (fração da célula) sem deixar sobra em branco.
 * Os valores não dependem da escala: tanto faz medir em pixels da tela ou em mm.
 */
fun maxOffset(imgW: Int, imgH: Int, cellW: Float, cellH: Float, zoom: Float): Pair<Float, Float> {
    val s = max(cellW / imgW, cellH / imgH) * zoom
    val mx = ((imgW * s - cellW) / 2f / cellW).coerceAtLeast(0f)
    val my = ((imgH * s - cellH) / 2f / cellH).coerceAtLeast(0f)
    return mx to my
}

/** A foto sempre cobre toda a célula; zoom e deslocamento só mudam o enquadramento. */
fun placeImage(
    imgW: Int, imgH: Int, cellW: Float, cellH: Float,
    zoom: Float, offsetX: Float, offsetY: Float,
): Placement {
    val s = max(cellW / imgW, cellH / imgH) * zoom
    val w = imgW * s
    val h = imgH * s
    val (mx, my) = maxOffset(imgW, imgH, cellW, cellH, zoom)
    val ox = offsetX.coerceIn(-mx, mx) * cellW
    val oy = offsetY.coerceIn(-my, my) * cellH
    return Placement((cellW - w) / 2f + ox, (cellH - h) / 2f + oy, w, h)
}

data class Slot(val xMm: Float, val yMm: Float, val photoIndex: Int)

class PageLayout(val pages: List<List<Slot>>, val cols: Int, val rows: Int) {
    val perPage get() = cols * rows
    val fits get() = cols > 0 && rows > 0
    val total get() = pages.sumOf { it.size }
}

fun computeLayout(
    pageW: Float, pageH: Float,
    cellW: Float, cellH: Float,
    template: Template, photoCount: Int, quantity: Int,
): PageLayout {
    val cols = floor((pageW - 2 * MARGIN_MM + GAP_MM) / (cellW + GAP_MM)).toInt().coerceAtLeast(0)
    val rows = floor((pageH - 2 * MARGIN_MM + GAP_MM) / (cellH + GAP_MM)).toInt().coerceAtLeast(0)
    if (cols == 0 || rows == 0 || photoCount == 0) return PageLayout(emptyList(), cols, rows)

    val perPage = cols * rows
    val total = when (template) {
        Template.SINGLE -> photoCount
        else -> if (quantity > 0) quantity else perPage
    }
    val gridW = cols * cellW + (cols - 1) * GAP_MM
    val x0 = (pageW - gridW) / 2f

    val pages = (0 until total).chunked(perPage).map { chunk ->
        chunk.mapIndexed { k, i ->
            val photo = if (template == Template.SINGLE) i else i * photoCount / total
            Slot(
                xMm = x0 + (k % cols) * (cellW + GAP_MM),
                yMm = MARGIN_MM + (k / cols) * (cellH + GAP_MM),
                photoIndex = photo,
            )
        }
    }
    return PageLayout(pages, cols, rows)
}

fun formatMm(v: Float): String =
    if (v % 1f == 0f) v.toInt().toString() else "%.1f".format(v).replace('.', ',')
