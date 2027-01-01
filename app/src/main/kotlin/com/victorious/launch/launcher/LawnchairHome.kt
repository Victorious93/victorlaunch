package com.victorious.launch.launcher

import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import com.victorious.launch.core.launcher.HomeLayoutConfig
import android.appwidget.AppWidgetManager
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.victorious.launch.core.backup.WorkspaceItem
import com.victorious.launch.core.launcher.GestureAction
import com.victorious.launch.core.launcher.GestureBinding
import com.victorious.launch.core.launcher.HomeGesture
import com.victorious.launch.core.launcher.GestureMap
import com.victorious.launch.core.launcher.WorkspacePages
import com.victorious.launch.core.launcher.DockEdit
import com.victorious.launch.core.launcher.HomeMoves
import com.victorious.launch.core.theme.FleetIconStyle
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.theme.LocalFleetColors
import java.util.UUID
import kotlinx.coroutines.launch
import com.victorious.launch.ui.FitDropdownMenu

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LawnchairWorkspace(
    onSpace: (AppSettings.HomeSpace) -> Unit,
    safeStartup: Boolean,
    onDeveloper: () -> Unit,
    onRestored: () -> Unit,
    settings: AppSettings,
    apps: List<LaunchableApp>,
    catalog: AppCatalog,
    iconPack: IconPackManager,
    widgets: WidgetHostHolder,
    activity: android.app.Activity,
    layoutRev: Int,
    onLaunch: (LaunchableApp) -> Unit,
    /** Asks for biometrics (title, then what to do once it passes). */
    unlock: (String, () -> Unit) -> Unit = { _, onOk -> onOk() },
    onOpenDrawer: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenVoice: () -> Unit = onOpenSearch,
    tray: com.victorious.launch.core.status.PublishedTray? = null,
    trayNote: String = "",
    onOpenFleet: () -> Unit = {},
    onGesture: (GestureBinding) -> Unit = { b ->
        when (b.action) {
            GestureAction.OPEN_DRAWER -> onOpenDrawer()
            GestureAction.OPEN_SEARCH -> onOpenSearch()
            else -> Unit
        }
    },
    /** Home presses while home is showing and no panel is open. */
    homePresses: kotlinx.coroutines.flow.Flow<Unit> = kotlinx.coroutines.flow.emptyFlow(),
) {
    val gestureBindings = settings.gestureBindings().also { layoutRev }
    val colors = LocalFleetColors.current
    val iconStyle = settings.iconStyle()
    val columns = settings.launcherPreferences().gridColumns.coerceIn(3, 6)
    // Bumped after Page overview saves, so the page count and main page re-read at once.
    var pageRev by remember { mutableIntStateOf(0) }
    val look = settings.homeLayout().also { layoutRev; pageRev }
    val hidden = settings.launcherPreferences().hiddenPackages.toSet()
    // Bumped after each edit made on this screen. Settings writes aren't observable, and the
    // menus that edit live inside child composables, so without this a removed icon could stay
    // on screen until something else redrew home.
    var editRev by remember { mutableIntStateOf(0) }
    // The item just removed from home, offered back for a few seconds (Undo).
    var showSpaces by remember { mutableStateOf(false) }
    var lastRemoved by remember { mutableStateOf<WorkspaceItem?>(null) }
    var editingWidget by remember { mutableStateOf<String?>(null) }
    // Where it sat in the workspace list; home pages lay items out in list order.
    var lastRemovedIndex by remember { mutableIntStateOf(-1) }
    // A removed widget keeps its widget id until Undo runs out, so it can come back as it was.
    fun releaseWidgetIds(item: WorkspaceItem?) {
        if (item?.kind == WorkspaceItem.KIND_WIDGET) {
            com.victorious.launch.core.launcher.WidgetStacks.ids(item).forEach { widgets.deleteId(it) }
        }
    }
    // The app just taken out of the dock and where it sat, offered back the same way.
    var lastDockRemoved by remember { mutableStateOf<Pair<String, Int>?>(null) }
    LaunchedEffect(lastDockRemoved) {
        val gone = lastDockRemoved ?: return@LaunchedEffect
        kotlinx.coroutines.delay(UNDO_WINDOW_MS)
        if (lastDockRemoved === gone) lastDockRemoved = null
    }
    LaunchedEffect(lastRemoved) {
        val gone = lastRemoved ?: return@LaunchedEffect
        kotlinx.coroutines.delay(UNDO_WINDOW_MS)
        if (lastRemoved === gone) {
            releaseWidgetIds(gone)
            lastRemoved = null
        }
    }
    val items = settings.launcherPreferences().workspace.also { layoutRev; editRev }
    val lockedFolders = settings.launcherPreferences().lockedFolders.also { layoutRev; editRev }
    val pageState = com.victorious.launch.core.launcher.PageOverview.state(items, look)
    val workspacePages = pageState.pageCount
    // The Fleet dashboard opens from its button on home, not from a page left of home.
    // The trackpad page, when switched on, comes after the last home page.
    val trackpadOn = settings.isTrackpadPageEnabled().also { layoutRev }
    val trackpadPage = if (trackpadOn) workspacePages + com.victorious.launch.core.launcher.PageOverview.LEADING_PAGES else -1
    val pages = workspacePages + com.victorious.launch.core.launcher.PageOverview.LEADING_PAGES + (if (trackpadOn) 1 else 0)
    // True while a finger is on the trackpad, so Home gestures and infinite scroll leave it alone.
    var padTouched by remember { mutableStateOf(false) }
    var fleetOpen by remember { mutableStateOf(false) }
    // The home page you picked as main in Page overview (pager index; the first home page by default).
    val mainPagerPage = com.victorious.launch.core.launcher.PageOverview.pagerIndex(pageState.mainPage)
    val pagerState = rememberPagerState(initialPage = mainPagerPage, pageCount = { pages })
    var overviewOpen by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // Wallpaper follows the pages (Dock & icons → Wallpaper moves with pages); centred when off.
    val hostView = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(look.wallpaperScroll, pages) {
        val wm = android.app.WallpaperManager.getInstance(activity)
        val step = com.victorious.launch.core.launcher.WallpaperScroll.step(look.wallpaperScroll, pages)
        androidx.compose.runtime.snapshotFlow { pagerState.currentPage + pagerState.currentPageOffsetFraction }
            .collect { position ->
                val token = hostView.windowToken ?: return@collect
                runCatching {
                    wm.setWallpaperOffsetSteps(step, 0f)
                    wm.setWallpaperOffsets(
                        token,
                        com.victorious.launch.core.launcher.WallpaperScroll.offset(look.wallpaperScroll, position, pages),
                        com.victorious.launch.core.launcher.WallpaperScroll.CENTER,
                    )
                }
            }
    }
    val dockToggles = remember { kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
    // Actions that act on home itself run here; the rest go up to HomeScreen.
    val runLocal: (GestureBinding) -> Unit = { b ->
        when (b.action) {
            GestureAction.NEXT_PAGE ->
                scope.launch {
                    pagerState.animateScrollToPage(
                        com.victorious.launch.core.launcher.InfiniteScroll.nextPage(look.infiniteScroll, pagerState.currentPage, pages - 1, MAIN_HOME_PAGE),
                    )
                }
            GestureAction.PREV_PAGE ->
                scope.launch { pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0)) }
            GestureAction.GO_TO_MAIN_PAGE -> scope.launch { pagerState.animateScrollToPage(mainPagerPage) }
            GestureAction.PAGE_OVERVIEW -> overviewOpen = true
            GestureAction.JUMP_TO_PAGE ->
                GestureMap.pageOf(b)?.let { target ->
                    val page = com.victorious.launch.core.launcher.PageOverview.jumpPagerIndex(target)
                    if (page == null) fleetOpen = true else scope.launch { pagerState.animateScrollToPage(page.coerceIn(0, pages - 1)) }
                }
            GestureAction.TOGGLE_DOCK -> dockToggles.tryEmit(Unit)
            GestureAction.NOOP -> Unit
            else -> onGesture(b)
        }
    }
    LaunchedEffect(homePresses) {
        homePresses.collect {
            val binding = GestureMap.resolve(HomeGesture.HOME_BUTTON, settings.gestureBindings())
            when (com.victorious.launch.core.launcher.HomeButton.decide(false, pagerState.currentPage, mainPagerPage, binding)) {
                com.victorious.launch.core.launcher.HomeButton.Press.GO_TO_MAIN_PAGE -> pagerState.animateScrollToPage(mainPagerPage)
                com.victorious.launch.core.launcher.HomeButton.Press.RUN_ACTION -> runLocal(binding)
                else -> Unit
            }
        }
    }
    if (overviewOpen) {
        PageOverviewDialog(
            state = pageState,
            currentHomePage = pagerState.currentPage - 1,
            onSave = { next ->
                if (!refuseIfLayoutLocked(settings, activity)) {
                    settings.setWorkspace(next.items)
                    settings.setHomeLayout(settings.homeLayout().copy(mainPage = next.mainPage, extraPages = next.extraPages))
                    editRev++
                    pageRev++
                }
            },
            onGo = { homePage ->
                overviewOpen = false
                scope.launch {
                    pagerState.animateScrollToPage(com.victorious.launch.core.launcher.PageOverview.pagerIndex(homePage).coerceIn(0, pages - 1))
                }
            },
            onDismiss = { overviewOpen = false },
        )
    }
    if (fleetOpen) {
        // The Fleet dashboard, full screen over home, with the same Install buttons, icons and
        // last-updated lines it had as the page left of home.
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { fleetOpen = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = colors.background) {
                Column(Modifier.fillMaxSize().systemBarsPadding()) {
                    TextButton(onClick = { fleetOpen = false }, modifier = Modifier.padding(start = 8.dp, top = 4.dp)) {
                        Text("Back to home", color = colors.primary)
                    }
                    Box(Modifier.weight(1f)) {
                        com.victorious.launch.fleet.FleetDashboardPage(
                            settings = settings,
                            catalog = catalog,
                            activity = activity,
                            tray = tray,
                            trayNote = trayNote,
                            onLaunchPackage = { pkg ->
                                fleetOpen = false
                                apps.firstOrNull { it.packageName == pkg }?.let { onLaunch(it) }
                                    ?: catalog.launchPackage(pkg)
                            },
                            onOpenInstall = {
                                fleetOpen = false
                                onOpenFleet()
                            },
                        )
                    }
                }
            }
        }
    }
    var picker by remember { mutableStateOf(false) }
    var swipeRev by remember { mutableIntStateOf(0) }
    val iconSwipes = remember(swipeRev, layoutRev) { settings.iconSwipes() }
    var folderRev by remember { mutableIntStateOf(0) }
    val swipeFolders = remember(folderRev, layoutRev) { settings.swipeFolders() }
    var swipeEditFor by remember { mutableStateOf<LaunchableApp?>(null) }
    // itemId of the widget slot the next picked widget joins, or null for a new slot.
    var stackTarget by remember { mutableStateOf<String?>(null) }
    var pendingStackTarget by remember { mutableStateOf<String?>(null) }
    // True while the widget picker was opened from the dock's long-press menu.
    var dockTarget by remember { mutableStateOf(false) }
    var pendingDockTarget by remember { mutableStateOf(false) }
    var dockWidgetId by remember { mutableStateOf(settings.dockWidgetId()) }
    // True while the widget picker or an Add card was opened from the widget page.
    var pageTarget by remember { mutableStateOf(false) }
    var pendingPageTarget by remember { mutableStateOf(false) }
    var widgetPageRev by remember { mutableIntStateOf(0) }
    fun placePicked(id: Int, toDock: Boolean, stack: String?) {
        if (pendingPageTarget) {
            pendingPageTarget = false
            val now = settings.widgetPage()
            val next = com.victorious.launch.core.launcher.WidgetPageLayout.add(now, id)
            if (next == now) widgets.deleteId(id) else settings.setWidgetPage(next)
            widgetPageRev++
            return
        }
        if (toDock) {
            dockWidgetId?.let { old -> if (old != id) widgets.deleteId(old) }
            settings.setDockWidgetId(id)
            dockWidgetId = id
        } else {
            placeWidget(settings, id, stack)
            editRev++
        }
    }
    var openFolder by remember { mutableStateOf<WorkspaceItem?>(null) }
    var pendingWidgetId by remember { mutableIntStateOf(AppWidgetManager.INVALID_APPWIDGET_ID) }
    val bindWidget =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val id = pendingWidgetId
            if (result.resultCode == android.app.Activity.RESULT_OK && id != AppWidgetManager.INVALID_APPWIDGET_ID) {
                placePicked(id, pendingDockTarget, pendingStackTarget)
            } else if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
                widgets.deleteId(id)
            }
            pendingPageTarget = false
            pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
            pendingDockTarget = false
            pendingStackTarget = null
        }

    val currentSpace = if (settings.homeSpace == AppSettings.HomeSpace.PERSONAL) "Personal" else "Developer"
    var panelRev by remember { mutableIntStateOf(0) }
    val panels = remember(settings, safeStartup, panelRev) {
        if (safeStartup) emptySet() else settings.visiblePanels()
    }
    if (showSpaces) {
        val busy = lastRemoved != null || lastDockRemoved != null || picker ||
            pendingWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID
        val point = remember(settings) { settings.restorePoint() }
        var saving by remember { mutableStateOf(false) }
        var preview by remember { mutableStateOf(false) }
        var customizing by remember { mutableStateOf(false) }
        if (customizing && !safeStartup) {
            SpacePanelPicker(
                space = currentSpace,
                selected = panels,
                onDismiss = { customizing = false },
                onSave = { next ->
                    if (!busy && settings.setPanels(next)) {
                        panelRev++
                        showSpaces = false
                    } else {
                        android.widget.Toast.makeText(activity, "Finish editing or unlock the layout first", android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
            )
        } else if (saving || (preview && point != null)) {
            val problem = if (!saving && point != null) settings.restoreProblem(point) else null
            AlertDialog(
                onDismissRequest = { showSpaces = false },
                title = { Text(if (saving) "Save $currentSpace layout?" else "Restore $currentSpace layout?") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        if (saving) {
                            Text("Save this Space’s pages, folders and dock on this device. This replaces its previous restore point.")
                        } else if (point != null) {
                            Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(point.savedAt)))
                            Text("Home items: ${items.size} → ${point.layout.items.size}")
                            Text("Dock pins: ${settings.launcherPreferences().dock.size} → ${point.layout.dock.size}")
                            Text(problem ?: "Your current layout becomes the next restore point. The dock widget and privacy settings stay as they are.")
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = !busy && problem == null,
                        onClick = {
                            val ok = if (saving) settings.saveRestorePoint() else point != null && settings.restoreLayout(point)
                            val message = when {
                                !ok -> "Layout unchanged. Check the Space and try again."
                                saving -> "Layout saved"
                                else -> "Layout restored"
                            }
                            showSpaces = false
                            android.widget.Toast.makeText(activity, message, android.widget.Toast.LENGTH_SHORT).show()
                            if (ok && !saving) onRestored()
                        },
                    ) { Text(if (saving) "Save" else "Restore") }
                },
                dismissButton = { TextButton(onClick = { showSpaces = false }) { Text("Cancel") } },
            )
        } else {
            AlertDialog(
                onDismissRequest = { showSpaces = false },
                title = { Text("VictorSpaces") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text(if (busy) "Finish adding the widget or wait for Undo to close." else
                            "Switch home pages and dock. Both Spaces share apps and privacy settings.")
                        AppSettings.HomeSpace.entries.forEach { target ->
                            val name = if (target == AppSettings.HomeSpace.PERSONAL) "Personal" else "Developer"
                            TextButton(
                                enabled = !busy && target != settings.homeSpace,
                                onClick = { showSpaces = false; onSpace(target) },
                            ) {
                                Text(if (target == settings.homeSpace) "$name (current)" else "Switch to $name")
                            }
                        }
                        TextButton(enabled = !busy, onClick = { saving = true }) {
                            Text("Save layout")
                        }
                        if (point != null) {
                            TextButton(enabled = !busy, onClick = { preview = true }) {
                                Text("Review saved layout")
                            }
                        }
                    }
                },
                dismissButton = {
                    if (!safeStartup) {
                        TextButton(enabled = !busy, onClick = {
                            if (!refuseIfLayoutLocked(settings, activity)) customizing = true
                        }) { Text("Edit shortcuts") }
                    }
                },
                confirmButton = { TextButton(onClick = { showSpaces = false }) { Text("Close") } },
            )
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            // Sees each new touch before anything else (Initial pass) and consumes nothing. A touch
            // that starts on the trackpad is marked by the pad afterwards, so Home gestures and
            // infinite scroll can leave it alone.
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    padTouched = false
                }
            }
            .pointerInput(pages, layoutRev) {
                val threshold = 48.dp.toPx()
                var lastTapUpMs = 0L
                var lastTapPos = androidx.compose.ui.geometry.Offset.Zero
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var maxPointers = 1
                    var startSpan = 0f
                    var endSpan = 0f
                    var startCy = 0f
                    var endCy = 0f
                    var drag = androidx.compose.ui.geometry.Offset.Zero
                    var childConsumed = false
                    var upConsumed = false
                    var upTime = down.uptimeMillis
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (event.changes.any { it.isConsumed }) childConsumed = true
                        if (pressed.isEmpty()) {
                            upConsumed = event.changes.any { it.isConsumed }
                            upTime = event.changes.maxOf { it.uptimeMillis }
                            break
                        }
                        if (pressed.size >= 2) {
                            val cy = pressed.map { it.position.y }.average().toFloat()
                            val span = (pressed[0].position - pressed[1].position).getDistance()
                            if (maxPointers < 2) {
                                startSpan = span
                                startCy = cy
                            }
                            endSpan = span
                            endCy = cy
                        } else if (maxPointers == 1) {
                            drag += pressed[0].positionChange()
                        }
                        maxPointers = maxOf(maxPointers, pressed.size)
                    }
                    val gesture =
                        if (maxPointers >= 2) {
                            if (padTouched) null else GestureMap.classifyMultiTouch(startSpan, endSpan, endCy - startCy, threshold)
                        } else if (!childConsumed && !padTouched) {
                            GestureMap.classifyDrag(drag.x, drag.y, threshold)
                                ?: run {
                                    if (upConsumed) return@run null
                                    val d = down.position - lastTapPos
                                    if (GestureMap.isDoubleTap(lastTapUpMs, down.uptimeMillis, d.x, d.y, slop = threshold * 2)) {
                                        lastTapUpMs = 0L
                                        HomeGesture.DOUBLE_TAP
                                    } else {
                                        lastTapUpMs = upTime
                                        lastTapPos = down.position
                                        null
                                    }
                                }
                        } else {
                            null
                        }
                    if (gesture == null) return@awaitEachGesture
                    runLocal(GestureMap.resolve(gesture, gestureBindings))
                }
            },
    ) {
        Column(Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pagerState,
                modifier =
                    Modifier.weight(1f).pointerInput(look.infiniteScroll, pages) {
                        if (!look.infiniteScroll) return@pointerInput
                        val threshold = 72.dp.toPx()
                        // Watches the swipe before the pager handles it (Initial pass) and consumes nothing.
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                            val startPage = pagerState.currentPage
                            var dx = 0f
                            var pointers = 1
                            while (true) {
                                val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) break
                                pointers = maxOf(pointers, pressed.size)
                                if (pressed.size == 1) dx += pressed[0].positionChange().x
                            }
                            if (pointers > 1 || padTouched) return@awaitEachGesture
                            val target =
                                com.victorious.launch.core.launcher.InfiniteScroll.wrapTarget(
                                    enabled = true,
                                    startPage = startPage,
                                    currentPage = pagerState.currentPage,
                                    lastPage = pages - 1,
                                    firstHomePage = MAIN_HOME_PAGE,
                                    dragX = dx,
                                    threshold = threshold,
                                )
                            if (target != null) scope.launch { pagerState.animateScrollToPage(target) }
                        }
                    },
            ) { page ->
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        val position = (page - pagerState.currentPage) - pagerState.currentPageOffsetFraction
                        val t = com.victorious.launch.core.launcher.ScrollEffects.transform(look.scrollEffect, position)
                        alpha = t.alpha
                        scaleX = t.scale
                        scaleY = t.scale
                        rotationY = t.rotationY
                        translationX = t.translationXFraction * size.width
                        transformOrigin = TransformOrigin(t.pivotXFraction, 0.5f)
                        cameraDistance = 12f * density
                    },
                ) {
                if (page < com.victorious.launch.core.launcher.PageOverview.LEADING_PAGES) {
                    WidgetsPage(
                        settings = settings,
                        widgets = widgets,
                        rev = widgetPageRev + layoutRev,
                        locked = settings.homeLayout().layoutLocked,
                        onChanged = { widgetPageRev++ },
                        onAddProvider = { info ->
                            pageTarget = true
                            com.victorious.launch.widgets.WidgetRequests.pending = info.provider
                        },
                        onAddAny = {
                            pageTarget = true
                            picker = true
                        },
                        onLockedTap = { refuseIfLayoutLocked(settings, activity) },
                        onHome = { scope.launch { pagerState.animateScrollToPage(mainPagerPage) } },
                    )
                    return@HorizontalPager
                }
                if (trackpadOn && page == trackpadPage) {
                    com.victorious.launch.trackpad.TrackpadPage(
                        sensitivityPct = settings.trackpadSensitivityPct().also { layoutRev },
                        accelerationPct = settings.trackpadAccelerationPct().also { layoutRev },
                        onPadTouch = { if (it) padTouched = true },
                    )
                    return@HorizontalPager
                }
                val workspacePage = page - com.victorious.launch.core.launcher.PageOverview.LEADING_PAGES
                Column(Modifier.fillMaxSize()) {
                if (workspacePage == 0) {
                    com.victorious.launch.glance.GlanceStrip(settings, layoutRev)
                }
                Box(Modifier.weight(1f)) {
                WorkspacePage(
                    page = workspacePage,
                    columns = columns,
                    look = look,
                    items = WorkspacePages.itemsOnPage(items, workspacePage),
                    allItems = items,
                    editingWidget = editingWidget,
                    onEditingWidget = { editingWidget = it },
                    onMoveWidgetCell = { item, x, y ->
                        if (!refuseIfLayoutLocked(settings, activity)) {
                            val now = settings.launcherPreferences().workspace
                            val next =
                                com.victorious.launch.core.launcher.WidgetGrid.moveTo(
                                    now, item.itemId(), x, y, columns, look.homeRows,
                                )
                            if (next != now) {
                                settings.setWorkspace(next)
                                editRev++
                            }
                        }
                    },
                    onResizeWidgetRect = { item, rect ->
                        if (!refuseIfLayoutLocked(settings, activity)) {
                            val now = settings.launcherPreferences().workspace
                            val next =
                                com.victorious.launch.core.launcher.WidgetGrid.setRect(
                                    now, item.itemId(), rect.x, rect.y, rect.spanX, rect.spanY, columns, look.homeRows,
                                )
                            if (next != now) {
                                settings.setWorkspace(next)
                                editRev++
                            }
                        }
                    },
                    apps = apps,
                    hidden = hidden,
                    catalog = catalog,
                    iconPack = iconPack,
                    iconPackPackage = settings.iconPackPackage(),
                    iconStyle = iconStyle,
                    widgets = widgets,
                    onLaunch = onLaunch,
                    onOpenFolder = { folder ->
                        if (com.victorious.launch.core.launcher.FolderLock.isLocked(folder, lockedFolders)) {
                            unlock("Unlock ${folder.title ?: "folder"}") { openFolder = folder }
                        } else {
                            openFolder = folder
                        }
                    },
                    lockedFolders = lockedFolders,
                    onLaunchLocked = { folder, app -> unlock("Unlock ${folder.title ?: "folder"}") { onLaunch(app) } },
                    onToggleFolderLock = { folder ->
                        val next = com.victorious.launch.core.launcher.FolderLock.toggle(
                            com.victorious.launch.core.launcher.FolderLock.prune(lockedFolders, items),
                            folder,
                        )
                        val save: () -> Unit = {
                            settings.setLockedFolders(next)
                            editRev++
                        }
                        // Taking a lock off asks for biometrics, or anyone holding the phone could.
                        if (com.victorious.launch.core.launcher.FolderLock.isLocked(folder, lockedFolders)) {
                            unlock("Unlock ${folder.title ?: "folder"}", save)
                        } else {
                            save()
                        }
                    },
                    swipeFolders = swipeFolders,
                    onToggleSwipeFolder = { item ->
                        if (refuseIfLayoutLocked(settings, activity)) return@WorkspacePage
                        val key = com.victorious.launch.core.launcher.SwipeFolders.key(item)
                        settings.setSwipeFolders(com.victorious.launch.core.launcher.SwipeFolders.toggle(settings.swipeFolders(), key))
                        folderRev++
                    },
                    iconSwipes = iconSwipes,
                    onIconSwipe = { b ->
                        when (b.action) {
                            GestureAction.LAUNCH_APP ->
                                b.packageName?.let { pkg -> apps.firstOrNull { it.packageName == pkg }?.let(onLaunch) ?: onGesture(b) }
                            else -> runLocal(b)
                        }
                    },
                    onEditIconSwipe = { if (!refuseIfLayoutLocked(settings, activity)) swipeEditFor = it },
                    onRenameFolder = { item, name ->
                        if (refuseIfLayoutLocked(settings, activity)) return@WorkspacePage
                        settings.setWorkspace(WorkspacePages.renameFolder(items, item.itemId(), name))
                        editRev++
                    },
                    onRemove = { item ->
                        if (refuseIfLayoutLocked(settings, activity)) return@WorkspacePage
                        // Only one item is offered back at a time; an earlier widget lets its ids go now.
                        releaseWidgetIds(lastRemoved)
                        lastRemovedIndex = items.indexOfFirst { it.itemId() == item.itemId() }
                        settings.setWorkspace(WorkspacePages.removeItem(items, item.itemId()))
                        editRev++
                        lastDockRemoved = null
                        lastRemoved = item
                    },
                    onAddToStack = { item ->
                        if (refuseIfLayoutLocked(settings, activity)) return@WorkspacePage
                        stackTarget = item.itemId()
                        picker = true
                    },
                    onRemoveWidget = { item, widgetId ->
                        if (refuseIfLayoutLocked(settings, activity)) return@WorkspacePage
                        val (next, found) = com.victorious.launch.core.launcher.WidgetStacks.remove(items, item.itemId(), widgetId)
                        if (found) {
                            widgets.deleteId(widgetId)
                            settings.setWorkspace(next)
                            editRev++
                        }
                    },
                    folderTargets =
                        WorkspacePages.foldersWithout(items, "")
                            .filterNot { com.victorious.launch.core.launcher.FolderLock.isLocked(it, lockedFolders) },
                    onAddToFolder = { item, folderId ->
                        if (refuseIfLayoutLocked(settings, activity)) return@WorkspacePage
                        settings.setWorkspace(WorkspacePages.addToFolder(items, folderId, item.packageName))
                        editRev++
                    },
                    movesFor = { item ->
                        HomeMoves.available(items, item.itemId(), columns, look.homeRows).map { m ->
                            moveLabel(m) to {
                                if (!refuseIfLayoutLocked(settings, activity)) {
                                    settings.setWorkspace(
                                        com.victorious.launch.core.launcher.WidgetGrid.afterReorder(
                                            items,
                                            HomeMoves.move(items, item.itemId(), m, columns, look.homeRows),
                                            item.itemId(),
                                            columns,
                                        ),
                                    )
                                    editRev++
                                }
                            }
                        }
                    },
                    onResizeWidget = { item, w, h ->
                        if (!refuseIfLayoutLocked(settings, activity)) {
                            // Re-read: the dialog can resize twice before home redraws.
                            val now = settings.launcherPreferences().workspace
                            val grid = com.victorious.launch.core.launcher.WidgetGrid
                            if (grid.isPositioned(now, item.page)) {
                                // On a page placed by cells, a bigger widget must not cover a neighbour.
                                val cell = grid.layout(now, item.page, columns).firstOrNull { it.itemId() == item.itemId() }
                                if (cell != null) {
                                    settings.setWorkspace(
                                        grid.setRect(now, item.itemId(), cell.x, cell.y, w.coerceIn(1, columns), h.coerceAtLeast(1), columns, look.homeRows),
                                    )
                                }
                            } else {
                                settings.setWorkspace(com.victorious.launch.core.launcher.WidgetEdit.resize(now, item.itemId(), w, h, columns, look.homeRows))
                            }
                            editRev++
                        }
                    },
                    onMoveWidget = { item, targetId ->
                        if (!refuseIfLayoutLocked(settings, activity)) {
                            val now = settings.launcherPreferences().workspace
                            val next = com.victorious.launch.core.launcher.WidgetEdit.moveTo(now, item.itemId(), targetId)
                            if (next != now) {
                                settings.setWorkspace(next)
                                editRev++
                            }
                        }
                    },
                )
                }
                }
                            }
            }
            lastRemoved?.let { gone ->
                val name =
                    when (gone.kind) {
                        WorkspaceItem.KIND_FOLDER -> gone.title ?: "Folder"
                        WorkspaceItem.KIND_WIDGET -> "a widget"
                        else -> apps.firstOrNull { it.pinId == gone.packageName }?.label ?: gone.packageName
                    }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.tile)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Removed $name from home", color = colors.onBackground, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        settings.setWorkspace(
                            WorkspacePages.restoreItem(
                                settings.launcherPreferences().workspace,
                                gone,
                                columns,
                                look.homeRows,
                                index = lastRemovedIndex.takeIf { it >= 0 },
                                allowWidget = true,
                            ),
                        )
                        editRev++
                        lastRemoved = null
                    }) { Text("Undo", color = colors.primary) }
                }
            }
            if (lastRemoved == null) {
                lastDockRemoved?.let { (pkg, index) ->
                    val name = apps.firstOrNull { it.pinId == pkg }?.label ?: pkg
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.tile)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Removed $name from the dock", color = colors.onBackground, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = {
                            val dockNow = settings.launcherPreferences().dock
                            settings.setDock(DockEdit.restore(dockNow, pkg, index, look.clamped().dockCapacity))
                            editRev++
                            lastDockRemoved = null
                        }) { Text("Undo", color = colors.primary) }
                    }
                }
            }
            SpacePanelRow(settings, panels, onOpenSearch, onDeveloper)
            if (pagerState.currentPage == mainPagerPage) {
                com.victorious.launch.audio.MusicMiniPlayer()
            }
            if (look.homeSearchBar) {
                HomeSearchBar(
                    activity = activity,
                    settings = settings,
                    onSearch = onOpenSearch,
                    onVoice = onOpenVoice,
                    onNote = { android.widget.Toast.makeText(activity, it, android.widget.Toast.LENGTH_SHORT).show() },
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val onTrackpad = trackpadOn && pagerState.currentPage == trackpadPage
                val label =
                    if (onTrackpad) "Trackpad · swipe back for home"
                    else com.victorious.launch.core.launcher.PageOverview.pagerLabel(pagerState.currentPage, workspacePages)
                HomeChip(onClick = { showSpaces = true }, accent = colors.primary) {
                    Text(currentSpace, color = colors.onBackground, fontSize = 13.sp, maxLines = 1)
                    Icon(
                        Icons.Outlined.KeyboardArrowDown,
                        contentDescription = null,
                        tint = colors.muted,
                        modifier = Modifier.padding(start = 2.dp).size(16.dp),
                    )
                }
                PageDots(
                    count = pagerState.pageCount,
                    current = pagerState.currentPage,
                    leading = com.victorious.launch.core.launcher.PageOverview.LEADING_PAGES,
                    label = label,
                    modifier = Modifier.weight(1f),
                    onClick = { overviewOpen = true },
                    onLongClick = { showSpaces = true },
                )
                if (onTrackpad) {
                    HomeChip(onClick = { scope.launch { pagerState.animateScrollToPage(mainPagerPage) } }, accent = colors.primary) {
                        Text("Back to home", color = colors.primary, fontSize = 13.sp, maxLines = 1)
                    }
                }
                HomeChip(onClick = { fleetOpen = true }, accent = colors.secondary, description = "Fleet apps") {
                    Icon(Icons.Outlined.Hub, contentDescription = null, tint = colors.secondary, modifier = Modifier.size(16.dp))
                    Text("Fleet", color = colors.onBackground, fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(start = 6.dp))
                }
                Box {
                    var editMenu by remember { mutableStateOf(false) }
                    HomeChip(
                        onClick = { if (!refuseIfLayoutLocked(settings, activity)) editMenu = true },
                        accent = colors.primary,
                        description = "Edit home",
                        square = true,
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = null, tint = colors.onBackground, modifier = Modifier.size(18.dp))
                    }
                    FitDropdownMenu(expanded = editMenu, onDismissRequest = { editMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Add widget", color = colors.onBackground) },
                            leadingIcon = { Icon(Icons.Outlined.Widgets, contentDescription = null, tint = colors.primary) },
                            onClick = {
                                editMenu = false
                                picker = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Pages", color = colors.onBackground) },
                            leadingIcon = { Icon(Icons.Outlined.ViewCarousel, contentDescription = null, tint = colors.primary) },
                            onClick = {
                                editMenu = false
                                overviewOpen = true
                            },
                        )
                    }
                }
            }
            DockRow(
                settings = settings,
                look = look,
                apps = apps,
                catalog = catalog,
                iconPack = iconPack,
                onLaunch = onLaunch,
                onOpenDrawer = onOpenDrawer,
                widgets = widgets,
                dockWidgetId = dockWidgetId,
                onAddDockWidget = {
                    if (refuseIfLayoutLocked(settings, activity)) return@DockRow
                    dockTarget = true
                    picker = true
                },
                onRemoveDockWidget = {
                    if (refuseIfLayoutLocked(settings, activity)) return@DockRow
                    dockWidgetId?.let { widgets.deleteId(it) }
                    settings.setDockWidgetId(null)
                    dockWidgetId = null
                },
                rev = editRev,
                iconSwipes = iconSwipes,
                onIconSwipe = { b ->
                    when (b.action) {
                        GestureAction.LAUNCH_APP ->
                            b.packageName?.let { pkg -> apps.firstOrNull { it.packageName == pkg }?.let(onLaunch) ?: onGesture(b) }
                        else -> runLocal(b)
                    }
                },
                dockToggles = dockToggles,
                onEditIconSwipe = { if (!refuseIfLayoutLocked(settings, activity)) swipeEditFor = it },
                onEditDock = { next ->
                    if (!refuseIfLayoutLocked(settings, activity)) {
                        val before = settings.launcherPreferences().dock
                        settings.setDock(next)
                        editRev++
                        // A removal is offered back for a few seconds, like Remove on home.
                        val gone = before.firstOrNull { it !in next }
                        if (gone != null && next.size < before.size) {
                            releaseWidgetIds(lastRemoved)
                            lastRemoved = null
                            lastDockRemoved = gone to before.indexOf(gone)
                        }
                    }
                },
            )
        }
        val startPick: (android.appwidget.AppWidgetProviderInfo) -> Unit = { info ->
                picker = false
                val toDock = dockTarget
                val target = stackTarget
                pendingPageTarget = pageTarget
                pageTarget = false
                dockTarget = false
                stackTarget = null
                pendingDockTarget = toDock
                pendingStackTarget = target
                val id = widgets.allocateId()
                val allowed = widgets.manager.bindAppWidgetIdIfAllowed(id, info.provider)
                if (allowed) {
                    val configure = info.configure
                    if (configure != null) {
                        pendingWidgetId = id
                        bindWidget.launch(
                            Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
                                component = configure
                                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                            },
                        )
                    } else {
                        placePicked(id, toDock, target)
                        pendingDockTarget = false
                        pendingStackTarget = null
                    }
                } else {
                    pendingWidgetId = id
                    bindWidget.launch(
                        Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
                            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                            putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                        },
                    )
                }
        }
        // A widget asked for from Settings (for example GitHub's "Add to home") goes through the same steps.
        LaunchedEffect(com.victorious.launch.widgets.WidgetRequests.pending) {
            val wanted = com.victorious.launch.widgets.WidgetRequests.pending ?: return@LaunchedEffect
            com.victorious.launch.widgets.WidgetRequests.pending = null
            widgets.providers().firstOrNull { it.provider == wanted }?.let(startPick)
        }
        if (picker) {
            WidgetPicker(
                widgets = widgets,
                onClose = {
                    picker = false
                    dockTarget = false
                    stackTarget = null
                    pageTarget = false
                },
                onPick = { info -> startPick(info) },
            )
        }
        swipeEditFor?.let { target ->
            IconSwipeDialog(
                target = target,
                current = iconSwipes[target.packageName],
                apps = apps,
                onDismiss = { swipeEditFor = null },
                onSave = { binding ->
                    settings.setIconSwipe(target.packageName, binding)
                    swipeRev++
                    swipeEditFor = null
                },
            )
        }
        val folder = openFolder
        if (folder != null) {
            FolderSheet(
                folder = folder,
                apps = apps,
                hidden = hidden,
                catalog = catalog,
                iconPack = iconPack,
                iconPackPackage = settings.iconPackPackage(),
                iconStyle = iconStyle,
                onLaunch = onLaunch,
                onRemoveApp = { app ->
                    if (!refuseIfLayoutLocked(settings, activity)) {
                        val next = WorkspacePages.removeFromFolder(items, folder.itemId(), app.packageName)
                        settings.setWorkspace(next)
                        editRev++
                        // Keep the sheet in step; close it once the folder is gone or became an icon.
                        openFolder = next.firstOrNull { it.itemId() == folder.itemId() && it.kind == WorkspaceItem.KIND_FOLDER }
                    }
                },
                onMoveApp = { app, delta, shown ->
                    if (!refuseIfLayoutLocked(settings, activity)) {
                        val next = WorkspacePages.moveInFolder(items, folder.itemId(), app.packageName, delta, shown)
                        settings.setWorkspace(next)
                        editRev++
                        openFolder = next.firstOrNull { it.itemId() == folder.itemId() && it.kind == WorkspaceItem.KIND_FOLDER }
                    }
                },
                onClose = { openFolder = null },
            )
        }
    }
}

@Composable
private fun WorkspacePage(
    page: Int,
    columns: Int,
    look: HomeLayoutConfig,
    items: List<WorkspaceItem>,
    /** The whole workspace, for cell positions across a page. */
    allItems: List<WorkspaceItem> = items,
    editingWidget: String? = null,
    onEditingWidget: (String?) -> Unit = {},
    onMoveWidgetCell: (WorkspaceItem, Int, Int) -> Unit = { _, _, _ -> },
    onResizeWidgetRect: (WorkspaceItem, com.victorious.launch.core.launcher.WidgetGrid.Rect) -> Unit = { _, _ -> },
    apps: List<LaunchableApp>,
    hidden: Set<String>,
    catalog: AppCatalog,
    iconPack: IconPackManager,
    iconPackPackage: String?,
    iconStyle: FleetIconStyle,
    widgets: WidgetHostHolder,
    onLaunch: (LaunchableApp) -> Unit,
    onOpenFolder: (WorkspaceItem) -> Unit,
    onRemove: (WorkspaceItem) -> Unit,
    swipeFolders: Set<String> = emptySet(),
    onToggleSwipeFolder: (WorkspaceItem) -> Unit = {},
    onRenameFolder: (WorkspaceItem, String) -> Unit = { _, _ -> },
    lockedFolders: List<String> = emptyList(),
    onLaunchLocked: (WorkspaceItem, LaunchableApp) -> Unit = { _, app -> onLaunch(app) },
    onToggleFolderLock: (WorkspaceItem) -> Unit = {},
    iconSwipes: Map<String, GestureBinding> = emptyMap(),
    onIconSwipe: (GestureBinding) -> Unit = {},
    onEditIconSwipe: (LaunchableApp) -> Unit = {},
    onAddToStack: (WorkspaceItem) -> Unit = {},
    onRemoveWidget: (WorkspaceItem, Int) -> Unit = { _, _ -> },
    folderTargets: List<WorkspaceItem> = emptyList(),
    onAddToFolder: (WorkspaceItem, String) -> Unit = { _, _ -> },
    movesFor: (WorkspaceItem) -> List<Pair<String, () -> Unit>> = { emptyList() },
    onResizeWidget: (WorkspaceItem, Int, Int) -> Unit = { _, _, _ -> },
    /** Puts the widget where the other item (by its itemId) sits on this page. */
    onMoveWidget: (WorkspaceItem, String) -> Unit = { _, _ -> },
) {
    if (items.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                "Swipe up for the drawer. Long-press an app to pin it, or tap the widget button.",
                color = LocalFleetColors.current.muted,
                modifier = Modifier.padding(24.dp),
            )
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val rows = look.homeRows
    val rowH = ((maxHeight - 16.dp - 12.dp * (rows - 1)) / rows).coerceAtLeast(48.dp)
    val cellW = ((maxWidth - 16.dp - 12.dp * (columns - 1)) / columns).coerceAtLeast(24.dp)
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    // A widget dragged in edit mode lands where its centre was let go: on the item under that
    // point, or after the last item when it was let go past the end of the page.
    val dropWidget: (WorkspaceItem, androidx.compose.ui.geometry.Offset) -> Unit = { item, moved ->
        val infos = gridState.layoutInfo.visibleItemsInfo
        val me = infos.firstOrNull { it.key == item.itemId() }
        if (me != null) {
            val cx = me.offset.x + me.size.width / 2f + moved.x
            val cy = me.offset.y + me.size.height / 2f + moved.y
            val others = infos.filter { it.key != item.itemId() }
            val hit =
                others.firstOrNull {
                    cx >= it.offset.x && cx < it.offset.x + it.size.width && cy >= it.offset.y && cy < it.offset.y + it.size.height
                }
            val last = infos.maxByOrNull { it.index }
            val target =
                hit
                    ?: last?.takeIf { l ->
                        l.key != item.itemId() &&
                            (cy >= l.offset.y + l.size.height || (cy >= l.offset.y && cx >= l.offset.x + l.size.width))
                    }
            (target?.key as? String)?.let { onMoveWidget(item, it) }
        }
    }
    var editBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var pageCoords by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
    val positioned = com.victorious.launch.core.launcher.WidgetGrid.isPositioned(allItems, page)
    val laid = com.victorious.launch.core.launcher.WidgetGrid.layout(allItems, page, columns)
    val laidById = laid.associateBy { it.itemId() }
    val gridRows = com.victorious.launch.core.launcher.WidgetGrid.rowsUsed(laid, rows).coerceAtLeast(rows)
    val cellContent: @Composable (WorkspaceItem) -> Unit = { item ->
            when (item.kind) {
                WorkspaceItem.KIND_WIDGET -> {
                    WidgetSlot(
                        item = item,
                        widgets = widgets,
                        onAddToStack = onAddToStack,
                        onRemoveWidget = onRemoveWidget,
                        onRemoveSlot = onRemove,
                        columns = columns,
                        rows = rows,
                        cellWidth = cellW,
                        rowHeight = rowH,
                        moves = movesFor(item),
                        onResize = onResizeWidget,
                        onDrop = dropWidget,
                        editing = if (editingWidget == null) false else editingWidget == item.itemId(),
                        onEditingChange = { on ->
                            if (on) onEditingWidget(item.itemId())
                            else if (editingWidget == item.itemId()) onEditingWidget(null)
                        },
                        pageLayout = laid,
                        gridRows = gridRows,
                        cellX = laidById[item.itemId()]?.x ?: item.x,
                        cellY = laidById[item.itemId()]?.y ?: item.y,
                        onMoveCell = onMoveWidgetCell,
                        onResizeRect = onResizeWidgetRect,
                        onBounds = { coords ->
                            val parent = pageCoords
                            if (parent != null && parent.isAttached && coords.isAttached) {
                                editBounds = parent.localBoundingBoxOf(coords, clipBounds = false)
                            }
                        },
                    )
                }
                WorkspaceItem.KIND_FOLDER -> {
                    Box(Modifier.height(rowH), contentAlignment = Alignment.Center) {
                        val swipeMode = com.victorious.launch.core.launcher.SwipeFolders.key(item) in swipeFolders
                        val launchable: (String) -> Boolean = { pkg -> pkg !in hidden && apps.any { it.pinId == pkg } }
                        val coverPkg = if (swipeMode) com.victorious.launch.core.launcher.SwipeFolders.cover(item, launchable) else null
                        val folderLocked = com.victorious.launch.core.launcher.FolderLock.isLocked(item, lockedFolders)
                        // Up to four of its apps as small icons; a locked folder shows none, nor names.
                        val preview =
                            if (folderLocked) emptyList()
                            else item.children.filter(launchable).take(4).mapNotNull { pkg -> apps.firstOrNull { it.pinId == pkg } }
                        FolderCell(
                            item,
                            swipeMode = swipeMode,
                            locked = folderLocked,
                            onToggleLock = { onToggleFolderLock(item) },
                            preview = preview,
                            previewStyle = look.folderStyle,
                            shape = look.folderShape,
                            iconFor = { app -> rememberMiniIcon(app, catalog, iconPack, iconPackPackage, iconStyle) },
                            coverLabel = if (folderLocked) null else coverPkg?.let { pkg -> apps.firstOrNull { it.pinId == pkg }?.label },
                            onClick = {
                                when (val tap = com.victorious.launch.core.launcher.SwipeFolders.onTap(item, swipeMode, launchable)) {
                                    is com.victorious.launch.core.launcher.SwipeFolders.Tap.OpenApp -> {
                                        val app = apps.firstOrNull { it.pinId == tap.packageName }
                                        when {
                                            app == null -> onOpenFolder(item)
                                            folderLocked -> onLaunchLocked(item, app)
                                            else -> onLaunch(app)
                                        }
                                    }
                                    com.victorious.launch.core.launcher.SwipeFolders.Tap.OpenFolder -> onOpenFolder(item)
                                }
                            },
                            onSwipeUp = { onOpenFolder(item) },
                            onToggleSwipe = { onToggleSwipeFolder(item) },
                            onRename = { name -> onRenameFolder(item, name) },
                            onRemove = { onRemove(item) },
                            moves = movesFor(item),
                        )
                    }
                }
                else -> {
                    val app = apps.firstOrNull { it.pinId == item.packageName && it.pinId !in hidden }
                    if (app != null) {
                        Box(Modifier.height(rowH), contentAlignment = Alignment.Center) {
                            AppCell(
                                app = app,
                                catalog = catalog,
                                iconPack = iconPack,
                                iconPackPackage = iconPackPackage,
                                iconStyle = iconStyle,
                                onClick = { onLaunch(app) },
                                onLong = { },
                                onRemove = { onRemove(item) },
                                iconScalePct = look.iconScalePct,
                                showLabel = look.showLabels,
                                labelSp = look.labelSizeSp,
                                extraMenu =
                                    buildList {
                                        add(
                                            (if (iconSwipes[app.packageName] != null) "Swipe-up action: change…" else "Swipe-up action…") to {
                                                onEditIconSwipe(app)
                                            },
                                        )
                                        // Move this icon into a folder already on home (unlocked ones only).
                                        folderTargets
                                            .filter { app.packageName !in it.children }
                                            .take(MAX_HOME_FOLDER_TARGETS)
                                            .forEach { f ->
                                                add(
                                                    "Move to ${f.title?.takeIf { t -> t.isNotBlank() } ?: "Folder"}" to {
                                                        onAddToFolder(item, f.folderId.orEmpty())
                                                    },
                                                )
                                            }
                                        addAll(movesFor(item))
                                    },
                                onSwipeUp = iconSwipes[app.packageName]?.let { b -> { onIconSwipe(b) } },
                            )
                        }
                    }
                }
            }
    }
    if (!positioned) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            modifier =
                Modifier.fillMaxSize().onGloballyPositioned { pageCoords = it }.pointerInput(editingWidget) {
                    if (editingWidget == null) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        val start = down.position
                        var moved = false
                        while (true) {
                            val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                            if (event.changes.any { (it.position - start).getDistance() > viewConfiguration.touchSlop }) moved = true
                            if (event.changes.all { !it.pressed }) break
                        }
                        val bounds = editBounds
                        if (!moved && (bounds == null || !bounds.contains(start))) onEditingWidget(null)
                    }
                },
            contentPadding = PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(
                items,
                key = { it.itemId() },
                span = { item ->
                    if (item.kind == WorkspaceItem.KIND_WIDGET) {
                        GridItemSpan(item.spanX.coerceIn(1, columns))
                    } else {
                        GridItemSpan(1)
                    }
                },
            ) { item -> cellContent(item) }
        }
    } else {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val stepX = cellW + HOME_CELL_GAP
        val stepY = rowH + HOME_CELL_GAP
        Box(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .onGloballyPositioned { pageCoords = it }
                .pointerInput(editingWidget) {
                    if (editingWidget == null) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        val start = down.position
                        var moved = false
                        while (true) {
                            val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                            if (event.changes.any { (it.position - start).getDistance() > viewConfiguration.touchSlop }) moved = true
                            if (event.changes.all { !it.pressed }) break
                        }
                        val bounds = editBounds
                        if (!moved && (bounds == null || !bounds.contains(start))) onEditingWidget(null)
                    }
                },
        ) {
            Box(Modifier.fillMaxWidth().height(8.dp + (rowH * gridRows + HOME_CELL_GAP * (gridRows - 1)) + 8.dp))
            laid.forEach { cell ->
                val item = items.firstOrNull { it.itemId() == cell.itemId() } ?: cell
                val sx = com.victorious.launch.core.launcher.WidgetGrid.spanXOf(cell, columns)
                val sy = com.victorious.launch.core.launcher.WidgetGrid.spanYOf(cell)
                val w = cellW * sx + HOME_CELL_GAP * (sx - 1)
                val h = if (item.kind == WorkspaceItem.KIND_WIDGET) widgetHeight(sy, rowH, rows) else rowH
                Box(
                    Modifier
                        .offset(x = 8.dp + stepX * cell.x, y = 8.dp + stepY * cell.y)
                        .size(w, h),
                ) { cellContent(item) }
            }
        }
    }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderCell(
    item: WorkspaceItem,
    swipeMode: Boolean,
    locked: Boolean,
    onToggleLock: () -> Unit,
    preview: List<LaunchableApp> = emptyList(),
    previewStyle: com.victorious.launch.core.launcher.FolderStyle = com.victorious.launch.core.launcher.FolderStyle.DEFAULT,
    shape: com.victorious.launch.core.launcher.FolderShape = com.victorious.launch.core.launcher.FolderShape.DEFAULT,
    iconFor: @Composable (LaunchableApp) -> androidx.compose.ui.graphics.ImageBitmap? = { null },
    coverLabel: String?,
    onClick: () -> Unit,
    onSwipeUp: () -> Unit,
    onToggleSwipe: () -> Unit,
    onRename: (String) -> Unit,
    onRemove: () -> Unit,
    moves: List<Pair<String, () -> Unit>> = emptyList(),
) {
    val colors = LocalFleetColors.current
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<String?>(null) }
    renaming?.let { draft ->
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename folder") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { renaming = it.take(WorkspacePages.MAX_FOLDER_TITLE) },
                    singleLine = true,
                    label = { Text("Name") },
                )
            },
            confirmButton = {
                TextButton(
                    enabled = draft.isNotBlank(),
                    onClick = {
                        onRename(draft)
                        renaming = null
                    },
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }
    val folderShape =
        when (shape) {
            com.victorious.launch.core.launcher.FolderShape.CIRCLE -> androidx.compose.foundation.shape.CircleShape
            else -> RoundedCornerShape(16.dp)
        }
    Surface(
        shape = folderShape,
        color = if (shape == com.victorious.launch.core.launcher.FolderShape.NONE) androidx.compose.ui.graphics.Color.Transparent else colors.tile,
        modifier =
            Modifier
                .padding(6.dp)
                .clip(folderShape)
                .then(if (swipeMode) Modifier.iconSwipeUp(onSwipeUp) else Modifier)
                .combinedClickable(
                    onClickLabel = if (swipeMode && coverLabel != null) "Open $coverLabel" else "Open folder",
                    onLongClickLabel = "Folder options",
                    onClick = onClick,
                    onLongClick = { menu = true },
                ),
    ) {
        Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (preview.isNotEmpty()) {
                // The folder's first apps, laid out by Dock & icons → Folder preview.
                val box = 40.dp
                val slots = com.victorious.launch.core.launcher.FolderPreviews.slots(previewStyle, preview.size)
                val order =
                    if (previewStyle == com.victorious.launch.core.launcher.FolderStyle.STACK) preview.reversed() else preview
                Box(Modifier.padding(bottom = 4.dp).size(box)) {
                    order.zip(slots).forEach { (app, slot) ->
                        val bmp = iconFor(app)
                        val side = box * slot.size
                        val m =
                            Modifier
                                .offset(x = box * slot.x, y = box * slot.y)
                                .size(side)
                                .padding(1.dp)
                                .graphicsLayer { rotationZ = slot.rotation }
                                .clip(RoundedCornerShape(5.dp))
                        if (bmp != null) {
                            androidx.compose.foundation.Image(bitmap = bmp, contentDescription = null, modifier = m)
                        } else {
                            Box(m)
                        }
                    }
                }
            }
            Text(item.title ?: "Folder", color = colors.primary, fontSize = 12.sp)
            if (locked) Text("Locked", color = colors.muted, fontSize = 10.sp)
            if (swipeMode && coverLabel != null) {
                Text("Tap: $coverLabel", color = colors.muted, fontSize = 10.sp, maxLines = 1)
                Text("↑ ${item.children.size} apps", color = colors.muted, fontSize = 10.sp)
            } else {
                Text("${item.children.size} apps", color = colors.muted, fontSize = 10.sp)
            }
        }
        // Remove lives in the long-press menu like it does for app icons. As a button on the
        // folder itself, a slightly low tap removed the whole folder at once.
        FitDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text(if (swipeMode) "Tap opens the folder" else "Tap opens first app, swipe up opens folder") },
                onClick = {
                    menu = false
                    onToggleSwipe()
                },
            )
            DropdownMenuItem(
                text = { Text(if (locked) "Unlock folder" else "Lock folder (asks for fingerprint or PIN)") },
                onClick = {
                    menu = false
                    onToggleLock()
                },
            )
            DropdownMenuItem(
                text = { Text("Rename folder") },
                onClick = {
                    menu = false
                    renaming = item.title ?: "Folder"
                },
            )
            moves.forEach { (label, action) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        menu = false
                        action()
                    },
                )
            }
            DropdownMenuItem(
                text = { Text("Remove folder from home", color = colors.secondary) },
                onClick = {
                    menu = false
                    onRemove()
                },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DockRow(
    settings: AppSettings,
    look: HomeLayoutConfig,
    apps: List<LaunchableApp>,
    catalog: AppCatalog,
    iconPack: IconPackManager,
    onLaunch: (LaunchableApp) -> Unit,
    onOpenDrawer: () -> Unit,
    widgets: WidgetHostHolder? = null,
    dockWidgetId: Int? = null,
    onAddDockWidget: () -> Unit = {},
    onRemoveDockWidget: () -> Unit = {},
    rev: Int = 0,
    onEditDock: (List<String>) -> Unit = {},
    iconSwipes: Map<String, GestureBinding> = emptyMap(),
    onIconSwipe: (GestureBinding) -> Unit = {},
    onEditIconSwipe: (LaunchableApp) -> Unit = {},
    /** "Show or hide the dock" gesture presses. */
    dockToggles: kotlinx.coroutines.flow.Flow<Unit> = kotlinx.coroutines.flow.emptyFlow(),
) {
    val colors = LocalFleetColors.current
    var dockMenu by remember { mutableStateOf(false) }
    // Read again whenever rev changes (settings writes aren't observable).
    val stored = settings.launcherPreferences().also { rev }
    val hidden = stored.hiddenPackages.toSet()
    val dock =
        stored.dock.mapNotNull { pkg ->
            apps.firstOrNull { it.pinId == pkg && pkg !in hidden }
        }
    val clampedLook = look.clamped()
    val shownPkgs = dock.map { it.pinId }.toSet()
    val dockPages = clampedLook.dockPagesOf(dock.map { it.pinId })
    val dockPagerState = rememberPagerState(pageCount = { clampedLook.dockPages })
    val dockScope = rememberCoroutineScope()
    LaunchedEffect(clampedLook.dockPages) {
        if (dockPagerState.currentPage >= clampedLook.dockPages) {
            dockPagerState.scrollToPage((clampedLook.dockPages - 1).coerceAtLeast(0))
        }
    }
    var revealed by remember(clampedLook.dockSwipeUp) { mutableStateOf(!clampedLook.dockSwipeUp) }
    LaunchedEffect(dockToggles) { dockToggles.collect { revealed = !revealed } }
    Column(Modifier.fillMaxWidth()) {
        // The handle also shows while a gesture has hidden an always-shown dock, so it can come back.
        if (look.dockSwipeUp || !revealed) {
            // Handle: swipe up to reveal the dock, down to hide it. Consumes its own drags
            // so the home gesture detector does not also open the drawer.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures { change, dy ->
                            change.consume()
                            if (dy < -6f) revealed = true
                            if (dy > 6f) revealed = false
                        }
                    }
                    .clickable { revealed = !revealed },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.width(40.dp).height(4.dp).clip(RoundedCornerShape(2.dp))
                        .background(colors.muted.copy(alpha = 0.6f)),
                )
            }
        }
        AnimatedVisibility(visible = revealed, enter = expandVertically(), exit = shrinkVertically()) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                shape = RoundedCornerShape(look.dockRadiusDp.dp),
                color =
                    if (look.dockBackground) colors.tile.copy(alpha = colors.tile.alpha * look.dockOpacityPct / 100f)
                    else androidx.compose.ui.graphics.Color.Transparent,
            ) {
                Column(
                    Modifier
                        .combinedClickable(onClick = {}, onLongClick = { dockMenu = true })
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                ) {
                    FitDropdownMenu(expanded = dockMenu, onDismissRequest = { dockMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(if (dockWidgetId == null) "Add a widget to the dock" else "Replace the dock widget") },
                            onClick = {
                                dockMenu = false
                                onAddDockWidget()
                            },
                        )
                        if (dockWidgetId != null) {
                            DropdownMenuItem(
                                text = { Text("Remove the dock widget") },
                                onClick = {
                                    dockMenu = false
                                    onRemoveDockWidget()
                                },
                            )
                        }
                    }
                    val info = if (widgets != null && dockWidgetId != null) widgets.manager.getAppWidgetInfo(dockWidgetId) else null
                    if (widgets != null && dockWidgetId != null && info != null) {
                        AndroidView(
                            factory = { ctx -> widgets.host.createView(ctx, dockWidgetId, info) },
                            modifier = Modifier.fillMaxWidth().height(clampedLook.dockWidgetDp.dp).padding(bottom = 6.dp),
                        )
                    }
                    val showDrawerBtn = GestureMap.showDockDrawerButton(dock.size, settings.gestureBindings())
                    val minRowHeightDp = (clampedLook.iconDp(44) + if (clampedLook.dockLabelsShown) 28 else 14).coerceAtLeast(56)
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val availWidthDp = maxWidth.value.toInt().coerceAtLeast(1)
                        HorizontalPager(
                            state = dockPagerState,
                            userScrollEnabled = clampedLook.dockPages > 1,
                            modifier = Modifier.fillMaxWidth(),
                        ) { pageIdx ->
                            val pageRows = dockPages.getOrElse(pageIdx) { emptyList() }
                            val showDrawerOnPage = pageIdx == 0 && showDrawerBtn
                            if (pageRows.isEmpty() && !showDrawerOnPage) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = (minRowHeightDp * clampedLook.dockRows).dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "Dock page ${pageIdx + 1} · Pin apps from drawer",
                                        color = colors.muted,
                                        fontSize = 12.sp,
                                    )
                                }
                            } else {
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = (minRowHeightDp * clampedLook.dockRows).dp),
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    val shown = if (pageRows.isEmpty()) listOf(emptyList()) else pageRows
                                    shown.forEachIndexed { index, rowPkgs ->
                                        val includeDrawer = showDrawerOnPage && index == shown.lastIndex
                                        val slotCount = maxOf(clampedLook.dockIcons, rowPkgs.size + if (includeDrawer) 1 else 0)
                                        val maxIconDp = clampedLook.dockIconMaxDp(availWidthDp, slotCount, cellHorizontalPaddingDp = 2)
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            rowPkgs.forEach { pkg ->
                                                val app = dock.first { it.pinId == pkg }
                                                AppCell(
                                                    app = app,
                                                    catalog = catalog,
                                                    iconPack = iconPack,
                                                    iconPackPackage = settings.iconPackPackage(),
                                                    iconStyle = settings.iconStyle(),
                                                    compact = true,
                                                    onClick = { onLaunch(app) },
                                                    onLong = { },
                                                    onRemove = { onEditDock(DockEdit.remove(stored.dock, pkg)) },
                                                    onSwipeUp = iconSwipes[pkg]?.let { b -> { onIconSwipe(b) } },
                                                    extraMenu =
                                                        buildList {
                                                            add(
                                                                (if (iconSwipes[pkg] != null) "Swipe-up action: change…" else "Swipe-up action…") to {
                                                                    onEditIconSwipe(app)
                                                                },
                                                            )
                                                            if (DockEdit.canMove(stored.dock, pkg, -1, shownPkgs)) {
                                                                add("Move left" to { onEditDock(DockEdit.move(stored.dock, pkg, -1, shownPkgs)) })
                                                            }
                                                            if (DockEdit.canMove(stored.dock, pkg, 1, shownPkgs)) {
                                                                add("Move right" to { onEditDock(DockEdit.move(stored.dock, pkg, 1, shownPkgs)) })
                                                            }
                                                        },
                                                    iconScalePct = clampedLook.iconScalePct,
                                                    showLabel = clampedLook.dockLabelsShown,
                                                    labelSp = clampedLook.labelSizeSp,
                                                    modifier = Modifier.weight(1f),
                                                    maxIconDp = maxIconDp,
                                                )
                                            }
                                            if (includeDrawer) {
                                                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                                    IconButton(onClick = onOpenDrawer) {
                                                        Icon(Icons.Outlined.Apps, contentDescription = "App drawer", tint = colors.primary)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (clampedLook.dockPages > 1) {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            repeat(clampedLook.dockPages) { idx ->
                                val active = dockPagerState.currentPage == idx
                                Box(
                                    Modifier
                                        .width(if (active) 14.dp else 6.dp)
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(if (active) colors.primary else colors.muted.copy(alpha = 0.45f))
                                        .clickable(onClickLabel = "Dock page ${idx + 1}") {
                                            dockScope.launch { dockPagerState.animateScrollToPage(idx) }
                                        },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetPicker(
    widgets: WidgetHostHolder,
    onClose: () -> Unit,
    onPick: (android.appwidget.AppWidgetProviderInfo) -> Unit,
) {
    val colors = LocalFleetColors.current
    // VictorLaunch's own widgets (fleet, device, GitHub) first, then the rest by app.
    val providers =
        remember {
            widgets.providers().sortedWith(
                compareBy<android.appwidget.AppWidgetProviderInfo>({ if (it.provider.packageName == "com.victorious.launch") 0 else 1 }, { it.provider.packageName }),
            )
        }
    Surface(Modifier.fillMaxSize().padding(24.dp), color = colors.tile, shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Widgets", color = colors.primary, modifier = Modifier.weight(1f))
                TextButton(onClick = onClose) { Text("Close", color = colors.secondary) }
            }
            Text(
                "VictorLaunch widgets are listed first. Android may ask once to allow a widget.",
                color = colors.muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            androidx.compose.foundation.lazy.LazyColumn(modifier = Modifier.weight(1f)) {
                items(providers.size) { index ->
                    val info = providers[index]
                    val label = info.loadLabel(widgets.packageManager).toString().ifBlank { info.provider.flattenToShortString() }
                    TextButton(onClick = { onPick(info) }) {
                        Text(label, color = colors.primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderSheet(
    folder: WorkspaceItem,
    apps: List<LaunchableApp>,
    hidden: Set<String> = emptySet(),
    catalog: AppCatalog,
    iconPack: IconPackManager,
    iconPackPackage: String?,
    iconStyle: FleetIconStyle = FleetIconStyle.SYSTEM,
    onLaunch: (LaunchableApp) -> Unit,
    onRemoveApp: (LaunchableApp) -> Unit = {},
    onMoveApp: (LaunchableApp, Int, Set<String>) -> Unit = { _, _, _ -> },
    onClose: () -> Unit,
) {
    val colors = LocalFleetColors.current
    Surface(Modifier.fillMaxSize().padding(32.dp), color = colors.tile, shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(folder.title ?: "Folder", color = colors.secondary, modifier = Modifier.weight(1f))
                TextButton(onClick = onClose) { Text("Close", color = colors.primary) }
            }
            // Hidden apps stay out of folders too, as they do everywhere else on home.
            val children = folder.children.filterNot { it in hidden }.mapNotNull { pkg -> apps.firstOrNull { it.pinId == pkg } }
            LazyVerticalGrid(columns = GridCells.Fixed(4), modifier = Modifier.weight(1f)) {
                items(children, key = { it.component }) { app ->
                    AppCell(
                        app = app,
                        catalog = catalog,
                        iconPack = iconPack,
                        iconPackPackage = iconPackPackage,
                        iconStyle = iconStyle,
                        onClick = { onLaunch(app) },
                        onLong = { },
                        onRemove = { onRemoveApp(app) },
                        extraMenu =
                            run {
                                val shown = children.map { it.pinId }.toSet()
                                val i = children.indexOf(app)
                                buildList {
                                    if (i > 0) add("Move left" to { onMoveApp(app, -1, shown) })
                                    if (i in 0 until children.lastIndex) add("Move right" to { onMoveApp(app, 1, shown) })
                                }
                            },
                    )
                }
            }
        }
    }
}

/** A small themed icon for folder previews, loaded once per app and icon settings. */
@Composable
private fun rememberMiniIcon(
    app: LaunchableApp,
    catalog: AppCatalog,
    iconPack: IconPackManager,
    iconPackPackage: String?,
    iconStyle: FleetIconStyle,
): androidx.compose.ui.graphics.ImageBitmap? {
    val tint = LocalFleetColors.current.primary
    return remember(app.component, iconPackPackage, iconStyle, tint) {
        try {
            val raw = iconPack.loadComponentIcon(iconPackPackage, app.component) ?: catalog.loadIcon(app)
            raw?.toThemedImageBitmap(iconStyle, tint.toArgb())
        } catch (_: Exception) {
            null
        }
    }
}

/** How long Undo stays offered after removing an app or folder from home. */
const val UNDO_WINDOW_MS = 6_000L

/** Pager index of the first home page (the Fleet dashboard is a button on home now). */
const val MAIN_HOME_PAGE = com.victorious.launch.core.launcher.PageOverview.LEADING_PAGES

/** Shown when an edit is refused because the home layout is locked. */
const val LAYOUT_LOCKED_NOTE = "Home layout is locked. Unlock it in Settings > Dock & icons."

/** True when the home layout is locked; also tells the user why nothing happened. */
fun refuseIfLayoutLocked(settings: AppSettings, context: android.content.Context): Boolean {
    if (!settings.homeLayout().layoutLocked) return false
    android.widget.Toast.makeText(context, LAYOUT_LOCKED_NOTE, android.widget.Toast.LENGTH_SHORT).show()
    return true
}

/**
 * Adds apps installed since the last check to home when "Add new apps to home" is on and the
 * layout isn't locked. Returns true when the workspace changed.
 */
fun autoPlaceNewApps(settings: AppSettings, apps: List<LaunchableApp>): Boolean {
    if (!settings.isAutoAddNewApps()) return false
    val prefs = settings.launcherPreferences()
    val placed =
        buildSet {
            addAll(prefs.dock)
            prefs.workspace.forEach { item ->
                if (item.kind == WorkspaceItem.KIND_APP) add(item.packageName)
                addAll(item.children)
            }
        }
    val plan =
        com.victorious.launch.core.launcher.NewAppPlacement.plan(
            installs = apps.filterNot { it.isWorkProfile }.map { it.packageName to it.firstInstallMs },
            watermarkMs = settings.autoAddWatermarkMs(),
            placed = placed,
            hidden = prefs.hiddenPackages.toSet(),
        )
    // A locked layout skips the icons but still moves the watermark, so unlocking later doesn't
    // drop a pile of old installs on home.
    val toPin = if (settings.homeLayout().layoutLocked) emptyList() else plan.toPin
    var workspace = prefs.workspace
    toPin.forEach { pkg ->
        workspace = WorkspacePages.pinApp(workspace, pkg, prefs.gridColumns, settings.homeLayout().homeRows)
    }
    if (plan.watermarkMs != settings.autoAddWatermarkMs()) settings.setAutoAddWatermarkMs(plan.watermarkMs)
    if (workspace == prefs.workspace) return false
    settings.setWorkspace(workspace)
    return true
}

/**
 * Pins [app] to the dock. [installed] is every app the dock could show; hidden or uninstalled
 * entries make room first when the dock is full. Returns the package of a shown app that had to
 * leave the dock to make room, or null.
 */
fun pinToDock(settings: AppSettings, app: LaunchableApp, installed: Collection<String>): String? {
    val prefs = settings.launcherPreferences()
    val shown = installed.toSet() - prefs.hiddenPackages.toSet()
    val result = DockEdit.pin(prefs.dock, app.pinId, settings.homeLayout().clamped().dockCapacity, shown)
    if (result.dock != prefs.dock) settings.setDock(result.dock)
    return result.movedOut
}

fun pinToWorkspace(settings: AppSettings, app: LaunchableApp) {
    settings.setWorkspace(
        WorkspacePages.pinApp(
            settings.launcherPreferences().workspace,
            app.pinId,
            settings.launcherPreferences().gridColumns,
            settings.homeLayout().homeRows,
        ),
    )
}

/**
 * New home folder holding just [app] (its home icon moves inside if it had one). It used to pull
 * the first app on home in as the second member, which moved an unrelated app without asking.
 * Add more apps from their drawer menu (Add to …).
 */
fun createFolderFromApp(settings: AppSettings, app: LaunchableApp) {
    val workspace = settings.launcherPreferences().workspace
    settings.setWorkspace(
        WorkspacePages.createFolder(
            workspace,
            app.pinId,
            app.pinId,
            UUID.randomUUID().toString(),
            WorkspacePages.nextFolderTitle(workspace),
            settings.launcherPreferences().gridColumns,
        ),
    )
}

private fun placeWidget(settings: AppSettings, widgetId: Int, stackTarget: String? = null) {
    val workspace = settings.launcherPreferences().workspace
    if (stackTarget != null) {
        val target = workspace.firstOrNull { it.itemId() == stackTarget }
        if (target != null && com.victorious.launch.core.launcher.WidgetStacks.canAdd(target)) {
            settings.setWorkspace(com.victorious.launch.core.launcher.WidgetStacks.add(workspace, stackTarget, widgetId))
            return
        }
    }
    val (page, x, y) = WorkspacePages.nextEmptySlot(workspace, settings.launcherPreferences().gridColumns, settings.homeLayout().homeRows)
    settings.setWorkspace(
        workspace +
            WorkspaceItem(
                packageName = "",
                x = x,
                y = y,
                kind = WorkspaceItem.KIND_WIDGET,
                page = page,
                widgetId = widgetId,
                spanX = 2,
                spanY = 2,
            ),
    )
}

/** At most this many folders are offered as "Move to …" in a home icon's menu. */
private const val MAX_HOME_FOLDER_TARGETS = 6

private fun moveLabel(m: HomeMoves.Move): String =
    when (m) {
        HomeMoves.Move.LEFT -> "Move left"
        HomeMoves.Move.RIGHT -> "Move right"
        HomeMoves.Move.PREV_PAGE -> "Move to previous page"
        HomeMoves.Move.NEXT_PAGE -> "Move to next page"
    }

/**
 * Page overview: every home page as a row, with Go, move up or down, Make main, Delete (empty
 * pages only, with Undo while the dialog is open) and Add page. Edits save straight away.
 */
@Composable
private fun PageOverviewDialog(
    state: com.victorious.launch.core.launcher.PageOverview.State,
    currentHomePage: Int,
    onSave: (com.victorious.launch.core.launcher.PageOverview.State) -> Unit,
    onGo: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalFleetColors.current
    // The last delete, offered back: the page number and the main page before it.
    var undo by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pages") },
        text = {
            androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 460.dp)) {
                items(state.pageCount) { page ->
                    val count = state.items.count { it.page == page }
                    val main = page == state.mainPage
                    Column(Modifier.padding(vertical = 4.dp)) {
                        Text(
                            buildString {
                                append("Home page ${page + 1}")
                                if (main) append(" · main")
                                if (page == currentHomePage) append(" · here")
                            },
                            color = colors.primary,
                            fontSize = 14.sp,
                        )
                        Text(if (count == 0) "Empty" else "$count items", color = colors.muted, fontSize = 12.sp)
                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                            TextButton(onClick = { onGo(page) }) { Text("Go") }
                            TextButton(
                                enabled = page > 0,
                                onClick = {
                                    undo = null
                                    onSave(com.victorious.launch.core.launcher.PageOverview.swap(state, page, page - 1))
                                },
                            ) { Text("Move up") }
                            TextButton(
                                enabled = page < state.pageCount - 1,
                                onClick = {
                                    undo = null
                                    onSave(com.victorious.launch.core.launcher.PageOverview.swap(state, page, page + 1))
                                },
                            ) { Text("Move down") }
                            TextButton(enabled = !main, onClick = { onSave(com.victorious.launch.core.launcher.PageOverview.setMain(state, page)) }) {
                                Text("Make main")
                            }
                            val after = com.victorious.launch.core.launcher.PageOverview.deleteEmpty(state, page)
                            TextButton(
                                enabled = after != null,
                                onClick = {
                                    if (after != null) {
                                        undo = page to state.mainPage
                                        onSave(after)
                                    }
                                },
                            ) { Text("Delete") }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row {
                undo?.let { (page, main) ->
                    TextButton(onClick = {
                        onSave(com.victorious.launch.core.launcher.PageOverview.restoreEmpty(state, page, main))
                        undo = null
                    }) { Text("Undo delete") }
                }
                TextButton(
                    enabled = com.victorious.launch.core.launcher.PageOverview.canAdd(state),
                    onClick = {
                        undo = null
                        onSave(com.victorious.launch.core.launcher.PageOverview.add(state))
                    },
                ) { Text("Add page") }
                TextButton(onClick = onDismiss) { Text("Done") }
            }
        },
    )
}


/** A pill above the dock in the Settings card style: solid dark fill, thin accent edge, 40dp tall. */
@Composable
private fun HomeChip(
    onClick: () -> Unit,
    accent: androidx.compose.ui.graphics.Color,
    description: String? = null,
    square: Boolean = false,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val colors = LocalFleetColors.current
    androidx.compose.material3.Surface(
        onClick = onClick,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
        color = colors.surface.copy(alpha = 0.92f),
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.32f)),
        modifier =
            Modifier.height(40.dp)
                .let { if (square) it.size(40.dp) else it }
                .let { m -> if (description != null) m.semantics { contentDescription = description } else m },
    ) {
        Row(
            Modifier.padding(horizontal = if (square) 0.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            content = content,
        )
    }
}

/**
 * One dot per page: the widget page is a hollow dot, the page you're on a wide bar. Tap for the
 * page overview, long-press to switch Space. TalkBack reads the same words the old label showed.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun PageDots(
    count: Int,
    current: Int,
    leading: Int,
    label: String,
    modifier: Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val colors = LocalFleetColors.current
    // Too many pages for dots: fall back to the short label.
    if (count > 9) {
        Text(
            label,
            color = colors.onBackground,
            fontSize = 12.sp,
            maxLines = 1,
            modifier = modifier.combinedClickable(onClickLabel = "Open page overview", onClick = onClick, onLongClickLabel = "Switch Space", onLongClick = onLongClick),
        )
        return
    }
    Row(
        modifier
            .height(40.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
            .combinedClickable(onClickLabel = "Open page overview", onClick = onClick, onLongClickLabel = "Switch Space", onLongClick = onLongClick)
            .semantics(mergeDescendants = true) { contentDescription = label },
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { i ->
            val on = i == current
            val shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp)
            Box(
                Modifier.height(8.dp)
                    .width(if (on) 20.dp else 8.dp)
                    .clip(shape)
                    .let {
                        when {
                            on -> it.background(colors.primary)
                            i < leading -> it.border(1.5.dp, colors.onBackground.copy(alpha = 0.8f), shape)
                            else -> it.background(colors.onBackground.copy(alpha = 0.45f))
                        }
                    },
            )
        }
    }
}
