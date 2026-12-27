package com.victorious.launch.update

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.victorious.launch.core.update.SelfUpdateRelease
import com.victorious.launch.core.update.SelfUpdateStatus
import com.victorious.launch.theme.LocalFleetColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun statusText(status: SelfUpdateStatus, release: SelfUpdateRelease): String =
    when (status) {
        SelfUpdateStatus.UP_TO_DATE -> "VictorLaunch is up to date (published build " + release.versionName + ")."
        SelfUpdateStatus.UPDATE_AVAILABLE -> "A newer VictorLaunch is available: " + release.versionName + " (" + release.releaseTag + ")."
        SelfUpdateStatus.DIFFERENT_BUILD ->
            "The published build (" + release.versionName + ", " + release.releaseTag + ") is different from the one installed, " +
                "but it isn't newer than your install. You can install it anyway."
        SelfUpdateStatus.INSTALLED_NEWER -> "This VictorLaunch is newer than the published build (" + release.versionName + ")."
        SelfUpdateStatus.SIGNER_MISMATCH -> "The published build is signed with a different key than this VictorLaunch, so it won't be installed."
    }

private fun canOffer(status: SelfUpdateStatus) =
    status == SelfUpdateStatus.UPDATE_AVAILABLE || status == SelfUpdateStatus.DIFFERENT_BUILD

/** Settings → Setup & backup → Update VictorLaunch. */
@Composable
fun SelfUpdateSection(activity: Activity) {
    val colors = LocalFleetColors.current
    val scope = rememberCoroutineScope()
    val phase by SelfUpdate.phase.collectAsState()
    var auto by remember { mutableStateOf(SelfUpdate.autoCheck(activity)) }
    var allowed by remember { mutableStateOf(SelfUpdate.canInstall(activity)) }
    val installed = remember { runCatching { SelfUpdate.installed(activity) }.getOrNull() }

    // Coming back from the "Install unknown apps" screen.
    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) allowed = SelfUpdate.canInstall(activity)
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }

    fun update(release: SelfUpdateRelease) {
        scope.launch { withContext(Dispatchers.IO) { SelfUpdate.downloadAndInstall(activity.applicationContext, release) } }
    }

    Column(Modifier.fillMaxWidth()) {
        Text(
            "Installed: " + (installed?.versionName ?: "?") + " (build " + (installed?.versionCode ?: "?") + ")",
            color = colors.onBackground,
            fontSize = 14.sp,
        )
        Text(
            "Checks the public Victorious fleet feed for the newest VictorLaunch build. No sign-in or token is used. " +
                "The download is checked against the feed's SHA-256 and must be signed with the same key as this app. " +
                "Android then asks you to confirm the install.",
            color = colors.muted,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 4.dp),
        )
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = phase !is SelfUpdatePhase.Checking && phase !is SelfUpdatePhase.Downloading,
                onClick = { scope.launch { withContext(Dispatchers.IO) { SelfUpdate.check(activity.applicationContext) } } },
            ) { Text("Check for updates") }
        }

        when (val p = phase) {
            SelfUpdatePhase.Idle -> Unit
            SelfUpdatePhase.Checking -> Text("Checking…", color = colors.primary, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            is SelfUpdatePhase.Checked -> {
                Text(statusText(p.status, p.release), color = colors.onBackground, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                if (canOffer(p.status)) UpdateButton(activity, allowed, p.release, ::update)
            }
            is SelfUpdatePhase.Downloading -> {
                val total = p.release.asset.sizeBytes.coerceAtLeast(1)
                Text(
                    "Downloading… " + (p.bytes * 100 / total).coerceIn(0, 100) + "%",
                    color = colors.primary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
                LinearProgressIndicator(
                    progress = { (p.bytes.toFloat() / total).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    color = colors.primary,
                    trackColor = colors.secondary.copy(alpha = 0.25f),
                )
            }
            is SelfUpdatePhase.ReadyToInstall -> Text("Verified. Opening the installer…", color = colors.primary, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            SelfUpdatePhase.WaitingForConfirm -> Text("Confirm the install on Android's screen.", color = colors.primary, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            is SelfUpdatePhase.Message -> {
                Text(p.text, color = colors.onBackground, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                val r = p.release
                if (r != null && !allowed) AllowInstallsButton(activity)
                if (r != null && allowed) UpdateButton(activity, allowed, r, ::update)
            }
        }

        var feed by remember { mutableStateOf(SelfUpdate.feedUrl(activity)) }
        var feedNote by remember { mutableStateOf<String?>(null) }
        androidx.compose.material3.OutlinedTextField(
            value = feed,
            onValueChange = { feed = it },
            label = { Text("Update feed (https, Victorious GitHub Pages)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = {
                feedNote = if (SelfUpdate.setFeedUrl(activity, feed)) "Feed saved." else "Not saved: use an https link on victorious93.github.io or raw.githubusercontent.com."
                feed = SelfUpdate.feedUrl(activity)
            }) { Text("Save feed", color = colors.primary) }
            TextButton(onClick = {
                SelfUpdate.setFeedUrl(activity, "")
                feed = SelfUpdate.feedUrl(activity)
                feedNote = "Back to the default feed."
            }) { Text("Default feed", color = colors.muted) }
        }
        feedNote?.let { Text(it, color = colors.muted, fontSize = 12.sp) }

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
            Text("Check quietly once a day and show a banner on Home", color = colors.onBackground, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Switch(checked = auto, onCheckedChange = {
                auto = it
                SelfUpdate.setAutoCheck(activity, it)
            })
        }
    }
}

@Composable
private fun UpdateButton(activity: Activity, allowed: Boolean, release: SelfUpdateRelease, onUpdate: (SelfUpdateRelease) -> Unit) {
    if (!allowed && Build.VERSION.SDK_INT >= 26) {
        AllowInstallsButton(activity)
    } else {
        Button(onClick = { onUpdate(release) }, modifier = Modifier.padding(top = 6.dp)) { Text("Download and install") }
    }
}

@Composable
private fun AllowInstallsButton(activity: Activity) {
    OutlinedButton(
        onClick = {
            runCatching {
                activity.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + activity.packageName)),
                )
            }
        },
        modifier = Modifier.padding(top = 6.dp),
    ) { Text("Allow installing apps") }
}

/** Neon banner on Home when the daily check found a newer build. */
@Composable
fun SelfUpdateBanner(activity: Activity, onOpen: () -> Unit) {
    val colors = LocalFleetColors.current
    val show by SelfUpdate.banner.collectAsState()
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { runCatching { SelfUpdate.quietCheckIfDue(activity.applicationContext) } }
    }
    if (!show) return
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, colors.secondary.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp)) {
            Text(
                "VictorLaunch update available",
                color = colors.onBackground,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onOpen) { Text("Update", color = colors.primary) }
            TextButton(onClick = { SelfUpdate.dismissBanner(activity) }) { Text("Later", color = colors.muted) }
        }
    }
}
