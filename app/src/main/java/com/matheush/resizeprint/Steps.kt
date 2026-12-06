package com.matheush.resizeprint

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

// ---------------------------------------------------------------- desenho

/** Desenha a foto recortada na célula, do mesmo jeito que vai sair no papel. */
fun DrawScope.drawPhotoCell(
    photo: PhotoItem,
    topLeft: Offset,
    cellSize: Size,
    circle: Boolean,
    ghost: Boolean = false,
) {
    val img = photo.image
    val p = placeImage(img.width, img.height, cellSize.width, cellSize.height, photo.zoom, photo.offsetX, photo.offsetY)
    val dstOffset = IntOffset((topLeft.x + p.left).roundToInt(), (topLeft.y + p.top).roundToInt())
    val dstSize = IntSize(p.width.roundToInt().coerceAtLeast(1), p.height.roundToInt().coerceAtLeast(1))
    if (ghost) {
        drawImage(img, dstOffset = dstOffset, dstSize = dstSize, alpha = 0.3f, filterQuality = FilterQuality.Medium)
    }
    val path = Path().apply {
        val r = Rect(topLeft, cellSize)
        if (circle) addOval(r) else addRect(r)
    }
    clipPath(path) {
        drawImage(img, dstOffset = dstOffset, dstSize = dstSize, filterQuality = FilterQuality.Medium)
    }
}

/**
 * Desenha uma folha em escala, com as fotos (ou blocos coloridos) na posição real.
 * [cellW]/[cellH] em mm.
 */
fun DrawScope.drawSheet(
    paperW: Float,
    paperH: Float,
    slots: List<Slot>,
    cellW: Float,
    cellH: Float,
    circle: Boolean,
    photos: List<PhotoItem>?,
    placeholder: Color,
    outline: Color,
    cutLines: Boolean,
) {
    val s = size.width / paperW
    drawRect(Color.White, size = Size(paperW * s, paperH * s))
    drawRect(outline, size = Size(paperW * s, paperH * s), style = Stroke(width = 1.dp.toPx()))
    for (slot in slots) {
        val tl = Offset(slot.xMm * s, slot.yMm * s)
        val cs = Size(cellW * s, cellH * s)
        val photo = photos?.getOrNull(slot.photoIndex)
        if (photo != null) {
            drawPhotoCell(photo, tl, cs, circle)
            if (cutLines) {
                val st = Stroke(width = 0.5.dp.toPx())
                if (circle) drawOval(Color.Gray, tl, cs, style = st) else drawRect(Color.Gray, tl, cs, style = st)
            }
        } else {
            if (circle) drawOval(placeholder, tl, cs) else drawRect(placeholder, tl, cs)
        }
    }
}

@Composable
private fun StepColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) { content() }
}

@Composable
private fun TipCard(text: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

// ---------------------------------------------------------------- 1. fotos

@Composable
fun PhotosStep(vm: PrintViewModel) {
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20),
    ) { uris -> vm.addPhotos(uris) }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            "Escolha uma ou mais fotos da sua galeria.",
            style = MaterialTheme.typography.bodyLarge,
        )
        Button(
            onClick = {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            modifier = Modifier.fillMaxWidth().height(64.dp),
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(
                if (vm.photos.isEmpty()) "Escolher fotos" else "Adicionar mais fotos",
                style = MaterialTheme.typography.titleMedium,
            )
        }
        if (vm.loadingPhotos) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Carregando fotos…")
            }
        }
        if (vm.photos.isEmpty() && !vm.loadingPhotos) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    "Nenhuma foto escolhida ainda.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            Text(
                if (vm.photos.size == 1) "1 foto escolhida" else "${vm.photos.size} fotos escolhidas",
                style = MaterialTheme.typography.titleSmall,
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(vm.photos, key = { it.uri.toString() }) { photo ->
                    Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp))) {
                        Image(
                            bitmap = photo.image,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        FilledTonalIconButton(
                            onClick = { vm.removePhoto(photo) },
                            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(32.dp),
                        ) { Icon(Icons.Default.Close, contentDescription = "Remover foto") }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 2. tamanho

private data class SizePreset(val label: String, val w: Float, val h: Float)

private val sizePresets = listOf(
    SizePreset("61 × 61 mm", 61f, 61f),
    SizePreset("3 × 4 cm (documento)", 30f, 40f),
    SizePreset("5 × 5 cm", 50f, 50f),
    SizePreset("5 × 7 cm", 50f, 70f),
    SizePreset("7 × 7 cm", 70f, 70f),
    SizePreset("10 × 15 cm", 100f, 150f),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SizeStep(vm: PrintViewModel) {
    StepColumn {
        Text(
            "Toque em um tamanho pronto ou digite a medida exata em milímetros.",
            style = MaterialTheme.typography.bodyLarge,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            sizePresets.forEach { p ->
                FilterChip(
                    selected = vm.widthMm == p.w && vm.heightMm == p.h,
                    onClick = { vm.applyPreset(p.w, p.h) },
                    label = { Text(p.label) },
                )
            }
        }

        HorizontalDivider()
        Text("Medida exata", style = MaterialTheme.typography.titleMedium)

        val clean: (String) -> String = { s -> s.filter { it.isDigit() || it == ',' || it == '.' }.take(6) }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = vm.widthText,
                onValueChange = { vm.widthText = clean(it) },
                label = { Text("Largura") },
                suffix = { Text("mm") },
                singleLine = true,
                isError = vm.widthMm == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = if (vm.keepSquare) vm.widthText else vm.heightText,
                onValueChange = { vm.heightText = clean(it) },
                label = { Text("Altura") },
                suffix = { Text("mm") },
                singleLine = true,
                enabled = !vm.keepSquare,
                isError = !vm.keepSquare && vm.heightMm == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            Modifier.fillMaxWidth().clickable { vm.updateKeepSquare(!vm.keepSquare) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = vm.keepSquare, onCheckedChange = { vm.updateKeepSquare(it) })
            Text("Quadrado (altura igual à largura)")
        }
        if (!vm.sizeValid) {
            Text(
                "Digite um valor entre 5 e 400 mm.",
                color = MaterialTheme.colorScheme.error,
            )
        }

        // Formato da foto
        val w = vm.widthMm
        val h = vm.heightMm
        if (w != null && h != null) {
            Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                val ratio = (w / h).coerceIn(0.2f, 5f)
                Box(
                    Modifier
                        .then(if (ratio >= 1f) Modifier.width(160.dp) else Modifier.height(160.dp))
                        .aspectRatio(ratio)
                        .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(4.dp))
                        .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "${formatMm(w)} × ${formatMm(h)} mm",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }
        TipCard("1 cm = 10 mm. Exemplo: 6,1 cm = 61 mm. A foto sai exatamente nessa medida no papel.")
    }
}

// ---------------------------------------------------------------- 3. modelo

@Composable
private fun TemplateIcon(t: Template, modifier: Modifier) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        val w = size.width
        when (t) {
            Template.SINGLE -> drawRoundRect(
                color, Offset(w * 0.2f, w * 0.15f), Size(w * 0.6f, w * 0.7f), CornerRadius(4f),
            )
            Template.SQUARES -> for (r in 0..2) for (c in 0..2) {
                drawRect(color, Offset(w * (0.06f + c * 0.32f), w * (0.06f + r * 0.32f)), Size(w * 0.26f, w * 0.26f))
            }
            Template.CIRCLES -> for (r in 0..2) for (c in 0..2) {
                drawCircle(color, w * 0.13f, Offset(w * (0.19f + c * 0.31f), w * (0.19f + r * 0.31f)))
            }
        }
    }
}

@Composable
fun TemplateStep(vm: PrintViewModel) {
    val w = vm.cellWidthMm
    val h = vm.heightMm ?: w
    StepColumn {
        Text("Como as fotos devem ficar na folha?", style = MaterialTheme.typography.bodyLarge)
        Template.entries.forEach { t ->
            val selected = vm.template == t
            val sizeLabel = when (t) {
                Template.SINGLE -> "${formatMm(w)} × ${formatMm(h)} mm"
                Template.SQUARES -> "Quadrados de ${formatMm(w)} × ${formatMm(w)} mm"
                Template.CIRCLES -> "Círculos de ${formatMm(w)} mm de diâmetro"
            }
            OutlinedCard(
                onClick = { vm.template = t },
                border = BorderStroke(
                    if (selected) 2.dp else 1.dp,
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    TemplateIcon(t, Modifier.size(56.dp))
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t.title, style = MaterialTheme.typography.titleMedium)
                        Text(t.description, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(sizeLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    RadioButton(selected = selected, onClick = { vm.template = t })
                }
            }
        }
        if (vm.template != Template.SINGLE && w != h) {
            TipCard("Neste modelo a foto usa a largura (${formatMm(w)} mm) nos dois lados.")
        }
    }
}

// ---------------------------------------------------------------- 4. folha

private val commonPapers = listOf(Paper.A4, Paper.A3, Paper.A5, Paper.LETTER, Paper.LEGAL)
private val photoPapers = listOf(Paper.PHOTO_9X13, Paper.PHOTO_10X15, Paper.PHOTO_13X18)

@Composable
fun PaperStep(vm: PrintViewModel) {
    val spec = vm.buildSpec()
    StepColumn {
        Text(
            "Em qual folha você vai imprimir? Os desenhos estão em proporção real entre si.",
            style = MaterialTheme.typography.bodyLarge,
        )
        Text("Folhas comuns", style = MaterialTheme.typography.titleMedium)
        PaperGrid(vm, spec, commonPapers)
        Text("Papel fotográfico", style = MaterialTheme.typography.titleMedium)
        PaperGrid(vm, spec, photoPapers)
    }
}

@Composable
private fun PaperGrid(vm: PrintViewModel, spec: PrintSpec, papers: List<Paper>) {
    papers.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            row.forEach { paper -> PaperCard(vm, spec, paper, Modifier.weight(1f)) }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun PaperCard(vm: PrintViewModel, spec: PrintSpec, paper: Paper, modifier: Modifier) {
    val selected = vm.paper == paper
    val layout = spec.layoutFor(paper.widthMm, paper.heightMm)
    val primary = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.outline
    OutlinedCard(
        onClick = { vm.paper = paper },
        border = BorderStroke(
            if (selected) 3.dp else 1.dp,
            if (selected) primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = modifier,
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // Altura proporcional ao maior papel (A3 = 420 mm)
            Box(Modifier.height(150.dp).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                val hDp = 150.dp * (paper.heightMm / 420f)
                Canvas(Modifier.height(hDp).aspectRatio(paper.widthMm / paper.heightMm)) {
                    drawSheet(
                        paper.widthMm, paper.heightMm,
                        layout.pages.firstOrNull().orEmpty(),
                        spec.printWidthMm, spec.printHeightMm, spec.circle,
                        photos = null, placeholder = primary.copy(alpha = 0.55f),
                        outline = outline, cutLines = false,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(paper.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(paper.dimensions, style = MaterialTheme.typography.bodySmall)
            Text(
                when {
                    !layout.fits -> "Não cabe"
                    vm.template == Template.SINGLE -> "Cabem ${layout.perPage} por folha"
                    else -> "${layout.perPage} fotos por folha"
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (layout.fits) primary else MaterialTheme.colorScheme.error,
            )
        }
    }
}

// ---------------------------------------------------------------- 5. enquadramento

@Composable
fun FramingStep(vm: PrintViewModel) {
    val photo = vm.photos.getOrNull(vm.currentPhoto) ?: return
    val ratio = vm.cellRatio
    val circle = vm.isCircle

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Arraste a foto para posicionar. Use dois dedos ou a barra abaixo para aproximar.",
            style = MaterialTheme.typography.bodyLarge,
        )
        if (vm.photos.size > 1) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                IconButton(onClick = { vm.currentPhoto-- }, enabled = vm.currentPhoto > 0) {
                    Icon(Icons.Default.KeyboardArrowLeft, contentDescription = "Foto anterior")
                }
                Text("Foto ${vm.currentPhoto + 1} de ${vm.photos.size}", style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = { vm.currentPhoto++ }, enabled = vm.currentPhoto < vm.photos.lastIndex) {
                    Icon(Icons.Default.KeyboardArrowRight, contentDescription = "Próxima foto")
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val maxW = maxWidth * 0.92f
            val maxH = maxHeight * 0.95f
            val boxW = if (maxW / maxH > ratio) maxH * ratio else maxW
            val boxH = boxW / ratio
            val frameColor = MaterialTheme.colorScheme.primary
            Box(
                Modifier
                    .size(boxW, boxH)
                    .clipToBounds()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .pointerInput(photo, ratio) {
                        detectTransformGestures { _, pan, zoomChange, _ ->
                            photo.zoom = (photo.zoom * zoomChange).coerceIn(1f, 5f)
                            photo.offsetX += pan.x / size.width
                            photo.offsetY += pan.y / size.height
                            photo.clamp(ratio)
                        }
                    },
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawPhotoCell(photo, Offset.Zero, size, circle, ghost = circle)
                    val st = Stroke(width = 2.dp.toPx())
                    if (circle) drawOval(frameColor, style = st) else drawRect(frameColor, style = st)
                }
            }
        }
        Text(
            if (circle) "Círculo de ${formatMm(vm.cellWidthMm)} mm"
            else "${formatMm(vm.cellWidthMm)} × ${formatMm(vm.cellHeightMm)} mm",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Zoom")
            Spacer(Modifier.width(12.dp))
            Slider(
                value = photo.zoom,
                onValueChange = {
                    photo.zoom = it
                    photo.clamp(ratio)
                },
                valueRange = 1f..5f,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { photo.resetFraming() }) { Text("Centralizar") }
        }
    }
}

// ---------------------------------------------------------------- 6. imprimir

@Composable
fun PrintStep(vm: PrintViewModel) {
    val spec = vm.buildSpec()
    val paper = vm.paper
    val layout = spec.layoutFor(paper.widthMm, paper.heightMm)
    val sizeLabel = if (spec.circle) "círculo de ${formatMm(spec.cellWidthMm)} mm"
    else "${formatMm(spec.cellWidthMm)} × ${formatMm(spec.cellHeightMm)} mm"

    StepColumn {
        // Prévia da folha
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Folha ${paper.title} (${paper.dimensions})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { vm.step = Step.PAPER }) { Text("Trocar") }
        }
        if (layout.fits) {
            val outline = MaterialTheme.colorScheme.outline
            Canvas(
                Modifier
                    .fillMaxWidth(if (paper.widthMm > paper.heightMm) 0.95f else 0.75f)
                    .align(Alignment.CenterHorizontally)
                    .aspectRatio(paper.widthMm / paper.heightMm),
            ) {
                drawSheet(
                    paper.widthMm, paper.heightMm, layout.pages.first(),
                    spec.printWidthMm, spec.printHeightMm, spec.circle,
                    photos = vm.photos, placeholder = Color.LightGray, outline = outline,
                    cutLines = spec.cutLines,
                )
            }
            val pages = layout.pages.size
            Text(
                buildString {
                    append(if (layout.total == 1) "1 foto" else "${layout.total} fotos")
                    append(" ($sizeLabel) em ")
                    append(if (pages == 1) "1 folha" else "$pages folhas")
                    if (pages > 1) append(". A prévia mostra a primeira.")
                },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.align(Alignment.CenterHorizontally),
                textAlign = TextAlign.Center,
            )
        } else {
            TipCard("A foto ($sizeLabel) não cabe na folha ${paper.title}. Escolha uma folha maior ou diminua o tamanho.")
        }

        // Quantidade
        if (vm.template != Template.SINGLE && layout.fits) {
            val shown = if (vm.quantity > 0) vm.quantity else layout.perPage
            Text("Quantidade", style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedIconButton(onClick = { vm.quantity = (shown - 1).coerceAtLeast(1) }, enabled = shown > 1) {
                    Text("−", style = MaterialTheme.typography.titleLarge)
                }
                Text(
                    "$shown",
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(64.dp),
                )
                OutlinedIconButton(onClick = { vm.quantity = (shown + 1).coerceAtMost(500) }) {
                    Text("+", style = MaterialTheme.typography.titleLarge)
                }
                Spacer(Modifier.weight(1f))
                FilterChip(
                    selected = vm.quantity == 0,
                    onClick = { vm.quantity = 0 },
                    label = { Text("Encher a folha") },
                )
            }
        }

        Row(
            Modifier.fillMaxWidth().clickable { vm.cutLines = !vm.cutLines },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Linhas de corte", style = MaterialTheme.typography.titleMedium)
                Text("Contorno fino para ajudar a recortar", style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = vm.cutLines, onCheckedChange = { vm.cutLines = it })
        }

        TipCard(
            "Ao tocar em Imprimir, o Android abre a tela de impressão. Lá, escolha a impressora e " +
                "confira se o papel é ${paper.title}. Se aparecer \"Ajustar à página\" ou \"Sem margens\", " +
                "desative para manter o tamanho exato.",
        )

        HorizontalDivider()
        CalibrationSection(vm, spec)
    }
}

@Composable
private fun CalibrationSection(vm: PrintViewModel, spec: PrintSpec) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    var measured by remember { mutableStateOf("") }

    Row(
        Modifier.fillMaxWidth().clickable { expanded = !expanded },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Ajuste fino do tamanho", style = MaterialTheme.typography.titleMedium)
            Text(
                if (vm.calibration == 1f) "Opcional. Use se a foto sair maior ou menor."
                else "Ajuste atual: ${"%.1f".format(vm.calibration * 100).replace('.', ',')}%",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Text(if (expanded) "Fechar" else "Abrir", color = MaterialTheme.colorScheme.primary)
    }
    if (!expanded) return

    Text(
        "Cada impressora pode imprimir um pouquinho maior ou menor. Faça isso uma vez e o app lembra:",
        style = MaterialTheme.typography.bodyMedium,
    )
    Text("1. Imprima a régua de teste (use folha A4 ou Carta).", style = MaterialTheme.typography.bodyMedium)
    OutlinedButton(onClick = { printTestPage(context, spec, vm.paper) }, modifier = Modifier.fillMaxWidth()) {
        Text("Imprimir régua de teste")
    }
    Text("2. Meça a linha com uma régua (deveria ter 100 mm) e digite quanto mediu:", style = MaterialTheme.typography.bodyMedium)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = measured,
            onValueChange = { s -> measured = s.filter { it.isDigit() || it == ',' || it == '.' }.take(6) },
            label = { Text("Mediu") },
            suffix = { Text("mm") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f),
        )
        Button(onClick = {
            val v = measured.replace(',', '.').toFloatOrNull()
            if (v == null || v < 80f || v > 120f) {
                Toast.makeText(context, "Digite um valor entre 80 e 120 mm.", Toast.LENGTH_SHORT).show()
            } else {
                vm.applyMeasurement(v)
                measured = ""
                Toast.makeText(context, "Ajuste salvo!", Toast.LENGTH_SHORT).show()
            }
        }) { Text("Aplicar") }
    }
    if (vm.calibration != 1f) {
        TextButton(onClick = { vm.resetCalibration() }) { Text("Voltar ao padrão (100%)") }
    }
}
