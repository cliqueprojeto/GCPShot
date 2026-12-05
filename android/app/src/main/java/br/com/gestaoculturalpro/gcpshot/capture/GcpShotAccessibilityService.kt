package br.com.gestaoculturalpro.gcpshot.capture

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import br.com.gestaoculturalpro.gcpshot.data.AppPreferences
import br.com.gestaoculturalpro.gcpshot.data.HardwareShortcutMode

/**
 * Native AccessibilityService enabling:
 * 1. Custom physical button combinations (Volume+ & Volume-, Long-press Volume-, Double-tap Volume+)
 * 2. Instant zero-prompt screen capture via Android 11+ takeScreenshot() API
 */
class GcpShotAccessibilityService : AccessibilityService() {
    private lateinit var preferences: AppPreferences
    private val mainHandler = Handler(Looper.getMainLooper())

    private var volUpPressed = false
    private var volDownPressed = false
    private var lastVolUpTapMs = 0L
    private var volDownLongRunnable: Runnable? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        preferences = AppPreferences(this)
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
        volDownLongRunnable?.let { mainHandler.removeCallbacks(it) }
        super.onDestroy()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val mode = preferences.settings.value.shortcutMode
        if (mode == HardwareShortcutMode.DISABLED) return false

        when (mode) {
            HardwareShortcutMode.VOLUME_BOTH -> {
                if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                    volUpPressed = event.action == KeyEvent.ACTION_DOWN
                } else if (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
                    volDownPressed = event.action == KeyEvent.ACTION_DOWN
                }
                if (volUpPressed && volDownPressed && event.action == KeyEvent.ACTION_DOWN) {
                    volUpPressed = false
                    volDownPressed = false
                    captureScreenDirectly(autoOcr = false)
                    return true
                }
            }

            HardwareShortcutMode.LONG_VOLUME_DOWN -> {
                if (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
                    if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                        val runnable = Runnable {
                            captureScreenDirectly(autoOcr = false)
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
                        captureScreenDirectly(autoOcr = false)
                        return true
                    }
                    lastVolUpTapMs = now
                }
            }

            HardwareShortcutMode.DISABLED -> Unit
        }
        return false
    }

    fun captureScreenDirectly(autoOcr: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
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
                                software
                            )
                            software.recycle()
                            CaptureCoordinator.openCapturedInEditor(
                                this@GcpShotAccessibilityService,
                                saved,
                                autoOcr = autoOcr
                            )
                        } else {
                            screenshot.hardwareBuffer.close()
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        // Fallback cleanly to MediaProjection trampoline
                        CaptureCoordinator.triggerCapture(this@GcpShotAccessibilityService, autoOcr)
                    }
                }
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
        }
    }

    companion object {
        @Volatile
        var instance: GcpShotAccessibilityService? = null
            private set
    }
}
