package com.victorious.launch.security

import android.content.pm.PackageManager
import com.victorious.launch.core.protocol.TrustedPeers
import com.victorious.launch.core.theme.FleetThemeAccess

/**
 * The caller checks that VictorLaunch's exported surfaces run before they do
 * anything. [com.victorious.launch.bridge.BridgeService] and
 * [com.victorious.launch.theme.FleetThemeProvider] call these, so the checks
 * can be unit-tested against a real [PackageManager] without the Binder
 * plumbing that supplies the caller's uid or package.
 *
 * Trust always comes from package name plus signing certificate, never from a
 * signature permission or from anything in the request.
 */
object ExportedCallerGate {
    data class BridgeCaller(
        val packages: List<String>,
        val certs: List<String>,
        val paired: Boolean,
        val pinnedController: Boolean,
    ) {
        val sourceNodeRef: String
            get() = packages.sorted().joinToString(",")
    }

    /**
     * Resolves the bridge caller from [uid]. A negative uid (unknown sender)
     * resolves to no packages, so the caller is neither paired nor pinned.
     */
    fun bridgeCaller(
        pm: PackageManager,
        uid: Int,
        isPaired: (packageName: String, certs: List<String>) -> Boolean,
    ): BridgeCaller {
        val pkgs = if (uid >= 0) pm.getPackagesForUid(uid)?.toList().orEmpty() else emptyList()
        val certs = pkgs.flatMap { SigningCerts.forPackage(pm, it) }
        return BridgeCaller(
            packages = pkgs,
            certs = certs,
            paired = pkgs.any { isPaired(it, certs) },
            pinnedController = pkgs.any { TrustedPeers.isPinnedController(it, certs) },
        )
    }

    /**
     * Returns [callingPackage] when it may read the fleet theme, otherwise
     * throws [SecurityException]. [extraPins] is only read once a calling
     * package is known.
     */
    fun requireThemeReader(
        pm: PackageManager,
        callingPackage: String?,
        selfPackage: String,
        extraPins: () -> Map<String, List<String>>,
    ): String {
        val pkg = callingPackage ?: throw SecurityException("missing calling package")
        val certs = SigningCerts.forPackage(pm, pkg)
        if (!FleetThemeAccess.canRead(pkg, certs, extraPins(), selfPackage)) {
            throw SecurityException("untrusted fleet-theme caller $pkg")
        }
        return pkg
    }
}
