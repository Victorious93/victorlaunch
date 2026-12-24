package com.victorious.launch.core.fleet

/**
 * Rules for a fleet install or update that runs in the background, after you tap Install or
 * Update and leave the screen. Nothing here touches Android, so it is unit-tested.
 */

/** How the verified APK reaches Android, most hands-off first. */
enum class FleetInstallRoute(val label: String) {
    /** `pm install` through the Shizuku service (adb or root user). Never asks. */
    SHIZUKU("Shizuku"),

    /** `pm install` through `su`, only after Dev panel → Allow root. Never asks. */
    ROOT("root"),

    /**
     * PackageInstaller session that asks Android not to prompt. Android 12+ honours it for an
     * update when VictorLaunch installed the current copy and the new APK targets a recent enough
     * SDK; otherwise Android still asks, and VictorLaunch posts a "Tap to finish" notification.
     */
    SESSION_NO_PROMPT("system installer, no prompt"),

    /** PackageInstaller session that Android always confirms (first installs, Android 11 and older). */
    SESSION_PROMPT("system installer"),
}

data class FleetRouteInputs(
    val sdkInt: Int,
    /** True when the app is already on the phone (an update, not a first install). */
    val isUpdate: Boolean,
    /** True when VictorLaunch is the installer of record of the copy on the phone. */
    val weAreInstaller: Boolean,
    /** The "Install fleet updates without asking" switch. */
    val silentAllowed: Boolean,
    /** Shizuku is on in Settings, its binder is alive and permission is granted. */
    val shizukuReady: Boolean,
    /** Dev panel → Allow root is on. */
    val rootAllowed: Boolean,
)

object FleetUpdateRules {
    /** Android 12 (API 31) added PackageInstaller.SessionParams.setRequireUserAction. */
    const val NO_PROMPT_MIN_SDK = 31

    /** Network failures are retried this many times before the job gives up. */
    const val MAX_ATTEMPTS = 3

    /**
     * Routes to try, in order. A failed privileged route falls through to the next one, and the
     * last entry is always a PackageInstaller session, so a tap never ends with nothing.
     */
    fun routes(input: FleetRouteInputs): List<FleetInstallRoute> {
        val out = mutableListOf<FleetInstallRoute>()
        if (input.silentAllowed && input.shizukuReady) out += FleetInstallRoute.SHIZUKU
        if (input.silentAllowed && input.rootAllowed) out += FleetInstallRoute.ROOT
        out += sessionRoute(input)
        return out
    }

    fun sessionRoute(input: FleetRouteInputs): FleetInstallRoute =
        if (input.sdkInt >= NO_PROMPT_MIN_SDK && input.isUpdate && input.weAreInstaller) {
            FleetInstallRoute.SESSION_NO_PROMPT
        } else {
            FleetInstallRoute.SESSION_PROMPT
        }

    /** True when a session should ask Android to skip the prompt (harmless when Android declines). */
    fun requestNoPrompt(sdkInt: Int): Boolean = sdkInt >= NO_PROMPT_MIN_SDK

    /** Whether a failed attempt should run again later. Checks and refusals never retry. */
    fun shouldRetry(failure: FleetUpdateFailure, attempt: Int): Boolean =
        failure == FleetUpdateFailure.NETWORK && attempt + 1 < MAX_ATTEMPTS

    /** Safe `pm install` argv for an APK streamed on stdin. */
    fun pmInstallArgv(sizeBytes: Long, installerPackage: String): List<String> {
        require(sizeBytes > 0) { "empty APK" }
        require(PACKAGE_RE.matches(installerPackage)) { "bad installer package" }
        return listOf("pm", "install", "-r", "-S", sizeBytes.toString(), "-i", installerPackage, "--user", "current")
    }

    /** `pm install` prints "Success" on its last line when it worked. */
    fun pmSucceeded(output: String): Boolean = output.lineSequence().map { it.trim() }.any { it == "Success" }

    /** A short reason from pm's output, e.g. INSTALL_FAILED_UPDATE_INCOMPATIBLE. */
    fun pmFailureReason(output: String): String =
        Regex("INSTALL_[A-Z_]+").find(output)?.value
            ?: output.lineSequence().map { it.trim() }.lastOrNull { it.isNotEmpty() }?.take(120)
            ?: "no output"

    private val PACKAGE_RE = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")
}

enum class FleetUpdateFailure {
    /** Couldn't reach GitHub or the download broke off. Retried. */
    NETWORK,

    /** Checksum, signer or package name didn't match. Never retried; nothing installed. */
    REFUSED,

    /** The feed no longer has an installable row for this app. */
    NOT_IN_FEED,

    /** Android refused the install. */
    INSTALL,
}

/** What the Install / Update screen and the notification show for one app. */
sealed class FleetUpdateState {
    data object Queued : FleetUpdateState()

    data class Downloading(val doneBytes: Long, val totalBytes: Long) : FleetUpdateState() {
        val fraction: Float get() = if (totalBytes > 0) (doneBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
    }

    data object Verifying : FleetUpdateState()

    data class Installing(val route: FleetInstallRoute) : FleetUpdateState()

    /** Android wants a tap: the notification (or the open screen) shows its confirm sheet. */
    data object NeedsConfirm : FleetUpdateState()

    data class Done(val route: FleetInstallRoute, val asked: Boolean) : FleetUpdateState()

    data class Failed(val reason: FleetUpdateFailure, val message: String) : FleetUpdateState()

    /** True while the job still owns the row (the button stays disabled). */
    val running: Boolean get() = this is Queued || this is Downloading || this is Verifying || this is Installing || this is NeedsConfirm

    fun describe(appName: String): String =
        when (this) {
            Queued -> "$appName: waiting to start"
            is Downloading -> "$appName: downloading ${doneBytes / MB} of ${totalBytes / MB} MB"
            Verifying -> "$appName: checking checksum and signer"
            is Installing -> "$appName: installing (${route.label})"
            NeedsConfirm -> "$appName: tap the notification to finish installing"
            is Done -> if (asked) "$appName installed" else "$appName installed without a prompt (${route.label})"
            is Failed -> "$appName: $message"
        }

    private companion object {
        const val MB = 1024L * 1024L
    }
}
