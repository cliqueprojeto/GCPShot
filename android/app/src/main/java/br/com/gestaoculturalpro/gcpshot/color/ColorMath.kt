package br.com.gestaoculturalpro.gcpshot.color

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

data class RgbColor(val r: Int, val g: Int, val b: Int)
data class HslColor(val h: Int, val s: Int, val l: Int)

object ColorMath {
    fun normalizeHex(input: String): String? {
        val clean = input.trim().removePrefix("#")
        val expanded = when (clean.length) {
            3 -> clean.map { "$it$it" }.joinToString("")
            6 -> clean
            else -> return null
        }
        if (!expanded.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
        return "#${expanded.uppercase()}"
    }

    fun hexToRgb(hex: String): RgbColor {
        val norm = normalizeHex(hex) ?: "#6D4AFF"
        val value = norm.substring(1).toInt(16)
        return RgbColor((value shr 16) and 0xFF, (value shr 8) and 0xFF, value and 0xFF)
    }

    fun rgbToHex(r: Int, g: Int, b: Int): String =
        "#%02X%02X%02X".format(r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))

    fun rgbToHsl(rgb: RgbColor): HslColor {
        val rf = rgb.r / 255.0
        val gf = rgb.g / 255.0
        val bf = rgb.b / 255.0
        val cMax = max(rf, max(gf, bf))
        val cMin = min(rf, min(gf, bf))
        val delta = cMax - cMin
        val l = (cMax + cMin) / 2.0
        val s = if (delta == 0.0) 0.0 else delta / (1.0 - abs(2.0 * l - 1.0))
        val h = when {
            delta == 0.0 -> 0.0
            cMax == rf -> 60.0 * (((gf - bf) / delta) % 6.0)
            cMax == gf -> 60.0 * (((bf - rf) / delta) + 2.0)
            else -> 60.0 * (((rf - gf) / delta) + 4.0)
        }
        val hueDeg = ((h % 360.0) + 360.0) % 360.0
        return HslColor(hueDeg.roundToInt() % 360, (s * 100.0).roundToInt(), (l * 100.0).roundToInt())
    }

    fun hslToHex(h: Int, s: Int, l: Int): String {
        val hf = ((h % 360) + 360) % 360
        val sf = s.coerceIn(0, 100) / 100.0
        val lf = l.coerceIn(0, 100) / 100.0
        val c = (1.0 - abs(2.0 * lf - 1.0)) * sf
        val x = c * (1.0 - abs((hf / 60.0) % 2.0 - 1.0))
        val m = lf - c / 2.0
        val (r1, g1, b1) = when {
            hf < 60 -> Triple(c, x, 0.0)
            hf < 120 -> Triple(x, c, 0.0)
            hf < 180 -> Triple(0.0, c, x)
            hf < 240 -> Triple(0.0, x, c)
            hf < 300 -> Triple(x, 0.0, c)
            else -> Triple(c, 0.0, x)
        }
        return rgbToHex(
            ((r1 + m) * 255.0).roundToInt(),
            ((g1 + m) * 255.0).roundToInt(),
            ((b1 + m) * 255.0).roundToInt()
        )
    }

    fun relativeLuminance(hex: String): Double {
        val rgb = hexToRgb(hex)
        fun channel(v: Int): Double {
            val s = v / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(rgb.r) + 0.7152 * channel(rgb.g) + 0.0722 * channel(rgb.b)
    }

    fun contrastRatio(hexA: String, hexB: String): Double {
        val l1 = relativeLuminance(hexA)
        val l2 = relativeLuminance(hexB)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    fun generateHarmony(hex: String, kind: String): List<String> {
        val hsl = rgbToHsl(hexToRgb(hex))
        return when (kind) {
            "complementary" -> listOf(
                hex,
                hslToHex(hsl.h, hsl.s, (hsl.l + 18).coerceAtMost(92)),
                hslToHex(hsl.h + 180, hsl.s, hsl.l),
                hslToHex(hsl.h + 180, hsl.s, (hsl.l - 16).coerceAtLeast(14)),
                hslToHex(hsl.h, (hsl.s - 25).coerceAtLeast(10), 22)
            )
            "triadic" -> listOf(
                hex,
                hslToHex(hsl.h + 120, hsl.s, hsl.l),
                hslToHex(hsl.h + 240, hsl.s, hsl.l),
                hslToHex(hsl.h + 120, hsl.s, (hsl.l + 16).coerceAtMost(90)),
                hslToHex(hsl.h + 240, hsl.s, (hsl.l - 16).coerceAtLeast(16))
            )
            else -> listOf(
                hslToHex(hsl.h - 32, hsl.s, hsl.l),
                hslToHex(hsl.h - 16, hsl.s, hsl.l),
                hex,
                hslToHex(hsl.h + 16, hsl.s, hsl.l),
                hslToHex(hsl.h + 32, hsl.s, hsl.l)
            )
        }
    }

    fun exportCss(name: String, colors: List<String>): String = buildString {
        val slug = name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "gcpshot" }
        appendLine("/* Paleta $name — GCPShot */")
        appendLine(":root {")
        colors.forEachIndexed { idx, hex ->
            appendLine("  --$slug-${idx + 1}: $hex;")
        }
        appendLine("}")
    }
}
