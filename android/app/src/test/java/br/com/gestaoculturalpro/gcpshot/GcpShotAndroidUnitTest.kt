package br.com.gestaoculturalpro.gcpshot

import br.com.gestaoculturalpro.gcpshot.color.ColorMath
import br.com.gestaoculturalpro.gcpshot.editor.AnnotationGeometry
import br.com.gestaoculturalpro.gcpshot.update.GitHubUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GcpShotAndroidUnitTest {

    @Test
    fun versionComparisonAndReleaseFeedParsing() {
        assertTrue(GitHubUpdater.compareVersions("0.9.0", "0.8.1") > 0)
        assertTrue(GitHubUpdater.compareVersions("v0.9.0", "0.9.0") == 0)
        assertTrue(GitHubUpdater.compareVersions("0.10.0", "0.9.9") > 0)
        assertTrue(GitHubUpdater.compareVersions("0.9.0-beta.1", "0.9.0") < 0)

        val feed = """
            <feed>
              <entry><link href="https://github.com/cliqueprojeto/GCPShot/releases/tag/v0.9.0"/></entry>
              <entry><link href="https://github.com/cliqueprojeto/GCPShot/releases/tag/v0.8.1"/></entry>
              <entry><link href="https://github.com/other/repo/releases/tag/v9.9.9"/></entry>
            </feed>
        """.trimIndent()
        val tags = GitHubUpdater.parseReleaseFeedTags(feed)
        assertEquals(listOf("v0.9.0", "v0.8.1"), tags)
    }

    @Test
    fun manifestParsingFindsAndroidApkAndSha256() {
        val manifest = """
            {
              "version": "0.9.0",
              "tag": "v0.9.0",
              "notes": "Lancamento v0.9.0",
              "assets": [
                { "name": "GCPShot-0.9.0-Windows-x64.exe", "sha256": "aaa", "size": 100 },
                { "name": "GCPShot-0.9.0-Android.apk", "sha256": "deadbeef1234", "size": 200 }
              ]
            }
        """.trimIndent()
        val info = GitHubUpdater.parseManifest(manifest, "v0.9.0")
        assertNotNull(info)
        assertEquals("0.9.0", info!!.version)
        assertEquals("GCPShot-0.9.0-Android.apk", info.assetName)
        assertEquals("deadbeef1234", info.expectedSha256)
        assertNull(GitHubUpdater.matchAndroidApk(listOf("GCPShot-0.9.0-Windows-x64.exe")))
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
    fun snagitArrowPolygonProducesSevenVertices() {
        val snagit = AnnotationGeometry.buildSnagitArrowPolygon(20f, 30f, 240f, 120f, 6f)
        assertEquals(7, snagit.size)
        assertTrue(snagit.all { it.first.isFinite() && it.second.isFinite() })

        val wide = AnnotationGeometry.buildWideArrowPolygon(20f, 30f, 240f, 120f, 6f)
        assertEquals(7, wide.size)
    }
}
