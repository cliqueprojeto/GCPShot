package br.com.gestaoculturalpro.gcpshot.capture

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import br.com.gestaoculturalpro.gcpshot.MainActivity
import br.com.gestaoculturalpro.gcpshot.data.AppPreferences
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CaptureCoordinator {
    const val EXTRA_IMAGE_PATH = "extra_image_path"
    const val EXTRA_AUTO_OCR = "extra_auto_ocr"

    /**
     * Triggers a screen capture from anywhere.
     * If AccessibilityService is active on Android 11+, captures directly via OS API without MediaProjection dialog!
     * Otherwise launches CaptureRequestActivity to obtain MediaProjection permission cleanly.
     */
    fun triggerCapture(context: Context, autoOcr: Boolean = false) {
        val accessibility = GcpShotAccessibilityService.instance
        if (accessibility != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            accessibility.captureScreenDirectly(autoOcr)
            return
        }
        val intent = Intent(context, CaptureRequestActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            putExtra(EXTRA_AUTO_OCR, autoOcr)
        }
        context.startActivity(intent)
    }

    fun saveBitmapToInternalLibrary(context: Context, bitmap: Bitmap, prefix: String = "GCPShot"): File {
        val dir = AppPreferences(context).getCapturesDirectory()
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val file = File(dir, "$prefix-$stamp.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return file
    }

    fun openCapturedInEditor(context: Context, file: File, autoOcr: Boolean = false) {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EXTRA_IMAGE_PATH, file.absolutePath)
            putExtra(EXTRA_AUTO_OCR, autoOcr)
        }
        context.startActivity(intent)
    }

    fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        format: Bitmap.CompressFormat = Bitmap.CompressFormat.PNG
    ): Uri? {
        val ext = if (format == Bitmap.CompressFormat.JPEG) "jpg" else "png"
        val mime = if (format == Bitmap.CompressFormat.JPEG) "image/jpeg" else "image/png"
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val filename = "GCPShot-$stamp.$ext"

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, filename)
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/GCPShot")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        resolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(format, if (format == Bitmap.CompressFormat.JPEG) 94 else 100, out)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        return uri
    }

    fun copyBitmapToClipboard(context: Context, bitmap: Bitmap): Boolean = runCatching {
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(exportsDir, "clipboard-${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newUri(context.contentResolver, "GCPShot", uri))
        true
    }.getOrDefault(false)

    fun shareFile(context: Context, file: File, mimeType: String, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun copyUriToInternalFile(context: Context, uri: Uri): File? = runCatching {
        val dir = AppPreferences(context).getCapturesDirectory()
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val target = File(dir, "Import-$stamp.png")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(target).use { output -> input.copyTo(output) }
        } ?: return null
        target
    }.getOrNull()
}
