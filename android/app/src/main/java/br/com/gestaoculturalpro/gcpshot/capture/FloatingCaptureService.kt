package br.com.gestaoculturalpro.gcpshot.capture

import android.animation.ValueAnimator
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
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
import android.util.DisplayMetrics
import android.view.Choreographer
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import br.com.gestaoculturalpro.gcpshot.GcpShotApplication
import br.com.gestaoculturalpro.gcpshot.MainActivity
import br.com.gestaoculturalpro.gcpshot.R
import br.com.gestaoculturalpro.gcpshot.data.AppPreferences
import br.com.gestaoculturalpro.gcpshot.data.BubbleColor
import br.com.gestaoculturalpro.gcpshot.data.BubbleLongPressAction
import br.com.gestaoculturalpro.gcpshot.data.BubbleStyle
import br.com.gestaoculturalpro.gcpshot.data.TouchGestureMode
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Keeps the floating capture bubble, multitouch gesture strip (2/3/4 fingers & edge swipe),
 * Shake-to-Capture sensor and the system screenshot interceptor active in the background.
 *
 * Every overlay window is registered in [overlays]. Before any screenshot the capture code calls
 * [hideForCapture]: all overlay windows are removed from the screen and the screenshot only starts
 * after the compositor has drawn two frames without them, so GCPShot's own buttons never appear in
 * captures. [releaseAfterCapture] puts them back.
 */
class FloatingCaptureService : Service(), SensorEventListener {
    private var windowManager: WindowManager? = null
    private lateinit var preferences: AppPreferences
    private val mainHandler = Handler(Looper.getMainLooper())

    /** Overlays that should be on screen (view -> layout params), in z-order. */
    private val overlays = LinkedHashMap<View, WindowManager.LayoutParams>()
    private val attached = HashSet<View>()
    private var hideDepth = 0

    private var bubbleView: FrameLayout? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var appliedStyle: BubbleStyle? = null
    private var menuView: View? = null
    private var docked = false
    private var positionAnimator: ValueAnimator? = null

    private var gestureView: View? = null
    private var leftEdgeNavView: View? = null
    private var rightEdgeNavView: View? = null
    private var activeGestureMode: TouchGestureMode = TouchGestureMode.DISABLED

    private var sensorManager: SensorManager? = null
    private var screenshotObserver: ContentObserver? = null
    private var lastShakeTime = 0L
    private var lastGestureTriggerTime = 0L
    private var lastInterceptedUri: String? = null

    private val fadeRunnable = Runnable { applyBubbleAlpha(idle = true) }
    private val dockRunnable = Runnable { dockBubble() }
    private val collapseMenuRunnable = Runnable { collapseMenu() }
    private val safetyReleaseRunnable = Runnable {
        if (hideDepth > 0) {
            hideDepth = 0
            reattachOverlays()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        preferences = AppPreferences(this)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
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

        if (state.floatingBubbleEnabled && canOverlay) showBubble(state.bubbleStyle) else removeBubble()
        if (state.touchGestureMode != TouchGestureMode.DISABLED && canOverlay) {
            showGestureZone(state.touchGestureMode)
        } else {
            removeGestureZone()
        }
        if (state.edgeNavGesturesEnabled && canOverlay) showEdgeNavStrips() else removeEdgeNavStrips()
        if (state.shakeToCaptureEnabled) registerShakeSensor() else unregisterShakeSensor()
        if (state.interceptSystemScreenshots) registerScreenshotObserver() else unregisterScreenshotObserver()

        val needsKeepAlive = (state.floatingBubbleEnabled && canOverlay) ||
            (state.touchGestureMode != TouchGestureMode.DISABLED && canOverlay) ||
            (state.edgeNavGesturesEnabled && canOverlay) ||
            state.shakeToCaptureEnabled ||
            state.interceptSystemScreenshots

        if (!needsKeepAlive) stopSelf()
        return START_STICKY
    }

    // ---------------------------------------------------------------------------------------------
    // Overlay registry and capture hiding
    // ---------------------------------------------------------------------------------------------

    private fun overlayWindowType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    private fun attachOverlay(view: View, params: WindowManager.LayoutParams): Boolean {
        overlays[view] = params
        if (hideDepth > 0) return true
        return runCatching {
            windowManager?.addView(view, params)
            attached.add(view)
            true
        }.getOrElse {
            overlays.remove(view)
            false
        }
    }

    private fun detachOverlay(view: View) {
        overlays.remove(view)
        if (attached.remove(view)) runCatching { windowManager?.removeViewImmediate(view) }
    }

    private fun relayout(view: View, params: WindowManager.LayoutParams) {
        overlays[view] = params
        if (view in attached) runCatching { windowManager?.updateViewLayout(view, params) }
    }

    private fun hideAllNow() {
        collapseMenu()
        positionAnimator?.cancel()
        attached.toList().forEach { v -> runCatching { windowManager?.removeViewImmediate(v) } }
        attached.clear()
    }

    private fun reattachOverlays() {
        overlays.forEach { (view, params) ->
            if (view !in attached) {
                runCatching {
                    windowManager?.addView(view, params)
                    attached.add(view)
                }
            }
        }
        if (bubbleView != null) scheduleIdle()
    }

    private fun beginHide(onHidden: () -> Unit) {
        hideDepth++
        mainHandler.removeCallbacks(safetyReleaseRunnable)
        mainHandler.postDelayed(safetyReleaseRunnable, SAFETY_RELEASE_MS)
        if (hideDepth == 1) hideAllNow()
        // Wait until SurfaceFlinger has composed frames without our windows.
        val choreographer = Choreographer.getInstance()
        choreographer.postFrameCallback {
            choreographer.postFrameCallback {
                mainHandler.postDelayed({ onHidden() }, 60L)
            }
        }
    }

    private fun endHide() {
        if (hideDepth == 0) return
        hideDepth--
        if (hideDepth == 0) {
            mainHandler.removeCallbacks(safetyReleaseRunnable)
            reattachOverlays()
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Floating bubble
    // ---------------------------------------------------------------------------------------------

    private fun screenSize(): Pair<Int, Int> {
        val wm = windowManager ?: return resources.displayMetrics.widthPixels to resources.displayMetrics.heightPixels
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.currentWindowMetrics.bounds
            b.width() to b.height()
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            dm.widthPixels to dm.heightPixels
        }
    }

    private fun dp(v: Float): Int = (v * resources.displayMetrics.density).toInt()

    private fun showBubble(style: BubbleStyle) {
        if (bubbleView != null && appliedStyle == style) return
        removeBubble()
        appliedStyle = style
        val sizePx = dp(style.sizeDp.toFloat())
        val color = BubbleColor.fromId(style.colorId)

        val container = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color.fillArgb.toInt())
                setStroke(dp(2f).coerceAtLeast(2), color.strokeArgb.toInt())
            }
            elevation = dp(10f).toFloat()
            contentDescription = "Botão flutuante GCPShot: toque para capturar, duplo toque para página inteira, " +
                if (style.longPressAction == BubbleLongPressAction.EXPAND_MENU) "segure para abrir o menu" else "segure para OCR"
        }
        val icon = ImageView(this).apply {
            setImageResource(R.drawable.ic_gcpshot_brand)
            val pad = (sizePx * 0.17f).toInt()
            setPadding(pad, pad, pad, pad)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        container.addView(icon, FrameLayout.LayoutParams(sizePx, sizePx))

        val (screenW, screenH) = screenSize()
        val (fx, fy, wasDocked) = preferences.loadBubblePosition()
        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (fx * (screenW - sizePx)).toInt()
            y = (fy * (screenH - sizePx)).toInt().coerceIn(0, max(0, screenH - sizePx))
        }
        bubbleParams = params
        bubbleView = container
        docked = wasDocked && style.autoDock
        if (docked) params.x = dockedX(params.x, sizePx, screenW)

        installBubbleTouch(container, params, sizePx)
        if (attachOverlay(container, params)) {
            applyBubbleAlpha(idle = docked)
            scheduleIdle()
        } else {
            bubbleView = null
            bubbleParams = null
        }
    }

    private fun installBubbleTouch(container: FrameLayout, params: WindowManager.LayoutParams, sizePx: Int) {
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var downTime = 0L
        var lastTapTime = 0L
        var pendingSingleTap: Runnable? = null
        var moved = false
        var longPressFired = false
        val slop = dp(8f)

        val longPressRunnable = Runnable {
            if (!moved) {
                longPressFired = true
                pendingSingleTap?.let { mainHandler.removeCallbacks(it) }
                pendingSingleTap = null
                container.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                when (appliedStyle?.longPressAction ?: BubbleLongPressAction.EXPAND_MENU) {
                    BubbleLongPressAction.EXPAND_MENU -> toggleMenu()
                    BubbleLongPressAction.OCR -> triggerOverlayCapture(autoOcr = true, scrolling = false)
                }
            }
        }

        container.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    wakeBubble()
                    positionAnimator?.cancel()
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    downTime = System.currentTimeMillis()
                    moved = false
                    longPressFired = false
                    mainHandler.postDelayed(longPressRunnable, 500L)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (moved || abs(dx) > slop || abs(dy) > slop) {
                        if (!moved) {
                            moved = true
                            mainHandler.removeCallbacks(longPressRunnable)
                            collapseMenu()
                            docked = false
                        }
                        val (sw, sh) = screenSize()
                        params.x = (startX + dx).coerceIn(-sizePx / 2, sw - sizePx / 2)
                        params.y = (startY + dy).coerceIn(0, max(0, sh - sizePx))
                        relayout(container, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    if (moved) {
                        settleAfterDrag(container, params, sizePx)
                    } else if (!longPressFired && event.actionMasked == MotionEvent.ACTION_UP &&
                        System.currentTimeMillis() - downTime < 480L
                    ) {
                        when {
                            docked -> undockBubble()
                            menuView != null -> collapseMenu()
                            else -> {
                                val now = System.currentTimeMillis()
                                if (now - lastTapTime <= 300L) {
                                    lastTapTime = 0L
                                    pendingSingleTap?.let { mainHandler.removeCallbacks(it) }
                                    pendingSingleTap = null
                                    triggerOverlayCapture(autoOcr = false, scrolling = true)
                                } else {
                                    lastTapTime = now
                                    val single = Runnable { triggerOverlayCapture(autoOcr = false, scrolling = false) }
                                    pendingSingleTap = single
                                    mainHandler.postDelayed(single, 310L)
                                }
                            }
                        }
                    }
                    scheduleIdle()
                    true
                }
                else -> false
            }
        }
    }

    private fun settleAfterDrag(container: View, params: WindowManager.LayoutParams, sizePx: Int) {
        val (sw, _) = screenSize()
        val style = appliedStyle ?: BubbleStyle()
        val margin = dp(8f)
        val target = when {
            // Dragging most of the bubble past the edge collapses it there.
            style.autoDock && (params.x < -sizePx / 4 || params.x > sw - sizePx * 3 / 4) -> {
                docked = true
                dockedX(params.x, sizePx, sw)
            }
            style.snapToEdge -> if (params.x + sizePx / 2 < sw / 2) margin else sw - sizePx - margin
            else -> params.x.coerceIn(0, sw - sizePx)
        }
        animateBubbleX(container, params, target)
        applyBubbleAlpha(idle = docked)
        saveBubblePosition()
    }

    private fun dockedX(currentX: Int, sizePx: Int, screenW: Int): Int =
        if (currentX + sizePx / 2 < screenW / 2) -(sizePx * 0.55f).toInt() else screenW - (sizePx * 0.45f).toInt()

    private fun animateBubbleX(view: View, params: WindowManager.LayoutParams, targetX: Int) {
        positionAnimator?.cancel()
        val from = params.x
        if (from == targetX) {
            relayout(view, params)
            return
        }
        positionAnimator = ValueAnimator.ofInt(from, targetX).apply {
            duration = 220L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                params.x = it.animatedValue as Int
                relayout(view, params)
            }
            start()
        }
    }

    private fun saveBubblePosition() {
        val params = bubbleParams ?: return
        val sizePx = params.width
        val (sw, sh) = screenSize()
        val xFrac = if (params.x + sizePx / 2 < sw / 2) 0f else 1f
        val yFrac = params.y.toFloat() / max(1, sh - sizePx)
        preferences.saveBubblePosition(xFrac, yFrac, docked)
    }

    private fun applyBubbleAlpha(idle: Boolean) {
        val view = bubbleView ?: return
        val style = appliedStyle ?: return
        val target = (if (idle) style.idleOpacity else style.activeOpacity) / 100f
        view.animate().alpha(target).setDuration(if (idle) 400L else 120L).start()
    }

    private fun wakeBubble() {
        mainHandler.removeCallbacks(fadeRunnable)
        mainHandler.removeCallbacks(dockRunnable)
        applyBubbleAlpha(idle = false)
    }

    private fun scheduleIdle() {
        mainHandler.removeCallbacks(fadeRunnable)
        mainHandler.removeCallbacks(dockRunnable)
        val style = appliedStyle ?: return
        if (bubbleView == null || menuView != null) return
        if (style.idleFadeSeconds > 0 && !docked) {
            mainHandler.postDelayed(fadeRunnable, style.idleFadeSeconds * 1000L)
        }
        if (style.autoDock && !docked) {
            mainHandler.postDelayed(dockRunnable, style.dockDelaySeconds * 1000L)
        }
    }

    private fun dockBubble() {
        val view = bubbleView ?: return
        val params = bubbleParams ?: return
        if (menuView != null || hideDepth > 0) return
        val (sw, _) = screenSize()
        docked = true
        animateBubbleX(view, params, dockedX(params.x, params.width, sw))
        applyBubbleAlpha(idle = true)
        saveBubblePosition()
    }

    private fun undockBubble() {
        val view = bubbleView ?: return
        val params = bubbleParams ?: return
        val (sw, _) = screenSize()
        docked = false
        val margin = dp(8f)
        val target = if (params.x + params.width / 2 < sw / 2) margin else sw - params.width - margin
        animateBubbleX(view, params, target)
        applyBubbleAlpha(idle = false)
        saveBubblePosition()
        scheduleIdle()
    }

    private fun removeBubble() {
        collapseMenu()
        positionAnimator?.cancel()
        mainHandler.removeCallbacks(fadeRunnable)
        mainHandler.removeCallbacks(dockRunnable)
        bubbleView?.let { detachOverlay(it) }
        bubbleView = null
        bubbleParams = null
        appliedStyle = null
    }

    // ---------------------------------------------------------------------------------------------
    // Expandable action menu
    // ---------------------------------------------------------------------------------------------

    private fun toggleMenu() {
        if (menuView != null) collapseMenu() else expandMenu()
    }

    private fun expandMenu() {
        val bParams = bubbleParams ?: return
        if (hideDepth > 0) return
        if (docked) undockBubble()
        val style = appliedStyle ?: BubbleStyle()
        val color = BubbleColor.fromId(style.colorId)
        val btn = dp(42f)
        val gap = dp(4f)
        val pad = dp(6f)

        data class Action(val icon: Int, val label: String, val run: () -> Unit)
        val actions = listOf(
            Action(R.drawable.ic_bubble_capture, "Capturar tela") { triggerOverlayCapture(false, false) },
            Action(R.drawable.ic_bubble_scroll, "Página inteira (rolagem)") { triggerOverlayCapture(false, true) },
            Action(R.drawable.ic_bubble_ocr, "Capturar e extrair texto") { triggerOverlayCapture(true, false) },
            Action(R.drawable.ic_bubble_color, "Live Color") { triggerOverlayCapture(false, false, colorPick = true) },
            Action(R.drawable.ic_bubble_dock, "Recolher na borda") { collapseMenu(); dockBubble() },
            Action(R.drawable.ic_bubble_close, "Fechar menu") { collapseMenu() }
        )

        val iconTint = if (color == BubbleColor.SNOW) Color.parseColor("#1E1B4B") else Color.WHITE
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                cornerRadius = (btn + pad * 2) / 2f
                setColor(color.fillArgb.toInt())
                setStroke(dp(1.5f).coerceAtLeast(1), color.strokeArgb.toInt())
            }
            elevation = dp(10f).toFloat()
            alpha = max(style.activeOpacity, 85) / 100f
        }
        actions.forEachIndexed { i, action ->
            val iv = ImageView(this).apply {
                setImageResource(action.icon)
                setColorFilter(iconTint)
                val p = dp(9f)
                setPadding(p, p, p, p)
                contentDescription = action.label
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor((color.strokeArgb.toInt() and 0x00FFFFFF) or 0x33000000)
                }
                setOnClickListener { action.run() }
            }
            row.addView(iv, LinearLayout.LayoutParams(btn, btn).apply { if (i > 0) marginStart = gap })
        }

        val menuW = actions.size * btn + (actions.size - 1) * gap + pad * 2
        val menuH = btn + pad * 2
        val (sw, sh) = screenSize()
        val bubbleOnRight = bParams.x + bParams.width / 2 >= sw / 2
        val spacing = dp(8f)
        var mx = if (bubbleOnRight) bParams.x - menuW - spacing else bParams.x + bParams.width + spacing
        var my = bParams.y + bParams.width / 2 - menuH / 2
        if (mx < dp(4f) || mx + menuW > sw - dp(4f)) {
            // Not enough room beside the bubble: place it above (or below) instead.
            mx = ((sw - menuW) / 2).coerceAtLeast(0)
            my = if (bParams.y - menuH - spacing > 0) bParams.y - menuH - spacing else bParams.y + bParams.width + spacing
        }
        my = my.coerceIn(0, max(0, sh - menuH))

        val params = WindowManager.LayoutParams(
            menuW,
            menuH,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = mx
            y = my
        }
        row.setOnTouchListener { _, ev ->
            if (ev.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                collapseMenu()
                true
            } else {
                false
            }
        }
        if (attachOverlay(row, params)) {
            menuView = row
            row.scaleX = 0.85f
            row.scaleY = 0.85f
            row.animate().scaleX(1f).scaleY(1f).setDuration(140L).start()
            mainHandler.removeCallbacks(fadeRunnable)
            mainHandler.removeCallbacks(dockRunnable)
            mainHandler.postDelayed(collapseMenuRunnable, 7000L)
        }
    }

    private fun collapseMenu() {
        mainHandler.removeCallbacks(collapseMenuRunnable)
        val menu = menuView ?: return
        menuView = null
        detachOverlay(menu)
        scheduleIdle()
    }

    private fun triggerOverlayCapture(autoOcr: Boolean, scrolling: Boolean, colorPick: Boolean = false) {
        collapseMenu()
        // Hiding of every overlay happens inside the capture paths (see hideForCapture).
        if (scrolling) {
            CaptureCoordinator.triggerScrollingCapture(this)
        } else {
            CaptureCoordinator.triggerCapture(this, autoOcr = autoOcr, delayMs = 60L, colorPick = colorPick)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val style = appliedStyle ?: return
        // Rebuild at the saved relative position for the new orientation.
        bubbleView?.let { detachOverlay(it) }
        collapseMenu()
        bubbleView = null
        bubbleParams = null
        appliedStyle = null
        showBubble(style)
    }

    // ---------------------------------------------------------------------------------------------
    // Gesture strips
    // ---------------------------------------------------------------------------------------------

    private fun showGestureZone(mode: TouchGestureMode) {
        if (gestureView != null && activeGestureMode == mode) return
        removeGestureZone()
        val density = resources.displayMetrics.density

        if (mode == TouchGestureMode.EDGE_SWIPE_IN) {
            val handle = FrameLayout(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadii = floatArrayOf(12 * density, 12 * density, 0f, 0f, 0f, 0f, 12 * density, 12 * density)
                    setColor(Color.parseColor("#668B5CF6"))
                }
                contentDescription = "Alça lateral GCPShot: deslize para dentro para capturar"
            }
            val params = WindowManager.LayoutParams(
                dp(18f),
                dp(112f),
                overlayWindowType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL }
            var startX = 0f
            var fired = false
            handle.setOnTouchListener { _, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = ev.rawX
                        fired = false
                    }
                    MotionEvent.ACTION_MOVE -> if (!fired && startX - ev.rawX >= 42f * density) {
                        fired = true
                        fireGestureCapture()
                    }
                }
                true
            }
            if (attachOverlay(handle, params)) {
                gestureView = handle
                activeGestureMode = mode
            }
            return
        }

        val strip = FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            contentDescription = "Faixa de gestos multitoque GCPShot"
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            dp(44f),
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL }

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
                        if (avgY(ev) - startAvgY >= 48f * density) {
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

        if (attachOverlay(strip, params)) {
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
        val density = resources.displayMetrics.density
        val yOffset = (screenSize().second * 0.14f).toInt()

        fun createEdgeStrip(isLeft: Boolean): View {
            val view = FrameLayout(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    val r = 10 * density
                    cornerRadii = if (isLeft) floatArrayOf(0f, 0f, r, r, r, r, 0f, 0f) else floatArrayOf(r, r, 0f, 0f, 0f, 0f, r, r)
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
                    }
                }
                true
            }
            return view
        }

        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        val leftView = createEdgeStrip(isLeft = true)
        val rightView = createEdgeStrip(isLeft = false)
        val leftParams = WindowManager.LayoutParams(dp(14f), dp(132f), overlayWindowType(), flags, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            y = yOffset
        }
        val rightParams = WindowManager.LayoutParams(dp(14f), dp(132f), overlayWindowType(), flags, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            y = yOffset
        }
        if (attachOverlay(leftView, leftParams)) leftEdgeNavView = leftView
        if (attachOverlay(rightView, rightParams)) rightEdgeNavView = rightView
    }

    private fun removeEdgeNavStrips() {
        leftEdgeNavView?.let { detachOverlay(it) }
        rightEdgeNavView?.let { detachOverlay(it) }
        leftEdgeNavView = null
        rightEdgeNavView = null
    }

    private fun removeGestureZone() {
        gestureView?.let { detachOverlay(it) }
        gestureView = null
        activeGestureMode = TouchGestureMode.DISABLED
    }

    // ---------------------------------------------------------------------------------------------
    // Shake + system screenshot interception
    // ---------------------------------------------------------------------------------------------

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
                if (uri.toString() == lastInterceptedUri) return
                handlePossibleSystemScreenshot(uri)
            }
        }
        runCatching {
            contentResolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer)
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
        mainHandler.removeCallbacksAndMessages(null)
        removeBubble()
        removeGestureZone()
        removeEdgeNavStrips()
        overlays.keys.toList().forEach { detachOverlay(it) }
        unregisterShakeSensor()
        unregisterScreenshotObserver()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "br.com.gestaoculturalpro.gcpshot.STOP_ASSISTANT"
        private const val NOTIFICATION_ID = 4105
        private const val SAFETY_RELEASE_MS = 120_000L

        @Volatile
        private var activeInstance: FloatingCaptureService? = null

        private val main = Handler(Looper.getMainLooper())

        /**
         * Removes every GCPShot overlay from the screen and calls [onHidden] (main thread) once the
         * screen has been redrawn without them. Each call must be balanced by [releaseAfterCapture].
         */
        fun hideForCapture(onHidden: () -> Unit) {
            main.post {
                val svc = activeInstance
                if (svc == null) onHidden() else svc.beginHide(onHidden)
            }
        }

        fun releaseAfterCapture() {
            main.post { activeInstance?.endHide() }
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
