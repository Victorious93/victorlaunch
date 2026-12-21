package com.victorious.launch.core.fleet

/**
 * Direct install from the live fleet feed. The feed says what to download; these rules decide
 * whether a row may be installed at all and which file to take. Nothing here talks to the network.
 *
 * Install trust is kept apart from [FleetPins.KNOWN] on purpose: [FleetPins.KNOWN] also decides who
 * may read the fleet theme provider, and trusting an app to install must not widen that.
 */
object FleetInstallPins {
    /**
     * Signing-cert SHA-256 per package, read on 2026-12-21 from each app's release APK (v2/v3
     * signing block) and matched against certSha256 in fleet-manifest.json generated 2026-12-19.
     * A new signing key means a new pin here; the feed alone can never add one.
     */
    val INSTALL: Map<String, Set<String>> =
        mapOf(
            "ai.droidcommand.app" to setOf("88:00:51:A6:D9:5D:38:DD:8D:81:E1:93:1E:17:05:48:03:87:D5:93:C3:09:43:53:99:68:E6:EF:11:A0:C8:4D"),
            "ai.rootforge.os.debug" to setOf("77:7A:C7:00:87:05:A8:B4:B8:93:AC:EF:0E:03:E9:1C:7F:49:52:C9:52:FE:B2:6E:06:D7:90:B9:14:86:64:6F"),
            "com.victorious.keyboard.debug" to setOf("47:1E:AD:6B:3F:96:7E:F3:C8:63:EF:49:08:74:8B:3B:E3:63:F9:1D:75:0B:FD:B1:E9:28:05:BC:F1:6B:AF:4F"),
            "com.termux" to setOf("8C:BF:09:AA:5D:0D:24:6B:5A:97:C9:5D:2E:70:DC:0C:5F:5B:D3:33:8C:39:9A:97:88:91:09:A1:0D:CE:19:80"),
            "ai.hackerai.companion" to setOf("9E:A7:B3:14:94:5B:0A:62:97:15:6F:F7:06:E7:0C:0A:B1:B7:24:DE:06:D5:09:9C:A5:12:8A:B4:43:F7:2D:8D"),
            "ai.victorious.filemanager.debug" to setOf("8C:1F:E3:C9:E5:34:F2:71:05:C0:68:8F:45:28:D7:7E:47:11:AE:0A:79:DD:08:D1:E8:59:30:B9:E9:48:85:F2"),
            "ai.edlcommander.companion" to setOf("E5:60:B6:92:BD:E6:51:9E:B7:CB:B5:2C:E4:DC:91:5A:19:E4:41:A0:1A:5D:03:68:82:71:AC:99:78:8A:58:C8"),
            "com.victorious.mesh" to setOf("F4:C9:25:B8:E8:0B:55:AB:83:E6:04:13:EE:49:86:57:DF:85:03:BB:30:D8:1F:9F:17:43:F2:2B:F5:36:B9:F4"),
            "com.victorious.mango" to setOf("08:02:D9:4C:BB:CB:C3:F8:0C:9D:2F:C5:30:57:9E:5B:BD:E2:26:AC:7C:40:F4:52:31:0C:A1:0A:DA:EC:FE:55"),
            "com.victorious.sms" to setOf("BA:81:F5:C7:6E:2C:59:04:E8:A0:E5:0C:80:67:A2:A1:6C:23:14:86:2F:13:DA:7F:49:67:94:8A:53:E7:D1:7A"),
            "com.victorious.launch" to setOf("B9:9A:AF:E2:C1:41:8B:5D:64:AA:0D:4B:AC:61:FC:F7:A7:BA:81:44:35:E0:EF:89:E8:AA:55:BE:56:4E:4A:69"),
            "com.victorious.spoof" to setOf("A4:84:62:2B:7E:86:E1:D9:F8:04:56:6E:B7:89:2D:EE:3C:64:EB:8E:B9:13:9E:04:25:BC:65:F3:EF:D0:FF:EE"),
            "com.victorious.taskbar" to setOf("4F:58:A5:C5:75:93:5E:10:3B:1F:73:C0:7A:D2:E0:0A:FF:64:57:76:27:71:1B:77:96:79:37:D5:FC:3B:C2:92"),
            "com.victorious.pyraclaw" to setOf("63:3A:96:07:E2:C6:5E:C7:58:DE:34:CC:B3:81:E4:21:C4:23:A5:18:65:07:F5:B8:8A:DD:97:61:50:15:9A:8C"),
            "com.victorious.gps" to setOf("38:AE:B4:F2:B9:A6:40:C5:46:FB:5D:DC:45:EA:79:BE:8E:89:BC:2C:76:9D:3C:87:B6:4B:F9:7A:27:B0:38:49"),
            "com.victorious.match" to setOf("65:61:ED:E9:D3:15:42:CD:05:7E:D2:1C:9B:FB:93:60:58:4E:3D:9A:B4:27:6B:9F:F7:29:D3:30:D3:82:D7:CF"),
        )

    fun isTrusted(applicationId: String, certSha256: String?, extraPins: List<String> = emptyList()): Boolean {
        if (certSha256.isNullOrBlank()) return false
        val incoming = FleetPins.normalize(certSha256)
        val pins = (INSTALL[applicationId].orEmpty() + FleetPins.KNOWN[applicationId].orEmpty()).map { FleetPins.normalize(it) }
        return incoming in pins || FleetPins.isTrusted(applicationId, certSha256, extraPins)
    }
}

object FleetDirectInstall {
    /** The live feed, published by Victorious93/fleet-manifest on GitHub Pages. */
    const val FEED_URL = "https://victorious93.github.io/fleet-manifest/fleet-manifest.json"
    const val FEED_MAX_BYTES = 1_000_000L
    const val APK_MAX_BYTES = 600L * 1024 * 1024
    const val OWNER = "Victorious93"

    /** Hosts a release download may come from or be redirected to. */
    fun isAllowedDownloadHost(host: String): Boolean {
        val h = host.lowercase()
        return h == "github.com" || h == "objects.githubusercontent.com" || h == "release-assets.githubusercontent.com"
    }

    /**
     * Only release downloads from the app's own repo under [OWNER], over https. That keeps a bad
     * feed from pointing a trusted row at some other site's file.
     */
    fun isAllowedAssetUrl(url: String, repo: String): Boolean {
        val m = Regex("^https://github\\.com/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)/releases/download/[^?#\\s]+\\.apk$").find(url) ?: return false
        val (owner, name) = m.destructured
        if (owner != OWNER) return false
        val repoName = repo.substringAfter('/', repo)
        val repoOwner = if ('/' in repo) repo.substringBefore('/') else OWNER
        return repoOwner.equals(OWNER, ignoreCase = true) && name.equals(repoName, ignoreCase = true) && !url.contains("..")
    }

    fun isSha256(s: String): Boolean = s.length == 64 && s.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }

    /**
     * The file to download for this phone: the first of the phone's ABIs that has its own APK
     * (smaller), then a universal APK. Only assets with an allowed URL and a SHA-256 count.
     */
    fun pickAsset(app: FleetApp, supportedAbis: List<String>): FleetAsset? {
        val usable = app.assets.filter { isAllowedAssetUrl(it.url, app.repo) && isSha256(it.sha256) && it.sizeBytes in 1..APK_MAX_BYTES }
        supportedAbis.forEach { abi -> usable.firstOrNull { it.abi == abi }?.let { return it } }
        return usable.firstOrNull { it.abi == "universal" || it.abi.isBlank() }
    }

    /** Why a row can't be installed from the feed, or null when it can. */
    fun blocker(row: FleetPlanRow, supportedAbis: List<String>): String? =
        when {
            !row.trusted -> "Untrusted: its signer is not pinned in VictorLaunch"
            row.state == FleetRowState.UP_TO_DATE -> "Already current"
            row.state == FleetRowState.DOWNGRADE -> "The installed version is newer than the feed"
            pickAsset(row.app, supportedAbis) == null -> "No download for this phone in the feed"
            else -> null
        }

    /** A downloaded file passes when its SHA-256 matches the asset and a signer matches the pinned cert. */
    fun downloadMatches(row: FleetPlanRow, asset: FleetAsset, apkCerts: List<String>, apkSha256: String): Boolean {
        if (!row.trusted || !isSha256(asset.sha256)) return false
        if (!asset.sha256.equals(apkSha256, ignoreCase = true)) return false
        val pinned = FleetPins.normalize(row.app.certSha256 ?: return false)
        return apkCerts.any { FleetPins.normalize(it) == pinned }
    }
}
