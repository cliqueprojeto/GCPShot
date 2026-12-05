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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatShapes
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LooksOne
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.OpenWith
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import br.com.gestaoculturalpro.gcpshot.editor.ElementHandleId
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
        Box(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center
        ) {
            Text("Não foi possível abrir a captura.", color = gcp.spec.textPrimary)
        }
        return
    }

    val annotations = remember(imageFile.absolutePath) { mutableStateListOf<AnnotationItem>() }
    val redoStack = remember(imageFile.absolutePath) { mutableStateListOf<AnnotationItem>() }
    var activeDraft by remember { mutableStateOf<AnnotationItem?>(null) }
    var selectedIndex by remember(imageFile.absolutePath) { mutableStateOf<Int?>(null) }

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
    var editingTextIndex by remember { mutableStateOf<Int?>(null) }
    var textDraft by remember { mutableStateOf("") }

    var ocrScanning by remember { mutableStateOf(false) }
    var ocrResultText by remember { mutableStateOf<String?>(null) }
    var ocrDurationMs by remember { mutableStateOf(0L) }
    var ocrWasCopied by remember { mutableStateOf(false) }
    var busyExporting by remember { mutableStateOf(false) }

    fun validSelectedIndex(): Int? = selectedIndex?.takeIf { it in annotations.indices }

    fun patchSelected(transform: (AnnotationItem) -> AnnotationItem) {
        val idx = validSelectedIndex() ?: return
        annotations[idx] = transform(annotations[idx])
    }

    fun applyColor(argb: Int) {
        activeColor = argb
        patchSelected { AnnotationGeometry.updateItemColor(it, argb) }
    }

    fun applyStroke(dp: Float) {
        strokeDp = dp
        patchSelected { AnnotationGeometry.updateItemStroke(it, dp) }
    }

    fun undoAction() {
        if (annotations.isNotEmpty()) {
            val removed = annotations.removeAt(annotations.lastIndex)
            redoStack.add(removed)
            if (selectedIndex != null && selectedIndex!! >= annotations.size) {
                selectedIndex = null
            }
        }
    }

    fun redoAction() {
        if (redoStack.isNotEmpty()) {
            annotations.add(redoStack.removeAt(redoStack.lastIndex))
        }
    }

    fun deleteSelected() {
        val idx = validSelectedIndex() ?: return
        val removed = annotations.removeAt(idx)
        redoStack.add(removed)
        selectedIndex = null
    }

    fun duplicateSelected() {
        val idx = validSelectedIndex() ?: return
        val copy = AnnotationGeometry.translateItem(annotations[idx], 0.045f, 0.045f)
        annotations.add(copy)
        redoStack.clear()
        selectedIndex = annotations.lastIndex
    }

    fun bringSelectedToFront() {
        val idx = validSelectedIndex() ?: return
        val item = annotations.removeAt(idx)
        annotations.add(item)
        selectedIndex = annotations.lastIndex
    }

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
        // Top Action Bar — properly inset below status bar & camera cutout/notch!
        Surface(
            color = gcp.spec.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                    )
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Voltar",
                        tint = gcp.spec.textPrimary
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // Contextual OCR button highlighted in Emerald
                    IconButton(
                        onClick = { runOcrNow() },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(gcp.ocrEmerald.copy(alpha = 0.18f))
                    ) {
                        Icon(
                            Icons.Rounded.DocumentScanner,
                            contentDescription = "OCR Offline",
                            tint = gcp.ocrEmerald,
                            modifier = Modifier.size(21.dp)
                        )
                    }

                    // Export Searchable PDF with OCR
                    IconButton(
                        enabled = !busyExporting,
                        modifier = Modifier.size(40.dp),
                        onClick = {
                            busyExporting = true
                            Toast.makeText(context, "Gerando PDF pesquisável com OCR…", Toast.LENGTH_SHORT).show()
                            scope.launch {
                                val baked = withContext(Dispatchers.Default) {
                                    AnnotationRenderer.bakeAnnotations(sourceBitmap, annotations.toList())
                                }
                                val pdfFile = File(
                                    File(context.cacheDir, "exports").apply { mkdirs() },
                                    "GCPShot-OCR-${System.currentTimeMillis()}.pdf"
                                )
                                val ocrDoc = OfflineOcrEngine.exportSearchablePdf(baked, pdfFile)
                                baked.recycle()
                                busyExporting = false
                                val wordsMsg = if (ocrDoc.words.isNotEmpty()) " (${ocrDoc.words.size} palavras indexadas)" else ""
                                Toast.makeText(context, "PDF pesquisável pronto$wordsMsg!", Toast.LENGTH_SHORT).show()
                                CaptureCoordinator.shareFile(context, pdfFile, "application/pdf", "Exportar PDF pesquisável (OCR)")
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Exportar PDF com OCR", tint = gcp.spec.textPrimary, modifier = Modifier.size(21.dp))
                    }

                    // Copy to Clipboard
                    IconButton(
                        modifier = Modifier.size(40.dp),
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
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copiar imagem", tint = gcp.spec.textPrimary, modifier = Modifier.size(20.dp))
                    }

                    // Save PNG to Gallery
                    IconButton(
                        modifier = Modifier.size(40.dp),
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
                        Icon(Icons.Rounded.SaveAlt, contentDescription = "Salvar na Galeria", tint = gcp.spec.accent, modifier = Modifier.size(21.dp))
                    }

                    // Share
                    IconButton(
                        modifier = Modifier.size(40.dp),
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
                        Icon(Icons.Rounded.Share, contentDescription = "Compartilhar", tint = gcp.spec.textPrimary, modifier = Modifier.size(20.dp))
                    }

                    // Open in Studio
                    IconButton(
                        modifier = Modifier.size(40.dp),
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
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = "Abrir no Estúdio", tint = gcp.spec.accentSecondary, modifier = Modifier.size(21.dp))
                    }
                }
            }
        }

        // Canvas Stage with Strategic Thumb-Reachable Undo/Redo Pill & Selected Element Action Bar
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 52.dp),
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
                        .pointerInput(tool, arrowStyle, shapeFill, withHalo, activeColor, strokeDp, nextNumber, autoConnect, curveDirection, selectedIndex) {
                            detectTapGestures(
                                onDoubleTap = { offset ->
                                    showSubOptions = false
                                    val norm = NormPoint(
                                        (offset.x / size.width.toFloat()).coerceIn(0f, 1f),
                                        (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                                    )
                                    val hitIdx = AnnotationGeometry.hitTestItems(norm, annotations)
                                    if (hitIdx != null) {
                                        selectedIndex = hitIdx
                                        val hit = annotations[hitIdx]
                                        if (hit is AnnotationItem.TextTag) {
                                            editingTextIndex = hitIdx
                                            pendingTextPoint = hit.position
                                            textDraft = hit.text
                                        } else {
                                            tool = AnnotationTool.SELECT
                                        }
                                    }
                                },
                                onTap = { offset ->
                                    showSubOptions = false
                                    val norm = NormPoint(
                                        (offset.x / size.width.toFloat()).coerceIn(0f, 1f),
                                        (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                                    )
                                    if (tool == AnnotationTool.SELECT) {
                                        val hitIdx = AnnotationGeometry.hitTestItems(norm, annotations)
                                        selectedIndex = hitIdx
                                        if (hitIdx != null) {
                                            val item = annotations[hitIdx]
                                            activeColor = item.colorArgb
                                            strokeDp = item.strokeDp
                                        }
                                        return@detectTapGestures
                                    }
                                    if (tool == AnnotationTool.NUMBER) {
                                        annotations.add(AnnotationItem.NumberBadge(norm, nextNumber, activeColor, strokeDp))
                                        selectedIndex = annotations.lastIndex
                                        redoStack.clear()
                                        nextNumber += 1
                                    } else if (tool == AnnotationTool.TEXT) {
                                        val hitIdx = AnnotationGeometry.hitTestItems(norm, annotations)
                                        val existing = hitIdx?.let { annotations[it] }
                                        if (existing is AnnotationItem.TextTag) {
                                            selectedIndex = hitIdx
                                            editingTextIndex = hitIdx
                                            pendingTextPoint = existing.position
                                            textDraft = existing.text
                                        } else {
                                            editingTextIndex = null
                                            pendingTextPoint = norm
                                            textDraft = ""
                                        }
                                    } else {
                                        // Smart tap: tapping directly on an existing item selects it for quick adjustment/deletion
                                        val hitIdx = AnnotationGeometry.hitTestItems(norm, annotations)
                                        selectedIndex = hitIdx
                                    }
                                }
                            )
                        }
                        .pointerInput(tool, arrowStyle, shapeFill, withHalo, activeColor, strokeDp, autoConnect, curveDirection, selectedIndex) {
                            var dragStart = NormPoint(0f, 0f)
                            val freePoints = mutableListOf<NormPoint>()
                            var dragMode = 0 // 0 = create, 1 = move element, 2 = resize element
                            var draggedIdx = -1
                            var draggedOrigin: AnnotationItem? = null
                            var draggedHandle: ElementHandleId? = null

                            detectDragGestures(
                                onDragStart = { offset ->
                                    showSubOptions = false
                                    val raw = NormPoint(
                                        (offset.x / size.width.toFloat()).coerceIn(0f, 1f),
                                        (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                                    )
                                    dragMode = 0
                                    draggedIdx = -1
                                    draggedOrigin = null
                                    draggedHandle = null

                                    // 1. Always allow grabbing handles of the currently selected element
                                    val selIdx = validSelectedIndex()
                                    if (selIdx != null) {
                                        val h = AnnotationGeometry.hitTestHandle(raw, annotations[selIdx])
                                        if (h != null) {
                                            dragMode = 2
                                            draggedIdx = selIdx
                                            draggedOrigin = annotations[selIdx]
                                            draggedHandle = h
                                            dragStart = raw
                                            return@detectDragGestures
                                        }
                                    }

                                    // 2. In SELECT/MOVE mode, grab and move any element under finger
                                    if (tool == AnnotationTool.SELECT) {
                                        val hitIdx = AnnotationGeometry.hitTestItems(raw, annotations)
                                        if (hitIdx != null) {
                                            selectedIndex = hitIdx
                                            dragMode = 1
                                            draggedIdx = hitIdx
                                            draggedOrigin = annotations[hitIdx]
                                            dragStart = raw
                                        } else {
                                            selectedIndex = null
                                        }
                                        return@detectDragGestures
                                    }

                                    if (tool == AnnotationTool.NUMBER || tool == AnnotationTool.TEXT) return@detectDragGestures

                                    val snappedStart = if (tool == AnnotationTool.ARROW && autoConnect) {
                                        AnnotationGeometry.findNearestAnchor(raw, annotations) ?: raw
                                    } else {
                                        raw
                                    }
                                    selectedIndex = null
                                    dragStart = snappedStart
                                    freePoints.clear()
                                    freePoints.add(snappedStart)
                                    activeDraft = buildDraft(tool, dragStart, snappedStart, freePoints, activeColor, strokeDp, arrowStyle, withHalo, shapeFill, curveDirection)
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val raw = NormPoint(
                                        (change.position.x / size.width.toFloat()).coerceIn(0f, 1f),
                                        (change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                                    )
                                    if (dragMode == 1 && draggedIdx in annotations.indices && draggedOrigin != null) {
                                        val dx = raw.x - dragStart.x
                                        val dy = raw.y - dragStart.y
                                        annotations[draggedIdx] = AnnotationGeometry.translateItem(draggedOrigin!!, dx, dy)
                                        return@detectDragGestures
                                    }
                                    if (dragMode == 2 && draggedIdx in annotations.indices && draggedOrigin != null && draggedHandle != null) {
                                        val dx = raw.x - dragStart.x
                                        val dy = raw.y - dragStart.y
                                        val snap = if (draggedOrigin is AnnotationItem.Arrow && autoConnect) {
                                            AnnotationGeometry.findNearestAnchor(raw, annotations.filterIndexed { i, _ -> i != draggedIdx })
                                        } else null
                                        annotations[draggedIdx] = AnnotationGeometry.resizeItemByHandle(
                                            draggedOrigin!!,
                                            draggedHandle!!,
                                            dx,
                                            dy,
                                            raw,
                                            snap
                                        )
                                        return@detectDragGestures
                                    }
                                    if (tool == AnnotationTool.SELECT || tool == AnnotationTool.NUMBER || tool == AnnotationTool.TEXT) return@detectDragGestures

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
                                    if (dragMode == 0) {
                                        activeDraft?.let { finished ->
                                            annotations.add(finished)
                                            selectedIndex = annotations.lastIndex
                                            redoStack.clear()
                                        }
                                        activeDraft = null
                                    } else {
                                        redoStack.clear()
                                    }
                                    dragMode = 0
                                },
                                onDragCancel = {
                                    activeDraft = null
                                    dragMode = 0
                                }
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
                                    center = Offset(pt.x * size.width, pt.y * size.height)
                                )
                            }
                        }

                        // Highlight selected element with dashed frame & draggable white/violet handles
                        val selIdx = validSelectedIndex()
                        if (selIdx != null) {
                            val selItem = annotations[selIdx]
                            val b = AnnotationGeometry.getItemBounds(selItem)
                            val pad = 6.dp.toPx()
                            val bx = (b.left * size.width - pad).coerceAtLeast(0f)
                            val by = (b.top * size.height - pad).coerceAtLeast(0f)
                            val bw = ((b.right - b.left) * size.width + pad * 2).coerceAtLeast(18f)
                            val bh = ((b.bottom - b.top) * size.height + pad * 2).coerceAtLeast(18f)
                            drawRect(
                                color = Color(0xFFA78BFA),
                                topLeft = Offset(bx, by),
                                size = Size(bw, bh),
                                style = Stroke(
                                    width = 2.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                                )
                            )
                            AnnotationGeometry.getItemHandles(selItem).forEach { h ->
                                val c = Offset(h.point.x * size.width, h.point.y * size.height)
                                drawCircle(color = Color(0xFF7C3AED), radius = 8.dp.toPx(), center = c)
                                drawCircle(color = Color.White, radius = 5.5.dp.toPx(), center = c)
                            }
                        }
                    }

                    if (ocrScanning) {
                        OcrScanningBeamOverlay()
                    }
                }
            }

            // Bottom floating bar inside canvas stage:
            // Left: Strategic Thumb-Reachable Undo / Redo / Clear pill
            // Right: Contextual Element Actions (Edit / Duplicate / Front / Delete) when an element is selected
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Strategic Thumb Undo / Redo Pill
                Surface(
                    color = gcp.spec.surface.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(999.dp),
                    tonalElevation = 6.dp,
                    modifier = Modifier.border(1.dp, gcp.spec.border, RoundedCornerShape(999.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { undoAction() },
                            enabled = annotations.isNotEmpty(),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.Undo,
                                contentDescription = "Desfazer",
                                tint = if (annotations.isNotEmpty()) gcp.spec.textPrimary else gcp.spec.textSecondary.copy(alpha = 0.35f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { redoAction() },
                            enabled = redoStack.isNotEmpty(),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.Redo,
                                contentDescription = "Refazer",
                                tint = if (redoStack.isNotEmpty()) gcp.spec.textPrimary else gcp.spec.textSecondary.copy(alpha = 0.35f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        if (annotations.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    annotations.clear()
                                    redoStack.clear()
                                    selectedIndex = null
                                    nextNumber = 1
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Limpar tudo",
                                    tint = gcp.spec.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Selected Element Quick Actions Pill (Edit / Duplicate / Bring to Front / Delete)
                val selIdx = validSelectedIndex()
                if (selIdx != null) {
                    val selItem = annotations[selIdx]
                    Surface(
                        color = gcp.spec.surface.copy(alpha = 0.96f),
                        shape = RoundedCornerShape(999.dp),
                        tonalElevation = 6.dp,
                        modifier = Modifier.border(1.dp, gcp.spec.accent.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (selItem is AnnotationItem.TextTag) {
                                IconButton(
                                    onClick = {
                                        editingTextIndex = selIdx
                                        pendingTextPoint = selItem.position
                                        textDraft = selItem.text
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Editar texto", tint = gcp.spec.textPrimary, modifier = Modifier.size(18.dp))
                                }
                            }
                            IconButton(
                                onClick = { duplicateSelected() },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicar elemento", tint = gcp.spec.textPrimary, modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { bringSelectedToFront() },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Rounded.Layers, contentDescription = "Trazer para frente", tint = gcp.spec.textPrimary, modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { deleteSelected() },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Excluir elemento", tint = Color(0xFFFB7185), modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                }
            }
        }

        // Contextual Auto-Collapsing Sub-Options Dock — properly inset above Android navigation bar!
        Surface(
            color = gcp.spec.surface,
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, gcp.spec.border, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (showSubOptions) {
                    val activeSel = validSelectedIndex()?.let { annotations[it] }
                    val showArrowOpts = tool == AnnotationTool.ARROW || (tool == AnnotationTool.SELECT && activeSel is AnnotationItem.Arrow)
                    val showShapeOpts = tool == AnnotationTool.RECT || tool == AnnotationTool.ELLIPSE ||
                        (tool == AnnotationTool.SELECT && activeSel is AnnotationItem.Shape && activeSel.tool != AnnotationTool.LINE)

                    if (showArrowOpts) {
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
                                    onClick = {
                                        arrowStyle = st
                                        patchSelected { item -> if (item is AnnotationItem.Arrow) item.copy(style = st) else item }
                                    },
                                    label = { Text(st.label, fontSize = 11.5.sp) }
                                )
                            }
                            if (arrowStyle == ArrowStyle.CURVED) {
                                FilterChip(
                                    selected = curveDirection < 0,
                                    onClick = {
                                        curveDirection = -curveDirection
                                        patchSelected { item -> if (item is AnnotationItem.Arrow) item.copy(curveDirection = -item.curveDirection) else item }
                                    },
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
                                onClick = {
                                    withHalo = !withHalo
                                    patchSelected { item -> if (item is AnnotationItem.Arrow) item.copy(withHalo = withHalo) else item }
                                },
                                label = { Text("Borda & Sombra", fontSize = 11.5.sp) }
                            )
                        }
                    } else if (showShapeOpts) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ShapeFill.entries.forEach { sf ->
                                FilterChip(
                                    selected = shapeFill == sf,
                                    onClick = {
                                        shapeFill = sf
                                        patchSelected { item -> if (item is AnnotationItem.Shape) item.copy(fill = sf) else item }
                                    },
                                    label = { Text(sf.label, fontSize = 11.5.sp) }
                                )
                            }
                        }
                    }

                    // Fine-grained Thickness Slider (2dp..18dp)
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
                            onValueChange = { applyStroke(it) },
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
                                    .clickable { applyColor(argb) }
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
                                    .clickable { applyStroke(wVal) },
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

                // Main Annotation Tool Strip (starting with Mover/SELECT!)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val toolIcons = listOf(
                        AnnotationTool.SELECT to Icons.Rounded.OpenWith,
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
                                        showSubOptions = tItem != AnnotationTool.SELECT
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

    // Text Tag Dialog (both create new & edit existing!)
    pendingTextPoint?.let { pt ->
        val isEditing = editingTextIndex != null && editingTextIndex!! in annotations.indices
        AlertDialog(
            onDismissRequest = {
                pendingTextPoint = null
                editingTextIndex = null
            },
            title = { Text(if (isEditing) "Editar texto" else "Adicionar texto na captura") },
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
                        val clean = textDraft.trim()
                        if (clean.isNotBlank()) {
                            if (isEditing) {
                                val idx = editingTextIndex!!
                                val prev = annotations[idx]
                                if (prev is AnnotationItem.TextTag) {
                                    annotations[idx] = prev.copy(text = clean)
                                    selectedIndex = idx
                                }
                            } else {
                                annotations.add(AnnotationItem.TextTag(pt, clean, activeColor, strokeDp))
                                selectedIndex = annotations.lastIndex
                                redoStack.clear()
                            }
                        }
                        pendingTextPoint = null
                        editingTextIndex = null
                    }
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isEditing) "Salvar" else "Inserir")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingTextPoint = null
                    editingTextIndex = null
                }) { Text("Cancelar") }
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
