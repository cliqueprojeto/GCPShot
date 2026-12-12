package br.com.gestaoculturalpro.gcpshot.capture

import android.app.Activity
import android.app.Notification
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import br.com.gestaoculturalpro.gcpshot.GcpShotApplication
import br.com.gestaoculturalpro.gcpshot.R

class CaptureForegroundService : Service() {
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        @Suppress("DEPRECATION")
        val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        val autoOcr = intent?.getBooleanExtra(CaptureCoordinator.EXTRA_AUTO_OCR, false) ?: false
        val colorPick = intent?.getBooleanExtra(CaptureCoordinator.EXTRA_COLOR_PICK, false) ?: false

        if (resultCode != Activity.RESULT_OK || data == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        // Remove GCPShot overlays and wait for the permission dialog to fade out before capturing.
        FloatingCaptureService.hideForCapture {
            mainHandler.postDelayed({
                performCapture(resultCode, data, autoOcr, colorPick)
            }, 380L)
        }

        return START_NOT_STICKY
    }

    private fun performCapture(resultCode: Int, data: Intent, autoOcr: Boolean, colorPick: Boolean) {
        val manager = getSystemService(MediaProjectionManager::class.java)
        val projection = runCatching { manager?.getMediaProjection(resultCode, data) }.getOrNull()
        if (projection == null) {
            releaseOverlays()
            stopSelf()
            return
        }
        mediaProjection = projection

        // Real full-screen size (status + navigation bars included), not the app window area.
        val wm = getSystemService(WINDOW_SERVICE) as android.view.WindowManager
        val (width, height) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.currentWindowMetrics.bounds
            b.width().coerceAtLeast(1) to b.height().coerceAtLeast(1)
        } else {
            val dm = android.util.DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            dm.widthPixels.coerceAtLeast(1) to dm.heightPixels.coerceAtLeast(1)
        }
        val density = resources.displayMetrics.densityDpi

        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        imageReader = reader

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            projection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    cleanup()
                }
            }, mainHandler)
        }

        virtualDisplay = projection.createVirtualDisplay(
            "GCPShotCapture",
            width,
            height,
            density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            mainHandler
        )

        var handled = false
        reader.setOnImageAvailableListener({ r ->
            if (handled) return@setOnImageAvailableListener
            val image = r.acquireLatestImage() ?: return@setOnImageAvailableListener
            handled = true
            try {
                val plane = image.planes[0]
                val buffer = plane.buffer
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val rowPadding = rowStride - pixelStride * width
                val paddedBitmap = Bitmap.createBitmap(
                    width + rowPadding / pixelStride,
                    height,
                    Bitmap.Config.ARGB_8888
                )
                paddedBitmap.copyPixelsFromBuffer(buffer)
                val cropped = Bitmap.createBitmap(paddedBitmap, 0, 0, width, height)
                if (paddedBitmap != cropped) paddedBitmap.recycle()

                val saved = CaptureCoordinator.saveBitmapToInternalLibrary(this, cropped)
                cropped.recycle()
                CaptureCoordinator.openCapturedInEditor(this, saved, autoOcr = autoOcr, colorPick = colorPick)
            } finally {
                image.close()
                cleanup()
                releaseOverlays()
                stopSelf()
            }
        }, mainHandler)
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, GcpShotApplication.CHANNEL_CAPTURE_SERVICE)
            .setSmallIcon(R.drawable.ic_gcpshot_brand)
            .setContentTitle("GCPShot")
            .setContentText("Capturando tela em alta definição…")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

    private var overlaysReleased = false

    private fun releaseOverlays() {
        if (overlaysReleased) return
        overlaysReleased = true
        FloatingCaptureService.releaseAfterCapture()
    }

    private fun cleanup() {
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.close()
        imageReader = null
        mediaProjection?.stop()
        mediaProjection = null
    }

    override fun onDestroy() {
        cleanup()
        releaseOverlays()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
        private const val NOTIFICATION_ID = 4102
    }
}
