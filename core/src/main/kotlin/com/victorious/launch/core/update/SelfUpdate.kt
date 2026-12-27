package com.victorious.launch.core.update

import com.victorious.launch.core.fleet.FleetApp
import com.victorious.launch.core.fleet.FleetAsset
import com.victorious.launch.core.fleet.FleetDirectInstall
import com.victorious.launch.core.fleet.FleetManifestCodec
import com.victorious.launch.core.fleet.FleetPins
import java.net.URI
import java.time.Instant
import java.time.OffsetDateTime

/** What the public fleet feed says about the newest VictorLaunch build. */
data class SelfUpdateRelease(
    val versionCode: Long,
    val versionName: String,
    val asset: FleetAsset,
    val certSha256: String?,
    /** Release publish time in epoch millis, or null when the feed doesn't say. */
    val publishedAtMs: Long?,
    val releaseTag: String,
)

/** The installed VictorLaunch, as read from the phone. */
data class InstalledBuild(
    val versionCode: Long,
    val versionName: String,
    /** SHA-256 of the installed base APK file, lowercase hex; null when it can't be read. */
    val apkSha256: String?,
    /** When this copy was installed or last updated, epoch millis. */
    val lastUpdateMs: Long,
    /** Signing certificate SHA-256 digests of the installed app. */
    val certs: List<String>,
)

enum class SelfUpdateStatus {
    /** The published build is the one installed. */
    UP_TO_DATE,

    /** A newer published build is available. */
    UPDATE_AVAILABLE,

    /**
     * The published build differs from the installed one, but nothing shows it is newer
     * (same version, and it was published before this copy was installed). Offered only as
     * "Install the published build", never announced by the quiet check.
     */
    DIFFERENT_BUILD,

    /** The installed copy is newer than the published build. Never offered. */
    INSTALLED_NEWER,

    /** The feed's signer doesn't match the installed app's signer. Never offered. */
    SIGNER_MISMATCH,
}

/**
 * Rules for updating VictorLaunch from inside VictorLaunch. Pure Kotlin, no network.
 *
 * Every published VictorLaunch debug build so far has versionCode 1 / versionName 0.1.0, so a
 * version compare alone can't tell builds apart. When the versions are equal, the SHA-256 of the
 * installed APK is compared with the feed's SHA-256, and the release's publish time is compared
 * with when the installed copy was installed, so a phone with a newer local build isn't pushed
 * back to an older published one without saying so.
 */
object SelfUpdateRules {
    const val PACKAGE = "com.victorious.launch"
    const val DEFAULT_FEED_URL = "https://victorious93.github.io/fleet-manifest/fleet-manifest.json"
    const val DAY_MS = 24L * 60 * 60 * 1000

    /** Feed hosts the updater may read. The download itself follows [FleetDirectInstall] hosts. */
    fun isAllowedFeedUrl(url: String): Boolean {
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
        if (uri.scheme?.lowercase() != "https") return false
        if (uri.userInfo != null) return false
        val host = uri.host?.lowercase() ?: return false
        return host == "victorious93.github.io" || host == "raw.githubusercontent.com"
    }

    /** The VictorLaunch entry of a fleet-manifest feed, or null when it isn't listed or has no usable APK. */
    fun parseRelease(feedJson: String): SelfUpdateRelease? {
        val manifest = FleetManifestCodec.parse(feedJson)
        val app: FleetApp = manifest.apps.firstOrNull { it.applicationId == PACKAGE } ?: return null
        val asset =
            app.assets.firstOrNull {
                (it.abi == "universal" || it.abi.isBlank()) &&
                    FleetDirectInstall.isAllowedAssetUrl(it.url, app.repo) &&
                    FleetDirectInstall.isSha256(it.sha256) &&
                    it.sizeBytes in 1..FleetDirectInstall.APK_MAX_BYTES
            } ?: app.assets.firstOrNull {
                FleetDirectInstall.isAllowedAssetUrl(it.url, app.repo) &&
                    FleetDirectInstall.isSha256(it.sha256) &&
                    it.sizeBytes in 1..FleetDirectInstall.APK_MAX_BYTES
            } ?: return null
        return SelfUpdateRelease(
            versionCode = app.versionCode.toLong(),
            versionName = app.versionName,
            asset = asset.copy(sha256 = asset.sha256.lowercase()),
            certSha256 = app.certSha256,
            publishedAtMs = parseTime(app.publishedAt),
            releaseTag = app.releaseTag,
        )
    }

    fun parseTime(text: String?): Long? {
        if (text.isNullOrBlank()) return null
        return runCatching { Instant.parse(text).toEpochMilli() }
            .recoverCatching { OffsetDateTime.parse(text).toInstant().toEpochMilli() }
            .getOrNull()
    }

    /** Negative when a < b, comparing dotted numbers first and then any suffix as text. */
    fun compareVersionNames(a: String, b: String): Int {
        fun parts(s: String) = s.trim().removePrefix("v").split(Regex("[.+\\-_]"))
        val pa = parts(a)
        val pb = parts(b)
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val x = pa.getOrNull(i)
            val y = pb.getOrNull(i)
            // A missing part counts as 0 only when it is numeric on the other side ("1.2" == "1.2.0").
            val nx = x?.toLongOrNull()
            val ny = y?.toLongOrNull()
            val c =
                when {
                    x == null && y == null -> 0
                    x == null -> if (ny != null) 0L.compareTo(ny) else -1
                    y == null -> if (nx != null) nx.compareTo(0L) else 1
                    nx != null && ny != null -> nx.compareTo(ny)
                    else -> x.compareTo(y)
                }
            if (c != 0) return c
        }
        return 0
    }

    fun decide(installed: InstalledBuild, remote: SelfUpdateRelease): SelfUpdateStatus {
        val feedCert = remote.certSha256
        if (feedCert != null && installed.certs.isNotEmpty() &&
            installed.certs.none { FleetPins.normalize(it) == FleetPins.normalize(feedCert) }
        ) {
            return SelfUpdateStatus.SIGNER_MISMATCH
        }
        if (remote.versionCode != installed.versionCode) {
            return if (remote.versionCode > installed.versionCode) SelfUpdateStatus.UPDATE_AVAILABLE else SelfUpdateStatus.INSTALLED_NEWER
        }
        val nameCmp = compareVersionNames(remote.versionName, installed.versionName)
        if (nameCmp != 0) return if (nameCmp > 0) SelfUpdateStatus.UPDATE_AVAILABLE else SelfUpdateStatus.INSTALLED_NEWER
        val installedHash = installed.apkSha256
        if (installedHash != null && installedHash.equals(remote.asset.sha256, ignoreCase = true)) {
            return SelfUpdateStatus.UP_TO_DATE
        }
        val published = remote.publishedAtMs
        return if (published != null && published > installed.lastUpdateMs) {
            SelfUpdateStatus.UPDATE_AVAILABLE
        } else {
            SelfUpdateStatus.DIFFERENT_BUILD
        }
    }

    /**
     * A downloaded APK may be installed only when its bytes match the feed's SHA-256, it is
     * VictorLaunch, and its signer is one of the installed app's signers.
     */
    fun downloadAccepted(
        remote: SelfUpdateRelease,
        downloadedSha256: String,
        apkPackage: String?,
        apkCerts: List<String>,
        installedCerts: List<String>,
    ): Boolean {
        if (!FleetDirectInstall.isSha256(remote.asset.sha256)) return false
        if (!remote.asset.sha256.equals(downloadedSha256, ignoreCase = true)) return false
        if (apkPackage != PACKAGE) return false
        if (apkCerts.isEmpty() || installedCerts.isEmpty()) return false
        val installed = installedCerts.map { FleetPins.normalize(it) }.toSet()
        return apkCerts.all { FleetPins.normalize(it) in installed }
    }

    /** The quiet check runs at most once a day, and only while it is switched on. */
    fun quietCheckDue(enabled: Boolean, lastCheckMs: Long, nowMs: Long): Boolean {
        if (!enabled) return false
        if (lastCheckMs <= 0L) return true
        if (nowMs < lastCheckMs) return true
        return nowMs - lastCheckMs >= DAY_MS
    }

    /** The Home banner shows for an announced update the user hasn't dismissed. */
    fun bannerVisible(status: SelfUpdateStatus?, remoteSha: String?, dismissedSha: String?): Boolean =
        status == SelfUpdateStatus.UPDATE_AVAILABLE && remoteSha != null && !remoteSha.equals(dismissedSha, ignoreCase = true)
}
