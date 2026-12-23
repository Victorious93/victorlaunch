package com.victorious.launch.bridge

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle

/**
 * On-device confirmation for remote ops that need it: layout.set from non-controller peers, and
 * fleet.action.open from anyone.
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
            if (env.op == com.victorious.launch.core.protocol.Ops.FLEET_ACTION_OPEN) {
                "${w.pending.sourceNodeRef} wants to open an app action:\n\n${w.pending.summary ?: summary}"
            } else {
                "${w.pending.sourceNodeRef} wants to change your home layout:\n\n$summary"
            }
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
            .show()
    }
}
