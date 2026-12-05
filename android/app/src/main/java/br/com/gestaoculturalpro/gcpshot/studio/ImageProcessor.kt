package br.com.gestaoculturalpro.gcpshot.studio

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.roundToInt

enum class StudioFilterPreset(val id: String, val label: String) {
    ORIGINAL("original", "Original"),
    VIVID("vivid", "Vívido"),
    CINEMA("cinema", "Cinema"),
    BW("bw", "P&B"),
    NOIR("noir", "Noir"),
    FILM("film", "Filme"),
    WARM("warm", "Quente"),
    COOL("cool", "Frio"),
    SEPIA("sepia", "Sépia"),
    RETRO("retro", "Retrô"),
    CHROME("chrome", "Cromo"),
    PASTEL("pastel", "Pastel")
}

data class FrameGradientPreset(
    val id: String,
    val label: String,
    val startColor: Int,
    val endColor: Int
)

val STUDIO_FRAME_GRADIENTS = listOf(
    FrameGradientPreset("none", "Sem moldura", Color.TRANSPARENT, Color.TRANSPARENT),
    FrameGradientPreset("obsidian", "Obsidian", Color.parseColor("#4F46E5"), Color.parseColor("#EC4899")),
    FrameGradientPreset("ocean", "Sapphire", Color.parseColor("#0284C7"), Color.parseColor("#2DD4BF")),
    FrameGradientPreset("emerald", "Emerald", Color.parseColor("#059669"), Color.parseColor("#84CC16")),
    FrameGradientPreset("sunset", "Sunset", Color.parseColor("#EA580C"), Color.parseColor("#F59E0B")),
    FrameGradientPreset("graphite", "Graphite", Color.parseColor("#1E293B"), Color.parseColor("#475569"))
)

data class StudioAdjustments(
    val exposure: Float = 0f,     // -50..50
    val contrast: Float = 1f,     // 0.6..1.5
    val saturation: Float = 1f,   // 0..1.8
    val filter: StudioFilterPreset = StudioFilterPreset.ORIGINAL,
    val frameId: String = "none",
    val framePaddingPct: Float = 0.08f,
    val cornerRadiusDp: Float = 18f,
    val rotationDeg: Int = 0,
    val flipHorizontal: Boolean = false
)

object ImageProcessor {
    fun render(source: Bitmap, adj: StudioAdjustments): Bitmap {
        // 1. Apply rotation / flip
        var working = if (adj.rotationDeg != 0 || adj.flipHorizontal) {
            val matrix = Matrix().apply {
                if (adj.flipHorizontal) postScale(-1f, 1f)
                if (adj.rotationDeg != 0) postRotate(adj.rotationDeg.toFloat())
            }
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        } else {
            source
        }

        // 2. Apply ColorMatrix (Exposure + Contrast + Saturation + Filter Preset)
        val cm = ColorMatrix()
        applyPresetMatrix(cm, adj.filter)

        if (adj.saturation != 1f) {
            val sat = ColorMatrix().apply { setSaturation(adj.saturation) }
            cm.postConcat(sat)
        }

        val c = adj.contrast
        val t = (1f - c) * 128f + adj.exposure * 1.4f
        val bc = ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, t,
                0f, c, 0f, 0f, t,
                0f, 0f, c, 0f, t,
                0f, 0f, 0f, 1f, 0f
            )
        )
        cm.postConcat(bc)

        val filtered = Bitmap.createBitmap(working.width, working.height, Bitmap.Config.ARGB_8888)
        Canvas(filtered).drawBitmap(
            working,
            0f,
            0f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { colorFilter = ColorMatrixColorFilter(cm) }
        )
        if (working !== source) working.recycle()
        working = filtered

        // 3. Apply Beautify/Moldura frame if selected
        val gradient = STUDIO_FRAME_GRADIENTS.firstOrNull { it.id == adj.frameId }
        if (gradient == null || gradient.id == "none") return working

        val pad = (minOf(working.width, working.height) * adj.framePaddingPct).roundToInt().coerceAtLeast(24)
        val outW = working.width + pad * 2
        val outH = working.height + pad * 2
        val framed = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(framed)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, outW.toFloat(), outH.toFloat(),
                gradient.startColor, gradient.endColor,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), bgPaint)

        val radius = adj.cornerRadiusDp * (outW / 540f).coerceIn(1f, 3f)
        val imgRect = RectF(pad.toFloat(), pad.toFloat(), (pad + working.width).toFloat(), (pad + working.height).toFloat())

        // Soft drop shadow
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(115, 0, 0, 0)
        }
        canvas.drawRoundRect(
            RectF(imgRect.left, imgRect.top + pad * 0.2f, imgRect.right, imgRect.bottom + pad * 0.24f),
            radius,
            radius,
            shadowPaint
        )

        val clipPath = Path().apply { addRoundRect(imgRect, radius, radius, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawBitmap(working, pad.toFloat(), pad.toFloat(), Paint(Paint.ANTI_ALIAS_FLAG))
        canvas.restore()

        working.recycle()
        return framed
    }

    private fun applyPresetMatrix(target: ColorMatrix, preset: StudioFilterPreset) {
        when (preset) {
            StudioFilterPreset.ORIGINAL -> Unit
            StudioFilterPreset.VIVID -> {
                target.setSaturation(1.38f)
            }
            StudioFilterPreset.CINEMA -> {
                target.set(
                    floatArrayOf(
                        1.08f, 0f, 0f, 0f, -8f,
                        0f, 1.02f, 0f, 0f, -4f,
                        0f, 0f, 1.12f, 0f, 8f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            StudioFilterPreset.BW -> target.setSaturation(0f)
            StudioFilterPreset.NOIR -> {
                target.setSaturation(0f)
                target.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            1.32f, 0f, 0f, 0f, -34f,
                            0f, 1.32f, 0f, 0f, -34f,
                            0f, 0f, 1.32f, 0f, -34f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            StudioFilterPreset.FILM -> {
                target.set(
                    floatArrayOf(
                        1.08f, 0.04f, 0f, 0f, 6f,
                        0f, 1.02f, 0.02f, 0f, 2f,
                        0f, 0f, 0.92f, 0f, 8f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            StudioFilterPreset.WARM -> {
                target.set(
                    floatArrayOf(
                        1.14f, 0f, 0f, 0f, 8f,
                        0f, 1.04f, 0f, 0f, 4f,
                        0f, 0f, 0.90f, 0f, -6f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            StudioFilterPreset.COOL -> {
                target.set(
                    floatArrayOf(
                        0.92f, 0f, 0f, 0f, -6f,
                        0f, 1.02f, 0f, 0f, 2f,
                        0f, 0f, 1.16f, 0f, 10f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            StudioFilterPreset.SEPIA -> {
                target.set(
                    floatArrayOf(
                        0.393f, 0.769f, 0.189f, 0f, 0f,
                        0.349f, 0.686f, 0.168f, 0f, 0f,
                        0.272f, 0.534f, 0.131f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            StudioFilterPreset.RETRO -> {
                target.set(
                    floatArrayOf(
                        1.15f, 0.12f, 0f, 0f, 12f,
                        0.05f, 1.05f, 0f, 0f, 4f,
                        0f, 0.06f, 0.82f, 0f, 10f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            StudioFilterPreset.CHROME -> {
                target.setSaturation(1.45f)
                target.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            1.18f, 0f, 0f, 0f, -14f,
                            0f, 1.18f, 0f, 0f, -14f,
                            0f, 0f, 1.18f, 0f, -14f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            StudioFilterPreset.PASTEL -> {
                target.setSaturation(0.75f)
                target.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            0.94f, 0f, 0f, 0f, 22f,
                            0f, 0.94f, 0f, 0f, 22f,
                            0f, 0f, 0.94f, 0f, 24f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
        }
    }
}
