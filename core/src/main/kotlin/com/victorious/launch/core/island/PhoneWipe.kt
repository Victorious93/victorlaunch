package com.victorious.launch.core.island

/**
 * The rooted whole-phone wipe (Victorious, 24 Dec 2026: "Start it"). Off by default, rooted phones only. While it is on,
 * the signed remote wipe from the VictorLinux coordinator can factory-reset the whole phone, and, if the owner chose it,
 * so can the inactivity timer. It runs Android's own factory reset through `su`; when root isn't there it erases Island
 * instead, which is always less than the owner allowed.
 */
data class PhoneWipeSettings(val enabled: Boolean, val onTimer: Boolean = false)

object PhoneWipe {
    /**
     * Android's own factory reset (the broadcast Settings → Reset uses), sent as root so the MASTER_CLEAR permission
     * check passes. [Likely, not tried on a phone] Some makers' builds may ignore it.
     */
    val FACTORY_RESET: List<String> =
        listOf(
            "am", "broadcast", "--receiver-foreground",
            "-a", "android.intent.action.FACTORY_RESET",
            "-p", "android",
            "--es", "android.intent.extra.REASON", "victorlaunch-wipe",
            "--ez", "android.intent.extra.WIPE_EXTERNAL_STORAGE", "true",
        )

    /** Asked once when the owner turns the wipe on, so a root manager can ask them to grant VictorLaunch. */
    val ROOT_CHECK: List<String> = listOf("id", "-u")

    /** True when [ROOT_CHECK] printed uid 0. */
    fun isRoot(output: String): Boolean = output.trim().lines().lastOrNull()?.trim() == "0"

    /** `enabled` (true or false) and optional `timer` (true or false, default false), nothing else. */
    fun parseSettings(enabled: Boolean?, timer: Boolean?, extra: Set<String>): Result<PhoneWipeSettings> {
        extra.firstOrNull()?.let { return Result.failure(IllegalArgumentException("unknown parameter $it")) }
        if (enabled == null) return Result.failure(IllegalArgumentException("enabled must be true or false"))
        if (timer == true && !enabled) return Result.failure(IllegalArgumentException("timer needs the whole-phone wipe on"))
        return Result.success(PhoneWipeSettings(enabled, timer ?: false))
    }

    /** What the owner reads on the Allow screen. */
    fun summary(s: PhoneWipeSettings): String =
        when {
            !s.enabled -> "Turn off the whole-phone wipe. Remote wipes and the timer go back to erasing only Island."
            s.onTimer ->
                "Turn on the whole-phone wipe: a remote wipe you send from your paired VictorLinux coordinator, and the " +
                    "inactivity timer when it runs out, will factory-reset this whole phone through root. Everything on " +
                    "it is erased, personal apps and files included, and this can't be undone."
            else ->
                "Turn on the whole-phone wipe: a remote wipe you send from your paired VictorLinux coordinator will " +
                    "factory-reset this whole phone through root. Everything on it is erased, personal apps and files " +
                    "included, and this can't be undone. The inactivity timer still erases only Island."
        }
}
