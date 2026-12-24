package com.victorious.launch.fleet

import android.content.Context
import com.victorious.launch.core.fleet.FleetAsset
import com.victorious.launch.core.fleet.FleetDirectInstall
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Network side of direct install: reads the live feed and downloads one release APK. Runs only
 * when you open Install / Update fleet apps or tap a row's button. Sends no data about you; the
 * requests are plain GETs to GitHub Pages and GitHub releases.
 */
object FleetDownloader {
    private const val TIMEOUT_MS = 20_000
    private const val MAX_REDIRECTS = 5

    fun fetchFeed(): String {
        val conn = open(FleetDirectInstall.FEED_URL, allowPagesHost = true)
        try {
            if (conn.responseCode != 200) throw IOException("The fleet feed answered ${conn.responseCode}")
            val bytes = conn.inputStream.use { readCapped(it, FleetDirectInstall.FEED_MAX_BYTES) }
            return bytes.toString(Charsets.UTF_8)
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Downloads [asset] into the cache and returns the file and its SHA-256. [onProgress] gets the
     * bytes read so far. The file is deleted again if anything goes wrong.
     */
    fun download(
        context: Context,
        asset: FleetAsset,
        fileName: String = "fleet-download.apk",
        onProgress: (Long) -> Unit,
    ): Pair<File, String> {
        val dest = File(context.cacheDir, fileName)
        dest.delete()
        val conn = open(asset.url, allowPagesHost = false)
        try {
            if (conn.responseCode != 200) throw IOException("GitHub answered ${conn.responseCode} for the download")
            val limit = minOf(FleetDirectInstall.APK_MAX_BYTES, asset.sizeBytes + 1024)
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            conn.inputStream.use { input ->
                dest.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var lastReport = 0L
                    while (true) {
                        if (Thread.currentThread().isInterrupted) throw java.io.InterruptedIOException("Stopped")
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > limit) throw IOException("The download is larger than the feed says")
                        digest.update(buf, 0, n)
                        out.write(buf, 0, n)
                        if (total - lastReport > 512 * 1024) {
                            lastReport = total
                            onProgress(total)
                        }
                    }
                }
            }
            onProgress(total)
            return dest to digest.digest().joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            dest.delete()
            throw e
        } finally {
            conn.disconnect()
        }
    }

    /** Follows redirects by hand so every hop stays on https and on an allowed host. */
    private fun open(start: String, allowPagesHost: Boolean): HttpURLConnection {
        var url = URL(start)
        repeat(MAX_REDIRECTS + 1) {
            if (url.protocol != "https") throw IOException("Refused a non-https link")
            val hostOk = FleetDirectInstall.isAllowedDownloadHost(url.host) || (allowPagesHost && url.host.equals("victorious93.github.io", ignoreCase = true))
            if (!hostOk) throw IOException("Refused a download from ${url.host}")
            val conn = url.openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.setRequestProperty("User-Agent", "VictorLaunch")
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
            if (total > max) throw IOException("The fleet feed is too large")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}
