package com.victorious.launch.fleet

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import com.victorious.launch.security.SigningCerts
import java.io.File
import java.security.MessageDigest

/** Package name and signer certificates of an APK file that is not installed. */
data class ApkArchive(val packageName: String?, val certs: List<String>)

fun readArchive(context: Context, path: String): ApkArchive {
    val pm = context.packageManager
    val flags =
        if (Build.VERSION.SDK_INT >= 28) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
    val info = pm.getPackageArchiveInfo(path, flags) ?: return ApkArchive(null, emptyList())
    val certs =
        try {
            if (Build.VERSION.SDK_INT >= 28) {
                info.signingInfo?.apkContentsSigners.orEmpty().map { SigningCerts.sha256Colon(it.toByteArray()) }
            } else {
                @Suppress("DEPRECATION")
                info.signatures.orEmpty().map { SigningCerts.sha256Colon(it.toByteArray()) }
            }
        } catch (_: Exception) {
            emptyList()
        }
    return ApkArchive(info.packageName, certs)
}

object FleetApkInstaller {
    fun copyToCache(activity: Activity, uri: Uri): File {
        val dest = File(activity.cacheDir, "fleet-install.apk")
        activity.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Could not read the selected APK" }
            dest.outputStream().use { input.copyTo(it) }
        }
        return dest
    }

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Installs [apk] through the system installer. [expectedPackage] is the app the fleet row
     * names; the installer then refuses a file for any other package, even one signed by a key
     * the fleet shares.
     */
    fun startSession(activity: Activity, apk: File, expectedPackage: String): String {
        val installer = activity.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(expectedPackage)
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite("base.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val confirm = Intent(activity, FleetInstallConfirmActivity::class.java)
            val flags =
                PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            val pi = PendingIntent.getActivity(activity, sessionId, confirm, flags)
            session.commit(pi.intentSender)
        }
        return "System installer will ask you to confirm"
    }
}

class FleetInstallConfirmActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm =
                    if (Build.VERSION.SDK_INT >= 33) {
                        intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(Intent.EXTRA_INTENT)
                    }
                if (confirm != null) {
                    startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
            else -> Unit
        }
        finish()
    }
}
