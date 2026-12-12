package br.com.gestaoculturalpro.gcpshot

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build

class GcpShotApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        // Background check for new official releases (notification + one-tap in-place update).
        if (br.com.gestaoculturalpro.gcpshot.data.AppPreferences(this).settings.value.autoCheckUpdates) {
            br.com.gestaoculturalpro.gcpshot.update.UpdateCheckWorker.schedule(this)
        } else {
            br.com.gestaoculturalpro.gcpshot.update.UpdateCheckWorker.cancel(this)
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return

        val captureChannel = NotificationChannel(
            CHANNEL_CAPTURE_SERVICE,
            "Serviço de Captura GCPShot",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Mantém o botão flutuante, atalhos e captura de tela ativos."
            setShowBadge(false)
        }

        val readyChannel = NotificationChannel(
            CHANNEL_CAPTURE_READY,
            "Capturas e OCR Prontos",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Notificações rápidas após capturar tela ou extrair texto."
        }

        val updatesChannel = NotificationChannel(
            CHANNEL_UPDATES,
            "Atualizações do GCPShot",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Avisos de novas versões oficiais publicadas no GitHub."
        }

        manager.createNotificationChannel(captureChannel)
        manager.createNotificationChannel(readyChannel)
        manager.createNotificationChannel(updatesChannel)
    }

    companion object {
        const val CHANNEL_CAPTURE_SERVICE = "gcpshot_capture_service"
        const val CHANNEL_CAPTURE_READY = "gcpshot_capture_ready"
        const val CHANNEL_UPDATES = "gcpshot_updates"
    }
}
