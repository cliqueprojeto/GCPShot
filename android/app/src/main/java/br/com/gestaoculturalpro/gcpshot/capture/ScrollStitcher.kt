package br.com.gestaoculturalpro.gcpshot.capture

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure pixel-level vertical scroll stitcher for full-page Android screenshots.
 * Detects sticky headers (status bar, Chrome address bar, app toolbars) and sticky footers
 * (Android gesture nav bar, bottom tabs), finds exact vertical overlap via coarse-to-fine
 * luminance SAD correlation, and stitches frames seamlessly into one tall Bitmap.
 */
object ScrollStitcher {
    data class FixedBands(val fixedTop: Int, val fixedBottom: Int)

    data class OverlapMatch(
        val deltaY: Int,
        val diffScore: Float,
        val reachedEnd: Boolean,
        val fixedTop: Int,
        val fixedBottom: Int
    )

    data class RawFrame(val width: Int, val height: Int, val pixels: IntArray)

    private fun rowMeanDiff(
        a: IntArray,
        rowA: Int,
        b: IntArray,
        rowB: Int,
        width: Int,
        marginX: Int,
        stepX: Int
    ): Float {
        val offA = rowA * width
        val offB = rowB * width
        val xStart = marginX.coerceIn(0, width - 1)
        val xEnd = (width - marginX).coerceIn(xStart + 1, width)
        var sum = 0L
        var count = 0
        var x = xStart
        while (x < xEnd) {
            val pa = a[offA + x]
            val pb = b[offB + x]
            val dr = abs(((pa ushr 16) and 0xFF) - ((pb ushr 16) and 0xFF))
            val dg = abs(((pa ushr 8) and 0xFF) - ((pb ushr 8) and 0xFF))
            val db = abs((pa and 0xFF) - (pb and 0xFF))
            sum += (dr + dg + db)
            count += 3
            x += stepX
        }
        return if (count > 0) sum.toFloat() / count.toFloat() else 0f
    }

    fun detectFixedBands(prev: RawFrame, next: RawFrame): FixedBands {
        val width = min(prev.width, next.width)
        val height = min(prev.height, next.height)
        val marginX = (width * 0.06f).toInt()
        val stepX = max(1, width / 96)
        val maxTop = (height * 0.36f).toInt()
        val maxBottom = (height * 0.24f).toInt()
        val identicalThreshold = 3.2f

        var fixedTop = 0
        for (y in 0 until maxTop) {
            if (rowMeanDiff(prev.pixels, y, next.pixels, y, width, marginX, stepX) <= identicalThreshold) {
                fixedTop = y + 1
            } else {
                break
            }
        }

        var fixedBottom = 0
        for (offset in 0 until maxBottom) {
            val y = height - 1 - offset
            if (rowMeanDiff(prev.pixels, y, next.pixels, y, width, marginX, stepX) <= identicalThreshold) {
                fixedBottom = offset + 1
            } else {
                break
            }
        }

        return FixedBands(fixedTop, fixedBottom)
    }

    fun findVerticalOverlap(prev: RawFrame, next: RawFrame, fixed: FixedBands? = null): OverlapMatch {
        val width = min(prev.width, next.width)
        val height = min(prev.height, next.height)
        val bands = fixed ?: detectFixedBands(prev, next)
        val contentTop = bands.fixedTop
        val contentBottom = max(contentTop + 20, height - bands.fixedBottom)
        val contentHeight = contentBottom - contentTop

        val marginX = (width * 0.08f).toInt()
        val stepX = max(1, width / 84)

        // Check if viewport content did not move (bottom of page reached)
        var unchangedSum = 0f
        var unchangedCount = 0
        val checkStep = max(1, contentHeight / 24)
        var y = contentTop
        while (y < contentBottom) {
            unchangedSum += rowMeanDiff(prev.pixels, y, next.pixels, y, width, marginX, stepX)
            unchangedCount++
            y += checkStep
        }
        val zeroDiff = if (unchangedCount > 0) unchangedSum / unchangedCount else 0f
        if (zeroDiff < 2.5f) {
            return OverlapMatch(0, zeroDiff, reachedEnd = true, bands.fixedTop, bands.fixedBottom)
        }

        val stripHeight = max(24, min(80, (contentHeight * 0.16f).toInt()))
        val prevStripStart = max(contentTop, contentBottom - stripHeight - (contentHeight * 0.04f).toInt())
        val maxDelta = max(8, contentHeight - stripHeight - 2)
        val minDelta = 4
        val coarseRowStep = max(1, stripHeight / 16)

        fun evalDelta(delta: Int, coarse: Boolean): Float {
            val nextStripStart = prevStripStart - delta
            if (nextStripStart < contentTop) return Float.POSITIVE_INFINITY
            val rStep = if (coarse) coarseRowStep else max(1, stripHeight / 28)
            val xStep = if (coarse) stepX else max(1, stepX / 2)
            var sum = 0f
            var rows = 0
            var r = 0
            while (r < stripHeight) {
                sum += rowMeanDiff(prev.pixels, prevStripStart + r, next.pixels, nextStripStart + r, width, marginX, xStep)
                rows++
                r += rStep
            }
            return if (rows > 0) sum / rows else Float.POSITIVE_INFINITY
        }

        var bestDelta = 0
        var bestScore = Float.POSITIVE_INFINITY
        var d = minDelta
        while (d <= maxDelta) {
            val score = evalDelta(d, coarse = true)
            if (score < bestScore) {
                bestScore = score
                bestDelta = d
            }
            d += 2
        }

        val fineStart = max(minDelta, bestDelta - 3)
        val fineEnd = min(maxDelta, bestDelta + 3)
        bestScore = Float.POSITIVE_INFINITY
        for (fd in fineStart..fineEnd) {
            val score = evalDelta(fd, coarse = false)
            if (score < bestScore) {
                bestScore = score
                bestDelta = fd
            }
        }

        if (!bestScore.isFinite() || bestScore > 28f) {
            return OverlapMatch(
                deltaY = max(16, (contentHeight * 0.65f).toInt()),
                diffScore = bestScore,
                reachedEnd = false,
                fixedTop = bands.fixedTop,
                fixedBottom = bands.fixedBottom
            )
        }

        return OverlapMatch(
            deltaY = bestDelta,
            diffScore = bestScore,
            reachedEnd = bestDelta <= 4,
            fixedTop = bands.fixedTop,
            fixedBottom = bands.fixedBottom
        )
    }

    /**
     * Pure JVM-testable stitcher operating on ARGB IntArrays.
     */
    fun stitchRawFrames(frames: List<RawFrame>, maxOutputHeight: Int = 22000): RawFrame {
        require(frames.isNotEmpty()) { "At least one frame required" }
        if (frames.size == 1) return frames.first()

        val width = frames.first().width
        val height = frames.first().height
        val bands = detectFixedBands(frames[0], frames[1])
        val contentBottom = max(bands.fixedTop + 20, height - bands.fixedBottom)

        data class Slice(val frame: RawFrame, val srcY: Int, val rows: Int)
        val slices = mutableListOf(Slice(frames[0], 0, contentBottom))
        var totalHeight = contentBottom

        for (i in 1 until frames.size) {
            val prev = frames[i - 1]
            val next = frames[i]
            if (next.width != width || next.height != height) continue
            val match = findVerticalOverlap(prev, next, bands)
            if (match.reachedEnd || match.deltaY <= 4) break
            val available = min(match.deltaY, contentBottom - bands.fixedTop)
            val allowed = min(available, max(0, maxOutputHeight - totalHeight - bands.fixedBottom))
            if (allowed <= 0) break
            slices.add(Slice(next, contentBottom - allowed, allowed))
            totalHeight += allowed
        }

        if (bands.fixedBottom > 0) {
            slices.add(Slice(frames.last(), height - bands.fixedBottom, bands.fixedBottom))
            totalHeight += bands.fixedBottom
        }

        val out = IntArray(width * totalHeight)
        var dstRow = 0
        for (slice in slices) {
            System.arraycopy(slice.frame.pixels, slice.srcY * width, out, dstRow * width, slice.rows * width)
            dstRow += slice.rows
        }
        return RawFrame(width, totalHeight, out)
    }

    /**
     * Converts Android Bitmaps to downscaled luminance-match strips and stitches full-res slices cleanly.
     */
    fun stitchBitmaps(bitmaps: List<Bitmap>, maxOutputHeight: Int = 18000): Bitmap {
        require(bitmaps.isNotEmpty()) { "At least one bitmap required" }
        if (bitmaps.size == 1) return bitmaps.first().copy(Bitmap.Config.ARGB_8888, false)

        val width = bitmaps.first().width
        val height = bitmaps.first().height
        // Analyze at ~360px width for fast, low-memory overlap matching on mobile devices
        val scale = if (width > 360) 360f / width.toFloat() else 1f
        val sw = max(1, (width * scale).toInt())
        val sh = max(1, (height * scale).toInt())

        val scaledFrames = bitmaps.map { bmp ->
            val small = if (scale < 1f) Bitmap.createScaledBitmap(bmp, sw, sh, true) else bmp
            val px = IntArray(sw * sh)
            small.getPixels(px, 0, sw, 0, 0, sw, sh)
            if (small !== bmp) small.recycle()
            RawFrame(sw, sh, px)
        }

        val bands = detectFixedBands(scaledFrames[0], scaledFrames[1])
        val fixedTopFull = (bands.fixedTop / scale).toInt().coerceIn(0, (height * 0.38f).toInt())
        val fixedBottomFull = (bands.fixedBottom / scale).toInt().coerceIn(0, (height * 0.25f).toInt())
        val contentBottomFull = max(fixedTopFull + 24, height - fixedBottomFull)

        data class FullSlice(val bmp: Bitmap, val srcY: Int, val rows: Int)
        val slices = mutableListOf(FullSlice(bitmaps[0], 0, contentBottomFull))
        var totalHeight = contentBottomFull

        for (i in 1 until bitmaps.size) {
            val match = findVerticalOverlap(scaledFrames[i - 1], scaledFrames[i], bands)
            if (match.reachedEnd || match.deltaY <= 3) break
            val deltaFull = (match.deltaY / scale).toInt()
            val available = min(deltaFull, contentBottomFull - fixedTopFull)
            val allowed = min(available, max(0, maxOutputHeight - totalHeight - fixedBottomFull))
            if (allowed <= 8) break
            slices.add(FullSlice(bitmaps[i], contentBottomFull - allowed, allowed))
            totalHeight += allowed
        }

        if (fixedBottomFull > 0) {
            slices.add(FullSlice(bitmaps.last(), height - fixedBottomFull, fixedBottomFull))
            totalHeight += fixedBottomFull
        }

        val result = Bitmap.createBitmap(width, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        var dstY = 0
        for (slice in slices) {
            val srcRect = Rect(0, slice.srcY, width, slice.srcY + slice.rows)
            val dstRect = Rect(0, dstY, width, dstY + slice.rows)
            canvas.drawBitmap(slice.bmp, srcRect, dstRect, null)
            dstY += slice.rows
        }
        return result
    }

    /**
     * Quick check used during live scrolling capture to know if the latest frame reached the bottom.
     */
    fun hasReachedScrollEnd(prevBmp: Bitmap, nextBmp: Bitmap): Boolean {
        val width = prevBmp.width
        val height = prevBmp.height
        if (nextBmp.width != width || nextBmp.height != height) return false
        val scale = if (width > 240) 240f / width.toFloat() else 1f
        val sw = max(1, (width * scale).toInt())
        val sh = max(1, (height * scale).toInt())
        val sPrev = if (scale < 1f) Bitmap.createScaledBitmap(prevBmp, sw, sh, true) else prevBmp
        val sNext = if (scale < 1f) Bitmap.createScaledBitmap(nextBmp, sw, sh, true) else nextBmp
        val p1 = IntArray(sw * sh)
        val p2 = IntArray(sw * sh)
        sPrev.getPixels(p1, 0, sw, 0, 0, sw, sh)
        sNext.getPixels(p2, 0, sw, 0, 0, sw, sh)
        if (sPrev !== prevBmp) sPrev.recycle()
        if (sNext !== nextBmp) sNext.recycle()
        val match = findVerticalOverlap(RawFrame(sw, sh, p1), RawFrame(sw, sh, p2))
        return match.reachedEnd || match.deltaY <= 3
    }
}
