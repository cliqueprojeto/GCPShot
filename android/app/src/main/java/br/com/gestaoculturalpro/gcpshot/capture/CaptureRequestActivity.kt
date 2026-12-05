package br.com.gestaoculturalpro.gcpshot.capture

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

class CaptureRequestActivity : ComponentActivity() {
    private var autoOcr = false

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val serviceIntent = Intent(this, CaptureForegroundService::class.java).apply {
                putExtra(CaptureForegroundService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(CaptureForegroundService.EXTRA_RESULT_DATA, result.data)
                putExtra(CaptureCoordinator.EXTRA_AUTO_OCR, autoOcr)
            }
            ContextCompat.startForegroundService(this, serviceIntent)
        }
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        autoOcr = intent.getBooleanExtra(CaptureCoordinator.EXTRA_AUTO_OCR, false)
        val manager = getSystemService(MediaProjectionManager::class.java)
        if (manager == null) {
            finish()
            return
        }
        projectionLauncher.launch(manager.createScreenCaptureIntent())
    }
}
