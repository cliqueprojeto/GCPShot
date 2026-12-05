package br.com.gestaoculturalpro.gcpshot

import br.com.gestaoculturalpro.gcpshot.capture.ScrollStitcher
import br.com.gestaoculturalpro.gcpshot.color.ColorMath
import br.com.gestaoculturalpro.gcpshot.editor.AnnotationGeometry
import br.com.gestaoculturalpro.gcpshot.editor.AnnotationItem
import br.com.gestaoculturalpro.gcpshot.editor.AnnotationTool
import br.com.gestaoculturalpro.gcpshot.editor.ElementHandleId
import br.com.gestaoculturalpro.gcpshot.editor.NormPoint
import br.com.gestaoculturalpro.gcpshot.update.GitHubUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GcpShotAndroidUnitTest {

    @Test
    fun versionComparisonAndReleaseFeedParsing() {
        assertTrue(GitHubUpdater.compareVersions("0.9.2", "0.9.1") > 0)
        assertTrue(GitHubUpdater.compareVersions("v0.9.2", "0.9.2") == 0)
        assertTrue(GitHubUpdater.compareVersions("0.10.0", "0.9.9") > 0)
        assertTrue(GitHubUpdater.compareVersions("0.9.2-beta.1", "0.9.2") < 0)

        val feed = """
            <feed>
              <entry><link href="https://github.com/cliqueprojeto/GCPShot/releases/tag/v0.9.2"/></entry>
              <entry><link href="https://github.com/cliqueprojeto/GCPShot/releases/tag/v0.9.1"/></entry>
              <entry><link href="https://github.com/other/repo/releases/tag/v9.9.9"/></entry>
            </feed>
        """.trimIndent()
        val tags = GitHubUpdater.parseReleaseFeedTags(feed)
        assertEquals(listOf("v0.9.2", "v0.9.1"), tags)
    }

    @Test
    fun manifestParsingFindsAndroidApkAndSha256() {
        val manifest = """
            {
              "version": "0.9.2",
              "tag": "v0.9.2",
              "notes": "Lancamento v0.9.2",
              "assets": [
                { "name": "GCPShot-0.9.2-Windows-x64.exe", "sha256": "aaa", "size": 100 },
                { "name": "GCPShot-0.9.2-Android.apk", "sha256": "deadbeef1234", "size": 200 }
              ]
            }
        """.trimIndent()
        val info = GitHubUpdater.parseManifest(manifest, "v0.9.2")
        assertNotNull(info)
        assertEquals("0.9.2", info!!.version)
        assertEquals("GCPShot-0.9.2-Android.apk", info.assetName)
        assertEquals("deadbeef1234", info.expectedSha256)
        assertNull(GitHubUpdater.matchAndroidApk(listOf("GCPShot-0.9.2-Windows-x64.exe")))
    }

    @Test
    fun colorMathHexWcagAndHarmonies() {
        assertEquals("#6D4AFF", ColorMath.normalizeHex("#6d4aff"))
        assertEquals("#FFFFFF", ColorMath.normalizeHex("fff"))
        assertNull(ColorMath.normalizeHex("not-a-hex"))
        assertTrue(ColorMath.contrastRatio("#FFFFFF", "#000000") > 20.9)
        assertEquals(5, ColorMath.generateHarmony("#6D4AFF", "analogous").size)
        assertEquals(5, ColorMath.generateHarmony("#6D4AFF", "complementary").size)
        assertEquals(5, ColorMath.generateHarmony("#6D4AFF", "triadic").size)
    }

    @Test
    fun gcpProArrowPolygonAndConnectors() {
        val pro = AnnotationGeometry.buildGcpProArrowPolygon(20f, 30f, 240f, 120f, 6f)
        assertEquals(7, pro.size)
        assertTrue(pro.all { it.first.isFinite() && it.second.isFinite() })

        val wide = AnnotationGeometry.buildWideArrowPolygon(20f, 30f, 240f, 120f, 6f)
        assertEquals(7, wide.size)
    }

    @Test
    fun elementHitTestMoveResizeAndColorUpdate() {
        val rect = AnnotationItem.Shape(
            tool = AnnotationTool.RECT,
            start = NormPoint(0.2f, 0.2f),
            end = NormPoint(0.5f, 0.4f),
            colorArgb = 0xFFFF0000.toInt(),
            strokeDp = 4f
        )
        val arrow = AnnotationItem.Arrow(
            start = NormPoint(0.5f, 0.3f),
            end = NormPoint(0.8f, 0.6f),
            colorArgb = 0xFF7B5CFA.toInt(),
            strokeDp = 5f
        )
        val items = listOf<AnnotationItem>(rect, arrow)

        assertEquals(0, AnnotationGeometry.hitTestItems(NormPoint(0.35f, 0.3f), items))
        assertEquals(1, AnnotationGeometry.hitTestItems(NormPoint(0.65f, 0.45f), items))
        assertNull(AnnotationGeometry.hitTestItems(NormPoint(0.02f, 0.95f), items))

        val moved = AnnotationGeometry.translateItem(rect, 0.1f, 0.05f) as AnnotationItem.Shape
        assertEquals(0.3f, moved.start.x, 0.001f)
        assertEquals(0.25f, moved.start.y, 0.001f)

        val resized = AnnotationGeometry.resizeItemByHandle(
            rect,
            ElementHandleId.SE,
            0.1f,
            0.1f,
            NormPoint(0.6f, 0.5f)
        ) as AnnotationItem.Shape
        assertEquals(0.6f, resized.end.x, 0.001f)
        assertEquals(0.5f, resized.end.y, 0.001f)

        val recolored = AnnotationGeometry.updateItemColor(rect, 0xFF10B981.toInt())
        assertEquals(0xFF10B981.toInt(), recolored.colorArgb)
    }

    @Test
    fun scrollStitcherDetectsFixedBarsAndStitchesExactOffset() {
        val w = 100
        val h = 180
        val stickyTop = 22
        val stickyBottom = 14
        val step = 70
        val totalVirt = h + step * 4
        val page = IntArray(w * totalVirt)
        for (y in 0 until totalVirt) {
            for (x in 0 until w) {
                val r = (y * 7 + x) and 0xFF
                val g = ((y * 13) xor (x * 5)) and 0xFF
                val b = (y * 23 + 31) and 0xFF
                page[y * w + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        fun buildFrame(offset: Int): ScrollStitcher.RawFrame {
            val px = IntArray(w * h)
            for (y in 0 until h) {
                for (x in 0 until w) {
                    px[y * w + x] = when {
                        y < stickyTop -> 0xFF1E2233.toInt()
                        y >= h - stickyBottom -> 0xFF10131C.toInt()
                        else -> page[(offset + (y - stickyTop)) * w + x]
                    }
                }
            }
            return ScrollStitcher.RawFrame(w, h, px)
        }

        val f0 = buildFrame(0)
        val f1 = buildFrame(step)
        val f2 = buildFrame(step * 2)

        val bands = ScrollStitcher.detectFixedBands(f0, f1)
        assertEquals(stickyTop, bands.fixedTop)
        assertEquals(stickyBottom, bands.fixedBottom)

        val match = ScrollStitcher.findVerticalOverlap(f0, f1, bands)
        assertFalse(match.reachedEnd)
        assertEquals(step, match.deltaY)

        val endMatch = ScrollStitcher.findVerticalOverlap(f2, f2, bands)
        assertTrue(endMatch.reachedEnd)

        val stitched = ScrollStitcher.stitchRawFrames(listOf(f0, f1, f2, f2))
        assertEquals(w, stitched.width)
        assertEquals(h + step * 2, stitched.height)
    }
}

