package com.victorious.launch.security

import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import java.security.MessageDigest
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.PackageInfoBuilder
import org.robolectric.shadows.SigningInfoBuilder

/** Installs fake packages with chosen signing bytes into Robolectric's PackageManager. */
internal object TestPackages {
    val CERT_A: ByteArray = "victorlaunch-test-cert-A".toByteArray()
    val CERT_B: ByteArray = "victorlaunch-test-cert-B".toByteArray()

    @Suppress("DEPRECATION")
    fun install(pm: PackageManager, packageName: String, cert: ByteArray) {
        val signature = Signature(cert)
        val info = PackageInfoBuilder.newBuilder().setPackageName(packageName).build()
        info.signatures = arrayOf(signature)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo = SigningInfoBuilder.newBuilder().setSignatures(signature).build()
        }
        shadowOf(pm).installPackage(info)
    }

    fun mapUid(pm: PackageManager, uid: Int, vararg packageNames: String) {
        shadowOf(pm).setPackagesForUid(uid, *packageNames)
    }

    /** Independent of [SigningCerts] so the format check is not circular. */
    fun sha256Colon(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(":") { "%02X".format(it) }
}
