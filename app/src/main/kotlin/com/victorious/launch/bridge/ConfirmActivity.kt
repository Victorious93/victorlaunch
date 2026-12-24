package com.victorious.launch.bridge

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle

/**
 * On-device confirmation for remote ops that need it: app.launch, layout.set and panel.open
 * (ask first; DroidCommand AI's prompt also offers Always allow), fleet.action.open from anyone,
 * and island.wipe_timer.set and island.remote_wipe.set from DroidCommand AI.
 */
class ConfirmActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showNext()
    }

    private fun showNext() {
        val w = BridgeEvents.oldest()
        if (w == null) {
            finish()
            return
        }
        val env = w.pending.envelope
        val summary = env.params.entries.joinToString("\n") { (k, v) -> "• $k: ${v.toString().take(200)}" }
        val message =
            if (env.op == com.victorious.launch.core.protocol.Ops.ISLAND_WIPE_TIMER_SET) {
                "${w.pending.sourceNodeRef} wants to change the Island inactivity wipe:\n\n${w.pending.summary ?: summary}"
            } else if (env.op == com.victorious.launch.core.protocol.Ops.ISLAND_REMOTE_WIPE_SET) {
                "${w.pending.sourceNodeRef} wants to change the Island remote wipe:\n\n${w.pending.summary ?: summary}"
            } else if (env.op == com.victorious.launch.core.protocol.Ops.ISLAND_APP_SET ||
                env.op == com.victorious.launch.core.protocol.Ops.ISLAND_APP_PERMISSION
            ) {
                "${w.pending.sourceNodeRef} wants to change an app in Island:\n\n${w.pending.summary ?: summary}"
            } else if (env.op == com.victorious.launch.core.protocol.Ops.FLEET_ACTION_OPEN) {
                "${w.pending.sourceNodeRef} wants to open an app action:\n\n${w.pending.summary ?: summary}"
            } else if (env.op == com.victorious.launch.core.protocol.Ops.APP_LAUNCH ||
                env.op == com.victorious.launch.core.protocol.Ops.PANEL_OPEN
            ) {
                "${w.pending.sourceNodeRef} wants to do this:\n\n${w.pending.summary ?: summary}"
            } else {
                "${w.pending.sourceNodeRef} wants to change your home layout:\n\n$summary"
            }
        val builder =
            AlertDialog.Builder(this)
                .setTitle("Allow remote ${env.op}?")
                .setMessage(message)
                .setCancelable(false)
                .setPositiveButton("Allow") { _, _ ->
                    BridgeEvents.resolve(w.id, approved = true)
                    showNext()
                }
                .setNegativeButton("Deny") { _, _ ->
                    BridgeEvents.resolve(w.id, approved = false)
                    showNext()
                }
        if (w.pending.offersAlwaysAllow) {
            // Same as Settings → DroidCommand AI full control → Always allow without asking.
            builder.setNeutralButton("Always allow") { _, _ ->
                com.victorious.launch.VictorLaunchApp.instance.settings.setControllerFullControlEnabled(true)
                BridgeEvents.resolve(w.id, approved = true)
                showNext()
            }
        }
        builder.show()
    }
}
