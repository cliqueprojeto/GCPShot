package br.com.gestaoculturalpro.gcpshot.update

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import br.com.gestaoculturalpro.gcpshot.GcpShotApplication
import br.com.gestaoculturalpro.gcpshot.MainActivity
import br.com.gestaoculturalpro.gcpshot.R
import br.com.gestaoculturalpro.gcpshot.data.AppPreferences
import java.util.concurrent.TimeUnit

/**
 * Checks GitHub releases in the background (every 12 h, only with network) and posts a notification
 * when a new official version exists. Tapping "Atualizar agora" opens GCPShot, downloads the APK,
 * verifies SHA-256 + signature and opens the system update confirmation.
 */
class UpdateCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val prefs = AppPreferences(applicationContext)
        if (!prefs.settings.value.autoCheckUpdates) return Result.success()
        val update = runCatching { GitHubUpdater.checkForUpdate() }.getOrNull() ?: return Result.success()
        if (prefs.lastNotifiedUpdate() == update.version) return Result.success()
        notifyUpdate(applicationContext, update)
        prefs.markUpdateNotified(update.version)
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "gcpshot-update-check"
        const val NOTIFICATION_ID = 4130
        const val EXTRA_START_UPDATE = "extra_start_update"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(12, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInitialDelay(20, TimeUnit.MINUTES)
                .build()
            runCatching {
                WorkManager.getInstance(context)
                    .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
            }
        }

        fun cancel(context: Context) {
            runCatching { WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME) }
        }

        fun notifyUpdate(context: Context, update: AndroidUpdateInfo) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return
            val open = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            val updateNow = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(EXTRA_START_UPDATE, true)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val summary = update.notes
                .lineSequence()
                .map { it.trim().trimStart('#', '-', '*', ' ') }
                .firstOrNull { it.isNotBlank() && !it.startsWith("GCPShot", ignoreCase = true) }
                ?: "Toque para baixar e instalar sem desinstalar o app."
            val notif = NotificationCompat.Builder(context, GcpShotApplication.CHANNEL_UPDATES)
                .setSmallIcon(R.drawable.ic_gcpshot_brand)
                .setContentTitle("GCPShot ${update.version} disponível")
                .setContentText(summary)
                .setStyle(NotificationCompat.BigTextStyle().bigText(summary))
                .setContentIntent(PendingIntent.getActivity(context, 4130, open, flags))
                .addAction(0, "Atualizar agora", PendingIntent.getActivity(context, 4131, updateNow, flags))
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            runCatching { nm.notify(NOTIFICATION_ID, notif) }
        }
    }
}
