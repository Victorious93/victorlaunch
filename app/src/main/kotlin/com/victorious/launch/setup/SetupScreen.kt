package com.victorious.launch.setup

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.victorious.launch.VictorLaunchApp
import com.victorious.launch.core.protocol.Protocol
import com.victorious.launch.core.setup.SetupGuide
import com.victorious.launch.core.setup.SetupStep
import com.victorious.launch.core.setup.StepState
import com.victorious.launch.island.IslandManager
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.security.SigningCerts
import com.victorious.launch.shizuku.ShizukuStarters
import com.victorious.launch.theme.Cyan
import com.victorious.launch.theme.Magenta
import com.victorious.launch.theme.Muted
import com.victorious.launch.theme.OnDark

/**
 * First-run setup guide. Page 0 is the welcome, one page per [SetupStep], and a last page that
 * lists every step. Each step's button opens the Android screen that sets it; the step turns to
 * Done when the user comes back and the phone shows it set. Everything can be skipped, and
 * Settings → Setup guide opens it again.
 *
 * Victorious Framework
 */
@Composable
fun SetupScreen(
    settings: AppSettings,
    island: IslandManager,
    activity: Activity,
    onOpenSettings: () -> Unit,
    onOpenFleet: () -> Unit,
    onOpenIsland: () -> Unit,
    onClose: () -> Unit,
) {
    val steps = SetupGuide.steps
    val summaryPage = steps.size + 1
    var page by remember { mutableIntStateOf(0) }
    var tick by remember { mutableIntStateOf(0) }
    var note by remember { mutableStateOf<String?>(null) }
    var confirmShizuku by remember { mutableStateOf(false) }
    var skipped by remember { mutableStateOf(SetupGuide.decodeSkipped(settings.setupSkippedRaw())) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) tick++ }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val homeRole =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { tick++ }

    val done = remember(tick, skipped) { SetupChecks.doneSteps(activity, settings, island) }
    val unavailable = remember(tick) { SetupChecks.unavailableSteps(activity, island) }
    val states = SetupGuide.states(done, unavailable, skipped)
    val (doneCount, possible) = SetupGuide.progress(states)

    fun setSkipped(step: SetupStep, on: Boolean) {
        skipped = if (on) skipped + step else skipped - step
        settings.setSetupSkippedRaw(SetupGuide.encodeSkipped(skipped))
    }

    fun finish(state: String) {
        settings.setSetupState(state)
        onClose()
    }

    fun nextFrom(stepIndex: Int) {
        note = null
        page = (SetupGuide.nextTodo(states, stepIndex)?.plus(1)) ?: summaryPage
    }

    BackHandler {
        if (page > 0) {
            note = null
            page--
        } else {
            onClose()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                when (page) {
                    0 -> "Set up VictorLaunch"
                    summaryPage -> "Setup summary"
                    else -> "Step $page of ${steps.size}"
                },
                color = Cyan,
                fontSize = 22.sp,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onClose) { Text("Later", color = Cyan) }
        }
        Text("$doneCount of $possible set", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.padding(top = 12.dp))

        when (page) {
            0 -> {
                Text(
                    "A few Android settings unlock VictorLaunch's features. Each step has a button that opens the right screen, and turns to Done once it's set. Skip any you don't need.",
                    color = OnDark,
                    fontSize = 15.sp,
                )
                Text(
                    "Things like the microphone, contacts and calendar are asked only when you turn on the feature that uses them. You can open this guide again from Settings → Setup guide.",
                    color = Muted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Button(onClick = { page = 1 }, modifier = Modifier.padding(top = 16.dp)) { Text("Start") }
                TextButton(onClick = { finish(SetupGuide.STATE_SKIPPED) }) {
                    Text("Skip setup", color = Muted)
                }
            }
            summaryPage -> {
                steps.forEachIndexed { i, step ->
                    val state = states.getValue(step)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { page = i + 1 }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(titleOf(step), color = OnDark, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text(labelOf(state), color = colorOf(state), fontSize = 13.sp)
                    }
                }
                val left = SetupGuide.recommendedLeft(states)
                if (left.isNotEmpty()) {
                    Text(
                        "Still recommended: " + left.joinToString(", ") { titleOf(it) } + ". Tap a step to set it.",
                        color = Magenta,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                Button(onClick = { finish(SetupGuide.STATE_FINISHED) }, modifier = Modifier.padding(top = 16.dp)) {
                    Text("Finish")
                }
                Text(
                    "Settings → Setup guide brings this back any time.",
                    color = Muted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            else -> {
                val index = page - 1
                val step = steps[index]
                val state = states.getValue(step)
                Text(titleOf(step), color = Magenta, fontSize = 18.sp)
                if (!step.recommended) Text("Optional", color = Muted, fontSize = 12.sp)
                Text(labelOf(state), color = colorOf(state), fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.padding(top = 8.dp))
                StepBody(
                    step = step,
                    state = state,
                    settings = settings,
                    island = island,
                    activity = activity,
                    onHomeRole = { intent -> homeRole.launch(intent) },
                    onOpenSettings = onOpenSettings,
                    onOpenFleet = onOpenFleet,
                    onOpenIsland = onOpenIsland,
                    onAskShizuku = { confirmShizuku = true },
                    onNote = { note = it },
                    onRefresh = { tick++ },
                )
                note?.let { Text(it, color = Magenta, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
                Row(Modifier.padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        note = null
                        page--
                    }) { Text("Back", color = Cyan) }
                    Spacer(Modifier.weight(1f))
                    if (state == StepState.TODO) {
                        TextButton(onClick = {
                            setSkipped(step, true)
                            nextFrom(index)
                        }) { Text("Skip this step", color = Muted) }
                    }
                    Button(onClick = {
                        note = null
                        page = if (index + 1 < steps.size) page + 1 else summaryPage
                    }) { Text(if (state == StepState.DONE) "Next" else "Next step") }
                }
                if (state == StepState.SKIPPED) {
                    TextButton(onClick = { setSkipped(step, false) }) { Text("Undo skip", color = Muted) }
                }
            }
        }
    }

    if (confirmShizuku) {
        AlertDialog(
            onDismissRequest = { confirmShizuku = false },
            title = { Text("Enable Shizuku?") },
            text = {
                Text(
                    "This lets VictorLaunch run freeze, hide, force-stop, usage-access grants and some Island commands as ADB (or root if you started Shizuku that way). It is off until you agree. The stock Shizuku app must be running.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmShizuku = false
                    settings.setShizukuEnabled(true)
                    VictorLaunchApp.instance.privileged.refreshBinding()
                    VictorLaunchApp.instance.shizuku.requestPermission()
                    tick++
                }) { Text("Enable") }
            },
            dismissButton = { TextButton(onClick = { confirmShizuku = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun StepBody(
    step: SetupStep,
    state: StepState,
    settings: AppSettings,
    island: IslandManager,
    activity: Activity,
    onHomeRole: (android.content.Intent) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFleet: () -> Unit,
    onOpenIsland: () -> Unit,
    onAskShizuku: () -> Unit,
    onNote: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    val done = state == StepState.DONE
    when (step) {
        SetupStep.HOME -> {
            Body("VictorLaunch shows your home screen, dock and fleet status tray only when it is the Home app. Android asks you to pick it.")
            if (done) {
                Body("VictorLaunch is your Home app.", Cyan)
            } else {
                Button(onClick = {
                    val role = SetupChecks.homeRoleIntent(activity)
                    try {
                        if (role != null) onHomeRole(role) else SetupChecks.open(activity, SetupChecks.homeSettingsIntent())
                    } catch (_: Exception) {
                        SetupChecks.open(activity, SetupChecks.homeSettingsIntent())
                    }
                }) { Text("Choose Home app") }
            }
        }
        SetupStep.NOTIFICATIONS -> {
            Body("Shows dots on app icons and a short preview in the long-press menu. Android has to let VictorLaunch read notifications. They stay in memory only and are never logged, saved or exported.")
            val granted = com.victorious.launch.notify.NotificationBadgeStore.isListenerGranted(activity)
            when {
                done -> Body("Notification dots are on.", Cyan)
                granted -> Button(onClick = {
                    settings.setNotificationBadgesEnabled(true)
                    com.victorious.launch.notify.NotificationBadgeStore.requestRebind(activity)
                    onRefresh()
                }) { Text("Turn on notification dots") }
                else -> {
                    Button(onClick = {
                        settings.setNotificationBadgesEnabled(true)
                        SetupChecks.open(activity, SetupChecks.notificationAccessIntent())
                        onNote("Turn on VictorLaunch in Notification access, then come back.")
                    }) { Text("Allow notification access") }
                }
            }
        }
        SetupStep.USAGE_ACCESS -> {
            Body("Lets the Fleet page show which fleet apps are running. In the list Android opens, find VictorLaunch and allow it.")
            if (done) {
                Body("Usage access is allowed.", Cyan)
            } else {
                Button(onClick = {
                    SetupChecks.open(activity, SetupChecks.usageAccessIntent(activity), SetupChecks.usageAccessListIntent())
                }) { Text("Open usage access") }
                if (SetupChecks.shizukuReady(settings)) {
                    OutlinedButton(onClick = {
                        onNote(VictorLaunchApp.instance.privileged.grantUsageAccess(activity.packageName).detail)
                        onRefresh()
                    }, modifier = Modifier.padding(top = 8.dp)) { Text("Allow it with Shizuku") }
                }
            }
        }
        SetupStep.INSTALL_APPS -> {
            Body("VictorLaunch can install and update your fleet apps from the fleet feed. Each download is checked against its checksum and signer, and Android still asks you before every install. First Android needs you to allow installs from VictorLaunch.")
            if (done) {
                Body("Installs from VictorLaunch are allowed.", Cyan)
                OutlinedButton(onClick = onOpenFleet, modifier = Modifier.padding(top = 8.dp)) { Text("Open Install / Update") }
            } else {
                Button(onClick = {
                    SetupChecks.open(activity, SetupChecks.installAppsIntent(activity), android.content.Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS))
                }) { Text("Allow installs from VictorLaunch") }
            }
        }
        SetupStep.HIDE_AND_LOCK -> {
            Body("Hide keeps an app out of the drawer and search. Lock asks for your fingerprint or PIN before an app opens. Lock needs a screen lock on the phone: without one, locked apps open with no check.")
            if (done) {
                Body("Your phone has a screen lock, so Lock can ask for it.", Cyan)
            } else {
                Button(onClick = {
                    SetupChecks.open(activity, SetupChecks.screenLockIntent(), android.content.Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS))
                }) { Text("Set a screen lock") }
            }
            OutlinedButton(onClick = onOpenSettings, modifier = Modifier.padding(top = 8.dp)) {
                Text("Pick apps in Settings → Lockdown")
            }
        }
        SetupStep.DROIDCOMMAND -> {
            Body("DroidCommand AI fills the status tray and can open panels and apps on VictorLaunch. VictorLaunch only talks to a DroidCommand AI whose signing key it trusts.")
            val installed = SetupChecks.controllerInstalled(activity, settings)
            when {
                done -> Body("DroidCommand AI is installed and trusted. Its status shows in the tray within a minute.", Cyan)
                !installed -> {
                    Body("DroidCommand AI isn't installed.", Muted)
                    Button(onClick = onOpenFleet, modifier = Modifier.padding(top = 8.dp)) { Text("Get it from Install / Update") }
                }
                else -> {
                    val cert = remember { SigningCerts.forPackage(activity.packageManager, Protocol.CONTROLLER_PACKAGE).firstOrNull() }
                    Body(
                        "DroidCommand AI is installed, but its signing key isn't the pinned one. Trust it only if you installed it yourself." +
                            (cert?.let { "\nKey SHA-256 ${it.take(23)}…" } ?: ""),
                        Muted,
                    )
                    Button(onClick = {
                        if (cert == null) {
                            onNote("Couldn't read DroidCommand AI's signing key.")
                        } else {
                            settings.pairController(Protocol.CONTROLLER_PACKAGE, cert)
                            onNote("Trusted this DroidCommand AI. Settings → Pair controller → Clear pairing undoes it.")
                        }
                        onRefresh()
                    }, modifier = Modifier.padding(top = 8.dp)) { Text("Trust this DroidCommand AI") }
                }
            }
        }
        SetupStep.WORK_PROFILE -> {
            when (if (state == StepState.UNAVAILABLE) null else SetupChecks.workProfileOwner(activity, island)) {
                null -> Body("This phone doesn't support work profiles, so Island isn't available.", Muted)
                SetupChecks.WorkProfileOwner.NONE -> {
                    Body("Island keeps second copies of apps in a work profile that you can pause. VictorLaunch becomes the owner of the profile it creates. Skip this if you don't need it.")
                    Button(onClick = {
                        SetupChecks.open(activity, island.provisionIntent())
                    }) { Text("Create work profile") }
                    if (SetupChecks.shizukuReady(settings)) {
                        OutlinedButton(onClick = {
                            onNote(VictorLaunchApp.instance.privileged.createManagedProfile("Island").detail)
                            onRefresh()
                        }, modifier = Modifier.padding(top = 8.dp)) { Text("Create it with Shizuku") }
                    }
                }
                SetupChecks.WorkProfileOwner.VICTORLAUNCH -> {
                    Body("Your work profile has VictorLaunch in it, so it's VictorLaunch's own Island.", Cyan)
                    OutlinedButton(onClick = onOpenIsland, modifier = Modifier.padding(top = 8.dp)) { Text("Open Island") }
                }
                SetupChecks.WorkProfileOwner.OTHER_APP -> {
                    Body("You already have a work profile made by another app, such as Island, Insular, Shelter or a work account. Most phones allow only one, so VictorLaunch uses it as its Island.", Cyan)
                    Body("Its apps show in the Island tab, and Pause and Resume work. VictorLaunch doesn't own this profile, so Clone, Freeze and Hide need Shizuku, and Wipe isn't possible.", Muted)
                    OutlinedButton(onClick = onOpenIsland, modifier = Modifier.padding(top = 8.dp)) { Text("Open Island") }
                }
            }
        }
        SetupStep.SHIZUKU -> {
            Body("Shizuku gives VictorLaunch ADB-level access for freeze, hide, force-stop, usage-access grants and Island commands on a profile it doesn't own. Leave it off unless you want those.")
            val snap = remember(state) { VictorLaunchApp.instance.shizuku.snapshot() }
            val stock = remember { ShizukuStarters.stockManagerIntent(activity) }
            when {
                done -> Body("Shizuku is on and VictorLaunch has its permission.", Cyan)
                stock == null -> Body("Install the Shizuku app first, then come back to this step.", Muted)
                !settings.isShizukuEnabled() -> Button(onClick = onAskShizuku) { Text("Turn on Shizuku") }
                !snap.binderAlive -> {
                    Body("Shizuku isn't running yet. Start it in the Shizuku app, with wireless debugging or root.", Muted)
                    Button(onClick = { SetupChecks.open(activity, stock) }, modifier = Modifier.padding(top = 8.dp)) { Text("Open Shizuku") }
                }
                else -> Button(onClick = {
                    VictorLaunchApp.instance.shizuku.requestPermission()
                    onNote("Allow VictorLaunch in the Shizuku prompt.")
                    onRefresh()
                }) { Text("Grant Shizuku permission") }
            }
        }
        SetupStep.ACCESSIBILITY -> {
            Body("Only needed if you want a home gesture to lock the screen, or headset buttons to run gesture actions. In Accessibility, turn on the VictorLaunch service you want.")
            if (done) {
                Body("A VictorLaunch accessibility service is on.", Cyan)
            } else {
                Button(onClick = { SetupChecks.open(activity, SetupChecks.accessibilityIntent()) }) { Text("Open Accessibility") }
            }
        }
    }
}

@Composable
private fun Body(text: String, color: androidx.compose.ui.graphics.Color = OnDark) {
    Text(text, color = color, fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
}

private fun titleOf(step: SetupStep): String =
    when (step) {
        SetupStep.HOME -> "Make VictorLaunch your Home app"
        SetupStep.NOTIFICATIONS -> "Notification dots"
        SetupStep.USAGE_ACCESS -> "Usage access"
        SetupStep.INSTALL_APPS -> "Install fleet apps"
        SetupStep.HIDE_AND_LOCK -> "Hide and Lock"
        SetupStep.DROIDCOMMAND -> "Connect DroidCommand AI"
        SetupStep.WORK_PROFILE -> "Island (work profile)"
        SetupStep.SHIZUKU -> "Shizuku"
        SetupStep.ACCESSIBILITY -> "Lock gesture and headset buttons"
    }

private fun labelOf(state: StepState): String =
    when (state) {
        StepState.DONE -> "✓ Done"
        StepState.TODO -> "Not set"
        StepState.SKIPPED -> "Skipped"
        StepState.UNAVAILABLE -> "Not on this phone"
    }

private fun colorOf(state: StepState) =
    when (state) {
        StepState.DONE -> Cyan
        StepState.TODO -> Magenta
        StepState.SKIPPED, StepState.UNAVAILABLE -> Muted
    }
