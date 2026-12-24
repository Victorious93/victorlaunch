package com.victorious.launch.core.launcher

/**
 * Rules for opening an app that lives in another profile (the Island work profile).
 *
 * Android's LauncherApps.startMainActivity can refuse a work-profile launch without telling the
 * caller: when the launcher may not reach that profile it only writes a log line and returns, and
 * a blocked start returns a result code nobody sees. [Likely] that is why a tap on a work app
 * could "do nothing". The app layer asks these rules what to do before the launch, and whether
 * a launch looks ignored afterwards, so a tap always ends in an open app or a message.
 */
object WorkLaunch {
    /** What to do before calling Android. */
    enum class Before {
        /** Open the app. */
        OPEN,

        /** Work apps are paused (quiet mode): ask to turn them on first. */
        ASK_TURN_ON,

        /** The profile is gone (removed, or the list is stale): say so and refresh. */
        PROFILE_GONE,
    }

    fun before(isWorkProfile: Boolean, profileExists: Boolean, quietMode: Boolean): Before =
        when {
            !isWorkProfile -> Before.OPEN
            !profileExists -> Before.PROFILE_GONE
            quietMode -> Before.ASK_TURN_ON
            else -> Before.OPEN
        }

    /**
     * How long after a work-app launch home may still be in front before the launch counts as
     * ignored. An app that opens pauses home within a few hundred milliseconds, because Android
     * shows the app's starting window at once.
     */
    const val IGNORED_AFTER_MS: Long = 1_500L

    /**
     * True when the launch looks ignored: home is still resumed and still has window focus, and
     * nothing else (a lock prompt, the work challenge, the app) took the screen.
     */
    fun looksIgnored(homeResumed: Boolean, homeHasFocus: Boolean): Boolean = homeResumed && homeHasFocus

    private val COMPONENT = Regex("""^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z0-9_]+)+/\.?[A-Za-z0-9_$.]+$""")

    /** True for a `package/class` or `package/.Class` component string, and nothing else. */
    fun isValidComponent(component: String): Boolean = COMPONENT.matches(component)

    /**
     * argv for `am start` in [userId], used by the Shizuku fallback after the user taps
     * "Open with Shizuku". Null when the component or user id is not plain, so nothing odd is run.
     */
    fun amStartArgv(component: String, userId: Int): List<String>? {
        if (userId < 0 || !isValidComponent(component)) return null
        return listOf(
            "am", "start",
            "--user", userId.toString(),
            "-a", "android.intent.action.MAIN",
            "-c", "android.intent.category.LAUNCHER",
            "-f", FLAG_ACTIVITY_NEW_TASK_HEX,
            "-n", component,
        )
    }

    /**
     * True when `am start` output reports a failure (it prints errors and can still exit 0).
     * "Warning: Activity not started, … brought to the front" means the app was already open
     * and is now in front, which counts as opened.
     */
    fun amStartFailed(output: String): Boolean {
        val text = output.trim()
        return text.isEmpty() ||
            text.startsWith("error", ignoreCase = true) ||
            text.contains("Error:") ||
            text.contains("Exception")
    }

    /** Short message for a launch that threw. */
    fun failureMessage(label: String, isWorkProfile: Boolean, error: Throwable?): String {
        val where = if (isWorkProfile) " in the work profile" else ""
        val why =
            when (error) {
                is SecurityException -> "Android blocked it"
                is IllegalStateException -> "the profile is off or locked"
                null -> "Android didn't start it"
                else -> error.javaClass.simpleName.ifBlank { "unknown error" }
            }
        return "Couldn't open $label$where: $why."
    }

    /** Why a work-app launch that Android dropped didn't open, when the phone can tell. */
    enum class IgnoredCause {
        /** Android lets only the default home app open apps in the work profile. [Likely] */
        NOT_DEFAULT_HOME,

        /** The work profile has its own lock and it hasn't been unlocked since the phone started. */
        PROFILE_LOCKED,

        /** Island (or another work-profile manager) has frozen the app. */
        FROZEN,

        /** The app, or its start screen, is no longer in the work profile. */
        APP_GONE,

        /** Nothing the phone reports explains it. */
        UNKNOWN,
    }

    /** Checks in order of how sure each one is. Null means that fact couldn't be read. */
    fun ignoredCause(
        isDefaultHome: Boolean?,
        profileUnlocked: Boolean?,
        suspended: Boolean?,
        appEnabled: Boolean?,
    ): IgnoredCause =
        when {
            appEnabled == false -> IgnoredCause.APP_GONE
            suspended == true -> IgnoredCause.FROZEN
            profileUnlocked == false -> IgnoredCause.PROFILE_LOCKED
            isDefaultHome == false -> IgnoredCause.NOT_DEFAULT_HOME
            else -> IgnoredCause.UNKNOWN
        }

    /** Plain-words text for the "didn't open" dialog. */
    fun ignoredMessage(label: String, cause: IgnoredCause, shizukuReady: Boolean): String {
        val why =
            when (cause) {
                IgnoredCause.NOT_DEFAULT_HOME ->
                    "VictorLaunch isn't set as your home app, and Android only lets the home app open work apps. " +
                        "Set VictorLaunch as your home app in Android's Settings, under Default apps, then tap $label again."
                IgnoredCause.PROFILE_LOCKED ->
                    "Your work profile is locked. Unlock it with its PIN or fingerprint, for example by opening any work app from Android's own app list, then tap $label again."
                IgnoredCause.FROZEN ->
                    "$label is frozen in your work profile. Unfreeze it in Island, then tap it again."
                IgnoredCause.APP_GONE ->
                    "$label isn't in your work profile any more, or its start screen was turned off. Its icon here may be out of date."
                IgnoredCause.UNKNOWN ->
                    "Android didn't open $label in your work profile, and it didn't say why. " +
                        "Sometimes the app opens and closes at once, for example when it needs you to sign in inside the work profile."
            }
        val extra =
            when {
                cause == IgnoredCause.APP_GONE || cause == IgnoredCause.FROZEN -> ""
                shizukuReady -> " You can also try Open with Shizuku, which opens it another way."
                else -> " If you turn on Shizuku in VictorLaunch's Settings, this message gets an Open with Shizuku button that opens it another way."
            }
        return why + extra
    }

    /** `0x10000000`, Intent.FLAG_ACTIVITY_NEW_TASK. */
    private const val FLAG_ACTIVITY_NEW_TASK_HEX = "0x10000000"
}
