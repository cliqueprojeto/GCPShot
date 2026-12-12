package br.com.gestaoculturalpro.gcpshot.update

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.core.app.NotificationCompat
import br.com.gestaoculturalpro.gcpshot.GcpShotApplication
import br.com.gestaoculturalpro.gcpshot.R
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

/**
 * Verifies and installs a downloaded update APK on top of the installed app (no uninstall needed).
 *
 * Before anything is installed the APK must:
 *  - be the same package (br.com.gestaoculturalpro.gcpshot);
 *  - be a newer versionCode than the installed one;
 *  - be signed by exactly the same certificate as the installed app.
 * Android would refuse a mismatched signature anyway ("app not installed"); checking first gives a
 * clear message and guarantees the file was not tampered with even if the SHA-256 list was.
 */
object UpdateInstaller {
    const val ACTION_INSTALL_STATUS = "br.com.gestaoculturalpro.gcpshot.UPDATE_INSTALL_STATUS"
    private const val NOTIFICATION_ID = 4131

    data class ApkCheck(val versionName: String, val versionCode: Long, val certSha256: String)

    @Suppress("DEPRECATION")
    private fun signerDigests(info: PackageInfo): Set<String> {
        val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val si = info.signingInfo ?: return emptySet()
            if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
        } else {
            info.signatures
        } ?: return emptySet()
        return sigs.map { sha256Hex(it.toByteArray()) }.toSet()
    }

    @Suppress("DEPRECATION")
    private fun versionCodeOf(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    fun fileSha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** SHA-256 of the certificate that signed the installed app (shown in Settings → About). */
    @Suppress("DEPRECATION")
    fun installedCertSha256(context: Context): String? = runCatching {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
        }
        signerDigests(info).firstOrNull()
    }.getOrNull()

    @Suppress("DEPRECATION")
    fun verifyDownloadedApk(context: Context, apk: File): Result<ApkCheck> = runCatching {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val archive = pm.getPackageArchiveInfo(apk.absolutePath, flags)
            ?: error("O arquivo baixado não é um APK válido.")
        check(archive.packageName == context.packageName) {
            "O APK baixado pertence a outro aplicativo (${archive.packageName})."
        }
        val installed = pm.getPackageInfo(
            context.packageName,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        )
        check(versionCodeOf(archive) > versionCodeOf(installed)) {
            "O APK baixado (${archive.versionName}) não é mais novo que a versão instalada."
        }
        val archiveSigners = signerDigests(archive)
        val installedSigners = signerDigests(installed)
        check(archiveSigners.isNotEmpty()) { "O APK baixado não está assinado." }
        check(archiveSigners.intersect(installedSigners).isNotEmpty()) {
            "A assinatura digital do APK não corresponde à do GCPShot instalado. Atualização bloqueada por segurança."
        }
        ApkCheck(archive.versionName ?: "", versionCodeOf(archive), archiveSigners.first())
    }

    /**
     * Installs through a PackageInstaller session: Android shows its standard "Update" confirmation
     * and replaces the app in place, keeping all captures and settings.
     */
    fun install(context: Context, apk: File): Result<Unit> = runCatching {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                setInstallReason(PackageManager.INSTALL_REASON_USER)
            }
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite("base.apk", 0, apk.length()).use { out ->
                FileInputStream(apk).use { it.copyTo(out, 64 * 1024) }
                session.fsync(out)
            }
            val statusIntent = Intent(context, UpdateInstallReceiver::class.java).setAction(ACTION_INSTALL_STATUS)
            val piFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pending = PendingIntent.getBroadcast(context, sessionId, statusIntent, piFlags)
            session.commit(pending.intentSender)
        }
    }

    internal fun notifyFailure(context: Context, message: String) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val notif = NotificationCompat.Builder(context, GcpShotApplication.CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_gcpshot_brand)
            .setContentTitle("Atualização do GCPShot não concluída")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(NOTIFICATION_ID, notif) }
    }
}

/** Receives PackageInstaller results: opens the system confirmation or reports failures. */
class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != UpdateInstaller.ACTION_INSTALL_STATUS) return
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                confirm?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (confirm != null) runCatching { context.startActivity(confirm) }
            }
            PackageInstaller.STATUS_SUCCESS -> Unit
            PackageInstaller.STATUS_FAILURE_ABORTED -> Unit
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                val text = when (status) {
                    PackageInstaller.STATUS_FAILURE_CONFLICT,
                    PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                        "O Android recusou a atualização por conflito de assinatura. Baixe o APK em github.com/cliqueprojeto/GCPShot/releases."
                    PackageInstaller.STATUS_FAILURE_STORAGE -> "Espaço insuficiente para instalar a atualização."
                    PackageInstaller.STATUS_FAILURE_BLOCKED -> "A instalação foi bloqueada pelo sistema ou pelo Play Protect."
                    else -> "Falha ao instalar a atualização${if (msg.isNullOrBlank()) "." else ": $msg"}"
                }
                Toast.makeText(context, text, Toast.LENGTH_LONG).show()
                UpdateInstaller.notifyFailure(context, text)
            }
        }
    }
}
