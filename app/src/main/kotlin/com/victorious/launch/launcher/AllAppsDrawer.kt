package com.victorious.launch.launcher

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material.icons.outlined.Assistant
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.IconButton
import androidx.compose.runtime.DisposableEffect
import androidx.core.content.ContextCompat
import com.victorious.launch.audio.VoiceSearch
import com.victorious.launch.audio.VoiceState
import com.victorious.launch.core.launcher.VoiceQuery
import com.victorious.launch.core.launcher.VoiceQueryParser
import com.victorious.launch.core.url.UrlToolsActions

import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.coerceAtLeast
import android.app.Activity
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.victorious.launch.core.launcher.AppSearch
import com.victorious.launch.core.launcher.DrawerModel
import com.victorious.launch.core.launcher.DrawerTab
import com.victorious.launch.core.launcher.SearchableApp
import com.victorious.launch.core.theme.FleetIconStyle
import com.victorious.launch.island.IslandManager
import com.victorious.launch.theme.LocalFleetColors
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import com.victorious.launch.ui.pageInsets
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AllAppsDrawer(
    apps: List<LaunchableApp>,
    islandApps: List<LaunchableApp>,
    /** Island is hidden: no Island tab and no Clone to Island. */
    islandHidden: Boolean = false,
    tab: Int,
    islandLocked: Boolean,
    searchFocused: Boolean,
    /** Start voice search as soon as the drawer opens (the search bar's mic). */
    startWithVoice: Boolean = false,
    onVoiceStarted: () -> Unit = {},
    catalog: AppCatalog,
    iconPack: IconPackManager,
    iconPackPackage: String?,
    iconStyle: FleetIconStyle = FleetIconStyle.SYSTEM,
    onTab: (Int) -> Unit,
    onLaunch: (LaunchableApp) -> Unit,
    onPinWorkspace: (LaunchableApp) -> Unit,
    onPinDock: (LaunchableApp) -> Unit,
    onCreateFolder: (LaunchableApp) -> Unit,
    onAddToFolder: (LaunchableApp, String) -> Unit = { _, _ -> },
    onClose: () -> Unit,
    island: IslandManager,
    activity: Activity,
    onOpenIsland: () -> Unit,
    onOpenUrlTools: () -> Unit = {},
    settings: com.victorious.launch.prefs.AppSettings? = null,
    /** Asks for fingerprint or PIN (title, then what to do once it passes). */
    unlock: (String, () -> Unit) -> Unit = { _, onOk -> onOk() },
) {
    val colors = LocalFleetColors.current
    var query by remember { mutableStateOf("") }
    var askDroidCommand by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    var palette by remember { mutableStateOf<String?>(null) }
    palette?.let { initial ->
        com.victorious.launch.command.CommandPaletteDialog(initial) { palette = null }
    }
    val paletteQuery = com.victorious.launch.core.command.CommandCodec.paletteQuery(query)
    // Voice search: tap the mic, speak; "open X" opens the top match, "command X" fills the palette query.
    val voice = remember { VoiceSearch(activity) }
    val voiceState by voice.state
    var askMic by remember { mutableStateOf(false) }
    var openTopMatch by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { voice.cancel() } }
    fun startVoice() {
        voice.start { text ->
            val q = VoiceQueryParser.parse(text) ?: return@start
            query = VoiceQueryParser.searchText(q)
            openTopMatch = q is VoiceQuery.Open
        }
    }
    val micPermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            if (ok) startVoice() else Toast.makeText(activity, "Microphone access was not allowed", Toast.LENGTH_SHORT).show()
        }
    fun onMicTap() {
        if (voiceState is VoiceState.Listening) {
            voice.cancel()
        } else if (ContextCompat.checkSelfPermission(activity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startVoice()
        } else {
            askMic = true
        }
    }
    if (askMic) {
        AlertDialog(
            onDismissRequest = { askMic = false },
            title = { Text("Voice search") },
            text = {
                Text(
                    "VictorLaunch listens only after you tap the mic, and stops when you finish speaking. It uses your " +
                        "headset's microphone when one is connected. Your phone's speech recognizer (often Google) turns " +
                        "speech into text and may send audio to its servers. VictorLaunch keeps no recordings. " +
                        "\"Open\" plus an app name opens it; \"command\" plus a name looks it up in the command " +
                        "palette, where you still tap and confirm.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    askMic = false
                    micPermission.launch(Manifest.permission.RECORD_AUDIO)
                }) { Text("Allow microphone") }
            },
            dismissButton = { TextButton(onClick = { askMic = false }) { Text("Not now") } },
        )
    }
    LaunchedEffect(startWithVoice) {
        if (startWithVoice) {
            onVoiceStarted()
            onMicTap()
        }
    }
    val storeTap =
        if (settings != null) {
            rememberStoreButton(activity, settings) { Toast.makeText(activity, it, Toast.LENGTH_SHORT).show() }
        } else {
            null
        }
    LaunchedEffect(searchFocused) {
        if (searchFocused) {
            try {
                focus.requestFocus()
            } catch (_: Exception) {
            }
        }
    }
    var rev by remember { mutableStateOf(0) }
    val hidden = remember(rev) { settings?.launcherPreferences()?.hiddenPackages?.toSet().orEmpty() }
    var showHidden by remember { mutableStateOf(settings?.isShowHiddenInDrawer() ?: false) }
    val userTabs = remember(rev, CategoryEdits.rev) { settings?.drawerTabs().orEmpty() }
    // "all", "new", "user:<id>" or "cat:<CATEGORY>"
    var section by remember { mutableStateOf("all") }
    var newTabName by remember { mutableStateOf<String?>(null) }
    // Editing the selected user tab: its new name while renaming, or a pending delete.
    var renameTabText by remember(section) { mutableStateOf<String?>(null) }
    var confirmDeleteTab by remember(section) { mutableStateOf(false) }
    val categories = remember(apps) { DrawerModel.presentChips(apps.map { it.category to it.fleetMember }) }
    // Apps installed in the last week, newest first (the New chip). Read once per app list.
    val newApps = remember(apps) { DrawerModel.recentlyInstalled(apps.map { it.component to it.firstInstallMs }, System.currentTimeMillis()) }
    val source0 = if (tab == 0) apps else islandApps
    val source =
        remember(source0, hidden, showHidden) {
            val keep = DrawerModel.visible(source0.map { it.packageName }, hidden, showHidden).toSet()
            source0.filter { it.packageName in keep }
        }
    val filtered =
        remember(source, query, section, userTabs, newApps) {
            if (query.isNotBlank()) {
                // Instant fuzzy search across every visible app, ignoring the selected tab.
                val byPkg = source.associateBy { it.component }
                // Read usage scores once per query, then rank with them (Settings → Search → Rank by use).
                val booster = settings?.usageBooster() ?: { _: String -> 0 }
                AppSearch.fuzzy(source.map { SearchableApp(it.packageName, it.label, it.component) }, query) { booster("app:" + it.component) }
                    .mapNotNull { byPkg[it.component] }
            } else if (tab == 1 || section == "all") {
                source
            } else if (section == "new") {
                val byComponent = source.associateBy { it.component }
                newApps.mapNotNull { byComponent[it] }
            } else if (section.startsWith("user:")) {
                val pk = userTabs.firstOrNull { "user:" + it.id == section }?.packages.orEmpty().toSet()
                source.filter { it.packageName in pk }
            } else {
                source.filter { app ->
                    DrawerModel.chipsFor(app.category, app.fleetMember).any { "cat:" + it.name == section }
                }
            }
        }
    LaunchedEffect(openTopMatch, filtered) {
        if (openTopMatch) {
            openTopMatch = false
            filtered.firstOrNull()?.let(onLaunch)
        }
    }
    fun saveTabs(next: List<DrawerTab>) {
        settings?.setDrawerTabs(next)
        rev++
    }
    if (askDroidCommand) AskDroidCommandDialog(activity, initial = query, onDismiss = { askDroidCommand = false })
    Column(Modifier.fillMaxSize().pageInsets().padding(16.dp)) {
        // Header: title, then the assistant, the store and Close, so the search field stays clear.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Apps", color = colors.onBackground, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, modifier = Modifier.weight(1f))
            androidx.compose.material3.IconButton(onClick = {
                // A pinned DroidCommand takes the question in the search box; else the phone's assistant.
                if (droidCommandReady(activity)) {
                    askDroidCommand = true
                } else if (!openAssistant(activity)) {
                    Toast.makeText(activity, "No assistant is set up on this phone", Toast.LENGTH_SHORT).show()
                }
            }) {
                Icon(androidx.compose.material.icons.Icons.Outlined.Assistant, contentDescription = "Assistant", tint = colors.onBackground)
            }
            if (storeTap != null && settings != null) {
                StoreIconButton(onTap = storeTap, onLongPress = {
                    settings.setDefaultAppStore(null)
                    storeTap()
                })
            }
            TextButton(onClick = onClose) { Text("Close", color = colors.primary) }
        }
        // One pill-shaped field: search icon, a one-line hint, clear and mic. Math, web and "> commands"
        // all still work from here; the hint stays short so it never wraps.
        androidx.compose.material3.TextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().focusRequester(focus).padding(top = 4.dp, bottom = 10.dp),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
            placeholder = {
                Text(
                    "Search apps and the web",
                    color = colors.muted,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            },
            singleLine = true,
            leadingIcon = { Icon(androidx.compose.material.icons.Icons.Outlined.Search, contentDescription = null, tint = colors.muted) },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                if (query.isNotEmpty()) {
                    androidx.compose.material3.IconButton(onClick = { query = "" }) {
                        Icon(androidx.compose.material.icons.Icons.Outlined.Close, contentDescription = "Clear search", tint = colors.muted)
                    }
                }
                // Tap: voice search here. Long-press: open DroidCommand's chat (nothing is passed to it).
                androidx.compose.foundation.layout.Box(
                    Modifier
                        .size(48.dp)
                        .combinedClickable(
                            onClickLabel = if (voiceState is VoiceState.Listening) "Stop voice search" else "Voice search",
                            onLongClickLabel = "Ask DroidCommand",
                            onClick = { onMicTap() },
                            onLongClick = {
                                if (voiceState is VoiceState.Listening) voice.cancel()
                                GestureActions.openFleetShortcut(activity, com.victorious.launch.core.launcher.FleetShortcut.ASSISTANT)
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.Mic,
                        contentDescription = if (voiceState is VoiceState.Listening) "Stop voice search" else "Voice search",
                        tint = if (voiceState is VoiceState.Listening) colors.secondary else colors.muted,
                    )
                }
                }
            },
            colors =
                TextFieldDefaults.colors(
                    focusedTextColor = colors.onBackground,
                    unfocusedTextColor = colors.onBackground,
                    focusedContainerColor = colors.tile.copy(alpha = 0.85f),
                    unfocusedContainerColor = colors.tile.copy(alpha = 0.85f),
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = colors.primary,
                ),
        )
        when (val v = voiceState) {
            is VoiceState.Listening ->
                Text(
                    "Listening on ${v.mic}: " + v.partial.ifBlank { "say \"open\" and an app, or what to search" },
                    color = colors.secondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            is VoiceState.Error ->
                Text(v.message, color = colors.muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
            VoiceState.Idle -> Unit
        }
        if (paletteQuery != null) {
            TextButton(onClick = { palette = paletteQuery }) {
                Text(
                    if (paletteQuery.isBlank()) "Open command palette" else "Open in command palette: $paletteQuery",
                    color = colors.primary,
                )
            }
        }
        Row {
            TextButton(onClick = { onTab(0) }, modifier = Modifier.tabSemantics(tab == 0)) {
                Text("Personal", color = if (tab == 0) colors.primary else colors.muted)
            }
            if (!islandHidden) {
                TextButton(onClick = { onTab(1) }, modifier = Modifier.tabSemantics(tab == 1)) {
                    Text("Island", color = if (tab == 1) colors.secondary else colors.muted)
                }
            }
        }
        // Category chips do nothing while searching (search covers every app), so they step aside.
        if (tab == 0 && query.isBlank()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                item { Chip("All", section == "all") { section = "all" } }
                if (newApps.isNotEmpty()) {
                    item { Chip("New (${newApps.size})", section == "new") { section = "new" } }
                }
                items(userTabs, key = { "u" + it.id }) { t ->
                    Chip(t.title, section == "user:" + t.id) { section = "user:" + t.id }
                }
                items(categories, key = { "c" + it.name }) { c ->
                    Chip(c.title, section == "cat:" + c.name) { section = "cat:" + c.name }
                }
                if (settings != null) {
                    item { Chip("+ Category", false) { newTabName = "" } }
                    item {
                        Chip(if (showHidden) "Hidden: shown" else "Hidden: off", showHidden) {
                            showHidden = !showHidden
                            settings.setShowHiddenInDrawer(showHidden)
                        }
                    }
                }
            }
            val name = newTabName
            if (name != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { newTabName = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Name it, like Important", color = colors.muted) },
                        singleLine = true,
                    )
                    TextButton(onClick = {
                        val id = java.util.UUID.randomUUID().toString()
                        saveTabs(DrawerModel.addTab(userTabs, id, name))
                        section = "user:$id"
                        newTabName = null
                    }) { Text("Add", color = colors.primary) }
                    TextButton(onClick = { newTabName = null }) { Text("Cancel", color = colors.muted) }
                }
            }
            if (section.startsWith("user:")) {
                val id = section.removePrefix("user:")
                val current = userTabs.firstOrNull { it.id == id }
                val renaming = renameTabText
                if (renaming != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = renaming,
                            onValueChange = { renameTabText = it.take(DrawerModel.MAX_TAB_TITLE) },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("Category name", color = colors.muted) },
                            singleLine = true,
                        )
                        TextButton(onClick = {
                            saveTabs(DrawerModel.renameTab(userTabs, id, renaming))
                            renameTabText = null
                        }) { Text("Save", color = colors.primary) }
                        TextButton(onClick = { renameTabText = null }) { Text("Cancel", color = colors.muted) }
                    }
                } else if (confirmDeleteTab) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Delete ${current?.title ?: "this category"}? Its apps stay installed.", color = colors.onBackground, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = {
                            saveTabs(DrawerModel.removeTab(userTabs, id))
                            confirmDeleteTab = false
                            section = "all"
                        }) { Text("Delete", color = colors.secondary) }
                        TextButton(onClick = { confirmDeleteTab = false }) { Text("Cancel", color = colors.muted) }
                    }
                } else {
                    val at = userTabs.indexOfFirst { it.id == id }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        item { TextButton(onClick = { renameTabText = current?.title.orEmpty() }) { Text("Rename", color = colors.muted, fontSize = 12.sp) } }
                        if (at > 0) item { TextButton(onClick = { saveTabs(DrawerModel.moveTab(userTabs, id, -1)) }) { Text("Move left", color = colors.muted, fontSize = 12.sp) } }
                        if (at in 0 until userTabs.lastIndex) item { TextButton(onClick = { saveTabs(DrawerModel.moveTab(userTabs, id, 1)) }) { Text("Move right", color = colors.muted, fontSize = 12.sp) } }
                        item { TextButton(onClick = { confirmDeleteTab = true }) { Text("Delete category", color = colors.muted, fontSize = 12.sp) } }
                    }
                }
                if (filtered.isEmpty() && query.isBlank()) {
                    Text("Nothing here yet. Long-press any app and choose \"Add to ${current?.title ?: "this category"}\" or \"Move to category\".", color = colors.muted, fontSize = 12.sp)
                }
            }
        }
        if (tab == 1) {
            IslandHeader(island, activity, onOpenIsland)
        }
        if (tab == 1 && islandLocked && islandApps.isEmpty()) {
            Text("Island tab is locked. Authenticate to open it.", color = colors.muted)
        }
        val look = settings?.homeLayout() ?: com.victorious.launch.core.launcher.HomeLayoutConfig()
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f)) {
        // Cell height comes from the drawer's full grid area. While searching, keep the height from
        // before the search so icons keep their size instead of shrinking into a squeezed box.
        val fullCellH = ((maxHeight - 8.dp * (look.drawerRows - 1)) / look.drawerRows).coerceAtLeast(56.dp)
        val screenCellH =
            ((androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp * 0.62f) / look.drawerRows).coerceAtLeast(72.dp)
        // Remember the tallest cell height the full (not searching) grid has had. Opening search from
        // the home search bar focuses the field, so the keyboard is already up and the grid area
        // shorter before the first letter is typed. Remembering that shorter height made every
        // search result cell as small as 56dp, which squashed the icons and clipped the app names.
        val stableCellH = remember(look.drawerRows) { arrayOfNulls<androidx.compose.ui.unit.Dp>(1) }
        if (query.isBlank()) {
            val seen = stableCellH[0]
            if (seen == null || fullCellH > seen) stableCellH[0] = fullCellH
        }
        // Room for the icon, the cell padding and, when labels are on, the name under the icon.
        val cellIconDp = ((52 * look.iconScalePct + 50) / 100).dp
        val cellLabelDp = if (look.showLabels) 4.dp + (look.labelSizeSp * 1.6f).dp else 0.dp
        val minCellH = cellIconDp + 12.dp + cellLabelDp + 4.dp
        val keptCellH = maxOf(stableCellH[0] ?: screenCellH, minCellH)
        val squeezed = stableCellH[0]?.let { fullCellH < it } ?: false
        val cellH =
            when {
                // Searching: keep the size from before the keyboard and the search.
                query.isNotBlank() -> keptCellH
                // Keyboard up before typing: don't shrink the icons either.
                squeezed -> keptCellH
                else -> fullCellH
            }
        @Composable
        fun DrawerCell(app: LaunchableApp) {
            androidx.compose.foundation.layout.Box(Modifier.height(cellH), contentAlignment = androidx.compose.ui.Alignment.Center) {
            AppCell(
                iconScalePct = look.iconScalePct,
                showLabel = look.showLabels,
                labelSp = look.labelSizeSp,
                app = app,
                catalog = catalog,
                iconPack = iconPack,
                iconPackPackage = iconPackPackage,
                iconStyle = iconStyle,
                onClick = {
                    onLaunch(app)
                    if (look.drawerCloseAfterLaunch) onClose()
                },
                onLong = { onPinWorkspace(app) },
                onDock = { onPinDock(app) },
                onFolder = { onCreateFolder(app) },
                extraMenu =
                    if (settings == null) {
                        emptyList()
                    } else {
                        buildList {
                            add(
                                (if (app.packageName in hidden) "Unhide in drawer" else "Hide from drawer") to {
                                    settings.setHidden(DrawerModel.toggleHidden(hidden, app.packageName))
                                    rev++
                                },
                            )
                            // Lock or unlock this app; taking a lock off asks for fingerprint or PIN first.
                            val lockedNow = app.packageName in settings.launcherPreferences().lockedPackages
                            add(
                                (if (lockedNow) "Unlock app" else "Lock app (fingerprint or PIN)") to {
                                    val apply: () -> Unit = {
                                        val current = settings.launcherPreferences().lockedPackages.toSet()
                                        settings.setLocked(com.victorious.launch.core.launcher.LockdownList.toggle(current, app.packageName))
                                        Toast.makeText(
                                            activity,
                                            if (lockedNow) "${app.label} opens without a check" else "${app.label} now asks for your fingerprint or PIN",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                        rev++
                                    }
                                    if (lockedNow) unlock("Unlock ${app.label}", apply) else apply()
                                },
                            )
                            // A copy of a personal app in the Island work profile: its own data and accounts.
                            if (tab == 0 && !islandHidden && island.hasWorkProfile()) {
                                add(
                                    "Clone to Island" to {
                                        val sent = island.sendCommand(com.victorious.launch.island.IslandCommandReceiver.CMD_CLONE, app.packageName)
                                        Toast.makeText(
                                            activity,
                                            if (sent) "Asked Island to add ${app.label}" else com.victorious.launch.core.island.IslandOwnership.LEAVE_ALONE,
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    },
                                )
                            }
                            // Existing home folders this app isn't in yet (locked folders stay out of the list).
                            val prefs = settings.launcherPreferences()
                            com.victorious.launch.core.launcher.WorkspacePages.foldersWithout(prefs.workspace, app.pinId)
                                .filterNot { com.victorious.launch.core.launcher.FolderLock.isLocked(it, prefs.lockedFolders) }
                                .take(MAX_FOLDER_TARGETS)
                                .forEach { f ->
                                    add(
                                        "Add to ${f.title?.takeIf { it.isNotBlank() } ?: "Folder"}" to {
                                            onAddToFolder(app, f.folderId.orEmpty())
                                            rev++
                                        },
                                    )
                                }
                            userTabs.forEach { t ->
                                val inTab = app.packageName in t.packages
                                add(
                                    (if (inTab) "Remove from ${t.title}" else "Add to ${t.title}") to {
                                        saveTabs(DrawerModel.toggleMembership(userTabs, t.id, app.packageName))
                                    },
                                )
                            }
                        }
                    },
            )
            }
        }
        // Your most opened apps, one row, above the full list (only on Personal / All, not while searching).
        val mostUsed =
            remember(source, look.drawerMostUsed, look.drawerColumns) {
                if (settings == null || !look.drawerMostUsed) {
                    emptyList()
                } else {
                    val byComponent = source.associateBy { it.component }
                    settings.mostUsedComponents(look.drawerColumns * 2).mapNotNull { byComponent[it] }.take(look.drawerColumns)
                }
            }
        val showMostUsed = mostUsed.isNotEmpty() && query.isBlank() && tab == 0 && section == "all"
        // Where the drawer opens: the top, or where you left it (Dock & icons → Remember drawer position).
        val gridState =
            androidx.compose.foundation.lazy.grid.rememberLazyGridState(
                initialFirstVisibleItemIndex = if (look.drawerRememberPosition) DrawerMemory.index else 0,
                initialFirstVisibleItemScrollOffset = if (look.drawerRememberPosition) DrawerMemory.offset else 0,
            )
        DisposableEffect(gridState) {
            onDispose {
                DrawerMemory.index = gridState.firstVisibleItemIndex
                DrawerMemory.offset = gridState.firstVisibleItemScrollOffset
            }
        }
        // A to Z bar: only on the full, alphabetical list.
        val letters =
            remember(filtered, query, section, tab, look.drawerFastScroll) {
                if (look.drawerFastScroll && query.isBlank() && (tab == 1 || section == "all")) {
                    com.victorious.launch.core.launcher.DrawerIndex.letters(filtered.map { it.label })
                } else {
                    emptyList()
                }
            }
        val headerItems = if (showMostUsed) mostUsed.size + 2 else 0
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(look.drawerColumns),
            state = gridState,
            modifier = Modifier.fillMaxSize().padding(end = if (letters.size >= 3) 20.dp else 0.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showMostUsed) {
                item(key = "most-used-title", span = { GridItemSpan(maxLineSpan) }) {
                    Text("Most used", color = colors.muted, fontSize = 12.sp)
                }
                items(mostUsed, key = { "most-used:" + it.component }) { app -> DrawerCell(app) }
                item(key = "all-apps-title", span = { GridItemSpan(maxLineSpan) }) {
                    Text("All apps", color = colors.muted, fontSize = 12.sp)
                }
            }
            items(filtered, key = { it.component }) { app -> DrawerCell(app) }
            // While searching: app matches first, then shortcuts, contacts, settings and web, in the same
            // scrolling list, so the other results no longer squeeze the app icons.
            if (query.isNotBlank()) {
                item(key = "search-extras", span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        if (paletteQuery == null) {
                            com.victorious.launch.search.CustomShortcutRows(query, activity, settings)
                            com.victorious.launch.search.ContactRows(query, activity, settings)
                            com.victorious.launch.search.ShortcutRows(query, activity, source, settings)
                            com.victorious.launch.search.FleetShortcutRows(query, activity)
                            com.victorious.launch.search.SettingsRows(query, activity, settings)
                        }
                        if (UrlToolsActions.matches(query)) {
                            TextButton(onClick = onOpenUrlTools) {
                                Text("${UrlToolsActions.TITLE} — ${UrlToolsActions.SUBTITLE}", color = colors.primary)
                            }
                        }
                        com.victorious.launch.search.SearchExtrasRows(query, activity, settings)
                    }
                }
            }
        }
        if (letters.size >= 3) {
            FastScrollBar(letters) { index -> gridState.scrollToItem(headerItems + index) }
        }
        }
        }
    }
}

@Composable
fun IslandHeader(island: IslandManager, activity: Activity, onOpenIsland: () -> Unit) {
    val colors = LocalFleetColors.current
    Column(Modifier.padding(bottom = 8.dp)) {
        val has = island.hasWorkProfile()
        Text(
            if (has) {
                if (island.isQuietMode()) "Island is paused" else "Island work profile is running"
            } else {
                "No work profile yet"
            },
            color = colors.muted,
            fontSize = 12.sp,
        )
        Row {
            if (!has) {
                TextButton(onClick = { activity.startActivity(island.provisionIntent()) }) {
                    Text("Create Island", color = colors.secondary)
                }
            } else {
                TextButton(onClick = { island.pauseWorkProfile() }) { Text("Pause", color = colors.muted) }
                TextButton(onClick = { island.resumeWorkProfile() }) { Text("Resume", color = colors.primary) }
            }
            TextButton(onClick = onOpenIsland) { Text("Manage Island", color = colors.secondary) }
            TextButton(onClick = { activity.startActivity(Intent(Settings.ACTION_SYNC_SETTINGS)) }) {
                Text("System settings", color = colors.muted)
            }
        }
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalFleetColors.current
    TextButton(onClick = onClick, modifier = Modifier.tabSemantics(selected)) {
        Text(label, color = if (selected) colors.primary else colors.muted, fontSize = 13.sp)
    }
}

/**
 * Drawer tabs and chips show which one is picked only by colour. This tells TalkBack too, so it
 * says "Selected" on the current one.
 */
private fun Modifier.tabSemantics(isSelected: Boolean): Modifier = semantics { selected = isSelected }

/** At most this many folders are offered as "Add to …" in an app's drawer menu. */
private const val MAX_FOLDER_TARGETS = 6


/** Where the drawer list was when it last closed, for "Remember drawer position". In memory only. */
internal object DrawerMemory {
    var index = 0
    var offset = 0
}

/** A to Z bar on the right edge: tap or drag to jump; a bubble shows the letter while the finger is down. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.FastScrollBar(
    letters: List<Pair<Char, Int>>,
    onJump: suspend (Int) -> Unit,
) {
    val colors = LocalFleetColors.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var bubble by remember { mutableStateOf<Char?>(null) }
    var barHeight by remember { mutableStateOf(1) }
    fun pick(y: Float) {
        val hit = com.victorious.launch.core.launcher.DrawerIndex.at(y / barHeight, letters) ?: return
        if (hit.first != bubble) {
            bubble = hit.first
            scope.launch { onJump(hit.second) }
        }
    }
    Column(
        Modifier
            .align(Alignment.CenterEnd)
            .fillMaxHeight(0.9f)
            .width(20.dp)
            .onSizeChanged { barHeight = it.height.coerceAtLeast(1) }
            .semantics { contentDescription = "A to Z scroll bar" }
            .pointerInput(letters) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    pick(down.position.y)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) break
                        change.consume()
                        pick(change.position.y)
                    }
                    bubble = null
                }
            },
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        letters.forEach { (c, _) ->
            Text(c.toString(), color = if (c == bubble) colors.primary else colors.muted, fontSize = 10.sp)
        }
    }
    bubble?.let { c ->
        androidx.compose.foundation.layout.Box(
            Modifier
                .align(Alignment.Center)
                .size(72.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(colors.surface),
            contentAlignment = Alignment.Center,
        ) {
            Text(c.toString(), color = colors.primary, fontSize = 32.sp)
        }
    }
}
