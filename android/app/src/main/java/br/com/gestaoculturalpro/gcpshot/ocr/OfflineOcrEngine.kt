package br.com.gestaoculturalpro.gcpshot.ocr

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

data class OcrWordBox(
    val text: String,
    val bounds: Rect
)

data class OcrDocumentResult(
    val text: String,
    val words: List<OcrWordBox>,
    val durationMs: Long
)

object OfflineOcrEngine {
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    /**
     * Runs 100% offline on-device ML Kit Latin OCR (PT-BR, EN, ES).
     */
    suspend fun recognize(bitmap: Bitmap): OcrDocumentResult = withContext(Dispatchers.Default) {
        val started = System.currentTimeMillis()
        val image = InputImage.fromBitmap(bitmap, 0)
        val visionText = recognizer.process(image).await()
        val words = buildList {
            for (block in visionText.textBlocks) {
                for (line in block.lines) {
                    for (element in line.elements) {
                        val rect = element.boundingBox
                        val text = element.text.trim()
                        if (rect != null && text.isNotEmpty()) {
                            add(OcrWordBox(text = text, bounds = rect))
                        }
                    }
                }
            }
        }
        val cleaned = cleanText(visionText.text, joinLines = false)
        OcrDocumentResult(
            text = cleaned,
            words = words,
            durationMs = max(1L, System.currentTimeMillis() - started)
        )
    }

    fun cleanText(raw: String, joinLines: Boolean): String {
        val normalized = raw
            .replace("\r\n", "\n")
            .replace(Regex("[ \t]+\n"), "\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
        if (!joinLines) return normalized
        return normalized
            .split(Regex("\n{2,}"))
            .map { it.replace(Regex("\n+"), " ").replace(Regex("\\s{2,}"), " ").trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n\n")
    }

    fun copyTextToClipboard(context: Context, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("GCPShot OCR", text))
    }

    /**
     * Exports a Searchable PDF whose visual appearance is 100% identical to the bitmap,
     * with an invisible selectable OCR text layer positioned over each recognized word box.
     */
    suspend fun exportSearchablePdf(bitmap: Bitmap, targetFile: File): OcrDocumentResult = withContext(Dispatchers.IO) {
        val ocr = runCatching { recognize(bitmap) }.getOrElse {
            OcrDocumentResult(text = "", words = emptyList(), durationMs = 0L)
        }

        val pageWidth = bitmap.width.coerceAtLeast(1)
        val pageHeight = bitmap.height.coerceAtLeast(1)
        val pdf = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
            val page = pdf.startPage(pageInfo)
            val canvas = page.canvas

            // 1. Draw the exact capture bitmap at full resolution
            canvas.drawBitmap(bitmap, 0f, 0f, null)

            // 2. Overlay invisible searchable text positioned over exact OCR word bounding boxes
            if (ocr.words.isNotEmpty()) {
                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(1, 0, 0, 0) // Practically invisible while preserved in PDF text stream
                    style = Paint.Style.FILL
                }
                for (word in ocr.words) {
                    val boxH = word.bounds.height().coerceAtLeast(8).toFloat()
                    textPaint.textSize = (boxH * 0.85f).coerceAtLeast(6f)
                    val measured = textPaint.measureText(word.text).coerceAtLeast(1f)
                    textPaint.textScaleX = (word.bounds.width().coerceAtLeast(4) / measured).coerceIn(0.4f, 2.5f)
                    val baseline = word.bounds.bottom - boxH * 0.14f
                    canvas.drawText(word.text, word.bounds.left.toFloat(), baseline, textPaint)
                }
            }

            pdf.finishPage(page)
            targetFile.parentFile?.mkdirs()
            FileOutputStream(targetFile).use { out -> pdf.writeTo(out) }
        } finally {
            pdf.close()
        }
        ocr
    }
}
