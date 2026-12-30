package com.victorious.launch.island.firewall

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.victorious.launch.core.island.IslandFirewall
import com.victorious.launch.theme.Cyan
import com.victorious.launch.theme.Muted
import com.victorious.launch.theme.VictorLaunchTheme
import com.victorious.launch.ui.pageInsets

/**
 * The Island firewall screen, inside Island only. Lists Island's own apps; the owner ticks the ones to cut off the
 * internet, then taps Turn on. Android asks to allow the VPN the first time. Not run on a device.
 */
class IslandFirewallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val inIsland = IslandFirewallVpnService.inIsland(this)
        val apps = if (inIsland) islandApps() else emptyList()
        setContent {
            VictorLaunchTheme(null) {
                var picked by remember { mutableStateOf(IslandFirewallStore.read(this)) }
                var running by remember { mutableStateOf(IslandFirewallStore.running(this)) }
                var note by remember { mutableStateOf<String?>(null) }
                val consent =
                    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                        if (result.resultCode == RESULT_OK) {
                            start()
                            running = true
                            note = IslandFirewall.describe(IslandFirewallStore.read(this).size, running = true)
                        } else {
                            note = "The VPN wasn't allowed, so the Island firewall stays off."
                        }
                    }
                Column(Modifier.fillMaxSize().pageInsets().padding(16.dp).verticalScroll(rememberScrollState())) {
                    Text("Island firewall", color = Cyan, fontSize = 22.sp)
                    if (!inIsland) {
                        Text(
                            "The Island firewall opens only inside Island. Use Island firewall on VictorLaunch's Island screen.",
                            color = Muted,
                        )
                        TextButton(onClick = { finish() }) { Text("Close", color = Cyan) }
                        return@Column
                    }
                    Text(
                        "Tick Island apps to cut them off the internet. Island runs a VPN that only those apps go into, and it drops " +
                            "what they send. Nothing is forwarded or logged. Other Island apps and your personal apps aren't affected.",
                        color = Muted,
                        fontSize = 12.sp,
                    )
                    Text(IslandFirewall.describe(picked.size, running), modifier = Modifier.padding(vertical = 8.dp))
                    Row {
                        Button(onClick = {
                            IslandFirewallStore.write(this@IslandFirewallActivity, picked)
                            val blocked = IslandFirewall.clean(picked, packageName)
                            val problem = IslandFirewall.startProblem(blocked)
                            if (problem != null) {
                                note = problem
                            } else {
                                val ask = VpnService.prepare(this@IslandFirewallActivity)
                                if (ask != null) {
                                    consent.launch(ask)
                                } else {
                                    start()
                                    running = true
                                    note = IslandFirewall.describe(blocked.size, running = true)
                                }
                            }
                        }) { Text(if (running) "Apply" else "Turn on") }
                        OutlinedButton(onClick = {
                            startService(
                                Intent(
                                    this@IslandFirewallActivity,
                                    IslandFirewallVpnService::class.java,
                                ).setAction(IslandFirewallVpnService.ACTION_STOP),
                            )
                            running = false
                            note = IslandFirewall.describe(0, running = false)
                        }, enabled = running, modifier = Modifier.padding(start = 8.dp)) { Text("Turn off") }
                    }
                    note?.let { Text(it, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp)) }
                    if (apps.isEmpty()) Text("No Island apps found.", color = Muted)
                    apps.forEach { (pkg, label) ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Checkbox(checked = pkg in picked, onCheckedChange = { on -> picked = if (on) picked + pkg else picked - pkg })
                            Column {
                                Text(label)
                                Text(pkg, color = Muted, fontSize = 11.sp)
                            }
                        }
                    }
                    TextButton(onClick = { finish() }) { Text("Close", color = Cyan) }
                }
            }
        }
    }

    private fun start() {
        startService(Intent(this, IslandFirewallVpnService::class.java).setAction(IslandFirewallVpnService.ACTION_START))
    }

    /** Island's own apps that can use the network: not system apps, and not VictorLaunch itself. */
    @Suppress("DEPRECATION")
    private fun islandApps(): List<Pair<String, String>> =
        runCatching {
            packageManager.getInstalledApplications(0)
                .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 && it.packageName != packageName }
                .map { it.packageName to packageManager.getApplicationLabel(it).toString() }
                .sortedBy { it.second.lowercase() }
        }.getOrDefault(emptyList())
}
