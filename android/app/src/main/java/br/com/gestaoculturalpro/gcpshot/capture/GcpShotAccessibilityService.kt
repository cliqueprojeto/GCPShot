package br.com.gestaoculturalpro.gcpshot.capture

import android.accessibilityservice.AccessibilityButtonController
import android.accessibilityservice.AccessibilityGestureEvent
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.GestureDescription
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.KeyEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import androidx.annotation.RequiresApi
import br.com.gestaoculturalpro.gcpshot.data.AppPreferences
import br.com.gestaoculturalpro.gcpshot.data.HardwareShortcutMode
import br.com.gestaoculturalpro.gcpshot.data.TouchGestureMode
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Native AccessibilityService enabling:
 * 1. Android System Floating Accessibility Button -> 1-tap instant zero-dialog screenshot!
 * 2. Physical button combos (Vol- + Power, Vol+ + Power, Vol+ & Vol-, Long Vol-, Double Vol+, Triple Vol-)
 * 3. Multitouch accessibility gestures (2/3/4-finger swipe down & 4-finger tap/hold)
 * 4. Direct Android 11+ takeScreenshot() with ZERO "Share your screen" dialog
 * 5. Automatic Full-Page Scrolling Capture with pixel-accurate ScrollStitcher!
 */
class GcpShotAccessibilityService : AccessibilityService() {
    private lateinit var preferences: AppPreferences
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val isCapturing = AtomicBoolean(false)
    private val isScrollingCapture = AtomicBoolean(false)

    private var volUpPressed = false
    private var volDownPressed = false
    private var powerPressed = false
    private var lastVolUpTapMs = 0L
    private var volDownTapTimestamps = ArrayDeque<Long>()
    private var volDownLongRunnable: Runnable? = null

    private var accessibilityButtonCallback: AccessibilityButtonController.AccessibilityButtonCallback? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        preferences = AppPreferences(this)
        instance = this
        applyDynamicServiceFlags()
        preferenceWatcher = mainScopeWatch()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val cb = object : AccessibilityButtonController.AccessibilityButtonCallback() {
                override fun onClicked(controller: AccessibilityButtonController) {
                    captureScreenDirectly(autoOcr = false, delayMs = 200L)
                }

                override fun onAvailabilityChanged(
                    controller: AccessibilityButtonController,
                    available: Boolean
                ) = Unit
            }
            accessibilityButtonCallback = cb
            runCatching {
                accessibilityButtonController.registerAccessibilityButtonCallback(cb, mainHandler)
            }
        }
    }

    private var preferenceWatcher: android.content.SharedPreferences.OnSharedPreferenceChangeListener? = null

    private fun mainScopeWatch(): android.content.SharedPreferences.OnSharedPreferenceChangeListener {
        val sp = getSharedPreferences("gcpshot_prefs", MODE_PRIVATE)
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "shortcut_mode") mainHandler.post { applyDynamicServiceFlags() }
        }
        sp.registerOnSharedPreferenceChangeListener(listener)
        return listener
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
        preferenceWatcher?.let {
            getSharedPreferences("gcpshot_prefs", MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(it)
        }
        volDownLongRunnable?.let { mainHandler.removeCallbacks(it) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            accessibilityButtonCallback?.let { cb ->
                runCatching { accessibilityButtonController.unregisterAccessibilityButtonCallback(cb) }
            }
            accessibilityButtonCallback = null
        }
        ioExecutor.shutdown()
        super.onDestroy()
    }

    override fun onGesture(gestureEvent: AccessibilityGestureEvent): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val gestureMode = preferences.settings.value.touchGestureMode
            val matched = when (gestureMode) {
                TouchGestureMode.SWIPE_DOWN_2_FINGERS ->
                    gestureEvent.gestureId == GESTURE_2_FINGER_SWIPE_DOWN
                TouchGestureMode.SWIPE_DOWN_3_FINGERS ->
                    gestureEvent.gestureId == GESTURE_3_FINGER_SWIPE_DOWN
                TouchGestureMode.SWIPE_DOWN_4_FINGERS ->
                    gestureEvent.gestureId == GESTURE_4_FINGER_SWIPE_DOWN
                TouchGestureMode.HOLD_4_FINGERS ->
                    gestureEvent.gestureId == GESTURE_4_FINGER_SINGLE_TAP ||
                        gestureEvent.gestureId == GESTURE_4_FINGER_DOUBLE_TAP
                else -> false
            }
            if (matched) {
                captureScreenDirectly(autoOcr = false, delayMs = 180L)
                return true
            }
        }
        return super.onGesture(gestureEvent)
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val mode = preferences.settings.value.shortcutMode
        if (mode == HardwareShortcutMode.DISABLED) return false

        when (mode) {
            HardwareShortcutMode.VOLUME_DOWN_POWER -> {
                if (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
                    volDownPressed = event.action == KeyEvent.ACTION_DOWN
                } else if (event.keyCode == KeyEvent.KEYCODE_POWER) {
                    powerPressed = event.action == KeyEvent.ACTION_DOWN
                }
                if (volDownPressed && powerPressed && event.action == KeyEvent.ACTION_DOWN) {
                    volDownPressed = false
                    powerPressed = false
                    captureScreenDirectly(autoOcr = false, delayMs = 120L)
                    return true
                }
            }

            HardwareShortcutMode.VOLUME_UP_POWER -> {
                if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                    volUpPressed = event.action == KeyEvent.ACTION_DOWN
                } else if (event.keyCode == KeyEvent.KEYCODE_POWER) {
                    powerPressed = event.action == KeyEvent.ACTION_DOWN
                }
                if (volUpPressed && powerPressed && event.action == KeyEvent.ACTION_DOWN) {
                    volUpPressed = false
                    powerPressed = false
                    captureScreenDirectly(autoOcr = false, delayMs = 120L)
                    return true
                }
            }

            HardwareShortcutMode.VOLUME_BOTH -> {
                if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                    volUpPressed = event.action == KeyEvent.ACTION_DOWN
                } else if (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
                    volDownPressed = event.action == KeyEvent.ACTION_DOWN
                }
                if (volUpPressed && volDownPressed && event.action == KeyEvent.ACTION_DOWN) {
                    volUpPressed = false
                    volDownPressed = false
                    captureScreenDirectly(autoOcr = false, delayMs = 140L)
                    return true
                }
            }

            HardwareShortcutMode.LONG_VOLUME_DOWN -> {
                if (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
                    if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                        val runnable = Runnable {
                            captureScreenDirectly(autoOcr = false, delayMs = 140L)
                        }
                        volDownLongRunnable = runnable
                        mainHandler.postDelayed(runnable, 580L)
                    } else if (event.action == KeyEvent.ACTION_UP) {
                        volDownLongRunnable?.let { mainHandler.removeCallbacks(it) }
                        volDownLongRunnable = null
                    }
                }
            }

            HardwareShortcutMode.DOUBLE_VOLUME_UP -> {
                if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    val now = System.currentTimeMillis()
                    if (now - lastVolUpTapMs <= 380L) {
                        lastVolUpTapMs = 0L
                        captureScreenDirectly(autoOcr = false, delayMs = 140L)
                        return true
                    }
                    lastVolUpTapMs = now
                }
            }

            HardwareShortcutMode.TRIPLE_VOLUME_DOWN -> {
                if (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    val now = System.currentTimeMillis()
                    volDownTapTimestamps.addLast(now)
                    while (volDownTapTimestamps.size > 3) volDownTapTimestamps.removeFirst()
                    if (volDownTapTimestamps.size == 3 && now - volDownTapTimestamps.first() <= 750L) {
                        volDownTapTimestamps.clear()
                        captureScreenDirectly(autoOcr = false, delayMs = 140L)
                        return true
                    }
                }
            }

            HardwareShortcutMode.DISABLED -> Unit
        }
        return false
    }

    fun dismissNotificationShade(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
        } else {
            performGlobalAction(GLOBAL_ACTION_BACK)
        }

    fun performEdgeBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    fun performEdgeForwardOrRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)

    /**
     * Captures the screen directly via Android 11+ takeScreenshot() with ZERO confirmation dialog.
     * GCPShot overlays are removed (and the screen redrawn) before the shot, kept hidden through
     * rate-limit retries and restored only after the image has been taken.
     */
    fun captureScreenDirectly(autoOcr: Boolean, delayMs: Long = 180L, colorPick: Boolean = false) {
        if (!isCapturing.compareAndSet(false, true)) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                FloatingCaptureService.hideForCapture {
                    mainHandler.postDelayed({
                        performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
                        mainHandler.postDelayed({ FloatingCaptureService.releaseAfterCapture() }, 900L)
                        isCapturing.set(false)
                    }, delayMs)
                }
            } else {
                isCapturing.set(false)
            }
            return
        }
        FloatingCaptureService.hideForCapture {
            mainHandler.postDelayed({ attemptDirectScreenshot(autoOcr, colorPick, attempt = 0) }, delayMs)
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun attemptDirectScreenshot(autoOcr: Boolean, colorPick: Boolean, attempt: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        takeScreenshot(
            Display.DEFAULT_DISPLAY,
            mainExecutor,
            object : TakeScreenshotCallback {
                override fun onSuccess(screenshot: ScreenshotResult) {
                    FloatingCaptureService.releaseAfterCapture()
                    ioExecutor.execute {
                        try {
                            val software = screenshotToBitmap(screenshot)
                            if (software != null) {
                                val saved = CaptureCoordinator.saveBitmapToInternalLibrary(
                                    this@GcpShotAccessibilityService,
                                    software,
                                    prefix = if (colorPick) "LiveColor" else "GCPShot"
                                )
                                software.recycle()
                                mainHandler.post {
                                    CaptureCoordinator.openCapturedInEditor(
                                        this@GcpShotAccessibilityService,
                                        saved,
                                        autoOcr = autoOcr,
                                        colorPick = colorPick
                                    )
                                }
                            }
                        } catch (_: Throwable) {
                        } finally {
                            isCapturing.set(false)
                        }
                    }
                }

                override fun onFailure(errorCode: Int) {
                    // Android enforces a minimum interval between accessibility screenshots: retry
                    // quietly, keeping the overlays hidden, instead of opening the MediaProjection dialog.
                    if (errorCode == ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT && attempt < 3) {
                        mainHandler.postDelayed({ attemptDirectScreenshot(autoOcr, colorPick, attempt + 1) }, 700L)
                        return
                    }
                    FloatingCaptureService.releaseAfterCapture()
                    isCapturing.set(false)
                    CaptureCoordinator.triggerCapture(
                        context = this@GcpShotAccessibilityService,
                        autoOcr = autoOcr,
                        forceMediaProjection = true,
                        colorPick = colorPick
                    )
                }
            }
        )
    }

    private fun screenshotToBitmap(screenshot: ScreenshotResult): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return try {
            val hardware = Bitmap.wrapHardwareBuffer(screenshot.hardwareBuffer, screenshot.colorSpace)
            val software = hardware?.copy(Bitmap.Config.ARGB_8888, false)
            hardware?.recycle()
            software
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { screenshot.hardwareBuffer.close() }
        }
    }

    /** Wraps a software bitmap as a stitcher frame (rows read on demand, no full-frame copies). */
    private class BitmapFrame(val bitmap: Bitmap) : ScrollStitcher.StitchFrame {
        override val width: Int get() = bitmap.width
        override val height: Int get() = bitmap.height
        override fun readRow(y: Int, out: IntArray) {
            bitmap.getPixels(out, 0, bitmap.width, 0, y, bitmap.width, 1)
        }
    }

    /**
     * Captures a full scrollable page (browsers, documents, chats, feeds): screenshot, controlled
     * drag (released without fling so nothing is skipped), screenshot... Each new frame is aligned
     * to the previous one pixel-exactly by [ScrollStitcher.Planner]; finished slices are cropped
     * immediately so only two full frames live in memory. Stops at the end of the page, when the
     * alignment is not certain, or at [maxFrames].
     */
    fun startScrollingCapture(initialDelayMs: Long = 420L, maxFrames: Int = 20) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            mainHandler.post {
                Toast.makeText(this, "Captura com rolagem requer Android 11 ou superior.", Toast.LENGTH_SHORT).show()
            }
            return
        }
        if (!isScrollingCapture.compareAndSet(false, true)) return
        runScrollingCapture(initialDelayMs, maxFrames)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun runScrollingCapture(initialDelayMs: Long, maxFrames: Int) {
        val bounds = (getSystemService(WINDOW_SERVICE) as WindowManager).currentWindowMetrics.bounds
        val screenW = bounds.width()
        val screenH = bounds.height()
        val dragStartY = screenH * 0.70f
        val dragEndY = screenH * 0.32f
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        val expectedDelta = (dragStartY - dragEndY).toInt() - touchSlop

        val planner = ScrollStitcher.Planner(maxOutputHeight = MAX_STITCHED_HEIGHT)
        val pieces = mutableListOf<Bitmap>()
        var previous: Bitmap? = null
        val finished = AtomicBoolean(false)

        fun cropSlice(src: Bitmap, slice: ScrollStitcher.Slice): Bitmap? {
            if (slice.rows <= 0) return null
            return Bitmap.createBitmap(src, 0, slice.startRow, src.width, slice.rows)
        }

        fun finishStitching() {
            if (!finished.compareAndSet(false, true)) return
            ioExecutor.execute {
                try {
                    val last = previous
                    previous = null
                    if (last != null) {
                        planner.finish()?.let { slice -> cropSlice(last, slice)?.let { pieces.add(it) } }
                        if (pieces.none { it === last }) last.recycle()
                    }
                    if (pieces.isEmpty()) return@execute
                    val width = pieces.first().width
                    val total = pieces.sumOf { it.height }
                    val result = Bitmap.createBitmap(width, total, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(result)
                    var y = 0f
                    for (piece in pieces) {
                        canvas.drawBitmap(piece, 0f, y, null)
                        y += piece.height
                        piece.recycle()
                    }
                    pieces.clear()
                    val saved = CaptureCoordinator.saveBitmapToInternalLibrary(
                        this@GcpShotAccessibilityService,
                        result,
                        prefix = "GCPShot-FullPage"
                    )
                    result.recycle()
                    mainHandler.post {
                        Toast.makeText(
                            this@GcpShotAccessibilityService,
                            "Página inteira costurada (${planner.acceptedFrames} telas).",
                            Toast.LENGTH_SHORT
                        ).show()
                        CaptureCoordinator.openCapturedInEditor(this@GcpShotAccessibilityService, saved, autoOcr = false)
                    }
                } catch (_: Throwable) {
                    pieces.forEach { runCatching { it.recycle() } }
                    pieces.clear()
                    mainHandler.post {
                        Toast.makeText(
                            this@GcpShotAccessibilityService,
                            "Não foi possível montar a página inteira (memória insuficiente).",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                } finally {
                    FloatingCaptureService.releaseAfterCapture()
                    isScrollingCapture.set(false)
                }
            }
        }

        fun performControlledScroll(onSettled: () -> Unit) {
            val cx = screenW * 0.5f
            val drag = GestureDescription.StrokeDescription(
                Path().apply {
                    moveTo(cx, dragStartY)
                    lineTo(cx, dragEndY)
                },
                0L,
                SCROLL_DRAG_MS,
                true
            )
            val dispatched = dispatchGesture(
                GestureDescription.Builder().addStroke(drag).build(),
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        // Hold the finger still before lifting: zero release velocity = no fling,
                        // so the page moves exactly by the drag distance and frames always overlap.
                        val hold = drag.continueStroke(
                            Path().apply {
                                moveTo(cx, dragEndY)
                                lineTo(cx + 1f, dragEndY)
                            },
                            0L,
                            SCROLL_HOLD_MS,
                            false
                        )
                        val holdDispatched = dispatchGesture(
                            GestureDescription.Builder().addStroke(hold).build(),
                            object : GestureResultCallback() {
                                override fun onCompleted(gestureDescription: GestureDescription?) {
                                    mainHandler.postDelayed(onSettled, SCROLL_SETTLE_MS)
                                }

                                override fun onCancelled(gestureDescription: GestureDescription?) {
                                    mainHandler.postDelayed(onSettled, SCROLL_SETTLE_MS)
                                }
                            },
                            mainHandler
                        )
                        if (!holdDispatched) mainHandler.postDelayed(onSettled, SCROLL_SETTLE_MS)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        finishStitching()
                    }
                },
                mainHandler
            )
            if (!dispatched) finishStitching()
        }

        fun captureStep(step: Int, retryCount: Int = 0) {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        ioExecutor.execute {
                            val bmp = screenshotToBitmap(screenshot)
                            if (bmp == null) {
                                mainHandler.post { finishStitching() }
                                return@execute
                            }
                            val keepGoing = try {
                                when (val offer = planner.offer(BitmapFrame(bmp), expectedDelta)) {
                                    is ScrollStitcher.Planner.Offer.First -> {
                                        previous = bmp
                                        true
                                    }
                                    is ScrollStitcher.Planner.Offer.Accepted -> {
                                        val prev = previous
                                        if (prev != null) {
                                            cropSlice(prev, offer.finished)?.let { pieces.add(it) }
                                            if (pieces.none { it === prev }) prev.recycle()
                                        }
                                        previous = bmp
                                        true
                                    }
                                    is ScrollStitcher.Planner.Offer.NoMovement,
                                    is ScrollStitcher.Planner.Offer.Rejected -> {
                                        bmp.recycle()
                                        false
                                    }
                                }
                            } catch (_: Throwable) {
                                runCatching { bmp.recycle() }
                                false
                            }
                            if (!keepGoing || step + 1 >= maxFrames) {
                                mainHandler.post { finishStitching() }
                            } else {
                                mainHandler.post { performControlledScroll { captureStep(step + 1) } }
                            }
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        if (errorCode == ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT && retryCount < 3) {
                            mainHandler.postDelayed({ captureStep(step, retryCount + 1) }, 450L)
                        } else {
                            finishStitching()
                        }
                    }
                }
            )
        }

        // No toast here: anything drawn on screen during the capture would end up in the image.
        FloatingCaptureService.hideForCapture {
            mainHandler.postDelayed({ captureStep(0) }, initialDelayMs)
        }
    }

    /** Requests key events only while a hardware shortcut is selected (least privilege). */
    private fun applyDynamicServiceFlags() {
        val info = serviceInfo ?: return
        val wantsKeys = preferences.settings.value.shortcutMode != HardwareShortcutMode.DISABLED
        val newFlags = if (wantsKeys) {
            info.flags or AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
        } else {
            info.flags and AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS.inv()
        }
        if (newFlags != info.flags) {
            info.flags = newFlags
            runCatching { serviceInfo = info }
        }
    }

    companion object {
        private const val MAX_STITCHED_HEIGHT = 20000
        private const val SCROLL_DRAG_MS = 600L
        private const val SCROLL_HOLD_MS = 260L
        private const val SCROLL_SETTLE_MS = 420L

        @Volatile
        var instance: GcpShotAccessibilityService? = null
            private set
    }
}
