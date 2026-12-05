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
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import br.com.gestaoculturalpro.gcpshot.GcpShotApplication
import br.com.gestaoculturalpro.gcpshot.MainActivity
import br.com.gestaoculturalpro.gcpshot.R
import br.com.gestaoculturalpro.gcpshot.data.AppPreferences
import br.com.gestaoculturalpro.gcpshot.data.TouchGestureMode
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Keeps the floating capture bubble, multitouch screen gesture strip (2/3/4 fingers & edge swipe),
 * Shake-to-Capture sensor, and System Screenshot Auto-Interceptor active in the background.
 */
class FloatingCaptureService : Service(), SensorEventListener {
    private var windowManager: WindowManager? = null
    private var bubbleView: View? = null
    private var gestureView: View? = null
    private var leftEdgeNavView: View? = null
    private var rightEdgeNavView: View? = null
    private var activeGestureMode: TouchGestureMode = TouchGestureMode.DISABLED
    private var sensorManager: SensorManager? = null
    private var screenshotObserver: ContentObserver? = null
    private var lastShakeTime = 0L
    private var lastGestureTriggerTime = 0L
    private var lastInterceptedUri: String? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var preferences: AppPreferences

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        preferences = AppPreferences(this)
        activeInstance = this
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
        val canOverlay = Settings.canDrawOverlays(this)

        if (state.floatingBubbleEnabled && canOverlay) {
            showBubbleIfNeeded()
        } else {
            removeBubble()
        }

        if (state.touchGestureMode != TouchGestureMode.DISABLED && canOverlay) {
            showGestureZone(state.touchGestureMode)
        } else {
            removeGestureZone()
        }

        if (state.edgeNavGesturesEnabled && canOverlay) {
            showEdgeNavStrips()
        } else {
            removeEdgeNavStrips()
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

        val needsKeepAlive = (state.floatingBubbleEnabled && canOverlay) ||
            (state.touchGestureMode != TouchGestureMode.DISABLED && canOverlay) ||
            (state.edgeNavGesturesEnabled && canOverlay) ||
            state.shakeToCaptureEnabled ||
            state.interceptSystemScreenshots

        if (!needsKeepAlive) {
            stopSelf()
        }

        return START_STICKY
    }

    private fun overlayWindowType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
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
            contentDescription = "Botão flutuante GCPShot: toque para capturar, duplo toque para página inteira, segure para OCR"
        }

        val icon = ImageView(this).apply {
            setImageResource(R.drawable.ic_gcpshot_brand)
            setPadding(padPx, padPx, padPx, padPx)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        container.addView(icon, FrameLayout.LayoutParams(sizePx, sizePx))

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            overlayWindowType(),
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
        var lastTapTime = 0L
        var pendingSingleTap: Runnable? = null
        var moved = false
        var longPressFired = false

        val longPressRunnable = Runnable {
            if (!moved) {
                longPressFired = true
                pendingSingleTap?.let { mainHandler.removeCallbacks(it) }
                pendingSingleTap = null
                triggerOverlayCapture(autoOcr = true, scrolling = false)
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
                    mainHandler.postDelayed(longPressRunnable, 520L)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 12 || abs(dy) > 12) {
                        moved = true
                        mainHandler.removeCallbacks(longPressRunnable)
                        params.x = startX + dx
                        params.y = startY + dy
                        wm.updateViewLayout(container, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    if (!moved && !longPressFired && System.currentTimeMillis() - downTime < 480L) {
                        val now = System.currentTimeMillis()
                        if (now - lastTapTime <= 300L) {
                            // Double tap -> Full-page scrolling capture!
                            lastTapTime = 0L
                            pendingSingleTap?.let { mainHandler.removeCallbacks(it) }
                            pendingSingleTap = null
                            triggerOverlayCapture(autoOcr = false, scrolling = true)
                        } else {
                            lastTapTime = now
                            val single = Runnable {
                                triggerOverlayCapture(autoOcr = false, scrolling = false)
                            }
                            pendingSingleTap = single
                            mainHandler.postDelayed(single, 310L)
                        }
                    } else if (moved) {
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

        runCatching {
            wm.addView(container, params)
            bubbleView = container
        }
    }

    private fun triggerOverlayCapture(autoOcr: Boolean, scrolling: Boolean) {
        setOverlaysVisible(false)
        mainHandler.postDelayed({
            if (scrolling) {
                CaptureCoordinator.triggerScrollingCapture(this)
            } else {
                CaptureCoordinator.triggerCapture(this, autoOcr = autoOcr, delayMs = 120L)
                mainHandler.postDelayed({ setOverlaysVisible(true) }, 1100L)
            }
        }, 120L)
    }

    private fun showGestureZone(mode: TouchGestureMode) {
        if (gestureView != null && activeGestureMode == mode) return
        removeGestureZone()
        val wm = (windowManager ?: getSystemService(WINDOW_SERVICE) as WindowManager).also { windowManager = it }
        val density = resources.displayMetrics.density

        if (mode == TouchGestureMode.EDGE_SWIPE_IN) {
            val handleW = (18 * density).toInt()
            val handleH = (112 * density).toInt()
            val handle = FrameLayout(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadii = floatArrayOf(12 * density, 12 * density, 0f, 0f, 0f, 0f, 12 * density, 12 * density)
                    setColor(Color.parseColor("#668B5CF6"))
                }
                contentDescription = "Alça lateral GCPShot: deslize para dentro para capturar"
            }
            val params = WindowManager.LayoutParams(
                handleW,
                handleH,
                overlayWindowType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.END or Gravity.CENTER_VERTICAL
            }
            var startX = 0f
            var fired = false
            handle.setOnTouchListener { _, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = ev.rawX
                        fired = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (!fired && startX - ev.rawX >= 42f * density) {
                            fired = true
                            fireGestureCapture()
                        }
                        true
                    }
                    else -> true
                }
            }
            runCatching {
                wm.addView(handle, params)
                gestureView = handle
                activeGestureMode = mode
            }
            return
        }

        // Multitouch 2/3/4-finger swipe down or 4-finger hold along a subtle non-intrusive top gesture strip
        val stripHeight = (44 * density).toInt()
        val strip = FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            contentDescription = "Faixa de gestos multitoque GCPShot"
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            stripHeight,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        }

        val requiredFingers = when (mode) {
            TouchGestureMode.SWIPE_DOWN_2_FINGERS -> 2
            TouchGestureMode.SWIPE_DOWN_3_FINGERS -> 3
            TouchGestureMode.SWIPE_DOWN_4_FINGERS, TouchGestureMode.HOLD_4_FINGERS -> 4
            else -> 3
        }
        var maxPointersSeen = 0
        var startAvgY = 0f
        var fired = false
        val holdRunnable = Runnable {
            if (!fired && mode == TouchGestureMode.HOLD_4_FINGERS && maxPointersSeen >= 4) {
                fired = true
                fireGestureCapture()
            }
        }

        strip.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    maxPointersSeen = ev.pointerCount
                    startAvgY = avgY(ev)
                    fired = false
                    true
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    if (ev.pointerCount > maxPointersSeen) maxPointersSeen = ev.pointerCount
                    if (ev.pointerCount == requiredFingers) {
                        startAvgY = avgY(ev)
                        if (mode == TouchGestureMode.HOLD_4_FINGERS) {
                            mainHandler.removeCallbacks(holdRunnable)
                            mainHandler.postDelayed(holdRunnable, 260L)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (ev.pointerCount > maxPointersSeen) maxPointersSeen = ev.pointerCount
                    if (!fired && mode != TouchGestureMode.HOLD_4_FINGERS && maxPointersSeen >= requiredFingers) {
                        val dy = avgY(ev) - startAvgY
                        if (dy >= 48f * density) {
                            fired = true
                            fireGestureCapture()
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(holdRunnable)
                    maxPointersSeen = 0
                    fired = false
                    true
                }
                else -> false
            }
        }

        runCatching {
            wm.addView(strip, params)
            gestureView = strip
            activeGestureMode = mode
        }
    }

    private fun avgY(ev: MotionEvent): Float {
        if (ev.pointerCount <= 0) return ev.y
        var sum = 0f
        for (i in 0 until ev.pointerCount) sum += ev.getY(i)
        return sum / ev.pointerCount
    }

    private fun fireGestureCapture() {
        val now = System.currentTimeMillis()
        if (now - lastGestureTriggerTime < 1400L) return
        lastGestureTriggerTime = now
        triggerOverlayCapture(autoOcr = false, scrolling = false)
    }

    private fun showEdgeNavStrips() {
        if (leftEdgeNavView != null && rightEdgeNavView != null) return
        removeEdgeNavStrips()
        val wm = (windowManager ?: getSystemService(WINDOW_SERVICE) as WindowManager).also { windowManager = it }
        val density = resources.displayMetrics.density
        val stripW = (14 * density).toInt()
        val stripH = (132 * density).toInt()
        val yOffset = (resources.displayMetrics.heightPixels * 0.14f).toInt()

        fun createEdgeStrip(isLeft: Boolean): View {
            val view = FrameLayout(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    val r = 10 * density
                    cornerRadii = if (isLeft) {
                        floatArrayOf(0f, 0f, r, r, r, r, 0f, 0f)
                    } else {
                        floatArrayOf(r, r, 0f, 0f, 0f, 0f, r, r)
                    }
                    setColor(Color.parseColor("#338B5CF6"))
                }
                contentDescription = if (isLeft) "Borda esquerda: deslize para voltar" else "Borda direita: deslize para avançar/alternar"
            }
            var startX = 0f
            var fired = false
            view.setOnTouchListener { _, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = ev.rawX
                        fired = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = ev.rawX - startX
                        if (!fired && isLeft && dx >= 38f * density) {
                            fired = true
                            GcpShotAccessibilityService.instance?.performEdgeBack()
                        } else if (!fired && !isLeft && dx <= -38f * density) {
                            fired = true
                            GcpShotAccessibilityService.instance?.performEdgeForwardOrRecents()
                        }
                        true
                    }
                    else -> true
                }
            }
            return view
        }

        val leftView = createEdgeStrip(isLeft = true)
        val rightView = createEdgeStrip(isLeft = false)
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN

        val leftParams = WindowManager.LayoutParams(stripW, stripH, overlayWindowType(), flags, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            y = yOffset
        }
        val rightParams = WindowManager.LayoutParams(stripW, stripH, overlayWindowType(), flags, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            y = yOffset
        }

        runCatching {
            wm.addView(leftView, leftParams)
            leftEdgeNavView = leftView
        }
        runCatching {
            wm.addView(rightView, rightParams)
            rightEdgeNavView = rightView
        }
    }

    private fun removeEdgeNavStrips() {
        leftEdgeNavView?.let { v -> runCatching { windowManager?.removeView(v) } }
        rightEdgeNavView?.let { v -> runCatching { windowManager?.removeView(v) } }
        leftEdgeNavView = null
        rightEdgeNavView = null
    }

    private fun setOverlaysVisible(visible: Boolean) {
        val vis = if (visible) View.VISIBLE else View.INVISIBLE
        bubbleView?.visibility = vis
        gestureView?.visibility = vis
        leftEdgeNavView?.visibility = vis
        rightEdgeNavView?.visibility = vis
    }

    private fun removeBubble() {
        bubbleView?.let { view ->
            runCatching { windowManager?.removeView(view) }
        }
        bubbleView = null
    }

    private fun removeGestureZone() {
        gestureView?.let { view ->
            runCatching { windowManager?.removeView(view) }
        }
        gestureView = null
        activeGestureMode = TouchGestureMode.DISABLED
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
            .setContentText("Toque no botão flutuante, gestos ou atalho físico para capturar.")
            .setContentIntent(openApp)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    override fun onDestroy() {
        if (activeInstance === this) activeInstance = null
        removeBubble()
        removeGestureZone()
        removeEdgeNavStrips()
        unregisterShakeSensor()
        unregisterScreenshotObserver()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "br.com.gestaoculturalpro.gcpshot.STOP_ASSISTANT"
        private const val NOTIFICATION_ID = 4105

        @Volatile
        private var activeInstance: FloatingCaptureService? = null

        fun setTemporarilyHidden(hidden: Boolean) {
            val svc = activeInstance ?: return
            svc.mainHandler.post {
                svc.setOverlaysVisible(!hidden)
            }
        }

        fun sync(context: Context) {
            val state = AppPreferences(context).settings.value
            val canOverlay = Settings.canDrawOverlays(context)
            val needsService = (state.floatingBubbleEnabled && canOverlay) ||
                (state.touchGestureMode != TouchGestureMode.DISABLED && canOverlay) ||
                (state.edgeNavGesturesEnabled && canOverlay) ||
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
