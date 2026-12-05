package br.com.gestaoculturalpro.gcpshot.capture

import android.accessibilityservice.AccessibilityButtonController
import android.accessibilityservice.AccessibilityGestureEvent
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Bitmap
import android.graphics.Path
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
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

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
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

    fun performEdgeBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    fun performEdgeForwardOrRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)

    /**
     * Captures the screen directly via Android 11+ takeScreenshot() with ZERO confirmation dialog.
     * Automatically hides GCPShot floating overlays, retries on rate-limit cooldown, and saves off the UI thread.
     */
    fun captureScreenDirectly(autoOcr: Boolean, delayMs: Long = 180L, attempt: Int = 0, colorPick: Boolean = false) {
        if (attempt == 0 && !isCapturing.compareAndSet(false, true)) return

        FloatingCaptureService.setTemporarilyHidden(true)

        mainHandler.postDelayed({
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    mainExecutor,
                    object : TakeScreenshotCallback {
                        override fun onSuccess(screenshot: ScreenshotResult) {
                            FloatingCaptureService.setTemporarilyHidden(false)
                            ioExecutor.execute {
                                try {
                                    val hardware = Bitmap.wrapHardwareBuffer(
                                        screenshot.hardwareBuffer,
                                        screenshot.colorSpace
                                    )
                                    if (hardware != null) {
                                        val software = hardware.copy(Bitmap.Config.ARGB_8888, false)
                                        hardware.recycle()
                                        screenshot.hardwareBuffer.close()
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
                                    } else {
                                        screenshot.hardwareBuffer.close()
                                    }
                                } catch (_: Throwable) {
                                    runCatching { screenshot.hardwareBuffer.close() }
                                } finally {
                                    isCapturing.set(false)
                                }
                            }
                        }

                        override fun onFailure(errorCode: Int) {
                            // Android enforces ~1s minimum interval between Accessibility screenshots.
                            // Retry once smoothly instead of popping up the MediaProjection dialog!
                            if (errorCode == ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT && attempt < 2) {
                                captureScreenDirectly(autoOcr = autoOcr, delayMs = 750L, attempt = attempt + 1, colorPick = colorPick)
                                return
                            }
                            FloatingCaptureService.setTemporarilyHidden(false)
                            isCapturing.set(false)
                            // Safe non-recursive fallback to MediaProjection only if OS genuinely denied takeScreenshot
                            CaptureCoordinator.triggerCapture(
                                context = this@GcpShotAccessibilityService,
                                autoOcr = autoOcr,
                                forceMediaProjection = true,
                                colorPick = colorPick
                            )
                        }
                    }
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
                FloatingCaptureService.setTemporarilyHidden(false)
                isCapturing.set(false)
            } else {
                FloatingCaptureService.setTemporarilyHidden(false)
                isCapturing.set(false)
            }
        }, delayMs)
    }

    /**
     * Captures a full scrollable page (Chrome, browsers, feeds, PDFs, chats) by taking screenshots
     * and dispatching smooth vertical scroll gestures until the bottom is detected, then stitches seamlessly.
     */
    fun startScrollingCapture(initialDelayMs: Long = 420L, maxFrames: Int = 14) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            mainHandler.post {
                Toast.makeText(this, "Captura com rolagem requer Android 11 ou superior.", Toast.LENGTH_SHORT).show()
            }
            return
        }
        if (!isScrollingCapture.compareAndSet(false, true)) return

        FloatingCaptureService.setTemporarilyHidden(true)
        mainHandler.post {
            Toast.makeText(this, "Capturando página inteira rolando…", Toast.LENGTH_SHORT).show()
        }

        val collected = mutableListOf<Bitmap>()

        fun finishStitching() {
            FloatingCaptureService.setTemporarilyHidden(false)
            ioExecutor.execute {
                try {
                    if (collected.isEmpty()) return@execute
                    val stitched = if (collected.size == 1) {
                        collected[0].copy(Bitmap.Config.ARGB_8888, false)
                    } else {
                        ScrollStitcher.stitchBitmaps(collected)
                    }
                    collected.forEach { it.recycle() }
                    collected.clear()
                    val saved = CaptureCoordinator.saveBitmapToInternalLibrary(
                        this@GcpShotAccessibilityService,
                        stitched,
                        prefix = "GCPShot-FullPage"
                    )
                    stitched.recycle()
                    mainHandler.post {
                        Toast.makeText(
                            this@GcpShotAccessibilityService,
                            "Página inteira costurada com sucesso!",
                            Toast.LENGTH_SHORT
                        ).show()
                        CaptureCoordinator.openCapturedInEditor(
                            this@GcpShotAccessibilityService,
                            saved,
                            autoOcr = false
                        )
                    }
                } catch (_: Throwable) {
                    collected.forEach { runCatching { it.recycle() } }
                    collected.clear()
                } finally {
                    isScrollingCapture.set(false)
                }
            }
        }

        fun performSmoothScrollDown(onComplete: () -> Unit) {
            val dm = resources.displayMetrics
            val cx = dm.widthPixels * 0.5f
            val startY = dm.heightPixels * 0.74f
            val endY = dm.heightPixels * 0.26f
            val path = Path().apply {
                moveTo(cx, startY)
                lineTo(cx, endY)
            }
            val stroke = GestureDescription.StrokeDescription(path, 0L, 380L)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            val dispatched = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        // Wait for scroll momentum & lazy images + Android's 1s takeScreenshot cooldown
                        mainHandler.postDelayed(onComplete, 780L)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        finishStitching()
                    }
                },
                mainHandler
            )
            if (!dispatched) {
                finishStitching()
            }
        }

        fun captureStep(step: Int, retryCount: Int = 0) {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        ioExecutor.execute {
                            val bmp = try {
                                val hw = Bitmap.wrapHardwareBuffer(screenshot.hardwareBuffer, screenshot.colorSpace)
                                val sw = hw?.copy(Bitmap.Config.ARGB_8888, false)
                                hw?.recycle()
                                screenshot.hardwareBuffer.close()
                                sw
                            } catch (_: Throwable) {
                                runCatching { screenshot.hardwareBuffer.close() }
                                null
                            }
                            if (bmp == null) {
                                mainHandler.post { finishStitching() }
                                return@execute
                            }
                            val reachedEnd = collected.isNotEmpty() && ScrollStitcher.hasReachedScrollEnd(collected.last(), bmp)
                            if (reachedEnd) {
                                bmp.recycle()
                                mainHandler.post { finishStitching() }
                                return@execute
                            }
                            collected.add(bmp)
                            if (step + 1 >= maxFrames) {
                                mainHandler.post { finishStitching() }
                            } else {
                                mainHandler.post {
                                    performSmoothScrollDown { captureStep(step + 1) }
                                }
                            }
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        if (errorCode == ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT && retryCount < 2) {
                            mainHandler.postDelayed({ captureStep(step, retryCount + 1) }, 750L)
                        } else {
                            finishStitching()
                        }
                    }
                }
            )
        }

        mainHandler.postDelayed({ captureStep(0) }, initialDelayMs)
    }

    companion object {
        @Volatile
        var instance: GcpShotAccessibilityService? = null
            private set
    }
}
