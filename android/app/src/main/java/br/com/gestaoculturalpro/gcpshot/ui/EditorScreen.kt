package br.com.gestaoculturalpro.gcpshot.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.FormatShapes
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.LooksOne
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.gestaoculturalpro.gcpshot.capture.CaptureCoordinator
import br.com.gestaoculturalpro.gcpshot.editor.AnnotationGeometry
import br.com.gestaoculturalpro.gcpshot.editor.AnnotationItem
import br.com.gestaoculturalpro.gcpshot.editor.AnnotationRenderer
import br.com.gestaoculturalpro.gcpshot.editor.AnnotationTool
import br.com.gestaoculturalpro.gcpshot.editor.ArrowStyle
import br.com.gestaoculturalpro.gcpshot.editor.NormPoint
import br.com.gestaoculturalpro.gcpshot.editor.ShapeFill
import br.com.gestaoculturalpro.gcpshot.ocr.OfflineOcrEngine
import br.com.gestaoculturalpro.gcpshot.ui.theme.LocalGcpColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private val EDITOR_PALETTE = listOf(
    AndroidColor.parseColor("#FF4560"),
    AndroidColor.parseColor("#7B5CFA"),
    AndroidColor.parseColor("#00D4AA"),
    AndroidColor.parseColor("#F59E0B"),
    AndroidColor.parseColor("#38BDF8"),
    AndroidColor.parseColor("#FFFFFF"),
    AndroidColor.parseColor("#111827")
)

@Composable
fun EditorScreen(
    imageFile: File,
    autoOcrOnOpen: Boolean,
    autoCopyOcr: Boolean,
    onBack: () -> Unit,
    onOpenInStudio: (File) -> Unit
) {
    val context = LocalContext.current
    val gcp = LocalGcpColors.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val sourceBitmap = remember(imageFile.absolutePath) {
        BitmapFactory.decodeFile(imageFile.absolutePath)
    }

    if (sourceBitmap == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Não foi possível abrir a captura.", color = gcp.spec.textPrimary)
        }
        return
    }

    val annotations = remember(imageFile.absolutePath) { mutableStateListOf<AnnotationItem>() }
    val redoStack = remember(imageFile.absolutePath) { mutableStateListOf<AnnotationItem>() }
    var activeDraft by remember { mutableStateOf<AnnotationItem?>(null) }

    var tool by remember { mutableStateOf(AnnotationTool.ARROW) }
    var arrowStyle by remember { mutableStateOf(ArrowStyle.GCP_PRO) }
    var curveDirection by remember { mutableIntStateOf(1) }
    var autoConnect by remember { mutableStateOf(true) }
    var showSubOptions by remember { mutableStateOf(false) }
    var shapeFill by remember { mutableStateOf(ShapeFill.NONE) }
    var withHalo by remember { mutableStateOf(true) }
    var activeColor by remember { mutableIntStateOf(EDITOR_PALETTE.first()) }
    var strokeDp by remember { mutableFloatStateOf(5f) }
    var nextNumber by remember { mutableIntStateOf(1) }

    var pendingTextPoint by remember { mutableStateOf<NormPoint?>(null) }
    var textDraft by remember { mutableStateOf("") }

    var ocrScanning by remember { mutableStateOf(false) }
    var ocrResultText by remember { mutableStateOf<String?>(null) }
    var ocrDurationMs by remember { mutableStateOf(0L) }
    var ocrWasCopied by remember { mutableStateOf(false) }
    var busyExporting by remember { mutableStateOf(false) }

    fun runOcrNow() {
        if (ocrScanning) return
        ocrScanning = true
        scope.launch {
            val baked = withContext(Dispatchers.Default) {
                AnnotationRenderer.bakeAnnotations(sourceBitmap, annotations.toList())
            }
            val result = runCatching { OfflineOcrEngine.recognize(baked) }.getOrNull()
            baked.recycle()
            ocrScanning = false
            if (result != null) {
                if (autoCopyOcr && result.text.isNotBlank()) {
                    OfflineOcrEngine.copyTextToClipboard(context, result.text)
                    ocrWasCopied = true
                    Toast.makeText(context, "Texto OCR copiado automaticamente!", Toast.LENGTH_SHORT).show()
                } else {
                    ocrWasCopied = false
                }
                ocrDurationMs = result.durationMs
                ocrResultText = result.text
            } else {
                Toast.makeText(context, "Não foi possível executar OCR nesta imagem.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(imageFile.absolutePath, autoOcrOnOpen) {
        if (autoOcrOnOpen) runOcrNow()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(gcp.spec.background)
    ) {
        // Top Action Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(gcp.spec.surface)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Voltar", tint = gcp.spec.textPrimary)
                }
                IconButton(
                    onClick = {
                        if (annotations.isNotEmpty()) {
                            redoStack.add(annotations.removeAt(annotations.lastIndex))
                        }
                    },
                    enabled = annotations.isNotEmpty()
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Desfazer", tint = gcp.spec.textPrimary)
                }
                IconButton(
                    onClick = {
                        if (redoStack.isNotEmpty()) {
                            annotations.add(redoStack.removeAt(redoStack.lastIndex))
                        }
                    },
                    enabled = redoStack.isNotEmpty()
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Refazer", tint = gcp.spec.textPrimary)
                }
                IconButton(
                    onClick = {
                        annotations.clear()
                        redoStack.clear()
                        nextNumber = 1
                    },
                    enabled = annotations.isNotEmpty()
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Limpar", tint = gcp.spec.textSecondary)
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                // Contextual OCR button highlighted in Emerald
                IconButton(
                    onClick = { runOcrNow() },
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(gcp.ocrEmerald.copy(alpha = 0.18f))
                ) {
                    Icon(Icons.Rounded.DocumentScanner, contentDescription = "OCR Offline", tint = gcp.ocrEmerald)
                }

                // Export Searchable PDF with OCR
                IconButton(
                    enabled = !busyExporting,
                    onClick = {
                        busyExporting = true
                        Toast.makeText(context, "Gerando PDF pesquisável com OCR…", Toast.LENGTH_SHORT).show()
                        scope.launch {
                            val baked = withContext(Dispatchers.Default) {
                                AnnotationRenderer.bakeAnnotations(sourceBitmap, annotations.toList())
                            }
                            val pdfFile = File(File(context.cacheDir, "exports").apply { mkdirs() }, "GCPShot-OCR-${System.currentTimeMillis()}.pdf")
                            val ocrDoc = OfflineOcrEngine.exportSearchablePdf(baked, pdfFile)
                            baked.recycle()
                            busyExporting = false
                            val wordsMsg = if (ocrDoc.words.isNotEmpty()) " (${ocrDoc.words.size} palavras indexadas)" else ""
                            Toast.makeText(context, "PDF pesquisável pronto$wordsMsg!", Toast.LENGTH_SHORT).show()
                            CaptureCoordinator.shareFile(context, pdfFile, "application/pdf", "Exportar PDF pesquisável (OCR)")
                        }
                    }
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Exportar PDF com OCR", tint = gcp.spec.textPrimary)
                }

                // Copy to Clipboard
                IconButton(
                    onClick = {
                        scope.launch {
                            val baked = withContext(Dispatchers.Default) {
                                AnnotationRenderer.bakeAnnotations(sourceBitmap, annotations.toList())
                            }
                            val ok = CaptureCoordinator.copyBitmapToClipboard(context, baked)
                            baked.recycle()
                            Toast.makeText(
                                context,
                                if (ok) "Captura copiada para a área de transferência!" else "Falha ao copiar.",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copiar imagem", tint = gcp.spec.textPrimary)
                }

                // Save PNG to Gallery
                IconButton(
                    onClick = {
                        scope.launch {
                            val baked = withContext(Dispatchers.Default) {
                                AnnotationRenderer.bakeAnnotations(sourceBitmap, annotations.toList())
                            }
                            val savedUri = withContext(Dispatchers.IO) {
                                CaptureCoordinator.saveBitmapToGallery(context, baked)
                            }
                            baked.recycle()
                            Toast.makeText(
                                context,
                                if (savedUri != null) "Salvo na Galeria (Pictures/GCPShot)!" else "Erro ao salvar.",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                ) {
                    Icon(Icons.Rounded.SaveAlt, contentDescription = "Salvar na Galeria", tint = gcp.spec.accent)
                }

                // Share
                IconButton(
                    onClick = {
                        scope.launch {
                            val baked = withContext(Dispatchers.Default) {
                                AnnotationRenderer.bakeAnnotations(sourceBitmap, annotations.toList())
                            }
                            val out = File(File(context.cacheDir, "exports").apply { mkdirs() }, "GCPShot-${System.currentTimeMillis()}.png")
                            withContext(Dispatchers.IO) {
                                FileOutputStream(out).use { baked.compress(Bitmap.CompressFormat.PNG, 100, it) }
                            }
                            baked.recycle()
                            CaptureCoordinator.shareFile(context, out, "image/png", "Compartilhar captura GCPShot")
                        }
                    }
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = "Compartilhar", tint = gcp.spec.textPrimary)
                }

                // Open in Studio
                IconButton(
                    onClick = {
                        scope.launch {
                            val baked = withContext(Dispatchers.Default) {
                                AnnotationRenderer.bakeAnnotations(sourceBitmap, annotations.toList())
                            }
                            val saved = withContext(Dispatchers.IO) {
                                CaptureCoordinator.saveBitmapToInternalLibrary(context, baked, "Studio")
                            }
                            baked.recycle()
                            onOpenInStudio(saved)
                        }
                    }
                ) {
                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = "Abrir no Estúdio", tint = gcp.spec.accentSecondary)
                }
            }
        }

        // Canvas Stage (exact image aspect ratio fit so finger coordinates map 1:1 to pixels!)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(10.dp),
            contentAlignment = Alignment.Center
        ) {
            val imgRatio = sourceBitmap.width.toFloat() / sourceBitmap.height.toFloat().coerceAtLeast(1f)
            val boxRatio = maxWidth.value / maxHeight.value.coerceAtLeast(1f)
            val displayW = if (imgRatio > boxRatio) maxWidth else maxHeight * imgRatio
            val displayH = if (imgRatio > boxRatio) maxWidth / imgRatio else maxHeight

            Box(
                modifier = Modifier
                    .size(displayW, displayH)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, gcp.spec.border, RoundedCornerShape(12.dp))
                    .pointerInput(tool, arrowStyle, shapeFill, withHalo, activeColor, strokeDp, nextNumber, autoConnect, curveDirection) {
                        detectTapGestures { offset ->
                            showSubOptions = false
                            val norm = NormPoint(
                                (offset.x / size.width.toFloat()).coerceIn(0f, 1f),
                                (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                            )
                            if (tool == AnnotationTool.NUMBER) {
                                annotations.add(AnnotationItem.NumberBadge(norm, nextNumber, activeColor, strokeDp))
                                redoStack.clear()
                                nextNumber += 1
                            } else if (tool == AnnotationTool.TEXT) {
                                pendingTextPoint = norm
                                textDraft = ""
                            }
                        }
                    }
                    .pointerInput(tool, arrowStyle, shapeFill, withHalo, activeColor, strokeDp, autoConnect, curveDirection) {
                        var dragStart = NormPoint(0f, 0f)
                        val freePoints = mutableListOf<NormPoint>()
                        detectDragGestures(
                            onDragStart = { offset ->
                                showSubOptions = false
                                if (tool == AnnotationTool.NUMBER || tool == AnnotationTool.TEXT) return@detectDragGestures
                                val raw = NormPoint(
                                    (offset.x / size.width.toFloat()).coerceIn(0f, 1f),
                                    (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                                )
                                val snappedStart = if (tool == AnnotationTool.ARROW && autoConnect) {
                                    AnnotationGeometry.findNearestAnchor(raw, annotations) ?: raw
                                } else {
                                    raw
                                }
                                dragStart = snappedStart
                                freePoints.clear()
                                freePoints.add(snappedStart)
                                activeDraft = buildDraft(tool, dragStart, snappedStart, freePoints, activeColor, strokeDp, arrowStyle, withHalo, shapeFill, curveDirection)
                            },
                            onDrag = { change, _ ->
                                if (tool == AnnotationTool.NUMBER || tool == AnnotationTool.TEXT) return@detectDragGestures
                                change.consume()
                                val raw = NormPoint(
                                    (change.position.x / size.width.toFloat()).coerceIn(0f, 1f),
                                    (change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                                )
                                val p = if (tool == AnnotationTool.ARROW && autoConnect) {
                                    AnnotationGeometry.findNearestAnchor(raw, annotations) ?: raw
                                } else {
                                    raw
                                }
                                if (tool == AnnotationTool.PEN || tool == AnnotationTool.HIGHLIGHTER) {
                                    freePoints.add(p)
                                }
                                activeDraft = buildDraft(tool, dragStart, p, freePoints, activeColor, strokeDp, arrowStyle, withHalo, shapeFill, curveDirection)
                            },
                            onDragEnd = {
                                activeDraft?.let { finished ->
                                    annotations.add(finished)
                                    redoStack.clear()
                                }
                                activeDraft = null
                            },
                            onDragCancel = { activeDraft = null }
                        )
                    }
            ) {
                Image(
                    bitmap = sourceBitmap.asImageBitmap(),
                    contentDescription = "Captura para anotação",
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize()
                )

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val itemsToDraw = activeDraft?.let { annotations + it } ?: annotations
                    AnnotationRenderer.drawAll(
                        canvas = drawContext.canvas.nativeCanvas,
                        sourceBitmap = sourceBitmap,
                        width = size.width,
                        height = size.height,
                        strokeScale = density.density * 0.68f,
                        items = itemsToDraw
                    )
                    if (tool == AnnotationTool.ARROW && autoConnect) {
                        val anchors = AnnotationGeometry.getConnectorAnchors(annotations)
                        anchors.forEach { pt ->
                            drawCircle(
                                color = Color(0xDD10B981),
                                radius = 5.dp.toPx(),
                                center = androidx.compose.ui.geometry.Offset(pt.x * size.width, pt.y * size.height)
                            )
                        }
                    }
                }

                if (ocrScanning) {
                    OcrScanningBeamOverlay()
                }
            }
        }

        // Contextual Auto-Collapsing Sub-Options Dock (Arrow Styles, Mind-Map Connectors, Fill, Thickness)
        Surface(
            color = gcp.spec.surface,
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, gcp.spec.border, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (showSubOptions) {
                    if (tool == AnnotationTool.ARROW) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ArrowStyle.entries.forEach { st ->
                                FilterChip(
                                    selected = arrowStyle == st,
                                    onClick = { arrowStyle = st },
                                    label = { Text(st.label, fontSize = 11.5.sp) }
                                )
                            }
                            if (arrowStyle == ArrowStyle.CURVED) {
                                FilterChip(
                                    selected = curveDirection < 0,
                                    onClick = { curveDirection = -curveDirection },
                                    label = { Text("Inverter arco", fontSize = 11.5.sp) }
                                )
                            }
                            FilterChip(
                                selected = autoConnect,
                                onClick = { autoConnect = !autoConnect },
                                label = { Text("Auto-conectar", fontSize = 11.5.sp) }
                            )
                            FilterChip(
                                selected = withHalo,
                                onClick = { withHalo = !withHalo },
                                label = { Text("Borda & Sombra", fontSize = 11.5.sp) }
                            )
                        }
                    } else if (tool == AnnotationTool.RECT || tool == AnnotationTool.ELLIPSE) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ShapeFill.entries.forEach { sf ->
                                FilterChip(
                                    selected = shapeFill == sf,
                                    onClick = { shapeFill = sf },
                                    label = { Text(sf.label, fontSize = 11.5.sp) }
                                )
                            }
                        }
                    }

                    // Fine-grained Thickness Slider (2dp..18dp) for all shapes and drawing tools
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Espessura ${strokeDp.toInt()}dp",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = gcp.spec.textSecondary
                        )
                        Slider(
                            value = strokeDp,
                            onValueChange = { strokeDp = it },
                            valueRange = 2f..18f,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Color, Quick Thickness & Options Toggle Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                        EDITOR_PALETTE.forEach { argb ->
                            val selected = activeColor == argb
                            Box(
                                modifier = Modifier
                                    .size(if (selected) 26.dp else 22.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) Color.White else gcp.spec.border,
                                        shape = CircleShape
                                    )
                                    .clickable { activeColor = argb }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf(3f to "P", 6f to "M", 11f to "G").forEach { (wVal, lbl) ->
                            val active = kotlin.math.abs(strokeDp - wVal) < 1.5f
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) gcp.spec.accent else gcp.spec.surfaceVariant)
                                    .clickable { strokeDp = wVal },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    lbl,
                                    color = if (active) Color.White else gcp.spec.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (showSubOptions) gcp.spec.accent else gcp.spec.surfaceVariant)
                                .clickable { showSubOptions = !showSubOptions },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Tune,
                                contentDescription = "Opções de estilo e espessura",
                                tint = if (showSubOptions) Color.White else gcp.spec.textPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // Main Annotation Tool Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val toolIcons = listOf(
                        AnnotationTool.ARROW to Icons.Rounded.NorthEast,
                        AnnotationTool.PEN to Icons.Rounded.Draw,
                        AnnotationTool.HIGHLIGHTER to Icons.Rounded.FormatShapes,
                        AnnotationTool.RECT to Icons.Rounded.CropSquare,
                        AnnotationTool.ELLIPSE to Icons.Rounded.RadioButtonUnchecked,
                        AnnotationTool.LINE to Icons.Rounded.HorizontalRule,
                        AnnotationTool.NUMBER to Icons.Rounded.LooksOne,
                        AnnotationTool.PIXELATE to Icons.Rounded.BlurOn,
                        AnnotationTool.TEXT to Icons.Rounded.TextFields
                    )
                    toolIcons.forEach { (tItem, icon) ->
                        val active = tool == tItem
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) gcp.spec.accent else gcp.spec.surfaceVariant)
                                .clickable {
                                    if (tool == tItem) {
                                        showSubOptions = !showSubOptions
                                    } else {
                                        tool = tItem
                                        showSubOptions = true
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                icon,
                                contentDescription = tItem.label,
                                tint = if (active) Color.White else gcp.spec.textPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                            Text(
                                tItem.label,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) Color.White else gcp.spec.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }

    // Text Tag Dialog
    pendingTextPoint?.let { pt ->
        AlertDialog(
            onDismissRequest = { pendingTextPoint = null },
            title = { Text("Adicionar texto na captura") },
            text = {
                OutlinedTextField(
                    value = textDraft,
                    onValueChange = { textDraft = it },
                    placeholder = { Text("Digite sua anotação…") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (textDraft.isNotBlank()) {
                            annotations.add(AnnotationItem.TextTag(pt, textDraft.trim(), activeColor, strokeDp))
                            redoStack.clear()
                        }
                        pendingTextPoint = null
                    }
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Inserir")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingTextPoint = null }) { Text("Cancelar") }
            }
        )
    }

    // OCR Result Dialog
    ocrResultText?.let { text ->
        OcrResultDialog(
            initialText = text,
            durationMs = ocrDurationMs,
            autoCopied = ocrWasCopied,
            onDismiss = { ocrResultText = null }
        )
    }
}

private fun buildDraft(
    tool: AnnotationTool,
    start: NormPoint,
    end: NormPoint,
    points: List<NormPoint>,
    colorArgb: Int,
    strokeDp: Float,
    arrowStyle: ArrowStyle,
    withHalo: Boolean,
    shapeFill: ShapeFill,
    curveDirection: Int
): AnnotationItem = when (tool) {
    AnnotationTool.PEN -> AnnotationItem.Freehand(points.toList(), colorArgb, strokeDp, isHighlighter = false)
    AnnotationTool.HIGHLIGHTER -> AnnotationItem.Freehand(points.toList(), colorArgb, strokeDp, isHighlighter = true)
    AnnotationTool.ARROW -> AnnotationItem.Arrow(start, end, colorArgb, strokeDp, arrowStyle, withHalo, curveDirection)
    AnnotationTool.PIXELATE -> AnnotationItem.PixelateBox(start, end)
    else -> AnnotationItem.Shape(tool, start, end, colorArgb, strokeDp, shapeFill)
}
