package br.com.gestaoculturalpro.gcpshot.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

object AnnotationRenderer {
    /**
     * Renders all annotations cleanly onto a full-resolution copy of [source] for saving/sharing/PDF.
     */
    fun bakeAnnotations(source: Bitmap, items: List<AnnotationItem>): Bitmap {
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val scale = (min(out.width, out.height) / 420f).coerceIn(1f, 4f)
        drawAll(canvas, source, out.width.toFloat(), out.height.toFloat(), scale, items)
        return out
    }

    fun drawAll(
        canvas: Canvas,
        sourceBitmap: Bitmap?,
        width: Float,
        height: Float,
        strokeScale: Float,
        items: List<AnnotationItem>
    ) {
        for (item in items) {
            drawItem(canvas, sourceBitmap, width, height, strokeScale, item)
        }
    }

    private fun drawItem(
        canvas: Canvas,
        sourceBitmap: Bitmap?,
        w: Float,
        h: Float,
        scale: Float,
        item: AnnotationItem
    ) {
        when (item) {
            is AnnotationItem.Freehand -> {
                if (item.points.size < 2) return
                val path = Path().apply {
                    val p0 = item.points.first()
                    moveTo(p0.x * w, p0.y * h)
                    for (i in 1 until item.points.size) {
                        val prev = item.points[i - 1]
                        val curr = item.points[i]
                        val midX = ((prev.x + curr.x) * 0.5f) * w
                        val midY = ((prev.y + curr.y) * 0.5f) * h
                        quadTo(prev.x * w, prev.y * h, midX, midY)
                    }
                    val last = item.points.last()
                    lineTo(last.x * w, last.y * h)
                }
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeCap = if (item.isHighlighter) Paint.Cap.SQUARE else Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                    strokeWidth = item.strokeDp * scale * (if (item.isHighlighter) 3.4f else 1f)
                    color = if (item.isHighlighter) {
                        Color.argb(110, Color.red(item.colorArgb), Color.green(item.colorArgb), Color.blue(item.colorArgb))
                    } else {
                        item.colorArgb
                    }
                }
                canvas.drawPath(path, paint)
            }

            is AnnotationItem.Arrow -> {
                val sx = item.start.x * w
                val sy = item.start.y * h
                val ex = item.end.x * w
                val ey = item.end.y * h
                val strokePx = item.strokeDp * scale

                if (item.style == ArrowStyle.GCP_PRO || item.style == ArrowStyle.WIDE) {
                    val pts = if (item.style == ArrowStyle.GCP_PRO) {
                        AnnotationGeometry.buildGcpProArrowPolygon(sx, sy, ex, ey, strokePx)
                    } else {
                        AnnotationGeometry.buildWideArrowPolygon(sx, sy, ex, ey, strokePx)
                    }
                    if (pts.isEmpty()) return
                    val path = Path().apply {
                        moveTo(pts[0].first, pts[0].second)
                        for (i in 1 until pts.size) lineTo(pts[i].first, pts[i].second)
                        close()
                    }
                    if (item.withHalo) {
                        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            style = Paint.Style.FILL
                            color = Color.argb(85, 0, 0, 0)
                        }
                        canvas.save()
                        canvas.translate(0f, 3f * scale)
                        canvas.drawPath(path, shadowPaint)
                        canvas.restore()

                        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            style = Paint.Style.STROKE
                            strokeWidth = max(3f, strokePx * 0.55f)
                            strokeJoin = Paint.Join.ROUND
                            color = Color.WHITE
                        }
                        canvas.drawPath(path, haloPaint)
                    }
                    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.FILL
                        color = item.colorArgb
                    }
                    canvas.drawPath(path, fillPaint)
                } else if (item.style == ArrowStyle.CURVED || item.style == ArrowStyle.MIND_MAP || item.style == ArrowStyle.ELBOW) {
                    val dx = ex - sx
                    val dy = ey - sy
                    val len = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
                    val headLen = max(24f, strokePx * 4.0f)
                    val path = Path().apply { moveTo(sx, sy) }
                    val endAngle: Double

                    when (item.style) {
                        ArrowStyle.CURVED -> {
                            val midX = (sx + ex) * 0.5f
                            val midY = (sy + ey) * 0.5f
                            val dir = if (item.curveDirection >= 0) 1f else -1f
                            val offset = max(26f, len * 0.28f)
                            val cx = midX + (-dy / len) * offset * dir
                            val cy = midY + (dx / len) * offset * dir
                            path.quadTo(cx, cy, ex, ey)
                            endAngle = atan2((ey - cy).toDouble(), (ex - cx).toDouble())
                        }
                        ArrowStyle.MIND_MAP -> {
                            val horiz = kotlin.math.abs(dx) >= kotlin.math.abs(dy)
                            val tension = (len * 0.45f).coerceIn(36f, 240f)
                            val cp1x = if (horiz) sx + kotlin.math.sign(dx) * tension else sx
                            val cp1y = if (horiz) sy else sy + kotlin.math.sign(dy) * tension
                            val cp2x = if (horiz) ex - kotlin.math.sign(dx) * tension else ex
                            val cp2y = if (horiz) ey else ey - kotlin.math.sign(dy) * tension
                            path.cubicTo(cp1x, cp1y, cp2x, cp2y, ex, ey)
                            endAngle = atan2((ey - cp2y).toDouble(), (ex - cp2x).toDouble())
                        }
                        else -> {
                            val horiz = kotlin.math.abs(dx) >= kotlin.math.abs(dy)
                            val midX = (sx + ex) * 0.5f
                            val midY = (sy + ey) * 0.5f
                            if (horiz) {
                                path.lineTo(midX, sy)
                                path.lineTo(midX, ey)
                                path.lineTo(ex, ey)
                                endAngle = atan2(0.0, (ex - midX).toDouble())
                            } else {
                                path.lineTo(sx, midY)
                                path.lineTo(ex, midY)
                                path.lineTo(ex, ey)
                                endAngle = atan2((ey - midY).toDouble(), 0.0)
                            }
                        }
                    }

                    if (item.withHalo) {
                        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            style = Paint.Style.STROKE
                            strokeCap = Paint.Cap.ROUND
                            strokeJoin = Paint.Join.ROUND
                            strokeWidth = strokePx + 3.2f * scale
                            color = Color.WHITE
                        }
                        canvas.drawPath(path, haloPaint)
                    }
                    val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                        strokeWidth = strokePx
                        color = item.colorArgb
                    }
                    canvas.drawPath(path, linePaint)
                    drawArrowHead(canvas, ex, ey, endAngle, headLen, ArrowStyle.CLASSIC, item.colorArgb, strokePx)
                } else {
                    val angle = atan2((ey - sy).toDouble(), (ex - sx).toDouble())
                    val headLen = max(24f, strokePx * 4.0f)
                    val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                        strokeWidth = strokePx
                        color = item.colorArgb
                    }
                    canvas.drawLine(sx, sy, ex, ey, linePaint)
                    drawArrowHead(canvas, ex, ey, angle, headLen, item.style, item.colorArgb, strokePx)
                    if (item.style == ArrowStyle.DOUBLE) {
                        drawArrowHead(canvas, sx, sy, angle + Math.PI, headLen, ArrowStyle.CLASSIC, item.colorArgb, strokePx)
                    }
                }
            }

            is AnnotationItem.Shape -> {
                val left = min(item.start.x, item.end.x) * w
                val top = min(item.start.y, item.end.y) * h
                val right = max(item.start.x, item.end.x) * w
                val bottom = max(item.start.y, item.end.y) * h
                val rect = RectF(left, top, right, bottom)
                val strokePx = item.strokeDp * scale

                if (item.tool == AnnotationTool.LINE) {
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeCap = Paint.Cap.ROUND
                        strokeWidth = strokePx
                        color = item.colorArgb
                    }
                    canvas.drawLine(item.start.x * w, item.start.y * h, item.end.x * w, item.end.y * h, paint)
                    return
                }

                if (item.fill != ShapeFill.NONE) {
                    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.FILL
                        color = if (item.fill == ShapeFill.TINTED) {
                            Color.argb(66, Color.red(item.colorArgb), Color.green(item.colorArgb), Color.blue(item.colorArgb))
                        } else {
                            item.colorArgb
                        }
                    }
                    if (item.tool == AnnotationTool.ELLIPSE) {
                        canvas.drawOval(rect, fillPaint)
                    } else {
                        canvas.drawRoundRect(rect, 10f * scale, 10f * scale, fillPaint)
                    }
                }

                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = strokePx
                    color = item.colorArgb
                }
                if (item.tool == AnnotationTool.ELLIPSE) {
                    canvas.drawOval(rect, strokePaint)
                } else {
                    canvas.drawRoundRect(rect, 10f * scale, 10f * scale, strokePaint)
                }
            }

            is AnnotationItem.NumberBadge -> {
                val cx = item.center.x * w
                val cy = item.center.y * h
                val radius = max(18f, item.strokeDp * 3.8f) * scale

                val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(90, 0, 0, 0)
                    style = Paint.Style.FILL
                }
                canvas.drawCircle(cx, cy + 2.5f * scale, radius + 2f * scale, shadow)

                val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    style = Paint.Style.FILL
                }
                canvas.drawCircle(cx, cy, radius + 2.5f * scale, halo)

                val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = item.colorArgb
                    style = Paint.Style.FILL
                }
                canvas.drawCircle(cx, cy, radius, fill)

                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.DEFAULT_BOLD
                    textSize = radius * 1.15f
                }
                val fm = textPaint.fontMetrics
                val baseline = cy - (fm.ascent + fm.descent) * 0.5f
                canvas.drawText(item.number.toString(), cx, baseline, textPaint)
            }

            is AnnotationItem.PixelateBox -> {
                val left = min(item.start.x, item.end.x) * w
                val top = min(item.start.y, item.end.y) * h
                val right = max(item.start.x, item.end.x) * w
                val bottom = max(item.start.y, item.end.y) * h
                val bw = (right - left).toInt().coerceAtLeast(1)
                val bh = (bottom - top).toInt().coerceAtLeast(1)

                if (sourceBitmap != null) {
                    val sx = (min(item.start.x, item.end.x) * sourceBitmap.width).toInt().coerceIn(0, sourceBitmap.width - 1)
                    val sy = (min(item.start.y, item.end.y) * sourceBitmap.height).toInt().coerceIn(0, sourceBitmap.height - 1)
                    val sw = ((max(item.start.x, item.end.x) - min(item.start.x, item.end.x)) * sourceBitmap.width).toInt().coerceIn(1, sourceBitmap.width - sx)
                    val sh = ((max(item.start.y, item.end.y) - min(item.start.y, item.end.y)) * sourceBitmap.height).toInt().coerceIn(1, sourceBitmap.height - sy)
                    val cell = item.blockSize.coerceIn(8, 36)
                    val tinyW = (sw / cell).coerceAtLeast(2)
                    val tinyH = (sh / cell).coerceAtLeast(2)
                    val crop = Bitmap.createBitmap(sourceBitmap, sx, sy, sw, sh)
                    val tiny = Bitmap.createScaledBitmap(crop, tinyW, tinyH, false)
                    val paint = Paint().apply { isFilterBitmap = false }
                    canvas.drawBitmap(
                        tiny,
                        Rect(0, 0, tiny.width, tiny.height),
                        RectF(left, top, right, bottom),
                        paint
                    )
                    crop.recycle()
                    tiny.recycle()
                } else {
                    val fallback = Paint().apply { color = Color.argb(215, 22, 24, 38) }
                    canvas.drawRect(left, top, right, bottom, fallback)
                }
            }

            is AnnotationItem.TextTag -> {
                val tx = item.position.x * w
                val ty = item.position.y * h
                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = max(16f, item.strokeDp * 4.2f) * scale
                    typeface = Typeface.DEFAULT_BOLD
                    color = if (item.pillBackground) Color.WHITE else item.colorArgb
                }
                val padX = 12f * scale
                val padY = 8f * scale
                val textW = textPaint.measureText(item.text)
                val fm = textPaint.fontMetrics
                val textH = fm.descent - fm.ascent

                if (item.pillBackground) {
                    val box = RectF(
                        tx - padX,
                        ty - textH * 0.5f - padY,
                        tx + textW + padX,
                        ty + textH * 0.5f + padY
                    )
                    val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = item.colorArgb
                        style = Paint.Style.FILL
                    }
                    canvas.drawRoundRect(box, 10f * scale, 10f * scale, bg)
                    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.WHITE
                        style = Paint.Style.STROKE
                        strokeWidth = 2f * scale
                    }
                    canvas.drawRoundRect(box, 10f * scale, 10f * scale, border)
                }
                val baseline = ty - (fm.ascent + fm.descent) * 0.5f
                canvas.drawText(item.text, tx, baseline, textPaint)
            }
        }
    }

    private fun drawArrowHead(
        canvas: Canvas,
        tipX: Float,
        tipY: Float,
        angle: Double,
        headLen: Float,
        style: ArrowStyle,
        colorArgb: Int,
        strokePx: Float
    ) {
        if (style == ArrowStyle.OPEN) {
            val spread = Math.PI / 5.5
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeWidth = strokePx
                color = colorArgb
            }
            canvas.drawLine(
                (tipX - headLen * cos(angle - spread)).toFloat(),
                (tipY - headLen * sin(angle - spread)).toFloat(),
                tipX,
                tipY,
                paint
            )
            canvas.drawLine(
                (tipX - headLen * cos(angle + spread)).toFloat(),
                (tipY - headLen * sin(angle + spread)).toFloat(),
                tipX,
                tipY,
                paint
            )
            return
        }

        val spread = if (style == ArrowStyle.STEALTH) Math.PI / 8.0 else Math.PI / 6.2
        val notch = if (style == ArrowStyle.STEALTH) 0.62f else 0.78f
        val path = Path().apply {
            moveTo(tipX, tipY)
            lineTo((tipX - headLen * cos(angle - spread)).toFloat(), (tipY - headLen * sin(angle - spread)).toFloat())
            lineTo((tipX - headLen * notch * cos(angle)).toFloat(), (tipY - headLen * notch * sin(angle)).toFloat())
            lineTo((tipX - headLen * cos(angle + spread)).toFloat(), (tipY - headLen * sin(angle + spread)).toFloat())
            close()
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.FILL
            color = colorArgb
        }
        canvas.drawPath(path, paint)
    }
}
