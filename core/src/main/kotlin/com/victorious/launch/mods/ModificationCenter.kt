package com.victorious.launch.mods

import com.victorious.launch.core.fleet.FleetCapabilities
import com.victorious.launch.core.fleet.FleetInstallPins

/**
 * Modification Center integration (coordinated with VictorRoot #23).
 *
 * Pure logic with no Android imports so every installation state, evidence freshness check,
 * and route decision is unit-tested in :core. Never requests root.
 */
enum class VictorRootInstallState {
    /** com.victorious.victorroot is not installed. */
    ABSENT,

    /** Installed under com.victorious.victorroot, but no signing cert matches a pin. */
    MISMATCHED,

    /** Installed with a verified signing cert, but older than the Modification Center minimum. */
    OUTDATED,

    /** Installed with a verified signing cert and at least the minimum versionCode. */
    VERIFIED,
}

data class VictorRootCheck(
    val state: VictorRootInstallState,
    val versionCode: Long? = null,
    val versionName: String? = null,
) {
    val canHandOff: Boolean get() = state == VictorRootInstallState.VERIFIED

    fun statusLabel(): String =
        when (state) {
            VictorRootInstallState.ABSENT -> "Not installed"
            VictorRootInstallState.MISMATCHED -> "Signature unverified"
            VictorRootInstallState.OUTDATED -> "Update needed"
            VictorRootInstallState.VERIFIED -> "Verified"
        }

    fun detailLine(): String =
        when (state) {
            VictorRootInstallState.ABSENT ->
                "VictorRoot is not installed. Standalone Mods controls below stay available."
            VictorRootInstallState.MISMATCHED ->
                "VictorRoot is installed, but its signing certificate is not pinned. Handoff is blocked; standalone Mods controls below stay available."
            VictorRootInstallState.OUTDATED -> {
                val ver = versionName?.let { " ($it)" } ?: ""
                "VictorRoot$ver is older than Modification Center support (needs versionCode ${ModificationCenter.MIN_VICTORROOT_VERSION_CODE}+). Standalone Mods controls below stay available."
            }
            VictorRootInstallState.VERIFIED -> {
                val ver = versionName?.let { " $it" } ?: ""
                "VictorRoot$ver passed package and signing-certificate verification."
            }
        }
}

enum class FrameworkEvidenceState {
    /** Fresh, same-boot, non-denied evidence with a recorded timestamp. */
    VERIFIED,

    /** No check has been recorded yet. */
    MISSING,

    /** Recorded evidence is too old, from an earlier boot, or has a future timestamp. */
    STALE,

    /** The check or permission was denied. */
    DENIED,
}

data class FrameworkSnapshot(
    val frameworkName: String?,
    val rootProvider: String?,
    val verifiedAtMs: Long?,
    val bootCount: Int?,
    val denied: Boolean = false,
)

data class FrameworkStatusView(
    val state: FrameworkEvidenceState,
    val displayStatus: String,
    val verifiedAtMs: Long?,
    val reason: String,
) {
    val isUnknown: Boolean get() = state != FrameworkEvidenceState.VERIFIED
}

enum class ModificationRoute(val title: String) {
    /** System-wide hooks via Vector-V (LSPosed lineage). */
    SYSTEM_VECTOR_V("System changes (Vector-V)"),

    /** Single-app rootless patching via LSPatch-V. */
    ROOTLESS_LSPATCH_V("Single app, no root (LSPatch-V)"),
}

data class RoutePlan(
    val route: ModificationRoute,
    val supportedByApi: Boolean,
    val targetPackage: String?,
    val targetLabel: String,
    val guidance: String,
)

object ModificationCenter {
    const val VICTORROOT_PACKAGE = FleetCapabilities.VICTORROOT
    /** VictorRoot 0.12.0 (PR #23) introduced the Modification Center guidance. */
    const val MIN_VICTORROOT_VERSION_CODE = 12L
    const val DEFAULT_MAX_EVIDENCE_AGE_MS = 24L * 60L * 60L * 1000L
    const val VECTOR_V_MIN_SDK = 27
    const val LSPATCH_V_MIN_SDK = 28
    const val MAX_DOCUMENTED_SDK = 37
    const val UNKNOWN_LABEL = "Unknown"

    /** Geto and MMRL remain standalone controls independent of VictorRoot. */
    val INDEPENDENT_TOOLS: List<ModsTool> = listOf(ModsTool.GETO, ModsTool.MMRL)

    fun checkVictorRoot(
        installed: Boolean,
        certs: List<String>,
        versionCode: Long?,
        versionName: String? = null,
        extraPins: List<String> = emptyList(),
        minVersionCode: Long = MIN_VICTORROOT_VERSION_CODE,
    ): VictorRootCheck {
        if (!installed) return VictorRootCheck(VictorRootInstallState.ABSENT)
        val trusted = certs.any { cert -> FleetInstallPins.isTrusted(VICTORROOT_PACKAGE, cert, extraPins) }
        if (!trusted) {
            return VictorRootCheck(VictorRootInstallState.MISMATCHED, versionCode = versionCode, versionName = versionName)
        }
        if (versionCode == null || versionCode < minVersionCode) {
            return VictorRootCheck(VictorRootInstallState.OUTDATED, versionCode = versionCode, versionName = versionName)
        }
        return VictorRootCheck(VictorRootInstallState.VERIFIED, versionCode = versionCode, versionName = versionName)
    }

    /**
     * Evaluates the last recorded framework status. Missing, stale, reboot-invalidated, or denied
     * evidence always reports [UNKNOWN_LABEL] so VictorLaunch never guesses framework state.
     */
    fun evaluateFrameworkStatus(
        snapshot: FrameworkSnapshot?,
        nowMs: Long,
        currentBootCount: Int?,
        maxAgeMs: Long = DEFAULT_MAX_EVIDENCE_AGE_MS,
    ): FrameworkStatusView {
        if (snapshot == null) {
            return FrameworkStatusView(
                state = FrameworkEvidenceState.MISSING,
                displayStatus = UNKNOWN_LABEL,
                verifiedAtMs = null,
                reason = "No check recorded yet. Tap Refresh status to check installed managers without requesting root.",
            )
        }
        if (snapshot.denied) {
            return FrameworkStatusView(
                state = FrameworkEvidenceState.DENIED,
                displayStatus = UNKNOWN_LABEL,
                verifiedAtMs = null,
                reason = "Evidence check was denied.",
            )
        }
        val ts = snapshot.verifiedAtMs
        val name = snapshot.frameworkName?.trim().orEmpty()
        if (ts == null || ts <= 0L || name.isEmpty()) {
            return FrameworkStatusView(
                state = FrameworkEvidenceState.MISSING,
                displayStatus = UNKNOWN_LABEL,
                verifiedAtMs = null,
                reason = "No verified framework evidence recorded.",
            )
        }
        if (snapshot.bootCount != null && currentBootCount != null && snapshot.bootCount != currentBootCount) {
            return FrameworkStatusView(
                state = FrameworkEvidenceState.STALE,
                displayStatus = UNKNOWN_LABEL,
                verifiedAtMs = null,
                reason = "Phone rebooted since last check.",
            )
        }
        if (nowMs < ts || nowMs - ts > maxAgeMs) {
            return FrameworkStatusView(
                state = FrameworkEvidenceState.STALE,
                displayStatus = UNKNOWN_LABEL,
                verifiedAtMs = null,
                reason = "Last check is stale.",
            )
        }
        val provider = snapshot.rootProvider?.trim().orEmpty()
        val label = if (provider.isNotEmpty()) "$name · $provider" else name
        return FrameworkStatusView(
            state = FrameworkEvidenceState.VERIFIED,
            displayStatus = label,
            verifiedAtMs = ts,
            reason = "Last verified",
        )
    }

    /**
     * Explicit user-action routing: system changes go to Vector-V management (or verified
     * VictorRoot); single-app rootless work goes to LSPatch-V. Approval, signing and recovery
     * stay in the appropriate manager.
     */
    fun planRoute(
        route: ModificationRoute,
        sdkInt: Int,
        installedPackages: Set<String>,
        victorRoot: VictorRootCheck,
    ): RoutePlan {
        val aboveDocumented = sdkInt > MAX_DOCUMENTED_SDK
        return when (route) {
            ModificationRoute.SYSTEM_VECTOR_V -> {
                val supported = sdkInt >= VECTOR_V_MIN_SDK
                val vectorPkg = ModsTool.LSPOSED.stockPackages.firstOrNull { it in installedPackages }
                val targetPkg =
                    when {
                        !supported -> null
                        vectorPkg != null -> vectorPkg
                        victorRoot.canHandOff -> VICTORROOT_PACKAGE
                        else -> null
                    }
                val label =
                    when {
                        !supported -> "Needs Android 8.1+"
                        vectorPkg != null -> "Open Vector-V"
                        victorRoot.canHandOff -> "Open VictorRoot"
                        else -> "Use Vector-V card below"
                    }
                val guidance =
                    when {
                        !supported -> "Vector-V requires Android 8.1 (API 27) or later."
                        aboveDocumented ->
                            "Android API $sdkInt is beyond the documented range. Check Vector-V release notes; root approval and recovery stay in your root manager."
                        else ->
                            "System changes route to Vector-V with Magisk or KernelSU and active Zygisk. Root approval and recovery stay in your manager."
                    }
                RoutePlan(route, supported, targetPkg, label, guidance)
            }

            ModificationRoute.ROOTLESS_LSPATCH_V -> {
                val supported = sdkInt >= LSPATCH_V_MIN_SDK
                val lspatchPkg = ModsTool.LSPATCH.stockPackages.firstOrNull { it in installedPackages }
                val targetPkg = if (supported) lspatchPkg else null
                val label =
                    when {
                        !supported -> "Needs Android 9+"
                        lspatchPkg != null -> "Open LSPatch-V"
                        else -> "Use LSPatch-V card below"
                    }
                val guidance =
                    when {
                        !supported -> "LSPatch-V requires Android 9 (API 28) or later."
                        aboveDocumented ->
                            "Android API $sdkInt is beyond the documented range. Check LSPatch-V release notes; APK signing and recovery stay in LSPatch-V."
                        else ->
                            "Single-app rootless changes route to LSPatch-V. Re-signing, update conflicts and original backups stay in LSPatch-V."
                    }
                RoutePlan(route, supported, targetPkg, label, guidance)
            }
        }
    }
}
