package com.victorious.launch.island.vault

import android.app.admin.DevicePolicyManager
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import com.victorious.launch.theme.Cyan
import com.victorious.launch.theme.Magenta
import com.victorious.launch.theme.Muted
import com.victorious.launch.theme.VictorLaunchTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The Island vault screen, inside Island only. Started by Island's copy of VictorLaunch (the Island screen's Open Island
 * vault) or as a share target ("Save to Island vault") that Island's copy turns on. A share always asks before it saves.
 */
class IslandVaultActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val inIsland = getSystemService(DevicePolicyManager::class.java).isProfileOwnerApp(packageName)
        val shared: Uri? = if (inIsland && intent?.action == Intent.ACTION_SEND) streamOf(intent) else null
        setContent {
            VictorLaunchTheme(null) {
                if (!inIsland) {
                    NotInIsland { finish() }
                } else {
                    VaultScreen(this, IslandVault(this), shared) { finish() }
                }
            }
        }
    }

    override fun onDestroy() {
        // The decrypted copy lives only while this screen does.
        if (isFinishing) IslandVault(this).clearViewed()
        super.onDestroy()
    }

    companion object {
        const val SHARE_ALIAS = "com.victorious.launch.island.vault.SaveToIslandVault"

        fun intent(context: Context): Intent = Intent(context, IslandVaultActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        @Suppress("DEPRECATION")
        private fun streamOf(intent: Intent): Uri? =
            if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
    }
}

@Composable
private fun NotInIsland(onClose: () -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp)) {
        Text("The Island vault opens only inside Island. Use Open Island vault on VictorLaunch's Island screen.", color = Muted)
        TextButton(onClick = onClose) { Text("Close", color = Cyan) }
    }
}

@Composable
private fun VaultScreen(activity: FragmentActivity, vault: IslandVault, shared: Uri?, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var folder by remember { mutableStateOf(vault.folder()) }
    var entries by remember { mutableStateOf<List<VaultEntry>>(emptyList()) }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var pendingShare by remember { mutableStateOf(shared) }
    var confirmDelete by remember { mutableStateOf<VaultEntry?>(null) }

    fun refresh() {
        scope.launch {
            entries = withContext(Dispatchers.IO) { runCatching { vault.list() }.getOrElse { emptyList() } }
        }
    }

    fun add(uri: Uri) {
        busy = true
        scope.launch {
            note =
                withContext(Dispatchers.IO) {
                    try {
                        "Saved ${vault.add(uri)} to the vault, encrypted. The original is still where it was; delete it there if you want only the vault copy."
                    } catch (e: Exception) {
                        "Not saved: ${e.message ?: e.javaClass.simpleName}"
                    }
                }
            busy = false
            refresh()
        }
    }

    val pickFolder =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
            if (tree != null) {
                runCatching { vault.setFolder(tree) }
                    .onSuccess {
                        folder = tree
                        note = "Vault folder chosen."
                        refresh()
                    }
                    .onFailure { note = "Couldn't keep access to that folder." }
            }
        }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) add(uri) }

    LaunchedEffect(folder) { if (folder != null) refresh() }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        TextButton(onClick = onClose) { Text("Close", color = Cyan) }
        Text("Island vault", color = Magenta, fontSize = 20.sp)
        Text(
            "Files you add here are encrypted with a key that lives only in Island. When Island is erased, the key goes with it " +
                "and these files can't be opened by anyone, even if the SD card is kept. Apps can't be made to save here by " +
                "themselves: share a file to Save to Island vault, or add it below.",
            color = Muted,
            fontSize = 12.sp,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        OutlinedButton(onClick = { pickFolder.launch(null) }) {
            Text(if (folder == null) "Choose a folder (for example on the SD card)" else "Choose another folder")
        }
        if (folder != null) {
            Button(onClick = { pickFile.launch(arrayOf("*/*")) }, enabled = !busy, modifier = Modifier.padding(top = 8.dp)) { Text("Add a file") }
            if (entries.isEmpty()) Text("No vault files in this folder yet.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
            entries.forEach { e ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(e.name ?: "Can't be opened with this Island's key", color = Muted, modifier = Modifier.weight(1f), fontSize = 13.sp)
                    if (e.name != null) {
                        TextButton(onClick = {
                            scope.launch {
                                val file = withContext(Dispatchers.IO) { runCatching { vault.decryptForViewing(e) } }
                                file.onSuccess { open(activity, it) }.onFailure { note = "Couldn't open it: ${it.message}" }
                            }
                        }) { Text("Open", color = Cyan) }
                    }
                    TextButton(onClick = { confirmDelete = e }) { Text("Delete", color = Magenta) }
                }
            }
        }
        if (busy) Text("Encrypting…", color = Cyan, fontSize = 13.sp)
        note?.let { Text(it, color = Cyan, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp)) }
    }

    pendingShare?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingShare = null },
            title = { Text("Save to the Island vault?") },
            text = {
                Text(
                    if (folder == null) "Choose a vault folder first, then share the file again." else "Encrypt \"${vault.displayName(uri)}\" into the vault folder.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingShare = null
                    if (folder != null) add(uri)
                }) { Text(if (folder == null) "OK" else "Save", color = Magenta) }
            },
            dismissButton = { TextButton(onClick = { pendingShare = null }) { Text("Cancel") } },
        )
    }
    confirmDelete?.let { e ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete this vault file?") },
            text = { Text("${e.name ?: "This file"} is removed from the folder. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = null
                    scope.launch {
                        note = withContext(Dispatchers.IO) { runCatching { vault.delete(e) }.fold({ "Deleted." }, { "Couldn't delete it." }) }
                        refresh()
                    }
                }) { Text("Delete", color = Magenta) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
        )
    }
}

/** Shows the decrypted copy in an Island app, read-only, through this app's own file provider. */
private fun open(activity: FragmentActivity, file: java.io.File) {
    val uri = FileProvider.getUriForFile(activity, activity.packageName + ".vaultfiles", file)
    val type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "application/octet-stream"
    val view =
        Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply {
            clipData = ClipData.newRawUri(file.name, uri)
        }
    try {
        activity.startActivity(Intent.createChooser(view, file.name))
    } catch (_: Exception) {
        android.widget.Toast.makeText(activity, "No Island app can open this kind of file.", android.widget.Toast.LENGTH_LONG).show()
    }
}
