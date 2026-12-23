package com.victorious.launch.mods

import android.app.Activity
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Downloads LSPosed, LSPatch, Geto and MMRL from their GitHub releases, only when you tap
 * Download. Plain GETs to api.github.com and github.com release files; nothing about you is sent.
 * A file whose SHA-256 does not match the digest GitHub publishes is deleted, not used.
 */
object ModsDownloader {
    private const val TIMEOUT_MS = 20_000
    private const val MAX_REDIRECTS = 5

    fun latest(source: ModsSource): ReleaseInfo {
        val conn = open(source.apiUrl)
        try {
            if (conn.responseCode != 200) throw IOException("GitHub answered ${conn.responseCode} for ${source.owner}/${source.repo}")
            val text = conn.inputStream.use { readCapped(it, ModsDownloads.API_MAX_BYTES) }.toString(Charsets.UTF_8)
            return ModsDownloads.parseRelease(text)
        } finally {
            conn.disconnect()
        }
    }

    /** Saves [asset] in the app's cache and checks its digest. [onProgress] gets bytes so far. */
    fun download(context: Context, source: ModsSource, asset: ReleaseAsset, onProgress: (Long) -> Unit): File {
        if (!ModsDownloads.isAllowedAssetUrl(asset.url, source)) throw IOException("Refused a file from outside ${source.owner}/${source.repo}")
        val dir = File(context.cacheDir, "mods-downloads").apply { mkdirs() }
        val dest = File(dir, ModsDownloads.safeFileName(asset.name))
        dest.delete()
        val conn = open(asset.url)
        try {
            if (conn.responseCode != 200) throw IOException("GitHub answered ${conn.responseCode} for the download")
            val limit = minOf(ModsDownloads.MAX_BYTES, asset.sizeBytes + 1024)
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            conn.inputStream.use { input ->
                dest.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var lastReport = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > limit) throw IOException("The download is larger than GitHub says")
                        digest.update(buf, 0, n)
                        out.write(buf, 0, n)
                        if (total - lastReport > 256 * 1024) {
                            lastReport = total
                            onProgress(total)
                        }
                    }
                }
            }
            onProgress(total)
            val hex = digest.digest().joinToString("") { "%02x".format(it) }
            if (!ModsDownloads.digestOk(asset.sha256, hex)) throw IOException("The file does not match GitHub's checksum, so it was deleted")
            return dest
        } catch (e: Exception) {
            dest.delete()
            throw e
        } finally {
            conn.disconnect()
        }
    }

    /** Hands an APK to Android's installer; Android always asks you to confirm. */
    fun installApk(activity: Activity, apk: File): String {
        val installer = activity.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite("base.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val confirm = Intent(activity, PatchedApkConfirmActivity::class.java)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            session.commit(PendingIntent.getActivity(activity, sessionId, confirm, flags).intentSender)
        }
        return "Android will ask you to confirm the install"
    }

    /**
     * Copies a module zip to Download/VictorLaunch so Magisk, KernelSU, APatch or MMRL can install
     * it from storage. Returns where it went, in words.
     */
    fun saveModuleZip(context: Context, zip: File): String {
        if (Build.VERSION.SDK_INT >= 29) {
            val values =
                ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, zip.name)
                    put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/VictorLaunch")
                }
            val uri =
                context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw IOException("Could not create the file in Downloads")
            context.contentResolver.openOutputStream(uri)?.use { out -> zip.inputStream().use { it.copyTo(out) } }
                ?: throw IOException("Could not write to Downloads")
            return "Download/VictorLaunch/${zip.name}"
        }
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: throw IOException("No storage for downloads")
        val dest = File(dir, zip.name)
        zip.copyTo(dest, overwrite = true)
        return dest.absolutePath
    }

    /** A copy in app storage with a plain path, for the confirmed "install with root" step. */
    fun stageForRoot(context: Context, zip: File): String {
        val dir = context.getExternalFilesDir("mods") ?: context.filesDir
        dir.mkdirs()
        val dest = File(dir, zip.name)
        zip.copyTo(dest, overwrite = true)
        return dest.absolutePath
    }

    /** Follows redirects by hand so every hop stays on https and on a GitHub host. */
    private fun open(start: String): HttpURLConnection {
        var url = URL(start)
        repeat(MAX_REDIRECTS + 1) {
            if (url.protocol != "https") throw IOException("Refused a non-https link")
            if (!ModsDownloads.isAllowedHost(url.host)) throw IOException("Refused a download from ${url.host}")
            val conn = url.openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.setRequestProperty("User-Agent", "VictorLaunch")
            if (url.host.equals("api.github.com", ignoreCase = true)) conn.setRequestProperty("Accept", "application/vnd.github+json")
            val code = conn.responseCode
            if (code in 300..399) {
                val next = conn.getHeaderField("Location") ?: throw IOException("Redirect without a target")
                conn.disconnect()
                url = URL(url, next)
            } else {
                return conn
            }
        }
        throw IOException("Too many redirects")
    }

    private fun readCapped(input: java.io.InputStream, max: Long): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > max) throw IOException("GitHub's answer is too large")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}
