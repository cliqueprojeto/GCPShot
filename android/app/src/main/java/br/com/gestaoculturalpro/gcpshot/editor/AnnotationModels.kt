package br.com.gestaoculturalpro.gcpshot.editor

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

enum class AnnotationTool(val label: String) {
    SELECT("Mover"),
    ARROW("Seta"),
    PEN("Caneta"),
    HIGHLIGHTER("Marca-texto"),
    RECT("Retângulo"),
    ELLIPSE("Elipse"),
    LINE("Linha"),
    NUMBER("Número"),
    PIXELATE("Ocultar"),
    TEXT("Texto")
}

enum class ArrowStyle(val label: String) {
    GCP_PRO("GCP Pro"),
    CURVED("Curva"),
    MIND_MAP("Mapa Mental"),
    ELBOW("Conector"),
    CLASSIC("Clássica"),
    STEALTH("Stealth"),
    WIDE("Bloco"),
    DOUBLE("Dupla"),
    OPEN("Aberta")
}

enum class ShapeFill(val label: String) {
    NONE("Contorno"),
    TINTED("Translúcido"),
    SOLID("Sólido")
}

data class NormPoint(val x: Float, val y: Float)

data class NormBounds(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = max(0.01f, right - left)
    val height: Float get() = max(0.01f, bottom - top)
}

enum class ElementHandleId { FROM, TO, NW, NE, SW, SE, SCALE }

data class ElementHandle(val id: ElementHandleId, val point: NormPoint)

sealed class AnnotationItem {
    abstract val colorArgb: Int
    abstract val strokeDp: Float

    data class Freehand(
        val points: List<NormPoint>,
        override val colorArgb: Int,
        override val strokeDp: Float,
        val isHighlighter: Boolean = false
    ) : AnnotationItem()

    data class Arrow(
        val start: NormPoint,
        val end: NormPoint,
        override val colorArgb: Int,
        override val strokeDp: Float,
        val style: ArrowStyle = ArrowStyle.GCP_PRO,
        val withHalo: Boolean = true,
        val curveDirection: Int = 1
    ) : AnnotationItem()

    data class Shape(
        val tool: AnnotationTool,
        val start: NormPoint,
        val end: NormPoint,
        override val colorArgb: Int,
        override val strokeDp: Float,
        val fill: ShapeFill = ShapeFill.NONE
    ) : AnnotationItem()

    data class NumberBadge(
        val center: NormPoint,
        val number: Int,
        override val colorArgb: Int,
        override val strokeDp: Float
    ) : AnnotationItem()

    data class PixelateBox(
        val start: NormPoint,
        val end: NormPoint,
        val blockSize: Int = 18,
        override val colorArgb: Int = 0xFFFFFFFF.toInt(),
        override val strokeDp: Float = 2f
    ) : AnnotationItem()

    data class TextTag(
        val position: NormPoint,
        val text: String,
        override val colorArgb: Int,
        override val strokeDp: Float,
        val pillBackground: Boolean = true
    ) : AnnotationItem()
}

object AnnotationGeometry {
    /**
     * Computes a 7-vertex GCP Pro tapered arrow polygon in pixel coordinates.
     */
    fun buildGcpProArrowPolygon(
        fromX: Float,
        fromY: Float,
        toX: Float,
        toY: Float,
        strokePx: Float
    ): List<Pair<Float, Float>> {
        val dx = toX - fromX
        val dy = toY - fromY
        val len = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        if (len < 3f) return emptyList()

        val ux = dx / len
        val uy = dy / len
        val px = -uy
        val py = ux

        val base = strokePx.coerceAtLeast(3f)
        val headLen = minOf(len * 0.56f, maxOf(26f, base * 4.2f))
        val headHalfW = maxOf(13f, base * 2.35f)
        val neckHalfW = maxOf(4.2f, base * 0.9f)
        val tailHalfW = maxOf(2.0f, base * 0.35f)
        val neckBack = headLen * 0.84f

        val neckX = toX - ux * neckBack
        val neckY = toY - uy * neckBack
        val wingX = toX - ux * headLen
        val wingY = toY - uy * headLen

        return listOf(
            (fromX + px * tailHalfW) to (fromY + py * tailHalfW),
            (neckX + px * neckHalfW) to (neckY + py * neckHalfW),
            (wingX + px * headHalfW) to (wingY + py * headHalfW),
            toX to toY,
            (wingX - px * headHalfW) to (wingY - py * headHalfW),
            (neckX - px * neckHalfW) to (neckY - py * neckHalfW),
            (fromX - px * tailHalfW) to (fromY - py * tailHalfW)
        )
    }

    /**
     * Computes a 7-vertex Wide/Block presentation arrow polygon.
     */
    fun buildWideArrowPolygon(
        fromX: Float,
        fromY: Float,
        toX: Float,
        toY: Float,
        strokePx: Float
    ): List<Pair<Float, Float>> {
        val dx = toX - fromX
        val dy = toY - fromY
        val len = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        if (len < 3f) return emptyList()

        val ux = dx / len
        val uy = dy / len
        val px = -uy
        val py = ux

        val base = strokePx.coerceAtLeast(3f)
        val headLen = minOf(len * 0.52f, maxOf(28f, base * 4.0f))
        val headHalfW = maxOf(17f, base * 2.7f)
        val shaftHalfW = maxOf(6.5f, base * 1.15f)
        val neckX = toX - ux * headLen
        val neckY = toY - uy * headLen

        return listOf(
            (fromX + px * shaftHalfW) to (fromY + py * shaftHalfW),
            (neckX + px * shaftHalfW) to (neckY + py * shaftHalfW),
            (neckX + px * headHalfW) to (neckY + py * headHalfW),
            toX to toY,
            (neckX - px * headHalfW) to (neckY - py * headHalfW),
            (neckX - px * shaftHalfW) to (neckY - py * shaftHalfW),
            (fromX - px * shaftHalfW) to (fromY - py * shaftHalfW)
        )
    }

    private fun pointToSegmentDist(p: NormPoint, a: NormPoint, b: NormPoint): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-6f) return hypot((p.x - a.x).toDouble(), (p.y - a.y).toDouble()).toFloat()
        val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq).coerceIn(0f, 1f)
        return hypot((p.x - (a.x + t * dx)).toDouble(), (p.y - (a.y + t * dy)).toDouble()).toFloat()
    }

    fun getItemBounds(item: AnnotationItem): NormBounds = when (item) {
        is AnnotationItem.Freehand -> {
            if (item.points.isEmpty()) NormBounds(0f, 0f, 0.05f, 0.05f)
            else {
                var minX = 1f
                var minY = 1f
                var maxX = 0f
                var maxY = 0f
                item.points.forEach {
                    if (it.x < minX) minX = it.x
                    if (it.y < minY) minY = it.y
                    if (it.x > maxX) maxX = it.x
                    if (it.y > maxY) maxY = it.y
                }
                NormBounds(
                    (minX - 0.015f).coerceIn(0f, 1f),
                    (minY - 0.015f).coerceIn(0f, 1f),
                    (maxX + 0.015f).coerceIn(0f, 1f),
                    (maxY + 0.015f).coerceIn(0f, 1f)
                )
            }
        }
        is AnnotationItem.Arrow -> NormBounds(
            min(item.start.x, item.end.x),
            min(item.start.y, item.end.y),
            max(item.start.x, item.end.x),
            max(item.start.y, item.end.y)
        )
        is AnnotationItem.Shape -> NormBounds(
            min(item.start.x, item.end.x),
            min(item.start.y, item.end.y),
            max(item.start.x, item.end.x),
            max(item.start.y, item.end.y)
        )
        is AnnotationItem.PixelateBox -> NormBounds(
            min(item.start.x, item.end.x),
            min(item.start.y, item.end.y),
            max(item.start.x, item.end.x),
            max(item.start.y, item.end.y)
        )
        is AnnotationItem.NumberBadge -> {
            val r = (0.028f + item.strokeDp * 0.0022f).coerceIn(0.03f, 0.085f)
            NormBounds(
                (item.center.x - r).coerceIn(0f, 1f),
                (item.center.y - r).coerceIn(0f, 1f),
                (item.center.x + r).coerceIn(0f, 1f),
                (item.center.y + r).coerceIn(0f, 1f)
            )
        }
        is AnnotationItem.TextTag -> {
            val w = (0.09f + item.text.length * (0.014f + item.strokeDp * 0.0012f)).coerceIn(0.12f, 0.72f)
            val h = (0.045f + item.strokeDp * 0.0025f).coerceIn(0.045f, 0.14f)
            NormBounds(
                (item.position.x - 0.02f).coerceIn(0f, 1f),
                (item.position.y - h).coerceIn(0f, 1f),
                (item.position.x + w).coerceIn(0f, 1f),
                (item.position.y + 0.018f).coerceIn(0f, 1f)
            )
        }
    }

    fun hitTestItem(point: NormPoint, item: AnnotationItem, tolerance: Float = 0.048f): Boolean = when (item) {
        is AnnotationItem.Freehand -> {
            if (item.points.size <= 1) {
                item.points.firstOrNull()?.let {
                    hypot((point.x - it.x).toDouble(), (point.y - it.y).toDouble()).toFloat() <= tolerance
                } ?: false
            } else {
                var hit = false
                for (i in 1 until item.points.size) {
                    if (pointToSegmentDist(point, item.points[i - 1], item.points[i]) <= tolerance) {
                        hit = true
                        break
                    }
                }
                hit
            }
        }
        is AnnotationItem.Arrow -> pointToSegmentDist(point, item.start, item.end) <= tolerance * 1.25f
        is AnnotationItem.Shape -> {
            if (item.tool == AnnotationTool.LINE) {
                pointToSegmentDist(point, item.start, item.end) <= tolerance
            } else {
                val b = getItemBounds(item)
                point.x >= b.left - 0.03f && point.x <= b.right + 0.03f &&
                    point.y >= b.top - 0.03f && point.y <= b.bottom + 0.03f
            }
        }
        else -> {
            val b = getItemBounds(item)
            point.x >= b.left - 0.03f && point.x <= b.right + 0.03f &&
                point.y >= b.top - 0.03f && point.y <= b.bottom + 0.03f
        }
    }

    fun hitTestItems(point: NormPoint, items: List<AnnotationItem>, tolerance: Float = 0.048f): Int? {
        for (i in items.lastIndex downTo 0) {
            if (hitTestItem(point, items[i], tolerance)) return i
        }
        return null
    }

    fun getItemHandles(item: AnnotationItem): List<ElementHandle> = when (item) {
        is AnnotationItem.Arrow -> listOf(
            ElementHandle(ElementHandleId.FROM, item.start),
            ElementHandle(ElementHandleId.TO, item.end)
        )
        is AnnotationItem.Shape -> if (item.tool == AnnotationTool.LINE) {
            listOf(
                ElementHandle(ElementHandleId.FROM, item.start),
                ElementHandle(ElementHandleId.TO, item.end)
            )
        } else {
            val b = getItemBounds(item)
            listOf(
                ElementHandle(ElementHandleId.NW, NormPoint(b.left, b.top)),
                ElementHandle(ElementHandleId.NE, NormPoint(b.right, b.top)),
                ElementHandle(ElementHandleId.SW, NormPoint(b.left, b.bottom)),
                ElementHandle(ElementHandleId.SE, NormPoint(b.right, b.bottom))
            )
        }
        is AnnotationItem.PixelateBox, is AnnotationItem.Freehand -> {
            val b = getItemBounds(item)
            listOf(
                ElementHandle(ElementHandleId.NW, NormPoint(b.left, b.top)),
                ElementHandle(ElementHandleId.NE, NormPoint(b.right, b.top)),
                ElementHandle(ElementHandleId.SW, NormPoint(b.left, b.bottom)),
                ElementHandle(ElementHandleId.SE, NormPoint(b.right, b.bottom))
            )
        }
        is AnnotationItem.NumberBadge, is AnnotationItem.TextTag -> {
            val b = getItemBounds(item)
            listOf(ElementHandle(ElementHandleId.SCALE, NormPoint(b.right, b.bottom)))
        }
    }

    fun hitTestHandle(point: NormPoint, item: AnnotationItem, radius: Float = 0.055f): ElementHandleId? {
        for (h in getItemHandles(item)) {
            if (hypot((point.x - h.point.x).toDouble(), (point.y - h.point.y).toDouble()).toFloat() <= radius) {
                return h.id
            }
        }
        return null
    }

    fun translateItem(item: AnnotationItem, dx: Float, dy: Float): AnnotationItem {
        fun shift(p: NormPoint) = NormPoint((p.x + dx).coerceIn(0f, 1f), (p.y + dy).coerceIn(0f, 1f))
        return when (item) {
            is AnnotationItem.Freehand -> item.copy(points = item.points.map(::shift))
            is AnnotationItem.Arrow -> item.copy(start = shift(item.start), end = shift(item.end))
            is AnnotationItem.Shape -> item.copy(start = shift(item.start), end = shift(item.end))
            is AnnotationItem.NumberBadge -> item.copy(center = shift(item.center))
            is AnnotationItem.PixelateBox -> item.copy(start = shift(item.start), end = shift(item.end))
            is AnnotationItem.TextTag -> item.copy(position = shift(item.position))
        }
    }

    fun resizeItemByHandle(
        origin: AnnotationItem,
        handle: ElementHandleId,
        dx: Float,
        dy: Float,
        pointer: NormPoint,
        snappedAnchor: NormPoint? = null
    ): AnnotationItem = when (origin) {
        is AnnotationItem.Arrow -> {
            val pt = snappedAnchor ?: pointer
            when (handle) {
                ElementHandleId.FROM -> origin.copy(start = pt)
                ElementHandleId.TO -> origin.copy(end = pt)
                else -> origin
            }
        }
        is AnnotationItem.Shape -> {
            if (origin.tool == AnnotationTool.LINE) {
                when (handle) {
                    ElementHandleId.FROM -> origin.copy(start = pointer)
                    ElementHandleId.TO -> origin.copy(end = pointer)
                    else -> origin
                }
            } else {
                val (s, e) = resizeBox(origin.start, origin.end, handle, dx, dy)
                origin.copy(start = s, end = e)
            }
        }
        is AnnotationItem.PixelateBox -> {
            val (s, e) = resizeBox(origin.start, origin.end, handle, dx, dy)
            origin.copy(start = s, end = e)
        }
        is AnnotationItem.Freehand -> {
            val b = getItemBounds(origin)
            val (s, e) = resizeBox(NormPoint(b.left, b.top), NormPoint(b.right, b.bottom), handle, dx, dy)
            val oldW = max(0.01f, b.right - b.left)
            val oldH = max(0.01f, b.bottom - b.top)
            val newW = max(0.02f, e.x - s.x)
            val newH = max(0.02f, e.y - s.y)
            origin.copy(
                points = origin.points.map { p ->
                    NormPoint(
                        (s.x + ((p.x - b.left) / oldW) * newW).coerceIn(0f, 1f),
                        (s.y + ((p.y - b.top) / oldH) * newH).coerceIn(0f, 1f)
                    )
                }
            )
        }
        is AnnotationItem.NumberBadge -> {
            val nextStroke = (origin.strokeDp + (dx + dy) * 26f).coerceIn(2f, 20f)
            origin.copy(strokeDp = nextStroke)
        }
        is AnnotationItem.TextTag -> {
            val nextStroke = (origin.strokeDp + (dx + dy) * 26f).coerceIn(2f, 20f)
            origin.copy(strokeDp = nextStroke)
        }
    }

    private fun resizeBox(
        start: NormPoint,
        end: NormPoint,
        handle: ElementHandleId,
        dx: Float,
        dy: Float
    ): Pair<NormPoint, NormPoint> {
        var left = min(start.x, end.x)
        var top = min(start.y, end.y)
        var right = max(start.x, end.x)
        var bottom = max(start.y, end.y)
        val minSpan = 0.03f
        if (handle == ElementHandleId.NW || handle == ElementHandleId.SW) {
            left = (left + dx).coerceIn(0f, right - minSpan)
        }
        if (handle == ElementHandleId.NE || handle == ElementHandleId.SE) {
            right = (right + dx).coerceIn(left + minSpan, 1f)
        }
        if (handle == ElementHandleId.NW || handle == ElementHandleId.NE) {
            top = (top + dy).coerceIn(0f, bottom - minSpan)
        }
        if (handle == ElementHandleId.SW || handle == ElementHandleId.SE) {
            bottom = (bottom + dy).coerceIn(top + minSpan, 1f)
        }
        return NormPoint(left, top) to NormPoint(right, bottom)
    }

    fun updateItemColor(item: AnnotationItem, colorArgb: Int): AnnotationItem = when (item) {
        is AnnotationItem.Freehand -> item.copy(colorArgb = colorArgb)
        is AnnotationItem.Arrow -> item.copy(colorArgb = colorArgb)
        is AnnotationItem.Shape -> item.copy(colorArgb = colorArgb)
        is AnnotationItem.NumberBadge -> item.copy(colorArgb = colorArgb)
        is AnnotationItem.PixelateBox -> item.copy(colorArgb = colorArgb)
        is AnnotationItem.TextTag -> item.copy(colorArgb = colorArgb)
    }

    fun updateItemStroke(item: AnnotationItem, strokeDp: Float): AnnotationItem = when (item) {
        is AnnotationItem.Freehand -> item.copy(strokeDp = strokeDp)
        is AnnotationItem.Arrow -> item.copy(strokeDp = strokeDp)
        is AnnotationItem.Shape -> item.copy(strokeDp = strokeDp)
        is AnnotationItem.NumberBadge -> item.copy(strokeDp = strokeDp)
        is AnnotationItem.PixelateBox -> item.copy(strokeDp = strokeDp)
        is AnnotationItem.TextTag -> item.copy(strokeDp = strokeDp)
    }

    /**
     * Returns normalized anchor points along borders of shapes, badges, and text tags
     * for automatic mind-map connector snapping.
     */
    fun getConnectorAnchors(items: List<AnnotationItem>): List<NormPoint> = buildList {
        for (item in items) {
            when (item) {
                is AnnotationItem.Shape -> if (item.tool == AnnotationTool.RECT || item.tool == AnnotationTool.ELLIPSE) {
                    val left = min(item.start.x, item.end.x)
                    val right = max(item.start.x, item.end.x)
                    val top = min(item.start.y, item.end.y)
                    val bottom = max(item.start.y, item.end.y)
                    val cx = (left + right) * 0.5f
                    val cy = (top + bottom) * 0.5f
                    add(NormPoint(cx, top))
                    add(NormPoint(right, cy))
                    add(NormPoint(cx, bottom))
                    add(NormPoint(left, cy))
                }
                is AnnotationItem.NumberBadge -> {
                    val r = 0.036f
                    add(NormPoint(item.center.x, (item.center.y - r).coerceIn(0f, 1f)))
                    add(NormPoint((item.center.x + r).coerceIn(0f, 1f), item.center.y))
                    add(NormPoint(item.center.x, (item.center.y + r).coerceIn(0f, 1f)))
                    add(NormPoint((item.center.x - r).coerceIn(0f, 1f), item.center.y))
                }
                is AnnotationItem.TextTag -> {
                    add(item.position)
                }
                else -> Unit
            }
        }
    }

    fun findNearestAnchor(point: NormPoint, items: List<AnnotationItem>, threshold: Float = 0.055f): NormPoint? {
        var best: NormPoint? = null
        var bestDist = threshold
        for (anchor in getConnectorAnchors(items)) {
            val d = hypot((anchor.x - point.x).toDouble(), (anchor.y - point.y).toDouble()).toFloat()
            if (d < bestDist) {
                bestDist = d
                best = anchor
            }
        }
        return best
    }
}
