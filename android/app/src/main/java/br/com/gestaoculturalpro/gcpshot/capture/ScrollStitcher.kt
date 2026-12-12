package br.com.gestaoculturalpro.gcpshot.capture

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pixel-exact vertical scroll stitcher (pure Kotlin, JVM-testable).
 *
 * How it works:
 * 1. Every frame is reduced to a "row signature": full vertical resolution (one entry per screen row)
 *    with the row split into [BINS] horizontal luminance bins. Keeping every row means the scroll
 *    offset found is exact to the pixel - no rounding from downscaled analysis.
 * 2. Fixed bands (status bar, toolbars, sticky headers, bottom tabs, navigation bar) are rows that stay
 *    identical across every consecutive pair of frames. They are printed once: the header from the
 *    first frame and the footer from the last frame.
 * 3. The scroll offset between two frames is the shift that minimises the texture-weighted difference
 *    over the whole overlapping content (not a single strip), searched coarse-to-fine. When several
 *    shifts match (repeated list items), the one closest to the gesture's expected distance wins.
 * 4. The seam is not glued at the frame edge: it is placed on the row inside the overlap where both
 *    frames are pixel-identical (usually the blank line between two text lines), away from edges where
 *    shadows, scrollbars and floating buttons live.
 * 5. If two frames cannot be aligned with confidence the capture stops cleanly instead of guessing,
 *    so the result never shows repeated or missing pieces.
 */
object ScrollStitcher {
    const val BINS = 64

    /** Mean per-channel difference (0-255) above which an alignment is not trusted. */
    private const val MAX_CONFIDENT_SCORE = 12f

    /** Difference below which a row is considered unchanged between two frames. */
    private const val FIXED_ROW_THRESHOLD = 1.6f

    interface StitchFrame {
        val width: Int
        val height: Int
        fun readRow(y: Int, out: IntArray)
    }

    class RawFrame(override val width: Int, override val height: Int, val pixels: IntArray) : StitchFrame {
        override fun readRow(y: Int, out: IntArray) {
            System.arraycopy(pixels, y * width, out, 0, width)
        }
    }

    class RowSignature(val height: Int, val data: FloatArray, val texture: FloatArray) {
        fun dist(rowA: Int, other: RowSignature, rowB: Int): Float {
            val oa = rowA * BINS
            val ob = rowB * BINS
            var sum = 0f
            for (b in 0 until BINS) sum += abs(data[oa + b] - other.data[ob + b])
            return sum / BINS
        }
    }

    data class FixedBands(val fixedTop: Int, val fixedBottom: Int)

    data class DeltaResult(
        val delta: Int,
        val score: Float,
        val noMovement: Boolean,
        val confident: Boolean
    )

    data class Slice(val frameIndex: Int, val startRow: Int, val endRow: Int) {
        val rows: Int get() = endRow - startRow
    }

    private fun luma(p: Int): Int =
        (((p ushr 16) and 0xFF) * 77 + ((p ushr 8) and 0xFF) * 150 + (p and 0xFF) * 29) ushr 8

    fun signature(frame: StitchFrame): RowSignature {
        val w = frame.width
        val h = frame.height
        val row = IntArray(w)
        val data = FloatArray(h * BINS)
        val texture = FloatArray(h)
        // Ignore the outer edges: scrollbars, edge glows and rounded-corner masks live there.
        val x0 = (w * 0.04f).toInt()
        val x1 = max(x0 + BINS, (w * 0.94f).toInt()).coerceAtMost(w)
        val span = (x1 - x0).toFloat()
        val step = if (w >= 720) 2 else 1
        for (y in 0 until h) {
            frame.readRow(y, row)
            val off = y * BINS
            for (b in 0 until BINS) {
                val bs = x0 + (b * span / BINS).toInt()
                val be = max(bs + 1, x0 + ((b + 1) * span / BINS).toInt())
                var s = 0
                var c = 0
                var x = bs
                while (x < be) {
                    s += luma(row[x])
                    c++
                    x += step
                }
                data[off + b] = if (c > 0) s.toFloat() / c else 0f
            }
            var t = 0f
            for (b in 1 until BINS) t += abs(data[off + b] - data[off + b - 1])
            if (y > 0) {
                val prevOff = off - BINS
                for (b in 0 until BINS) t += abs(data[off + b] - data[prevOff + b])
            }
            texture[y] = t / BINS
        }
        return RowSignature(h, data, texture)
    }

    /** Rows identical at the top/bottom between two frames (candidate sticky header / footer). */
    fun detectFixedBands(a: RowSignature, b: RowSignature): FixedBands {
        val h = min(a.height, b.height)
        val maxTop = (h * 0.40f).toInt()
        val maxBottom = (h * 0.30f).toInt()
        var top = 0
        while (top < maxTop && a.dist(top, b, top) <= FIXED_ROW_THRESHOLD) top++
        var bottom = 0
        while (bottom < maxBottom && a.dist(h - 1 - bottom, b, h - 1 - bottom) <= FIXED_ROW_THRESHOLD) bottom++
        return FixedBands(top, bottom)
    }

    /**
     * Finds how many rows the content moved up from [prev] to [next] inside rows [top, bottom).
     * next[y] == prev[y + delta] for the overlapping content.
     */
    fun findDelta(
        prev: RowSignature,
        next: RowSignature,
        top: Int,
        bottom: Int,
        expectedDelta: Int? = null
    ): DeltaResult {
        val content = bottom - top
        if (content < 32) return DeltaResult(0, Float.POSITIVE_INFINITY, noMovement = false, confident = false)

        fun score(d: Int, rowStep: Int): Float {
            var sum = 0f
            var wsum = 0f
            var textured = 0
            var sampled = 0
            var y = top
            val end = bottom - d
            while (y < end) {
                val tex = prev.texture[y + d] + next.texture[y]
                if (tex > 4f) textured++
                sampled++
                val w = 1f + min(tex, 48f) * 0.5f
                sum += prev.dist(y + d, next, y) * w
                wsum += w
                y += rowStep
            }
            if (wsum <= 0f) return Float.POSITIVE_INFINITY
            // An overlap made only of flat background matches any shift: never trust it.
            val minTextured = max(2, min(8, sampled / 20))
            val penalty = if (textured < minTextured) 40f else 0f
            return sum / wsum + penalty
        }

        // Is there any texture at all? A completely flat viewport cannot be aligned.
        var informative = 0
        for (y in top until bottom) if (next.texture[y] > 2f) informative++

        val score0 = score(0, 2)
        if (score0 <= 1.0f || informative == 0) {
            return DeltaResult(0, score0, noMovement = true, confident = true)
        }

        val minOverlap = max(40, (content * 0.10f).toInt())
        val maxD = content - minOverlap
        if (maxD < 2) return DeltaResult(0, score0, noMovement = false, confident = false)

        // Coarse pass over every shift with sparse rows.
        val coarse = FloatArray(maxD + 1) { Float.POSITIVE_INFINITY }
        val coarseStep = if (content > 900) 4 else 2
        for (d in 1..maxD) coarse[d] = score(d, coarseStep)

        // Keep the best local minima and refine them with every row.
        val minima = (1..maxD).filter { d ->
            val c = coarse[d]
            (d == 1 || c <= coarse[d - 1]) && (d == maxD || c <= coarse[d + 1])
        }.sortedBy { coarse[it] }.take(8)

        val refined = HashMap<Int, Float>()
        for (m in minima) {
            for (d in max(1, m - 3)..min(maxD, m + 3)) {
                if (!refined.containsKey(d)) refined[d] = score(d, 1)
            }
        }
        if (refined.isEmpty()) return DeltaResult(0, score0, noMovement = false, confident = false)

        val best = refined.minByOrNull { it.value }!!
        val tolerance = max(0.5f, best.value * 0.2f)
        // Local minima that match about as well as the best one (repeated layouts).
        val candidates = refined.filter { (d, s) ->
            s <= best.value + tolerance &&
                (refined[d - 1]?.let { s <= it } ?: true) &&
                (refined[d + 1]?.let { s <= it } ?: true)
        }
        val chosen = if (expectedDelta != null && candidates.size > 1) {
            candidates.minByOrNull { abs(it.key - expectedDelta) }!!
        } else {
            best
        }
        return DeltaResult(
            delta = chosen.key,
            score = chosen.value,
            noMovement = false,
            confident = chosen.value <= MAX_CONFIDENT_SCORE
        )
    }

    private fun exactRowDiff(a: IntArray, b: IntArray, width: Int): Float {
        var sum = 0L
        var x = 0
        while (x < width) {
            val pa = a[x]
            val pb = b[x]
            sum += abs(((pa ushr 16) and 0xFF) - ((pb ushr 16) and 0xFF)) +
                abs(((pa ushr 8) and 0xFF) - ((pb ushr 8) and 0xFF)) +
                abs((pa and 0xFF) - (pb and 0xFF))
            x++
        }
        return sum.toFloat() / (width * 3)
    }

    /**
     * Picks the seam row s (in [next] coordinates). The output uses prev rows < s + delta and
     * next rows >= s. Searched in [lo, hi) preferring the centre of the overlap.
     */
    fun chooseSeam(
        prevFrame: StitchFrame,
        prevSig: RowSignature,
        nextFrame: StitchFrame,
        nextSig: RowSignature,
        delta: Int,
        lo: Int,
        hi: Int
    ): Int {
        if (hi <= lo) return lo
        val len = hi - lo
        val centre = lo + len / 2f
        // Rank by signature (3-row window) then confirm on real pixels.
        val ranked = (lo until hi).map { s ->
            var d = 0f
            var n = 0
            for (k in -1..1) {
                val r = s + k
                if (r in lo until hi) {
                    d += prevSig.dist(r + delta, nextSig, r)
                    n++
                }
            }
            val centrality = abs(s - centre) / len
            s to (d / max(1, n) + centrality * 0.8f)
        }.sortedBy { it.second }.take(12)

        val w = min(prevFrame.width, nextFrame.width)
        val ra = IntArray(prevFrame.width)
        val rb = IntArray(nextFrame.width)
        var bestS = ranked.first().first
        var bestV = Float.POSITIVE_INFINITY
        for ((s, _) in ranked) {
            var v = 0f
            var n = 0
            for (k in -1..1) {
                val r = s + k
                if (r in lo until hi) {
                    prevFrame.readRow(r + delta, ra)
                    nextFrame.readRow(r, rb)
                    v += exactRowDiff(ra, rb, w)
                    n++
                }
            }
            val total = v / max(1, n) + abs(s - centre) / len * 0.5f
            if (total < bestV) {
                bestV = total
                bestS = s
            }
        }
        return bestS
    }

    /**
     * Incremental planner: feed frames in capture order. It keeps only signatures and returns the
     * finished slice of the previous frame as soon as it is known, so callers can crop and release
     * full-size bitmaps immediately (low memory on phones).
     */
    class Planner(private val maxOutputHeight: Int = 20000) {
        sealed class Offer {
            /** First frame stored. */
            object First : Offer()

            /** Frame accepted; [finished] is the final slice of the previous frame. */
            data class Accepted(val finished: Slice, val delta: Int) : Offer()

            /** Content did not move: end of the page. The offered frame is not used. */
            object NoMovement : Offer()

            /** Frames could not be aligned with confidence (or height limit). Stop and finish. */
            data class Rejected(val reason: String) : Offer()
        }

        private var prevFrame: StitchFrame? = null
        private var prevSig: RowSignature? = null
        private var prevIndex = -1
        private var prevStart = 0
        private var fixedTop = -1
        private var fixedBottom = -1
        private var emitted = 0
        private var frameCount = 0

        val acceptedFrames: Int get() = frameCount

        fun offer(frame: StitchFrame, expectedDelta: Int? = null): Offer {
            val sig = signature(frame)
            val pFrame = prevFrame
            val pSig = prevSig
            if (pFrame == null || pSig == null) {
                prevFrame = frame
                prevSig = sig
                prevIndex = 0
                prevStart = 0
                frameCount = 1
                return Offer.First
            }
            if (frame.width != pFrame.width || frame.height != pFrame.height) {
                return Offer.Rejected("Tamanho de quadro diferente (rotação de tela?)")
            }
            val h = frame.height
            val bands = detectFixedBands(pSig, sig)
            fixedTop = if (fixedTop < 0) bands.fixedTop else min(fixedTop, bands.fixedTop)
            fixedBottom = if (fixedBottom < 0) bands.fixedBottom else min(fixedBottom, bands.fixedBottom)
            val top = fixedTop
            val bottom = max(top + 32, h - fixedBottom)

            val result = findDelta(pSig, sig, top, bottom, expectedDelta)
            if (result.noMovement) return Offer.NoMovement
            if (!result.confident) return Offer.Rejected("Não foi possível alinhar os quadros com precisão")
            val d = result.delta

            val lo = max(top, prevStart - d + 1)
            val hi = bottom - d
            if (hi - lo < 1) return Offer.NoMovement
            val overlap = hi - lo
            val cLo = lo + (overlap * 0.2f).toInt()
            val cHi = max(cLo + 1, hi - (overlap * 0.2f).toInt())
            val seam = chooseSeam(pFrame, pSig, frame, sig, d, cLo, cHi)

            val finished = Slice(prevIndex, prevStart, seam + d)
            // Keep room for the remainder of this frame (the footer included).
            if (emitted + finished.rows + (h - seam) > maxOutputHeight) {
                return Offer.Rejected("Limite de altura atingido")
            }
            emitted += finished.rows
            prevFrame = frame
            prevSig = sig
            prevIndex += 1
            prevStart = seam
            frameCount += 1
            return Offer.Accepted(finished, d)
        }

        /** Final slice of the last accepted frame (includes the sticky footer once). */
        fun finish(): Slice? {
            val f = prevFrame ?: return null
            return Slice(prevIndex, prevStart, f.height)
        }
    }

    /** Convenience for tests and small batches: stitch a list of frames in memory. */
    fun stitchRawFrames(
        frames: List<RawFrame>,
        expectedDelta: Int? = null,
        maxOutputHeight: Int = 20000
    ): RawFrame {
        require(frames.isNotEmpty()) { "At least one frame required" }
        if (frames.size == 1) return frames.first()
        val planner = Planner(maxOutputHeight)
        val slices = mutableListOf<Slice>()
        loop@ for (f in frames) {
            when (val o = planner.offer(f, expectedDelta)) {
                is Planner.Offer.Accepted -> slices.add(o.finished)
                is Planner.Offer.First -> Unit
                is Planner.Offer.NoMovement, is Planner.Offer.Rejected -> break@loop
            }
        }
        planner.finish()?.let { slices.add(it) }
        val width = frames.first().width
        val total = slices.sumOf { it.rows }
        val out = IntArray(width * total)
        var dst = 0
        for (s in slices) {
            val src = frames[s.frameIndex]
            System.arraycopy(src.pixels, s.startRow * width, out, dst * width, s.rows * width)
            dst += s.rows
        }
        return RawFrame(width, total, out)
    }
}
