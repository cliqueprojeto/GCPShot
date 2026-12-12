package br.com.gestaoculturalpro.gcpshot

import br.com.gestaoculturalpro.gcpshot.capture.ScrollStitcher
import br.com.gestaoculturalpro.gcpshot.capture.ScrollStitcher.Planner.Offer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ScrollStitcherTest {
    private val white = 0xFFFFFFFF.toInt()

    /** A realistic page: text lines, blank gaps, identical-layout cards with different text, an image. */
    private fun buildPage(w: Int, h: Int, seed: Int, repeatedCards: Boolean = false): IntArray {
        val rnd = Random(seed)
        val px = IntArray(w * h) { white }
        var y = 20
        var block = 0
        while (y < h - 40) {
            when (if (repeatedCards) 1 else block % 4) {
                0 -> { // paragraph of text lines
                    val lines = 3 + rnd.nextInt(5)
                    repeat(lines) {
                        val lineLen = (w * (0.4 + rnd.nextDouble() * 0.5)).toInt()
                        for (ly in 0 until 14) {
                            if (y + ly >= h) break
                            var x = 16
                            while (x < lineLen) {
                                val wordLen = 6 + rnd.nextInt(30)
                                val shade = 0xFF000000.toInt() or (0x22 + rnd.nextInt(40)) * 0x010101
                                for (xx in x until minOf(x + wordLen, lineLen)) {
                                    if (ly in 2..11 && rnd.nextInt(3) != 0) px[(y + ly) * w + xx] = shade
                                }
                                x += wordLen + 5
                            }
                        }
                        y += 22
                    }
                    y += 30 + rnd.nextInt(90) // blank gap
                }
                1 -> { // card with the same frame every time, different text inside
                    val cardH = 120
                    for (cy in 0 until cardH) {
                        if (y + cy >= h) break
                        for (x in 10 until w - 10) {
                            val border = cy == 0 || cy == cardH - 1 || x == 10 || x == w - 11
                            px[(y + cy) * w + x] = if (border) 0xFFD0D4DC.toInt() else 0xFFF6F7FA.toInt()
                        }
                    }
                    for (cy in 30 until 44) {
                        val len = 40 + rnd.nextInt(w - 80)
                        for (x in 24 until len) if (rnd.nextInt(2) == 0 && y + cy < h) px[(y + cy) * w + x] = 0xFF333333.toInt()
                    }
                    y += cardH + 16
                }
                2 -> { // image with gradient
                    val imgH = 140
                    for (iy in 0 until imgH) {
                        if (y + iy >= h) break
                        for (x in 16 until w - 16) {
                            val r = (x * 255 / w)
                            val g = (iy * 255 / imgH)
                            val b = ((x + iy + seed) * 3) and 0xFF
                            px[(y + iy) * w + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                        }
                    }
                    y += imgH + 24
                }
                else -> y += 60 // pure whitespace section
            }
            block++
        }
        return px
    }

    private fun frameAt(page: IntArray, w: Int, h: Int, header: Int, footer: Int, offset: Int): ScrollStitcher.RawFrame {
        val px = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                px[y * w + x] = when {
                    y < header -> if (y in 30..50 && x in 20..140 && (x / 3) % 2 == 0) 0xFFFFFFFF.toInt() else 0xFF5B3CC4.toInt()
                    y >= h - footer -> if (x % 72 in 30..42 && y % 70 in 20..40) 0xFF8B5CF6.toInt() else 0xFF14121F.toInt()
                    else -> page[(offset + y - header) * w + x]
                }
            }
        }
        return ScrollStitcher.RawFrame(w, h, px)
    }

    private fun expected(page: IntArray, w: Int, h: Int, header: Int, footer: Int, lastOffset: Int): IntArray {
        val content = h - header - footer
        val frameTop = frameAt(page, w, h, header, footer, 0)
        val pageRows = lastOffset + content
        val out = IntArray(w * (header + pageRows + footer))
        System.arraycopy(frameTop.pixels, 0, out, 0, header * w)
        System.arraycopy(page, 0, out, header * w, pageRows * w)
        System.arraycopy(frameTop.pixels, (h - footer) * w, out, (header + pageRows) * w, footer * w)
        return out
    }

    @Test
    fun stitchesPixelExactWithStickyHeaderFooterAndShortLastScroll() {
        val w = 360
        val h = 800
        val header = 90
        val footer = 70
        val offsets = listOf(0, 331, 657, 990, 1100)
        val pageH = offsets.last() + (h - header - footer)
        val page = buildPage(w, pageH, seed = 7)
        val frames = offsets.map { frameAt(page, w, h, header, footer, it) } + frameAt(page, w, h, header, footer, offsets.last())

        val out = ScrollStitcher.stitchRawFrames(frames, expectedDelta = 330)
        val exp = expected(page, w, h, header, footer, offsets.last())
        assertEquals(exp.size / w, out.height)
        assertArrayEquals(exp, out.pixels)
    }

    @Test
    fun repeatedCardLayoutsUseExpectedScrollToStayAligned() {
        val w = 320
        val h = 700
        val header = 60
        val footer = 0
        val offsets = listOf(0, 300, 602, 905)
        val pageH = offsets.last() + (h - header - footer)
        val page = buildPage(w, pageH, seed = 3, repeatedCards = true)
        val frames = offsets.map { frameAt(page, w, h, header, footer, it) }

        val out = ScrollStitcher.stitchRawFrames(frames, expectedDelta = 300)
        val exp = expected(page, w, h, header, footer, offsets.last())
        assertEquals(exp.size / w, out.height)
        assertArrayEquals(exp, out.pixels)
    }

    @Test
    fun plannerReportsEndOfPageAndRejectsUnrelatedFrames() {
        val w = 300
        val h = 600
        val page = buildPage(w, 1400, seed = 11)
        val planner = ScrollStitcher.Planner()
        val f0 = frameAt(page, w, h, 50, 40, 0)
        val f1 = frameAt(page, w, h, 50, 40, 250)
        assertTrue(planner.offer(f0) is Offer.First)
        val accepted = planner.offer(f1, expectedDelta = 250)
        assertTrue(accepted is Offer.Accepted)
        assertEquals(250, (accepted as Offer.Accepted).delta)
        assertTrue(planner.offer(frameAt(page, w, h, 50, 40, 250)) is Offer.NoMovement)

        val rnd = Random(99)
        val noise = ScrollStitcher.RawFrame(w, h, IntArray(w * h) { 0xFF000000.toInt() or rnd.nextInt(0xFFFFFF) })
        assertTrue(planner.offer(noise) is Offer.Rejected)
    }

    @Test
    fun fullHdFramesWithScrollbarIndicatorStitchExactlyAndFast() {
        val w = 1080
        val h = 2400
        val header = 210
        val footer = 160
        val offsets = listOf(0, 880, 1755, 2640, 3000)
        val pageH = offsets.last() + (h - header - footer)
        val page = buildPage(w, pageH, seed = 21)
        val frames = offsets.mapIndexed { i, off ->
            val f = frameAt(page, w, h, header, footer, off)
            // Scrollbar thumb drawn at the right edge, at a different place on every frame.
            val thumbTop = header + 100 + i * 300
            for (y in thumbTop until thumbTop + 160) for (x in w - 14 until w - 6) f.pixels[y * w + x] = 0xFF9CA3AF.toInt()
            f
        }
        val t0 = System.nanoTime()
        val out = ScrollStitcher.stitchRawFrames(frames, expectedDelta = 880)
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("Full HD stitch of ${frames.size} frames: $ms ms")

        val exp = expected(page, w, h, header, footer, offsets.last())
        assertEquals(exp.size / w, out.height)
        // Compare everything except the scrollbar lane, which legitimately differs.
        var mismatches = 0
        for (y in 0 until out.height) for (x in 0 until w - 20) if (out.pixels[y * w + x] != exp[y * w + x]) mismatches++
        assertEquals(0, mismatches)
    }
}
