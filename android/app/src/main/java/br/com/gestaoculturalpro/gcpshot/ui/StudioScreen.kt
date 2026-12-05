package br.com.gestaoculturalpro.gcpshot.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.gestaoculturalpro.gcpshot.capture.CaptureCoordinator
import br.com.gestaoculturalpro.gcpshot.ocr.OfflineOcrEngine
import br.com.gestaoculturalpro.gcpshot.studio.ImageProcessor
import br.com.gestaoculturalpro.gcpshot.studio.STUDIO_FRAME_GRADIENTS
import br.com.gestaoculturalpro.gcpshot.studio.StudioAdjustments
import br.com.gestaoculturalpro.gcpshot.studio.StudioFilterPreset
import br.com.gestaoculturalpro.gcpshot.ui.theme.LocalGcpColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

@Composable
fun StudioScreen(
    captures: List<File>,
    selectedFile: File?,
    autoCopyOcr: Boolean,
    onSelectFile: (File) -> Unit,
    onPickFromGallery: () -> Unit,
    onAnnotateFile: (File) -> Unit
) {
    val context = LocalContext.current
    val gcp = LocalGcpColors.current
    val scope = rememberCoroutineScope()

    val activeFile = selectedFile ?: captures.firstOrNull()
    var adjustments by remember(activeFile?.absolutePath) { mutableStateOf(StudioAdjustments()) }
    var activeTab by remember { mutableIntStateOf(0) } // 0=Moldura, 1=Filtros, 2=Luz & Cor
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var ocrScanning by remember { mutableStateOf(false) }
    var ocrResult by remember { mutableStateOf<Pair<String, Long>?>(null) }

    val sourceBitmap = remember(activeFile?.absolutePath) {
        activeFile?.let { BitmapFactory.decodeFile(it.absolutePath) }
    }

    LaunchedEffect(sourceBitmap, adjustments) {
        if (sourceBitmap == null) {
            previewBitmap = null
            return@LaunchedEffect
        }
        previewBitmap = withContext(Dispatchers.Default) {
            ImageProcessor.render(sourceBitmap, adjustments)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(gcp.spec.background)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "ESTÚDIO DE IMAGEM",
                    color = gcp.spec.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "Molduras, Filtros & PDF (OCR)",
                    style = MaterialTheme.typography.titleMedium,
                    color = gcp.spec.textPrimary
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(onClick = { CaptureCoordinator.triggerScrollingCapture(context) }) {
                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = "Capturar página inteira (Rolagem)", tint = gcp.spec.accent)
                }
                IconButton(onClick = onPickFromGallery) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Importar da Galeria", tint = gcp.spec.textPrimary)
                }
                if (activeFile != null && previewBitmap != null) {
                    IconButton(onClick = {
                        ocrScanning = true
                        scope.launch {
                            val bmp = previewBitmap ?: return@launch
                            val res = runCatching { OfflineOcrEngine.recognize(bmp) }.getOrNull()
                            ocrScanning = false
                            if (res != null) {
                                if (autoCopyOcr && res.text.isNotBlank()) {
                                    OfflineOcrEngine.copyTextToClipboard(context, res.text)
                                    Toast.makeText(context, "Texto OCR copiado!", Toast.LENGTH_SHORT).show()
                                }
                                ocrResult = res.text to res.durationMs
                            }
                        }
                    }) {
                        Icon(Icons.Rounded.DocumentScanner, contentDescription = "OCR", tint = gcp.ocrEmerald)
                    }
                    IconButton(onClick = {
                        val bmp = previewBitmap ?: return@IconButton
                        Toast.makeText(context, "Gerando PDF pesquisável…", Toast.LENGTH_SHORT).show()
                        scope.launch {
                            val pdf = File(File(context.cacheDir, "exports").apply { mkdirs() }, "GCPShot-Studio-${System.currentTimeMillis()}.pdf")
                            OfflineOcrEngine.exportSearchablePdf(bmp, pdf)
                            CaptureCoordinator.shareFile(context, pdf, "application/pdf", "Exportar PDF (OCR)")
                        }
                    }) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Exportar PDF", tint = gcp.spec.textPrimary)
                    }
                    IconButton(onClick = {
                        val bmp = previewBitmap ?: return@IconButton
                        scope.launch {
                            val uri = withContext(Dispatchers.IO) { CaptureCoordinator.saveBitmapToGallery(context, bmp) }
                            Toast.makeText(
                                context,
                                if (uri != null) "Salvo na Galeria!" else "Erro ao salvar.",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }) {
                        Icon(Icons.Rounded.SaveAlt, contentDescription = "Salvar PNG", tint = gcp.spec.accent)
                    }
                    IconButton(onClick = {
                        val bmp = previewBitmap ?: return@IconButton
                        scope.launch {
                            val out = File(File(context.cacheDir, "exports").apply { mkdirs() }, "GCPShot-Studio-${System.currentTimeMillis()}.png")
                            withContext(Dispatchers.IO) {
                                FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                            }
                            CaptureCoordinator.shareFile(context, out, "image/png", "Compartilhar do Estúdio")
                        }
                    }) {
                        Icon(Icons.Rounded.Share, contentDescription = "Compartilhar", tint = gcp.spec.textPrimary)
                    }
                }
            }
        }

        if (activeFile == null || previewBitmap == null) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(gcp.spec.surface)
                    .border(1.dp, gcp.spec.border, RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = gcp.spec.accent, modifier = Modifier.size(44.dp))
                    Text("Nenhuma imagem selecionada", color = gcp.spec.textPrimary, fontWeight = FontWeight.Bold)
                    Text("Capture a tela ou importe da galeria para editar.", color = gcp.spec.textSecondary, fontSize = 13.sp)
                    Button(onClick = onPickFromGallery) { Text("Importar imagem da Galeria") }
                }
            }
            return
        }

        // Main Preview Stage
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(gcp.spec.surface)
                .border(1.dp, gcp.spec.border, RoundedCornerShape(18.dp))
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            Image(
                bitmap = previewBitmap!!.asImageBitmap(),
                contentDescription = "Prévia do Estúdio",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
            if (ocrScanning) OcrScanningBeamOverlay()
        }

        // Quick Transform Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Moldura", "Filtros", "Luz & Cor").forEachIndexed { idx, label ->
                    FilterChip(
                        selected = activeTab == idx,
                        onClick = { activeTab = idx },
                        label = { Text(label, fontSize = 12.sp) }
                    )
                }
            }
            Row {
                IconButton(onClick = { adjustments = adjustments.copy(rotationDeg = (adjustments.rotationDeg + 90) % 360) }) {
                    Icon(Icons.Rounded.RotateRight, contentDescription = "Girar", tint = gcp.spec.textPrimary, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { adjustments = adjustments.copy(flipHorizontal = !adjustments.flipHorizontal) }) {
                    Icon(Icons.Rounded.Flip, contentDescription = "Espelhar", tint = gcp.spec.textPrimary, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { adjustments = StudioAdjustments() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Restaurar", tint = gcp.spec.textSecondary, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { onAnnotateFile(activeFile) }) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Anotar", tint = gcp.spec.accent, modifier = Modifier.size(20.dp))
                }
            }
        }

        // Tool Inspector Panel
        Surface(
            color = gcp.spec.surface,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, gcp.spec.border, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (activeTab) {
                    0 -> {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            STUDIO_FRAME_GRADIENTS.forEach { preset ->
                                val selected = adjustments.frameId == preset.id
                                Column(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(
                                            if (selected) 2.dp else 1.dp,
                                            if (selected) gcp.spec.accent else gcp.spec.border,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable { adjustments = adjustments.copy(frameId = preset.id) }
                                        .padding(6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp, 30.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                if (preset.id == "none") Brush.linearGradient(listOf(gcp.spec.surfaceVariant, gcp.spec.surfaceVariant))
                                                else Brush.linearGradient(listOf(Color(preset.startColor), Color(preset.endColor)))
                                            )
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(preset.label, fontSize = 10.5.sp, color = gcp.spec.textPrimary)
                                }
                            }
                        }
                        if (adjustments.frameId != "none") {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Margem", fontSize = 12.sp, color = gcp.spec.textSecondary, modifier = Modifier.width(68.dp))
                                Slider(
                                    value = adjustments.framePaddingPct,
                                    onValueChange = { adjustments = adjustments.copy(framePaddingPct = it) },
                                    valueRange = 0.04f..0.18f,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                    1 -> {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StudioFilterPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = adjustments.filter == preset,
                                    onClick = { adjustments = adjustments.copy(filter = preset) },
                                    label = { Text(preset.label, fontSize = 11.5.sp) }
                                )
                            }
                        }
                    }
                    else -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Exposição", fontSize = 12.sp, color = gcp.spec.textSecondary, modifier = Modifier.width(74.dp))
                            Slider(
                                value = adjustments.exposure,
                                onValueChange = { adjustments = adjustments.copy(exposure = it) },
                                valueRange = -40f..40f,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Contraste", fontSize = 12.sp, color = gcp.spec.textSecondary, modifier = Modifier.width(74.dp))
                            Slider(
                                value = adjustments.contrast,
                                onValueChange = { adjustments = adjustments.copy(contrast = it) },
                                valueRange = 0.65f..1.45f,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Saturação", fontSize = 12.sp, color = gcp.spec.textSecondary, modifier = Modifier.width(74.dp))
                            Slider(
                                value = adjustments.saturation,
                                onValueChange = { adjustments = adjustments.copy(saturation = it) },
                                valueRange = 0f..1.8f,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Recent Captures Filmstrip
        if (captures.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                captures.take(12).forEach { file ->
                    val thumb = remember(file.absolutePath) {
                        val opts = BitmapFactory.Options().apply { inSampleSize = 6 }
                        BitmapFactory.decodeFile(file.absolutePath, opts)
                    }
                    val selected = file.absolutePath == activeFile.absolutePath
                    if (thumb != null) {
                        Image(
                            bitmap = thumb.asImageBitmap(),
                            contentDescription = file.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(
                                    if (selected) 2.dp else 1.dp,
                                    if (selected) gcp.spec.accent else gcp.spec.border,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { onSelectFile(file) }
                        )
                    }
                }
            }
        }
    }

    ocrResult?.let { (txt, ms) ->
        OcrResultDialog(
            initialText = txt,
            durationMs = ms,
            autoCopied = autoCopyOcr && txt.isNotBlank(),
            onDismiss = { ocrResult = null }
        )
    }
}
