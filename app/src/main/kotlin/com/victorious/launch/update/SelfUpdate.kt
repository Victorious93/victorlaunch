package com.victorious.launch.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import com.victorious.launch.fleet.FleetApkInstaller
import com.victorious.launch.fleet.readArchive
import com.victorious.launch.security.SigningCerts
import com.victorious.launch.core.fleet.FleetAsset
import com.victorious.launch.core.fleet.FleetDirectInstall
import com.victorious.launch.core.update.InstalledBuild
import com.victorious.launch.core.update.SelfUpdateRelease
import com.victorious.launch.core.update.SelfUpdateRules
import com.victorious.launch.core.update.SelfUpdateStatus
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What the updater is doing right now, shared by the Settings section and the Home banner. */
sealed class SelfUpdatePhase {
    object Idle : SelfUpdatePhase()
    object Checking : SelfUpdatePhase()
    data class Checked(val status: SelfUpdateStatus, val release: SelfUpdateRelease) : SelfUpdatePhase()
    data class Downloading(val release: SelfUpdateRelease, val bytes: Long) : SelfUpdatePhase()
    data class ReadyToInstall(val release: SelfUpdateRelease) : SelfUpdatePhase()
    object WaitingForConfirm : SelfUpdatePhase()
    data class Message(val text: String, val release: SelfUpdateRelease? = null) : SelfUpdatePhase()
}

/**
 * Update VictorLaunch from inside VictorLaunch.
 *
 * Reads the public fleet feed (no sign-in, no token), compares it with the installed copy,
 * downloads the APK into the cache, checks its SHA-256 and that it is signed by the same key as
 * the installed app, then hands it to Android's package installer, which asks the user to confirm.
 * Requests are plain HTTPS GETs; nothing about the phone is sent.
 */
object SelfUpdate {
    private const val PREFS = "victorlaunch_self_update"
    private const val KEY_AUTO = "auto_check"
    private const val KEY_LAST = "last_check_ms"
    private const val KEY_STATUS = "last_status"
    private const val KEY_SHA = "last_remote_sha"
    private const val KEY_NAME = "last_remote_name"
    private const val KEY_DISMISSED = "dismissed_sha"
    private const val KEY_FEED = "feed_url"
    private const val FILE = "victorlaunch-update.apk"
    private const val TIMEOUT_MS = 20_000

    private val _phase = MutableStateFlow<SelfUpdatePhase>(SelfUpdatePhase.Idle)
    val phase: StateFlow<SelfUpdatePhase> = _phase

    private val _banner = MutableStateFlow(false)
    /** True when Home should show the "update available" banner. */
    val banner: StateFlow<Boolean> = _banner

    private fun prefs(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun autoCheck(c: Context): Boolean = prefs(c).getBoolean(KEY_AUTO, true)

    fun setAutoCheck(c: Context, on: Boolean) {
        prefs(c).edit().putBoolean(KEY_AUTO, on).apply()
        refreshBanner(c)
    }

    fun feedUrl(c: Context): String = prefs(c).getString(KEY_FEED, null)?.takeIf { SelfUpdateRules.isAllowedFeedUrl(it) }
        ?: SelfUpdateRules.DEFAULT_FEED_URL

    /** Saves a custom feed URL. Returns false (and keeps the old one) unless it is https on an allowed host. */
    fun setFeedUrl(c: Context, url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty() || trimmed == SelfUpdateRules.DEFAULT_FEED_URL) {
            prefs(c).edit().remove(KEY_FEED).apply()
            return true
        }
        if (!SelfUpdateRules.isAllowedFeedUrl(trimmed)) return false
        prefs(c).edit().putString(KEY_FEED, trimmed).apply()
        return true
    }

    fun dismissBanner(c: Context) {
        val sha = prefs(c).getString(KEY_SHA, null) ?: return
        prefs(c).edit().putString(KEY_DISMISSED, sha).apply()
        refreshBanner(c)
    }

    fun refreshBanner(c: Context) {
        val p = prefs(c)
        val status = p.getString(KEY_STATUS, null)?.let { runCatching { SelfUpdateStatus.valueOf(it) }.getOrNull() }
        _banner.value = autoCheck(c) &&
            SelfUpdateRules.bannerVisible(status, p.getString(KEY_SHA, null), p.getString(KEY_DISMISSED, null))
    }

    fun installed(c: Context): InstalledBuild {
        val pm = c.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val info = pm.getPackageInfo(c.packageName, flags)
        val certs =
            try {
                if (Build.VERSION.SDK_INT >= 28) {
                    val si = info.signingInfo
                    val signers = if (si?.hasMultipleSigners() == true) si.apkContentsSigners else si?.signingCertificateHistory ?: si?.apkContentsSigners
                    signers.orEmpty().map { SigningCerts.sha256Colon(it.toByteArray()) }
                } else {
                    @Suppress("DEPRECATION")
                    info.signatures.orEmpty().map { SigningCerts.sha256Colon(it.toByteArray()) }
                }
            } catch (_: Exception) {
                emptyList()
            }
        val hash = runCatching { FleetApkInstaller.sha256Hex(File(c.applicationInfo.sourceDir)) }.getOrNull()
        val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
        return InstalledBuild(code, info.versionName.orEmpty(), hash, info.lastUpdateTime, certs)
    }

    /** Blocking. Reads the feed and compares. Stores the result for the banner. */
    fun check(c: Context): SelfUpdatePhase {
        _phase.value = SelfUpdatePhase.Checking
        val result =
            try {
                val release = SelfUpdateRules.parseRelease(fetch(feedUrl(c)))
                if (release == null) {
                    SelfUpdatePhase.Message("The update feed doesn't list a VictorLaunch download right now.")
                } else {
                    SelfUpdatePhase.Checked(SelfUpdateRules.decide(installed(c), release), release)
                }
            } catch (e: Exception) {
                SelfUpdatePhase.Message("Couldn't check for updates: " + (e.message ?: e.javaClass.simpleName))
            }
        val edit = prefs(c).edit().putLong(KEY_LAST, System.currentTimeMillis())
        if (result is SelfUpdatePhase.Checked) {
            edit.putString(KEY_STATUS, result.status.name)
                .putString(KEY_SHA, result.release.asset.sha256)
                .putString(KEY_NAME, result.release.versionName)
        }
        edit.apply()
        _phase.value = result
        refreshBanner(c)
        return result
    }

    /** Quiet check, at most once a day. Call from a background thread. */
    fun quietCheckIfDue(c: Context) {
        refreshBanner(c)
        val last = prefs(c).getLong(KEY_LAST, 0L)
        if (SelfUpdateRules.quietCheckDue(autoCheck(c), last, System.currentTimeMillis())) {
            check(c)
        }
    }

    fun canInstall(c: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || c.packageManager.canRequestPackageInstalls()

    /** Blocking. Downloads, verifies, and starts the install session. */
    fun downloadAndInstall(c: Context, release: SelfUpdateRelease) {
        if (!canInstall(c)) {
            _phase.value = SelfUpdatePhase.Message(
                "Allow VictorLaunch to install apps first (\"Install unknown apps\"), then tap Update again.",
                release,
            )
            return
        }
        _phase.value = SelfUpdatePhase.Downloading(release, 0)
        val file = File(c.cacheDir, FILE)
        try {
            val sha = download(release.asset, file) { n -> _phase.value = SelfUpdatePhase.Downloading(release, n) }
            val archive = readArchive(c, file.absolutePath)
            val installedCerts = installed(c).certs
            if (!SelfUpdateRules.downloadAccepted(release, sha, archive.packageName, archive.certs, installedCerts)) {
                file.delete()
                _phase.value = SelfUpdatePhase.Message(
                    "The download didn't match the feed's checksum or isn't signed by the same key as this VictorLaunch, so it was not installed.",
                    release,
                )
                return
            }
            _phase.value = SelfUpdatePhase.ReadyToInstall(release)
            startSession(c, file)
            _phase.value = SelfUpdatePhase.WaitingForConfirm
        } catch (e: Exception) {
            file.delete()
            _phase.value = SelfUpdatePhase.Message("Download failed: " + (e.message ?: e.javaClass.simpleName), release)
        }
    }

    internal fun onInstallStatus(c: Context, status: Int, message: String?) {
        _phase.value =
            when (status) {
                PackageInstaller.STATUS_SUCCESS -> SelfUpdatePhase.Message("VictorLaunch was updated.")
                PackageInstaller.STATUS_FAILURE_ABORTED -> SelfUpdatePhase.Message("The update was cancelled.")
                else -> SelfUpdatePhase.Message("Android didn't install the update" + (message?.let { " ($it)" } ?: "") + ".")
            }
        File(c.cacheDir, FILE).delete()
    }

    private fun startSession(c: Context, apk: File) {
        val installer = c.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(SelfUpdateRules.PACKAGE)
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite("base.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val intent = Intent(c, SelfUpdateInstallReceiver::class.java).setAction(SelfUpdateInstallReceiver.ACTION)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            val pi = PendingIntent.getBroadcast(c, sessionId, intent, flags)
            session.commit(pi.intentSender)
        }
    }

    private fun fetch(url: String): String {
        val conn = open(url, feed = true)
        try {
            if (conn.responseCode != 200) throw IOException("the update feed answered " + conn.responseCode)
            val out = java.io.ByteArrayOutputStream()
            conn.inputStream.use { input ->
                val buf = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > FleetDirectInstall.FEED_MAX_BYTES) throw IOException("the update feed is too large")
                    out.write(buf, 0, n)
                }
            }
            return out.toString("UTF-8")
        } finally {
            conn.disconnect()
        }
    }

    private fun download(asset: FleetAsset, dest: File, onProgress: (Long) -> Unit): String {
        dest.delete()
        val conn = open(asset.url, feed = false)
        try {
            if (conn.responseCode != 200) throw IOException("GitHub answered " + conn.responseCode)
            val limit = minOf(FleetDirectInstall.APK_MAX_BYTES, asset.sizeBytes + 1024)
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            conn.inputStream.use { input ->
                dest.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var last = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > limit) throw IOException("the download is larger than the feed says")
                        digest.update(buf, 0, n)
                        out.write(buf, 0, n)
                        if (total - last > 256 * 1024) {
                            last = total
                            onProgress(total)
                        }
                    }
                }
            }
            onProgress(total)
            return digest.digest().joinToString("") { "%02x".format(it) }
        } finally {
            conn.disconnect()
        }
    }

    /** Follows redirects by hand; every hop must be https and on an allowed host. */
    private fun open(start: String, feed: Boolean): HttpURLConnection {
        var url = URL(start)
        repeat(6) {
            if (url.protocol != "https") throw IOException("refused a non-https link")
            val host = url.host.orEmpty()
            val ok = if (feed) SelfUpdateRules.isAllowedFeedUrl(url.toString()) else FleetDirectInstall.isAllowedDownloadHost(host)
            if (!ok) throw IOException("refused a download from $host")
            val conn = url.openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.setRequestProperty("User-Agent", "VictorLaunch")
            val code = conn.responseCode
            if (code in 300..399) {
                val next = conn.getHeaderField("Location") ?: throw IOException("redirect without a target")
                conn.disconnect()
                url = URL(url, next)
            } else {
                return conn
            }
        }
        throw IOException("too many redirects")
    }
}
