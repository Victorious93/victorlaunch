package com.victorious.launch.github

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.victorious.launch.core.github.DeviceCode
import com.victorious.launch.core.github.DevicePoll
import com.victorious.launch.core.github.GitHubCopy
import com.victorious.launch.core.github.GitHubError
import com.victorious.launch.core.github.GitHubWidgetKind
import com.victorious.launch.core.github.RelativeTime
import com.victorious.launch.core.github.UserRepo
import com.victorious.launch.theme.LocalFleetColors
import com.victorious.launch.ui.GlassCard
import com.victorious.launch.ui.GroupLabel
import com.victorious.launch.ui.PillTone
import com.victorious.launch.ui.ScreenHeader
import com.victorious.launch.ui.SettingRow
import com.victorious.launch.ui.StatusPill
import com.victorious.launch.widgets.GitHubWidgets
import com.victorious.launch.widgets.WidgetRequests
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * GitHub account, repositories and widgets. "Sign in with GitHub" uses the device flow: GitHub
 * shows a short code, you approve on github.com, and the token is stored with
 * EncryptedSharedPreferences (Android Keystore). It is never logged and never in a backup.
 * A pasted fine-grained token still works under "Use a token instead".
 */
@Composable
fun GitHubSettingsScreen(activity: Activity, onClose: () -> Unit) {
    val colors = LocalFleetColors.current
    val store = remember { GitHubTokenStore(activity) }
    val prefs = remember { GitHubPrefs(activity) }
    var hasToken by remember { mutableStateOf(store.hasToken()) }
    var login by remember { mutableStateOf(prefs.login()) }
    var clientId by remember { mutableStateOf(GitHubDeviceAuth.clientId(activity)) }
    var repos by remember { mutableStateOf(prefs.repos()) }
    var note by remember { mutableStateOf<String?>(null) }
    var state by remember { mutableStateOf(prefs.state().copy(hasToken = hasToken, repos = repos)) }
    var code by remember { mutableStateOf<DeviceCode?>(null) }
    var signInJob by remember { mutableStateOf<Job?>(null) }
    var myRepos by remember { mutableStateOf<List<UserRepo>?>(null) }
    var loadingRepos by remember { mutableStateOf(false) }
    var showToken by remember { mutableStateOf(false) }
    var showManualRepo by remember { mutableStateOf(false) }
    var tokenField by remember { mutableStateOf("") }
    var repoField by remember { mutableStateOf("") }
    var clientField by remember { mutableStateOf(prefs.clientIdOverride().orEmpty()) }
    val scope = rememberCoroutineScope()

    fun reload() {
        hasToken = store.hasToken()
        login = prefs.login()
        repos = prefs.repos()
        state = prefs.state().copy(hasToken = hasToken, repos = repos)
    }

    fun loadMyRepos() {
        val token = store.token() ?: return
        scope.launch {
            loadingRepos = true
            myRepos =
                try {
                    GitHubDeviceAuth.repos(token)
                } catch (e: Exception) {
                    note = e.message ?: "Couldn't list your repositories"
                    null
                }
            loadingRepos = false
        }
    }

    fun signIn(id: String) {
        signInJob?.cancel()
        signInJob =
            scope.launch {
                try {
                    val c = GitHubDeviceAuth.start(id)
                    code = c
                    copyToClipboard(activity, c.userCode)
                    openUrl(activity, c.verificationUri)
                    when (val result = GitHubDeviceAuth.waitForToken(id, c)) {
                        is DevicePoll.Token -> {
                            if (!store.save(result.accessToken)) {
                                note = "Signed in, but this phone couldn't store the token safely, so it wasn't kept."
                            } else {
                                prefs.setLogin(GitHubDeviceAuth.login(result.accessToken))
                                note = null
                                reload()
                                GitHubRefresh.schedule(activity)
                                GitHubRefresh.refreshNow(activity)
                                loadMyRepos()
                            }
                        }
                        DevicePoll.Denied -> note = "Sign-in was cancelled on GitHub."
                        DevicePoll.Expired -> note = "The code ran out. Tap Sign in with GitHub to get a new one."
                        is DevicePoll.Failed -> note = result.message
                        is DevicePoll.Pending -> Unit
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    note = e.message ?: "Sign-in failed"
                } finally {
                    code = null
                }
            }
    }

    LaunchedEffect(Unit) {
        GitHubRefresh.schedule(activity)
        if (store.hasToken() && prefs.login() == null) {
            store.token()?.let { t ->
                GitHubDeviceAuth.login(t)?.let {
                    prefs.setLogin(it)
                    login = it
                }
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        ScreenHeader(title = "GitHub", subtitle = "Your account, repositories and widgets", onBack = onClose)

        GroupLabel("Account")
        GlassCard {
            val pending = code
            when {
                pending != null -> {
                    Text("Enter this code on GitHub", color = colors.onBackground, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text(
                        pending.userCode,
                        color = colors.primary,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 4.sp,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                    Text(
                        "It's copied, so you can paste it on the page that opened. VictorLaunch is waiting for you to approve.",
                        color = colors.muted,
                        fontSize = 13.sp,
                    )
                    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { openUrl(activity, pending.verificationUri) }) { Text("Open GitHub") }
                        OutlinedButton(onClick = { copyToClipboard(activity, pending.userCode) }) { Text("Copy code") }
                        TextButton(onClick = { signInJob?.cancel() }) { Text("Cancel", color = colors.muted) }
                    }
                }
                hasToken -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(login?.let { "@$it" } ?: "Signed in", color = colors.onBackground, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                            Text("Token stored encrypted on this phone", color = colors.muted, fontSize = 13.sp)
                        }
                        StatusPill("Linked", PillTone.GOOD)
                    }
                    OutlinedButton(
                        onClick = {
                            store.clear()
                            prefs.setLogin(null)
                            myRepos = null
                            note = "Signed out. The token was removed from this phone."
                            reload()
                            GitHubRefresh.refreshNow(activity)
                        },
                        modifier = Modifier.padding(top = 10.dp),
                    ) { Text("Sign out") }
                }
                else -> {
                    Text("Link your GitHub account", color = colors.onBackground, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "See pull requests, Actions runs and releases from your repositories on the home screen. You approve on github.com; your password never touches VictorLaunch.",
                        color = colors.muted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    val id = clientId
                    if (id != null && store.available()) {
                        Button(onClick = { signIn(id) }, modifier = Modifier.padding(top = 10.dp)) { Text("Sign in with GitHub") }
                    } else if (!store.available()) {
                        Text("This phone can't store a token safely, so sign-in is off.", color = colors.stale, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                    } else {
                        Text(
                            "Sign in with GitHub isn't set up in this build yet. Use a token below for now.",
                            color = colors.stale,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }

        GroupLabel("Repositories")
        GlassCard(padding = 8.dp) {
            if (repos.isEmpty()) {
                Text("No repositories yet.", color = colors.muted, fontSize = 13.sp, modifier = Modifier.padding(8.dp))
            }
            repos.forEach { repo ->
                RepoRow(repo.full, null, checked = true) {
                    prefs.removeRepo(repo)
                    reload()
                    GitHubRefresh.refreshNow(activity)
                }
            }
            if (hasToken) {
                val mine = myRepos
                if (mine == null) {
                    TextButton(onClick = { loadMyRepos() }, enabled = !loadingRepos) {
                        Text(if (loadingRepos) "Loading your repositories…" else "Choose from your repositories", color = colors.primary)
                    }
                } else {
                    Text("Your repositories", color = colors.muted, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp, top = 8.dp))
                    mine.filter { m -> repos.none { it.full == m.slug.full } }.forEach { m ->
                        RepoRow(m.slug.full, if (m.isPrivate) "private" else null, checked = false) {
                            prefs.addRepo(m.slug.full)
                            reload()
                            GitHubRefresh.refreshNow(activity)
                        }
                    }
                }
            }
            TextButton(onClick = { showManualRepo = !showManualRepo }) {
                Text(if (showManualRepo) "Hide" else "Add one by name", color = colors.muted)
            }
            if (showManualRepo) {
                OutlinedTextField(
                    value = repoField,
                    onValueChange = { repoField = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    label = { Text("owner/repo or a github.com link") },
                    singleLine = true,
                )
                Button(
                    onClick = {
                        val added = prefs.addRepo(repoField)
                        if (added == null) {
                            note = "That isn't an owner/repo name"
                        } else {
                            repoField = ""
                            reload()
                            GitHubRefresh.refreshNow(activity)
                        }
                    },
                    modifier = Modifier.padding(8.dp),
                ) { Text("Add") }
            }
        }

        GroupLabel("Widgets")
        GlassCard(padding = 8.dp) {
            WidgetRow("Pull requests", "Open PRs across your repositories", Icons.Outlined.AccountTree, GitHubWidgetKind.PULLS, activity, onClose)
            WidgetRow("Actions runs", "Latest workflow runs and their result", Icons.Outlined.PlayCircleOutline, GitHubWidgetKind.ACTIONS, activity, onClose)
            WidgetRow("Releases", "Newest releases and tags", Icons.Outlined.NewReleases, GitHubWidgetKind.RELEASES, activity, onClose)
        }

        GroupLabel("Status")
        GlassCard {
            val err = state.globalError
            if (err != null) {
                Text(err.message, color = if (err is GitHubError.RateLimited) colors.stale else colors.danger, fontSize = 13.sp)
            }
            GitHubCopy.rateLine(state.rate, System.currentTimeMillis())?.let {
                Text(it, color = colors.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            }
            Text(
                if (state.fetchedAtMs > 0L) {
                    "Last refresh ${RelativeTime.ago(java.time.Instant.ofEpochMilli(state.fetchedAtMs).toString(), System.currentTimeMillis())}. Widgets refresh at least every 15 minutes."
                } else {
                    "Widgets refresh at least every 15 minutes, and when you tap Refresh."
                },
                color = colors.muted,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
            Button(
                onClick = {
                    scope.launch {
                        note = "Refreshing…"
                        val next = GitHubRefresh.run(activity)
                        state = next
                        hasToken = next.hasToken
                        repos = next.repos
                        note = next.globalError?.message ?: "Refreshed"
                    }
                },
                modifier = Modifier.padding(top = 8.dp),
            ) { Text("Refresh now") }
        }

        note?.let {
            GlassCard(modifier = Modifier.padding(top = 12.dp), accent = colors.secondary) { Text(it, color = colors.secondary, fontSize = 13.sp) }
        }

        TextButton(onClick = { showToken = !showToken }, modifier = Modifier.padding(top = 8.dp)) {
            Text(if (showToken) "Hide token options" else "Use a token instead", color = colors.muted)
        }
        if (showToken) {
            GlassCard {
                Text(
                    "Paste a fine-grained personal access token with read access to Pull requests, Actions and Contents of the repos you add.",
                    color = colors.muted,
                    fontSize = 13.sp,
                )
                OutlinedTextField(
                    value = tokenField,
                    onValueChange = { tokenField = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    label = { Text("Fine-grained token") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    enabled = store.available(),
                )
                Button(
                    onClick = {
                        val value = tokenField.trim()
                        when {
                            value.isBlank() -> note = "Paste a token first"
                            !store.save(value) -> note = "Could not save the token"
                            else -> {
                                tokenField = ""
                                note = "Token saved"
                                scope.launch {
                                    prefs.setLogin(GitHubDeviceAuth.login(value))
                                    reload()
                                }
                                GitHubRefresh.schedule(activity)
                                GitHubRefresh.refreshNow(activity)
                                reload()
                            }
                        }
                    },
                    enabled = store.available(),
                    modifier = Modifier.padding(top = 8.dp),
                ) { Text("Save token") }
                Text(
                    "OAuth app client ID for Sign in with GitHub, only if this build has none. It's public, not a secret.",
                    color = colors.muted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 16.dp),
                )
                OutlinedTextField(
                    value = clientField,
                    onValueChange = { clientField = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    label = { Text("Client ID") },
                    singleLine = true,
                )
                OutlinedButton(
                    onClick = {
                        prefs.setClientIdOverride(clientField)
                        clientId = GitHubDeviceAuth.clientId(activity)
                        note = if (clientId != null) "Sign in with GitHub is ready" else "That client ID doesn't look right"
                    },
                    modifier = Modifier.padding(top = 8.dp),
                ) { Text("Save client ID") }
            }
        }
    }
}

@Composable
private fun RepoRow(name: String, tag: String?, checked: Boolean, onToggle: () -> Unit) {
    val colors = LocalFleetColors.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = { onToggle() })
        Text(name, color = colors.onBackground, fontSize = 14.sp, modifier = Modifier.weight(1f))
        if (tag != null) StatusPill(tag, PillTone.NEUTRAL)
    }
}

@Composable
private fun WidgetRow(
    title: String,
    summary: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    kind: GitHubWidgetKind,
    activity: Activity,
    onClose: () -> Unit,
) {
    SettingRow(
        title = title,
        summary = summary,
        icon = icon,
        trailing = {
            OutlinedButton(
                onClick = {
                    // The home screen binds and places it (Android may ask once to allow it).
                    WidgetRequests.pending = ComponentName(activity, GitHubWidgets.providerClass(kind))
                    onClose()
                },
            ) { Text("Add") }
        },
    )
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(ClipboardManager::class.java) ?: return
    cm.setPrimaryClip(ClipData.newPlainText("GitHub code", text))
}

private fun openUrl(activity: Activity, url: String) {
    try {
        activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: android.content.ActivityNotFoundException) {
        // No browser: the code stays on screen to enter on another device.
    }
}
