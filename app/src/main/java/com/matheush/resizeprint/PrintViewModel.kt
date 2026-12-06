package com.matheush.resizeprint

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PhotoItem(val uri: Uri, preview: Bitmap) {
    val image: ImageBitmap = preview.asImageBitmap()
    var zoom by mutableFloatStateOf(1f)
    var offsetX by mutableFloatStateOf(0f)
    var offsetY by mutableFloatStateOf(0f)

    fun resetFraming() {
        zoom = 1f
        offsetX = 0f
        offsetY = 0f
    }

    /** Mantém a foto cobrindo toda a célula. [ratio] = largura / altura da célula. */
    fun clamp(ratio: Float) {
        val (mx, my) = maxOffset(image.width, image.height, ratio, 1f, zoom)
        offsetX = offsetX.coerceIn(-mx, mx)
        offsetY = offsetY.coerceIn(-my, my)
    }
}

enum class Step(val title: String) {
    PHOTOS("Escolha as fotos"),
    SIZE("Qual o tamanho da foto?"),
    TEMPLATE("Escolha o modelo"),
    PAPER("Escolha a folha"),
    FRAMING("Ajuste o enquadramento"),
    PRINT("Revise e imprima"),
}

class PrintViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)

    val photos = mutableStateListOf<PhotoItem>()
    var loadingPhotos by mutableStateOf(false)
        private set

    var step by mutableStateOf(Step.PHOTOS)
    var currentPhoto by mutableIntStateOf(0)

    var widthText by mutableStateOf("61")
    var heightText by mutableStateOf("61")
    var keepSquare by mutableStateOf(true)
    var template by mutableStateOf(Template.SINGLE)
    var paper by mutableStateOf(Paper.A4)
    /** 0 = encher a folha. */
    var quantity by mutableIntStateOf(0)
    var cutLines by mutableStateOf(true)
    var calibration by mutableFloatStateOf(prefs.getFloat("calibration", 1f))
        private set

    val widthMm: Float? get() = parseMm(widthText)
    val heightMm: Float? get() = if (keepSquare) widthMm else parseMm(heightText)
    val sizeValid get() = widthMm != null && heightMm != null

    val cellWidthMm get() = widthMm ?: 61f
    val cellHeightMm get() = if (template == Template.SINGLE) (heightMm ?: cellWidthMm) else cellWidthMm
    val cellRatio get() = cellWidthMm / cellHeightMm
    val isCircle get() = template == Template.CIRCLES

    val canAdvance: Boolean
        get() = when (step) {
            Step.PHOTOS -> photos.isNotEmpty() && !loadingPhotos
            Step.SIZE -> sizeValid
            else -> true
        }

    fun next() {
        val all = Step.entries
        if (step.ordinal < all.lastIndex) step = all[step.ordinal + 1]
        if (step == Step.FRAMING) currentPhoto = currentPhoto.coerceIn(0, (photos.size - 1).coerceAtLeast(0))
    }

    fun back() {
        if (step.ordinal > 0) step = Step.entries[step.ordinal - 1]
    }

    fun addPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val context = getApplication<Application>()
        viewModelScope.launch {
            loadingPhotos = true
            for (uri in uris) {
                if (photos.any { it.uri == uri }) continue
                val bmp = withContext(Dispatchers.IO) {
                    runCatching { loadBitmap(context, uri, 1600) }.getOrNull()
                }
                if (bmp != null) photos.add(PhotoItem(uri, bmp))
            }
            loadingPhotos = false
        }
    }

    fun removePhoto(photo: PhotoItem) {
        photos.remove(photo)
        currentPhoto = currentPhoto.coerceIn(0, (photos.size - 1).coerceAtLeast(0))
    }

    fun applyPreset(w: Float, h: Float) {
        widthText = formatMm(w)
        heightText = formatMm(h)
        keepSquare = w == h
    }

    fun updateKeepSquare(value: Boolean) {
        if (!value) heightText = widthText
        keepSquare = value
    }

    fun buildSpec() = PrintSpec(
        photos = photos.map { PhotoSpec(it.uri, it.zoom, it.offsetX, it.offsetY) },
        cellWidthMm = cellWidthMm,
        cellHeightMm = cellHeightMm,
        circle = isCircle,
        template = template,
        quantity = quantity,
        calibration = calibration,
        cutLines = cutLines,
    )

    fun applyMeasurement(measuredMm: Float) {
        setCalibrationValue(calibration * TEST_LINE_MM / measuredMm)
    }

    fun resetCalibration() = setCalibrationValue(1f)

    private fun setCalibrationValue(v: Float) {
        calibration = v.coerceIn(0.8f, 1.2f)
        prefs.edit().putFloat("calibration", calibration).apply()
    }

    companion object {
        fun parseMm(text: String): Float? =
            text.trim().replace(',', '.').toFloatOrNull()?.takeIf { it in 5f..400f }
    }
}
