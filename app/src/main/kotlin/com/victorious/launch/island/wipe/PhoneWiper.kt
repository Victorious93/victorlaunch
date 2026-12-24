package com.victorious.launch.island.wipe

import android.content.Context
import com.victorious.launch.VictorLaunchApp
import com.victorious.launch.core.island.PhoneWipe
import com.victorious.launch.dev.RootShell
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.shizuku.PrivilegedResult

/**
 * Runs the whole-phone factory reset through `su`. Only [InactivityWipeController] and the bridge host call it, and only
 * while the owner's whole-phone wipe is on. `RootShell` itself refuses unless Dev panel → Allow root is on.
 */
object PhoneWiper {
    private fun settings(context: Context): AppSettings =
        runCatching { VictorLaunchApp.instance.settings }.getOrElse { AppSettings(context.applicationContext) }

    /** True when root is allowed in VictorLaunch and `su` gives uid 0. A root manager may ask the owner here. */
    fun rootReady(context: Context): Boolean {
        val r = RootShell.run(settings(context), PhoneWipe.ROOT_CHECK, timeoutSec = 20)
        return r.ok && PhoneWipe.isRoot(r.detail)
    }

    fun factoryReset(context: Context): PrivilegedResult = RootShell.run(settings(context), PhoneWipe.FACTORY_RESET, timeoutSec = 20)
}
