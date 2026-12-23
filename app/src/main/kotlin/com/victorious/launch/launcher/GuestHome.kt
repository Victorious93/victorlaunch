package com.victorious.launch.launcher

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.victorious.launch.core.guest.GuestMode
import com.victorious.launch.core.theme.FleetIconStyle
import com.victorious.launch.lockdown.BiometricGate
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.theme.LocalFleetColors

/**
 * Home while guest mode is on: only the allowed apps, opened with a tap. No long-press menus,
 * drawer, Settings, widgets, gestures or fleet tray. Leaving asks for fingerprint or PIN.
 */
@Composable
fun GuestHome(
    guest: GuestMode,
    settings: AppSettings,
    apps: List<LaunchableApp>,
    catalog: AppCatalog,
    biometric: BiometricGate,
    activity: Activity,
) {
    val colors = LocalFleetColors.current
    val hidden = settings.launcherPreferences().hiddenPackages.toSet()
    val shown = remember(guest, apps, hidden) { guest.visible(apps, hidden) { it.packageName } }
    BackHandler { /* Back stays on the guest home. */ }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("Guest mode", color = colors.primary, fontSize = 22.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = {
                biometric.prompt(
                    title = "Leave guest mode",
                    onOk = { GuestModeStore.set(settings, guest.copy(enabled = false)) },
                )
            }) { Text("Leave", color = colors.primary) }
        }
        if (shown.isEmpty()) {
            Text("None of the allowed apps are installed.", color = colors.muted, fontSize = 14.sp, modifier = Modifier.padding(top = 16.dp))
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier.fillMaxSize().padding(top = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(shown, key = { it.component }) { app ->
                val image = remember(app.component) { catalog.loadIcon(app)?.toThemedImageBitmap(FleetIconStyle.SYSTEM, colors.primary.toArgb()) }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier =
                        Modifier.clickable(onClickLabel = "Open ${app.label}") {
                            // A locked app still asks first, as it does outside guest mode.
                            if (app.packageName in settings.launcherPreferences().lockedPackages) {
                                biometric.prompt(title = "Unlock ${app.label}", onOk = { catalog.launch(app) })
                            } else {
                                catalog.launch(app)
                            }
                        },
                ) {
                    if (image != null) Image(bitmap = image, contentDescription = null, modifier = Modifier.size(52.dp))
                    Text(app.label, color = colors.onBackground, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Guest mode as it is now, so home switches the moment Settings starts it or the guest leaves. */
object GuestModeStore {
    private val flow = kotlinx.coroutines.flow.MutableStateFlow<GuestMode?>(null)

    fun state(settings: AppSettings): kotlinx.coroutines.flow.StateFlow<GuestMode?> {
        if (flow.value == null) flow.value = settings.guestMode()
        return flow
    }

    fun set(settings: AppSettings, mode: GuestMode) {
        settings.setGuestMode(mode)
        flow.value = mode
    }
}
