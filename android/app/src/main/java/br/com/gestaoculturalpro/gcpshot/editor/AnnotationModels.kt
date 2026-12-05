package br.com.gestaoculturalpro.gcpshot.editor

enum class AnnotationTool(val label: String) {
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
    SNAGIT("Snagit"),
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
        val style: ArrowStyle = ArrowStyle.SNAGIT,
        val withHalo: Boolean = true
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
     * Computes a 7-vertex Snagit-style tapered arrow polygon in pixel coordinates.
     */
    fun buildSnagitArrowPolygon(
        fromX: Float,
        fromY: Float,
        toX: Float,
        toY: Float,
        strokePx: Float
    ): List<Pair<Float, Float>> {
        val dx = toX - fromX
        val dy = toY - fromY
        val len = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
        if (len < 3f) return emptyList()

        val ux = dx / len
        val uy = dy / len
        val px = -uy
        val py = ux

        val base = strokePx.coerceAtLeast(4f)
        val headLen = minOf(len * 0.56f, maxOf(28f, base * 4.2f))
        val headHalfW = maxOf(14f, base * 2.35f)
        val neckHalfW = maxOf(4.5f, base * 0.9f)
        val tailHalfW = maxOf(2.2f, base * 0.35f)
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
        val len = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
        if (len < 3f) return emptyList()

        val ux = dx / len
        val uy = dy / len
        val px = -uy
        val py = ux

        val base = strokePx.coerceAtLeast(4f)
        val headLen = minOf(len * 0.52f, maxOf(30f, base * 4.0f))
        val headHalfW = maxOf(18f, base * 2.7f)
        val shaftHalfW = maxOf(7f, base * 1.15f)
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
}
