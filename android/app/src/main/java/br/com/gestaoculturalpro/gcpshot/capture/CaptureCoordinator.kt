package br.com.gestaoculturalpro.gcpshot.capture

import android.app.Activity
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import br.com.gestaoculturalpro.gcpshot.GcpShotApplication
import br.com.gestaoculturalpro.gcpshot.MainActivity
import br.com.gestaoculturalpro.gcpshot.R
import br.com.gestaoculturalpro.gcpshot.data.AppPreferences
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CaptureCoordinator {
    const val EXTRA_IMAGE_PATH = "extra_image_path"
    const val EXTRA_AUTO_OCR = "extra_auto_ocr"
    const val EXTRA_COLOR_PICK = "extra_color_pick"
    private const val CAPTURE_READY_NOTIFICATION_ID = 4119
    private const val ACTIVITY_EXIT_DELAY_MS = 700L

    /**
     * Triggers a screen capture from anywhere.
     * On Android 11+ when AccessibilityService is enabled, captures directly via OS API
     * with ZERO "Share your screen" system confirmation dialog!
     * Passing `forceMediaProjection = true` prevents recursion when Accessibility fallback is needed.
     */
    fun triggerCapture(
        context: Context,
        autoOcr: Boolean = false,
        forceMediaProjection: Boolean = false,
        delayMs: Long = 160L,
        colorPick: Boolean = false
    ) {
        val accessibility = GcpShotAccessibilityService.instance
        if (!forceMediaProjection && accessibility != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (context is Activity) {
                // Move GCPShot to background first and wait for the task-switch animation to end,
                // so no piece of GCPShot's own interface is captured.
                context.moveTaskToBack(true)
                accessibility.captureScreenDirectly(autoOcr = autoOcr, delayMs = maxOf(delayMs, ACTIVITY_EXIT_DELAY_MS), colorPick = colorPick)
            } else {
                accessibility.captureScreenDirectly(autoOcr = autoOcr, delayMs = delayMs, colorPick = colorPick)
            }
            return
        }

        val intent = Intent(context, CaptureRequestActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            putExtra(EXTRA_AUTO_OCR, autoOcr)
            putExtra(EXTRA_COLOR_PICK, colorPick)
        }
        runCatching { context.startActivity(intent) }
    }

    /**
     * Triggers Live Color screen capture directly into the 9x9 pixel magnifier eyedropper!
     */
    fun triggerLiveColor(context: Context) {
        triggerCapture(context, autoOcr = false, colorPick = true)
    }

    /**
     * Triggers full-page scrolling capture (automatically scrolls Chrome/apps and stitches seamlessly).
     */
    fun triggerScrollingCapture(context: Context): Boolean {
        val accessibility = GcpShotAccessibilityService.instance
        if (accessibility != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (context is Activity) {
                context.moveTaskToBack(true)
                accessibility.startScrollingCapture(initialDelayMs = ACTIVITY_EXIT_DELAY_MS)
            } else {
                accessibility.startScrollingCapture(initialDelayMs = 240L)
            }
            return true
        }
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(
                context,
                "Ative 'Captura Direta (Acessibilidade)' para rolar e costurar páginas automaticamente!",
                Toast.LENGTH_LONG
            ).show()
        }
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        return false
    }

    fun saveBitmapToInternalLibrary(context: Context, bitmap: Bitmap, prefix: String = "GCPShot"): File {
        val dir = AppPreferences(context).getCapturesDirectory()
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(Date())
        val file = File(dir, "$prefix-$stamp.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return file
    }

    fun openCapturedInEditor(context: Context, file: File, autoOcr: Boolean = false, colorPick: Boolean = false) {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EXTRA_IMAGE_PATH, file.absolutePath)
            putExtra(EXTRA_AUTO_OCR, autoOcr)
            putExtra(EXTRA_COLOR_PICK, colorPick)
        }
        val launched = runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)

        if (!launched) {
            // Fallback notification with high-priority PendingIntent if OS restricted background launch
            val pending = PendingIntent.getActivity(
                context,
                CAPTURE_READY_NOTIFICATION_ID,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notif = NotificationCompat.Builder(context, GcpShotApplication.CHANNEL_CAPTURE_SERVICE)
                .setSmallIcon(R.drawable.ic_gcpshot_brand)
                .setContentTitle("Captura pronta no GCPShot")
                .setContentText("Toque para abrir e anotar agora.")
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pending)
                .build()
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.notify(CAPTURE_READY_NOTIFICATION_ID, notif)
        }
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
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(Date())
        val target = File(dir, "Import-$stamp.png")

        // Decode bitmap cleanly so WebP/HEIC/JPEG/PNG from native Screenshot Share all become valid PNG
        val decoded = context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input)
        }
        if (decoded != null) {
            FileOutputStream(target).use { out ->
                decoded.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            decoded.recycle()
            return@runCatching target
        }

        // Raw byte copy fallback
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(target).use { output -> input.copyTo(output) }
        } ?: return@runCatching null
        target
    }.getOrNull()
}
