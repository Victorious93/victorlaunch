package com.victorious.launch.launcher

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Dock
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shop
import androidx.compose.material.icons.filled.VerticalSplit
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.toArgb
import com.victorious.launch.core.fleet.FleetActionKind
import com.victorious.launch.core.fleet.FleetPublicActions
import com.victorious.launch.fleet.FleetToggleResolver
import com.victorious.launch.core.theme.FleetIconStyle
import com.victorious.launch.theme.LocalFleetColors
import com.victorious.launch.notify.LocalNotificationBadges
import com.victorious.launch.core.notify.NotificationBadges
import com.victorious.launch.ui.FitDropdownMenu

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppCell(
    app: LaunchableApp,
    catalog: AppCatalog,
    iconPack: IconPackManager,
    iconPackPackage: String?,
    iconStyle: FleetIconStyle = FleetIconStyle.SYSTEM,
    compact: Boolean = false,
    onClick: () -> Unit,
    onLong: () -> Unit,
    onDock: (() -> Unit)? = null,
    onFolder: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
    extraMenu: List<Pair<String, () -> Unit>> = emptyList(),
    iconScalePct: Int = 100,
    showLabel: Boolean = true,
    labelSp: Int = 11,
    /** Swipe-up action for this icon (home workspace). Null: the icon ignores swipes. */
    onSwipeUp: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    /** Optional upper bound on outer icon diameter in dp (used by the dock to fit 5–7 icons without clipping). */
    maxIconDp: Int? = null,
) {
    val scaledOuterDp = ((if (compact) 44 else 52) * iconScalePct + 50) / 100
    val outerDp = maxIconDp?.let { minOf(scaledOuterDp, it) } ?: scaledOuterDp
    val scaledInnerDp = ((if (compact) 40 else 48) * iconScalePct + 50) / 100
    val innerDp = minOf(scaledInnerDp, (outerDp - 4).coerceAtLeast(16))
    val colors = LocalFleetColors.current
    val badge = LocalNotificationBadges.current[app.packageName]
    val override = LocalIconOverrides.current[app.packageName]
    val iconShape = LocalIconShape.current
    val label = override?.label ?: app.label
    val image =
        remember(app.component, iconPackPackage, iconStyle, colors.primary, override) {
            // A per-app icon the user picked is shown as drawn, without the global tint.
            val picked =
                if (override?.hasIcon == true) iconPack.loadDrawable(override.packPackage!!, override.drawable!!) else null
            if (picked != null) {
                picked.toThemedImageBitmap(FleetIconStyle.SYSTEM, colors.primary.toArgb())
            } else {
                val packed = iconPack.loadComponentIcon(iconPackPackage, app.component)
                val raw = packed ?: catalog.loadIcon(app)
                raw?.toThemedImageBitmap(iconStyle, colors.primary.toArgb())
            }
        }
    var editIcon by remember { mutableStateOf(false) }
    if (editIcon) {
        IconEditDialog(app = app, current = override, iconPack = iconPack, onDismiss = { editIcon = false })
    }
    var menu by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    // A locked app (Settings > Lockdown) only opens after biometrics, so its menu shows no
    // shortcuts, fleet actions or notification text that would reach into it without the prompt.
    val locked = remember(menu, app.packageName) { menu && isLockedApp(app.packageName) }
    // Loaded only when the menu opens, so scrolling the drawer stays cheap.
    val shortcuts = remember(menu, app.component, locked) { if (menu && !locked) AppActions.shortcuts(context, app) else emptyList() }
    val fleetActions = remember(menu, app.packageName, shortcuts, locked) {
        if (!menu || locked) emptyList()
        else {
            val capability = FleetToggleResolver.capability(context, app.packageName, app.user)
            FleetPublicActions.extras(app.packageName, shortcuts.map { it.label }, capability)
        }
    }
    val menuShortcuts = remember(shortcuts, fleetActions) {
        val claimed = FleetPublicActions.claimedShortcutIds(fleetActions)
        shortcuts.filter { it.info.id !in claimed }
    }
    val uninstall = remember(menu, app.component) { if (menu) AppActions.uninstallKind(context, app) else UninstallKind.NONE }
    var pickCategory by remember { mutableStateOf(false) }
    var perApp by remember { mutableStateOf(false) }
    if (perApp) {
        com.victorious.launch.perapp.PerAppSettingsDialog(app.packageName, app.label) { perApp = false }
    }
    if (pickCategory) {
        CategoryPickerDialog(app = app, onDismiss = { pickCategory = false })
    }
    var inspect by remember { mutableStateOf(false) }
    // Only with a pinned DroidCommand installed, and never for a locked app.
    val askActivity = remember(context) { context.findActivity() }
    val canAskDroidCommand = remember(menu, locked) { menu && !locked && askActivity != null && droidCommandReady(context) }
    var askDroidCommand by remember { mutableStateOf(false) }
    if (askDroidCommand && askActivity != null) {
        AskDroidCommandDialog(
            askActivity,
            initial = com.victorious.launch.core.fleet.DroidCommandAssist.aboutAppPrompt(app.label, app.packageName),
            onDismiss = { askDroidCommand = false },
        )
    }
    if (inspect) {
        com.victorious.launch.inspect.AppInspectorDialog(app.packageName, app.label) { inspect = false }
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
            modifier
                .clip(RoundedCornerShape(16.dp))
                .then(if (onSwipeUp != null) Modifier.iconSwipeUp(onSwipeUp) else Modifier)
                .combinedClickable(
                    onClickLabel = "Open",
                    onLongClickLabel = "More options",
                    onClick = onClick,
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        menu = true
                    },
                )
                .padding(horizontal = if (compact) 2.dp else 6.dp, vertical = 6.dp),
    ) {
        Box(
            Modifier.size(outerDp.dp).testTag("app-icon:" + app.component),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(outerDp.dp)
                    .clip(iconShape)
                    .background(Brush.linearGradient(listOf(colors.primary.copy(alpha = 0.35f), colors.secondary.copy(alpha = 0.35f)))),
                contentAlignment = Alignment.Center,
            ) {
                if (image != null) {
                    Image(
                        bitmap = image,
                        // TalkBack reads the label below once; a second copy here made it say the
                        // name twice. With labels off, the icon carries the name instead.
                        contentDescription = iconDescription(label, showLabel, app.isWorkProfile),
                        modifier = Modifier.size(innerDp.dp).clip(iconShape),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Text(label.take(1), color = colors.onBackground, fontWeight = FontWeight.Bold)
                }
            }
            val countLabel = badge?.let { NotificationBadges.badgeLabel(it.count) }.orEmpty()
            if (countLabel.isNotEmpty()) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .clearAndSetSemantics { contentDescription = badgeDescription(badge?.count ?: 0) }
                        .clip(CircleShape)
                        .background(colors.danger)
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                ) {
                    Text(countLabel, color = colors.background, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (showLabel) {
            Spacer(Modifier.height(4.dp))
            Text(
                label,
                color = colors.onBackground,
                fontSize = labelSp.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        FitDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            val close = { menu = false }
            Text(
                app.label + if (app.isWorkProfile) "  · Island" else "",
                color = colors.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp).widthIn(max = 240.dp),
            )
            if (locked) {
                Text(
                    "Locked: shortcuts and previews are hidden",
                    color = colors.muted, fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp).widthIn(max = 240.dp),
                )
            }
            badge?.previews.orEmpty().takeUnless { locked }.orEmpty().forEach { preview ->
                val line = listOf(preview.title, preview.text).filter { it.isNotBlank() }.joinToString(" — ").take(80)
                if (line.isNotEmpty()) {
                    Text(
                        line,
                        color = colors.onBackground,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp).widthIn(max = 240.dp).clickable { close(); onClick() },
                    )
                }
            }
            if (!locked && badge?.previews?.isNotEmpty() == true) HorizontalDivider()
            fleetActions.filter { it.kind == FleetActionKind.OPEN }.forEach { act ->
                MenuItem(act.label, Icons.AutoMirrored.Filled.ArrowForward, close) { onClick() }
            }
            menuShortcuts.forEach { sc -> MenuItem(sc.label, Icons.AutoMirrored.Filled.ArrowForward, close) { AppActions.startShortcut(context, sc) } }
            fleetActions.filter { it.kind != FleetActionKind.OPEN }.forEach { act ->
                MenuItem(act.label, Icons.AutoMirrored.Filled.ArrowForward, close) { AppActions.startPublic(context, act, app.user) }
            }
            if (menuShortcuts.isNotEmpty() || fleetActions.isNotEmpty()) HorizontalDivider()
            MenuItem("Pin to workspace", Icons.Filled.PushPin, close) { onLong() }
            if (onDock != null) MenuItem("Pin to dock", Icons.Filled.Dock, close) { onDock() }
            if (onFolder != null) MenuItem("New folder", Icons.Filled.CreateNewFolder, close) { onFolder() }
            MenuItem("Split screen", Icons.Filled.VerticalSplit, close) { AppActions.openSplit(context, app) }
            extraMenu.forEach { (label, action) -> MenuItem(label, Icons.Filled.MoreHoriz, close) { action() } }
            HorizontalDivider()
            MenuItem("Edit icon and label", Icons.Filled.Edit, close) { editIcon = true }
            MenuItem("Categories…", Icons.Filled.Category, close) { pickCategory = true }
            MenuItem("Settings while open", Icons.Filled.Tune, close) { perApp = true }
            MenuItem("App info", Icons.Filled.Info, close) { AppActions.appInfo(context, app) }
            MenuItem("Inspect / extract APK", Icons.Filled.Search, close) { inspect = true }
            if (canAskDroidCommand) MenuItem("Ask DroidCommand about this app", Icons.Filled.AutoAwesome, close) { askDroidCommand = true }
            MenuItem("Open in store", Icons.Filled.Shop, close) { AppActions.openInPlayStore(context, app) }
            if (onRemove != null) MenuItem("Remove from here", Icons.Filled.RemoveCircleOutline, close) { onRemove() }
            when (uninstall) {
                UninstallKind.UNINSTALL -> MenuItem("Uninstall", Icons.Filled.Delete, close, danger = true) { AppActions.uninstall(context, app) }
                UninstallKind.UNINSTALL_UPDATES -> MenuItem("Uninstall updates", Icons.Filled.Delete, close, danger = true) { AppActions.uninstall(context, app) }
                UninstallKind.NONE -> {}
            }
        }
    }
}

@Composable
private fun MenuItem(label: String, icon: ImageVector, close: () -> Unit, danger: Boolean = false, action: () -> Unit) {
    val colors = LocalFleetColors.current
    val tint = if (danger) colors.danger else colors.primary
    DropdownMenuItem(
        text = { Text(label, color = if (danger) colors.danger else colors.onBackground) },
        leadingIcon = { Icon(icon, null, tint = tint) },
        onClick = { close(); action() },
    )
}


/**
 * Detects a swipe up that starts on the icon. Watches the Initial pass so it can claim the gesture
 * before the click handler and the home screen's own swipe-up; it consumes only once the drag is a
 * clear upward swipe, so taps, long-presses and sideways page swipes are left alone.
 */
internal fun Modifier.iconSwipeUp(onSwipeUp: () -> Unit): Modifier =
    pointerInput(onSwipeUp) {
        val threshold = 36.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var claimed = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) {
                    if (claimed) {
                        change.consume()
                        onSwipeUp()
                    }
                    break
                }
                val d = change.position - down.position
                if (!claimed && com.victorious.launch.core.launcher.IconSwipes.isSwipeUp(d.x, d.y, threshold)) claimed = true
                if (claimed) change.consume()
            }
        }
    }

/** What TalkBack says for an app icon: nothing extra when the label is shown, the name when not. */
internal fun iconDescription(label: String, labelShown: Boolean, workProfile: Boolean): String? =
    when {
        labelShown && workProfile -> "Island"
        labelShown -> null
        workProfile -> "$label, Island"
        else -> label
    }

/** Spoken form of the notification badge, instead of a bare number. */
internal fun badgeDescription(count: Int): String =
    when {
        count <= 0 -> "New notifications"
        count == 1 -> "1 notification"
        else -> "$count notifications"
    }

/** Whether Lockdown has this app locked. Read when a menu opens; false if settings can't be read. */
private fun isLockedApp(packageName: String): Boolean =
    try {
        packageName in com.victorious.launch.VictorLaunchApp.instance.settings.launcherPreferences().lockedPackages
    } catch (_: Exception) {
        false
    }

/** The Activity behind a Compose context, for the activity-result launcher in Ask DroidCommand. */
private tailrec fun android.content.Context.findActivity(): android.app.Activity? =
    when (this) {
        is android.app.Activity -> this
        is android.content.ContextWrapper -> baseContext.findActivity()
        else -> null
    }
