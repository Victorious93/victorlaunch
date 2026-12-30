package com.victorious.launch.launcher

import android.content.Intent
import com.victorious.launch.security.SafeExtras
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

/** In-process extras from home-screen widgets / shortcuts. Not a bridge op. */
object LauncherIntents {
    const val EXTRA_OPEN = "open"
    const val GITHUB = "github"
    const val DEVICE = "device"
    const val NETWORK = "network"
    const val FLEET = "fleet"

    /** Settings, opened at its Add-ons page. */
    const val ADD_ONS = "addons"

    val open = MutableStateFlow<String?>(null)

    /** Home pressed while VictorLaunch was already showing (see HomeButton). */
    val homePresses = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Home pressed while another app was in front, bringing VictorLaunch back (see HomeButton.Arrival). */
    val homeReturns = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    fun consume(intent: Intent?) {
        // HomeActivity is exported, so the extras may come from any app.
        val target = SafeExtras.string(intent, EXTRA_OPEN) ?: return
        if (target.isNotBlank()) open.value = target
    }
}
