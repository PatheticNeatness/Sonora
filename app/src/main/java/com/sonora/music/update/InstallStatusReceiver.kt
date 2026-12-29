package com.sonora.music.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.IntentCompat
import androidx.core.content.pm.PackageInfoCompat
import com.sonora.music.BuildConfig
import com.sonora.music.SonoraApp
import java.io.File
import java.io.IOException
import java.security.MessageDigest

internal fun verifyUpdateFile(file: File, release: AppReleaseInfo) {
    if (file.length() <= 0 || (release.apkSizeBytes > 0 && file.length() != release.apkSizeBytes)) {
        throw IOException("The update download is incomplete.")
    }
    val expected = release.digest?.takeIf { it.isNotBlank() } ?: return
    val hash = MessageDigest.getInstance("SHA-256")
    file.inputStream().buffered().use { input ->
        val buffer = ByteArray(32768)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            hash.update(buffer, 0, n)
        }
    }
    val actual = hash.digest().joinToString("") { "%02x".format(it) }
    if (!expected.equals("sha256:$actual", ignoreCase = true)) throw IOException("The update checksum did not match.")
}

@Suppress("DEPRECATION")
internal fun submitUpdate(
    context: Context,
    apk: File,
    version: String,
    originUrl: String? = null,
    onSession: (Int) -> Unit,
) {
    val manager = context.packageManager
    val archive = manager.getPackageArchiveInfo(apk.path, 0) ?: throw IOException("Invalid APK.")
    if (archive.packageName != context.packageName || archive.versionName != version ||
        PackageInfoCompat.getLongVersionCode(archive) <= BuildConfig.VERSION_CODE
    ) throw IOException("The APK does not match the Sonora update.")

    val installer = manager.packageInstaller
    val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
        setAppPackageName(context.packageName)
        setAppLabel("Sonora")
        setSize(apk.length())
        setInstallReason(PackageManager.INSTALL_REASON_USER)
        originUrl?.takeIf { it.startsWith("https://", ignoreCase = true) }?.let { url ->
            setOriginatingUri(Uri.parse(url))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            setInstallScenario(PackageManager.INSTALL_SCENARIO_FAST)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            setRequestUpdateOwnership(true)
        }
    }
    val id = installer.createSession(params)
    try {
        installer.openSession(id).use { session ->
            session.openWrite("base.apk", 0L, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            // Android fills in the status extras. Restrict the mutable callback to our private receiver.
            val callback = PendingIntent.getBroadcast(
                context, id, Intent(context, InstallStatusReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0),
            )
            onSession(id)
            session.commit(callback.intentSender)
        }
    } catch (error: Exception) {
        abandonUpdateSession(context, id)
        throw error
    }
}

internal fun abandonUpdateSession(context: Context, sessionId: Int) {
    try {
        context.packageManager.packageInstaller.abandonSession(sessionId)
    } catch (_: Exception) {
    }
}

internal fun hasActiveUpdateSession(context: Context, sessionId: Int): Boolean = try {
    context.packageManager.packageInstaller.getSessionInfo(sessionId) != null
} catch (_: Exception) {
    false
}

internal fun UpdateState.Installing.afterStatus(
    status: Int,
    confirmation: Intent?,
    statusMessage: String? = null,
): UpdateState = when (status) {
    PackageInstaller.STATUS_PENDING_USER_ACTION -> confirmation?.let { copy(confirmation = it) }
        ?: UpdateState.Error("Android did not provide an installation prompt.")
    PackageInstaller.STATUS_SUCCESS -> UpdateState.Idle
    PackageInstaller.STATUS_FAILURE_ABORTED -> UpdateState.Available(release)
    else -> {
        val cleanMsg = statusMessage?.trim()?.takeIf { it.isNotBlank() }
        val isSignatureConflict = status == PackageInstaller.STATUS_FAILURE_CONFLICT ||
            (cleanMsg != null && (
                cleanMsg.contains("UPDATE_INCOMPATIBLE", ignoreCase = true) ||
                    cleanMsg.contains("signatures do not match", ignoreCase = true)
                ))
        if (isSignatureConflict) {
            val detail = cleanMsg?.let { " ($it)" }.orEmpty()
            UpdateState.Error(
                "Signing certificate conflict$detail. Export a backup in Settings → Backup & Restore, uninstall the old app, then install this release.",
            )
        } else {
            val detail = cleanMsg?.let { ": $it" }.orEmpty()
            UpdateState.Error("Android could not install this update ($status)$detail.")
        }
    }
}

class InstallStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val statusMessage = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        val confirmation = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
        (context.applicationContext as SonoraApp).container.updater.installStatus(id, status, confirmation, statusMessage)
    }
}
