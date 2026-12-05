package br.com.gestaoculturalpro.gcpshot.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import br.com.gestaoculturalpro.gcpshot.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class AndroidUpdateInfo(
    val version: String,
    val tag: String,
    val notes: String,
    val assetName: String,
    val downloadUrl: String,
    val expectedSha256: String?,
    val releaseUrl: String
)

object GitHubUpdater {
    const val REPO = "cliqueprojeto/GCPShot"
    const val RELEASES_FEED_URL = "https://github.com/$REPO/releases.atom"
    const val RELEASES_PAGE_URL = "https://github.com/$REPO/releases"

    fun parseReleaseFeedTags(xml: String, repo: String = REPO): List<String> {
        val escapedRepo = Regex.escape(repo)
        val regex = Regex("""https://github\.com/$escapedRepo/releases/tag/([^"'\s<>]+)""")
        return regex.findAll(xml).map { it.groupValues[1] }.distinct().toList()
    }

    fun isPrerelease(version: String): Boolean = version.removePrefix("v").contains("-")

    fun compareVersions(a: String, b: String): Int {
        val pa = parseSemver(a)
        val pb = parseSemver(b)
        for (i in 0 until 3) {
            if (pa.nums[i] != pb.nums[i]) return pa.nums[i].compareTo(pb.nums[i])
        }
        val preA = pa.prerelease
        val preB = pb.prerelease
        if (preA == preB) return 0
        if (preA == null) return 1
        if (preB == null) return -1
        val partsA = preA.split(".")
        val partsB = preB.split(".")
        val maxLen = maxOf(partsA.size, partsB.size)
        for (i in 0 until maxLen) {
            val sa = partsA.getOrNull(i) ?: return -1
            val sb = partsB.getOrNull(i) ?: return 1
            val na = sa.toIntOrNull()
            val nb = sb.toIntOrNull()
            val cmp = when {
                na != null && nb != null -> na.compareTo(nb)
                else -> sa.compareTo(sb)
            }
            if (cmp != 0) return cmp
        }
        return 0
    }

    fun matchAndroidApk(assetNames: List<String>): String? =
        assetNames.firstOrNull { it.endsWith(".apk", ignoreCase = true) && !it.endsWith(".blockmap", ignoreCase = true) }

    private data class SemverParts(val nums: IntArray, val prerelease: String?)

    private fun parseSemver(raw: String): SemverParts {
        val clean = raw.trim().removePrefix("v").removePrefix("V")
        val dashIdx = clean.indexOf('-')
        val core = if (dashIdx >= 0) clean.substring(0, dashIdx) else clean
        val pre = if (dashIdx >= 0) clean.substring(dashIdx + 1) else null
        val split = core.split(".")
        val nums = IntArray(3) { idx -> split.getOrNull(idx)?.toIntOrNull() ?: 0 }
        return SemverParts(nums, pre)
    }

    suspend fun checkForUpdate(currentVersion: String = BuildConfig.VERSION_NAME): AndroidUpdateInfo? =
        withContext(Dispatchers.IO) {
            val feedXml = httpGetString(RELEASES_FEED_URL) ?: return@withContext null
            val tags = parseReleaseFeedTags(feedXml, REPO)
                .filterNot { isPrerelease(it) }
                .sortedWith { x, y -> compareVersions(y, x) }

            val latestTag = tags.firstOrNull() ?: return@withContext null
            val latestVersion = latestTag.removePrefix("v")
            if (compareVersions(latestVersion, currentVersion) <= 0) return@withContext null

            val manifestUrl = "https://github.com/$REPO/releases/download/$latestTag/update-manifest.json"
            val manifestRaw = httpGetString(manifestUrl)
            if (manifestRaw != null) {
                val parsed = parseManifest(manifestRaw, latestTag)
                if (parsed != null) return@withContext parsed
            }

            // Fallback if manifest wasn't found yet: direct expected APK naming
            val fallbackName = "GCPShot-$latestVersion-Android.apk"
            AndroidUpdateInfo(
                version = latestVersion,
                tag = latestTag,
                notes = "Nova versão oficial $latestVersion disponível para Android.",
                assetName = fallbackName,
                downloadUrl = "https://github.com/$REPO/releases/download/$latestTag/$fallbackName",
                expectedSha256 = null,
                releaseUrl = "https://github.com/$REPO/releases/tag/$latestTag"
            )
        }

    fun parseManifest(manifestJson: String, fallbackTag: String): AndroidUpdateInfo? {
        return runCatching {
            val root = JSONObject(manifestJson)
            val version = root.optString("version").ifBlank { fallbackTag.removePrefix("v") }
            val tag = root.optString("tag").ifBlank { fallbackTag }
            val notes = root.optString("notes", "")

            var apkName: String? = null
            var sha: String? = null

            val assetsArr = root.optJSONArray("assets")
            if (assetsArr != null) {
                val entries = buildList {
                    for (i in 0 until assetsArr.length()) {
                        assetsArr.optJSONObject(i)?.let { add(it) }
                    }
                }
                val matchedName = matchAndroidApk(entries.map { it.optString("name") }) ?: return null
                val matchedObj = entries.firstOrNull { it.optString("name") == matchedName }
                apkName = matchedName
                sha = matchedObj?.optString("sha256")?.takeIf { it.isNotBlank() }
            } else {
                val assetsObj = root.optJSONObject("assets") ?: return null
                val names = buildList {
                    val keys = assetsObj.keys()
                    while (keys.hasNext()) add(keys.next())
                }
                val matchedName = matchAndroidApk(names) ?: return null
                apkName = matchedName
                sha = assetsObj.optJSONObject(matchedName)?.optString("sha256")?.takeIf { it.isNotBlank() }
            }

            val finalName = apkName ?: return null
            AndroidUpdateInfo(
                version = version,
                tag = tag,
                notes = notes,
                assetName = finalName,
                downloadUrl = "https://github.com/$REPO/releases/download/$tag/$finalName",
                expectedSha256 = sha,
                releaseUrl = "https://github.com/$REPO/releases/tag/$tag"
            )
        }.getOrNull()
    }

    suspend fun downloadAndVerifyApk(
        context: Context,
        update: AndroidUpdateInfo,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val target = File(updatesDir, update.assetName)
            val conn = openFollowRedirects(update.downloadUrl)
            val total = conn.contentLengthLong.coerceAtLeast(-1L)
            val digest = MessageDigest.getInstance("SHA-256")

            conn.inputStream.use { input ->
                FileOutputStream(target).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var downloaded = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloaded += read
                        if (total > 0L) {
                            onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                }
            }

            if (!update.expectedSha256.isNullOrBlank()) {
                val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                check(actualSha.equals(update.expectedSha256, ignoreCase = true)) {
                    "Falha na verificação SHA-256 do APK baixado."
                }
            }
            onProgress(1f)
            target
        }
    }

    fun buildInstallIntent(context: Context, apkFile: File): Intent {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun httpGetString(url: String): String? = runCatching {
        val conn = openFollowRedirects(url)
        if (conn.responseCode !in 200..299) return null
        conn.inputStream.bufferedReader().use { it.readText() }
    }.getOrNull()

    private fun openFollowRedirects(initialUrl: String): HttpURLConnection {
        var current = initialUrl
        repeat(5) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "GCPShot-Android/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location") ?: return conn
                current = URL(URL(current), location).toString()
                conn.disconnect()
            } else {
                return conn
            }
        }
        error("Redirecionamentos excessivos ao acessar $initialUrl")
    }
}
