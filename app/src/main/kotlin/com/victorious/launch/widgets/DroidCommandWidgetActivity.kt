package com.victorious.launch.widgets

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.fragment.app.FragmentActivity
import com.victorious.launch.VictorLaunchApp
import com.victorious.launch.core.fleet.DroidCommandQuickAction
import com.victorious.launch.core.fleet.FleetCapabilities
import com.victorious.launch.launcher.AskDroidCommandDialog
import com.victorious.launch.launcher.HomeActivity
import com.victorious.launch.launcher.LauncherIntents
import com.victorious.launch.launcher.droidCommandReady
import com.victorious.launch.theme.FleetThemeResolver
import com.victorious.launch.theme.VictorLaunchTheme

/**
 * What a DroidCommand widget button opens. Not exported: only VictorLaunch's own widget starts it.
 * It re-checks that the assistant add-on is on and DroidCommand's signature is pinned, then opens
 * one of DroidCommand's own screens, or shows the Ask box over the home screen. Without a trusted
 * DroidCommand it opens fleet Install / Update instead.
 */
class DroidCommandWidgetActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val action = DroidCommandQuickAction.fromName(intent.getStringExtra(EXTRA_ACTION))
        if (action == null) {
            finish()
            return
        }
        if (!droidCommandReady(this)) {
            Toast.makeText(this, "DroidCommand AI isn't installed from the fleet, or its add-on is off.", Toast.LENGTH_LONG).show()
            startActivity(
                Intent(this, HomeActivity::class.java)
                    .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(LauncherIntents.EXTRA_OPEN, LauncherIntents.FLEET),
            )
            finish()
            return
        }
        val screen = action.action
        if (screen != null) {
            try {
                startActivity(
                    Intent(screen)
                        .setPackage(FleetCapabilities.DROIDCOMMAND)
                        .addCategory(Intent.CATEGORY_DEFAULT)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } catch (_: ActivityNotFoundException) {
                packageManager.getLaunchIntentForPackage(FleetCapabilities.DROIDCOMMAND)?.let { startActivity(it) }
                    ?: Toast.makeText(this, "This DroidCommand build can't open ${action.label} yet.", Toast.LENGTH_LONG).show()
            }
            finish()
            return
        }
        val settings = runCatching { VictorLaunchApp.instance.settings }.getOrNull()
        setContent {
            val snapshot = androidx.compose.runtime.remember { settings?.let { FleetThemeResolver.current(this, it) } }
            VictorLaunchTheme(snapshot) {
                AskDroidCommandDialog(this, initial = "", onDismiss = { finish() })
            }
        }
    }

    companion object {
        private const val EXTRA_ACTION = "droidcommand_action"

        fun intent(context: Context, action: DroidCommandQuickAction): Intent =
            Intent(context, DroidCommandWidgetActivity::class.java)
                .setAction("com.victorious.launch.DROIDCOMMAND_WIDGET." + action.name)
                .putExtra(EXTRA_ACTION, action.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
