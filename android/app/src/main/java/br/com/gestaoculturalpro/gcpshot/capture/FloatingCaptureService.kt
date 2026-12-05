package br.com.gestaoculturalpro.gcpshot.capture

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import br.com.gestaoculturalpro.gcpshot.GcpShotApplication
import br.com.gestaoculturalpro.gcpshot.MainActivity
import br.com.gestaoculturalpro.gcpshot.R
import br.com.gestaoculturalpro.gcpshot.data.AppPreferences
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Keeps the subtle floating capture bubble, Shake-to-Capture gesture sensor,
 * and System Screenshot Auto-Interceptor active in the background.
 */
class FloatingCaptureService : Service(), SensorEventListener {
    private var windowManager: WindowManager? = null
    private var bubbleView: View? = null
    private var sensorManager: SensorManager? = null
    private var screenshotObserver: ContentObserver? = null
    private var lastShakeTime = 0L
    private var lastInterceptedUri: String? = null
    private lateinit var preferences: AppPreferences

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        preferences = AppPreferences(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val state = preferences.settings.value
        if (state.floatingBubbleEnabled && Settings.canDrawOverlays(this)) {
            showBubbleIfNeeded()
        } else {
            removeBubble()
        }

        if (state.shakeToCaptureEnabled) {
            registerShakeSensor()
        } else {
            unregisterShakeSensor()
        }

        if (state.interceptSystemScreenshots) {
            registerScreenshotObserver()
        } else {
            unregisterScreenshotObserver()
        }

        if (!state.floatingBubbleEnabled && !state.shakeToCaptureEnabled && !state.interceptSystemScreenshots) {
            stopSelf()
        }

        return START_STICKY
    }

    private fun showBubbleIfNeeded() {
        if (bubbleView != null) return
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        windowManager = wm

        val density = resources.displayMetrics.density
        val sizePx = (52 * density).toInt()
        val padPx = (9 * density).toInt()

        val container = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#E6161428"))
                setStroke((2 * density).toInt(), Color.parseColor("#8B5CF6"))
            }
            elevation = 12 * density
            contentDescription = "Botão flutuante GCPShot: toque para capturar, segure para OCR"
        }

        val icon = ImageView(this).apply {
            setImageResource(R.drawable.ic_gcpshot_brand)
            setPadding(padPx, padPx, padPx, padPx)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        container.addView(icon, FrameLayout.LayoutParams(sizePx, sizePx))

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = resources.displayMetrics.widthPixels - sizePx - (12 * density).toInt()
            y = (resources.displayMetrics.heightPixels * 0.42f).toInt()
        }

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var downTime = 0L
        var moved = false
        val longPressHandler = Handler(Looper.getMainLooper())
        var longPressFired = false

        val longPressRunnable = Runnable {
            if (!moved) {
                longPressFired = true
                container.visibility = View.INVISIBLE
                Handler(Looper.getMainLooper()).postDelayed({
                    CaptureCoordinator.triggerCapture(this, autoOcr = true)
                    Handler(Looper.getMainLooper()).postDelayed({
                        container.visibility = View.VISIBLE
                    }, 900L)
                }, 120L)
            }
        }

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    downTime = System.currentTimeMillis()
                    moved = false
                    longPressFired = false
                    longPressHandler.postDelayed(longPressRunnable, 520L)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 12 || abs(dy) > 12) {
                        moved = true
                        longPressHandler.removeCallbacks(longPressRunnable)
                        params.x = startX + dx
                        params.y = startY + dy
                        wm.updateViewLayout(container, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    longPressHandler.removeCallbacks(longPressRunnable)
                    if (!moved && !longPressFired && System.currentTimeMillis() - downTime < 500L) {
                        container.visibility = View.INVISIBLE
                        Handler(Looper.getMainLooper()).postDelayed({
                            CaptureCoordinator.triggerCapture(this, autoOcr = false)
                            Handler(Looper.getMainLooper()).postDelayed({
                                container.visibility = View.VISIBLE
                            }, 900L)
                        }, 120L)
                    } else if (moved) {
                        // Snap cleanly to left or right edge
                        val screenW = resources.displayMetrics.widthPixels
                        val margin = (8 * density).toInt()
                        params.x = if (params.x + sizePx / 2 < screenW / 2) margin else screenW - sizePx - margin
                        wm.updateViewLayout(container, params)
                    }
                    true
                }
                else -> false
            }
        }

        wm.addView(container, params)
        bubbleView = container
    }

    private fun removeBubble() {
        bubbleView?.let { view ->
            runCatching { windowManager?.removeView(view) }
        }
        bubbleView = null
    }

    private fun registerShakeSensor() {
        if (sensorManager != null) return
        val sm = getSystemService(SENSOR_SERVICE) as? SensorManager ?: return
        val accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        sm.registerListener(this, accel, SensorManager.SENSOR_DELAY_UI)
        sensorManager = sm
    }

    private fun unregisterShakeSensor() {
        sensorManager?.unregisterListener(this)
        sensorManager = null
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val gx = event.values[0] / SensorManager.GRAVITY_EARTH
        val gy = event.values[1] / SensorManager.GRAVITY_EARTH
        val gz = event.values[2] / SensorManager.GRAVITY_EARTH
        val gForce = sqrt(gx * gx + gy * gy + gz * gz)
        val now = System.currentTimeMillis()
        if (gForce > 2.65f && now - lastShakeTime > 2400L) {
            lastShakeTime = now
            CaptureCoordinator.triggerCapture(this, autoOcr = false)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun registerScreenshotObserver() {
        if (screenshotObserver != null) return
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                super.onChange(selfChange, uri)
                if (uri == null) return
                val uriStr = uri.toString()
                if (uriStr == lastInterceptedUri) return
                handlePossibleSystemScreenshot(uri)
            }
        }
        runCatching {
            contentResolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                observer
            )
            screenshotObserver = observer
        }
    }

    private fun handlePossibleSystemScreenshot(uri: Uri) {
        val projection = arrayOf(
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.Images.Media.DATE_ADDED
        )
        runCatching {
            contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return
                val name = cursor.getString(0) ?: ""
                val relPath = cursor.getString(1) ?: ""
                val addedSec = cursor.getLong(2)
                val nowSec = System.currentTimeMillis() / 1000L
                val isRecent = abs(nowSec - addedSec) <= 8L
                val isSystemShot = (name.contains("screenshot", true) || relPath.contains("screenshot", true)) &&
                    !name.startsWith("GCPShot-", true) &&
                    !relPath.contains("GCPShot", true)
                if (isRecent && isSystemShot) {
                    lastInterceptedUri = uri.toString()
                    val copied = CaptureCoordinator.copyUriToInternalFile(this, uri) ?: return
                    CaptureCoordinator.openCapturedInEditor(this, copied, autoOcr = false)
                }
            }
        }
    }

    private fun unregisterScreenshotObserver() {
        screenshotObserver?.let { contentResolver.unregisterContentObserver(it) }
        screenshotObserver = null
    }

    private fun buildNotification(): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, GcpShotApplication.CHANNEL_CAPTURE_SERVICE)
            .setSmallIcon(R.drawable.ic_gcpshot_brand)
            .setContentTitle("GCPShot Assistente Ativo")
            .setContentText("Toque no botão flutuante ou use seu atalho para capturar e anotar.")
            .setContentIntent(openApp)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    override fun onDestroy() {
        removeBubble()
        unregisterShakeSensor()
        unregisterScreenshotObserver()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "br.com.gestaoculturalpro.gcpshot.STOP_ASSISTANT"
        private const val NOTIFICATION_ID = 4105

        fun sync(context: Context) {
            val state = AppPreferences(context).settings.value
            val needsService = (state.floatingBubbleEnabled && Settings.canDrawOverlays(context)) ||
                state.shakeToCaptureEnabled ||
                state.interceptSystemScreenshots
            val intent = Intent(context, FloatingCaptureService::class.java)
            if (needsService) {
                runCatching { ContextCompat.startForegroundService(context, intent) }
            } else {
                context.stopService(intent)
            }
        }
    }
}
