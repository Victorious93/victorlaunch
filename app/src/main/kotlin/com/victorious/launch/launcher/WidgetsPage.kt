package com.victorious.launch.launcher

import android.appwidget.AppWidgetProviderInfo
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.victorious.launch.ui.GroupLabel
import com.victorious.launch.ui.IconBadge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.victorious.launch.core.fleet.FleetInstallPins
import com.victorious.launch.core.launcher.WidgetPageEntry
import com.victorious.launch.core.launcher.WidgetPageLayout
import com.victorious.launch.core.launcher.WidgetSuggestion
import com.victorious.launch.core.launcher.WidgetSuggestions
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.security.SigningCerts
import com.victorious.launch.theme.LocalFleetColors
import com.victorious.launch.ui.GlassCard

/** Height of one row on the widget page. */
private const val ROW_DP = 96

/**
 * The page left of the first home page. It starts empty, with a one-tap Add card for each fleet
 * widget whose app is installed; Add any widget opens the widget list for any Android widget.
 * Each widget's menu offers Taller, Shorter, Move up, Move down and Remove.
 */
@Composable
fun WidgetsPage(
    settings: AppSettings,
    widgets: WidgetHostHolder,
    rev: Int,
    locked: Boolean,
    onChanged: () -> Unit,
    onAddProvider: (AppWidgetProviderInfo) -> Unit,
    onAddAny: () -> Unit,
    onLockedTap: () -> Unit,
    onHome: () -> Unit,
) {
    val colors = LocalFleetColors.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val entries = remember(rev) { settings.widgetPage() }
    val providers = remember(rev) { runCatching { widgets.providers() }.getOrDefault(emptyList()) }
    val suggestions =
        remember(rev, providers) {
            val extra = settings.themeExtraPins()
            val offerable =
                providers.filter { info ->
                    val pkg = info.provider.packageName
                    // Another app's widget is offered only when it is signed with its pinned key,
                    // where a pin exists; the widget list still shows every widget either way.
                    pkg == context.packageName ||
                        FleetInstallPins.INSTALL[pkg] == null ||
                        SigningCerts.forPackage(context.packageManager, pkg).any { FleetInstallPins.isTrusted(pkg, it, extra[pkg].orEmpty()) }
                }.map { it.provider.packageName to it.provider.className }.toSet()
            val onPage =
                entries.mapNotNull { e -> widgets.manager.getAppWidgetInfo(e.widgetId)?.provider?.let { it.packageName to it.className } }.toSet()
            WidgetSuggestions.available(offerable, onPage, context.packageName)
        }
    fun save(next: List<WidgetPageEntry>) {
        settings.setWidgetPage(next)
        onChanged()
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Widgets", color = colors.onBackground, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Surface(
                onClick = onHome,
                shape = RoundedCornerShape(20.dp),
                color = colors.surface.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.32f)),
                modifier = Modifier.height(40.dp).semantics { contentDescription = "Back to home" },
            ) {
                Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Home", color = colors.onBackground, fontSize = 13.sp)
                    Icon(
                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.padding(start = 2.dp).size(18.dp),
                    )
                }
            }
        }
        Surface(
            onClick = {
                context.startActivity(android.content.Intent(context, com.victorious.launch.audio.MusicActivity::class.java))
            },
            shape = RoundedCornerShape(18.dp),
            color = colors.surface.copy(alpha = 0.92f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.MusicNote, contentDescription = null, tint = colors.primary)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text("Music", color = colors.onBackground, fontWeight = FontWeight.SemiBold)
                    Text("Open player or browse VictorFiles", color = colors.muted, fontSize = 12.sp)
                }
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = colors.primary)
            }
        }
        entries.forEach { entry ->
            key(entry.widgetId) {
                WidgetSlot(
                    entry = entry,
                    widgets = widgets,
                    first = entry == entries.first(),
                    last = entry == entries.last(),
                    locked = locked,
                    onLockedTap = onLockedTap,
                    onResize = { by -> save(WidgetPageLayout.resize(entries, entry.widgetId, by)) },
                    onMove = { by -> save(WidgetPageLayout.move(entries, entry.widgetId, by)) },
                    onRemove = {
                        save(WidgetPageLayout.remove(entries, entry.widgetId))
                        widgets.deleteId(entry.widgetId)
                    },
                )
            }
        }
        if (entries.isEmpty()) {
            GlassCard(padding = 16.dp) {
                Text(
                    "Add the widgets you want here. Android may ask you once to allow VictorLaunch to add each app's widgets.",
                    color = colors.onBackground,
                    fontSize = 14.sp,
                )
            }
        }
        val canAdd = WidgetPageLayout.canAdd(entries)
        if (suggestions.isNotEmpty()) {
            GroupLabel("Suggested for you", Modifier.padding(top = 0.dp))
            GlassCard(padding = 12.dp) {
                Column {
                    suggestions.forEachIndexed { i, s ->
                        if (i > 0) HorizontalDivider(color = colors.onBackground.copy(alpha = 0.08f))
                        SuggestionRow(s, enabled = canAdd) {
                            if (locked) {
                                onLockedTap()
                                return@SuggestionRow
                            }
                            val pkg = s.packageName ?: context.packageName
                            providers.firstOrNull { it.provider.packageName == pkg && it.provider.className == s.providerClass }?.let(onAddProvider)
                        }
                    }
                }
            }
        }
        Surface(
            onClick = { if (locked) onLockedTap() else onAddAny() },
            enabled = canAdd,
            shape = RoundedCornerShape(16.dp),
            color = colors.surface.copy(alpha = 0.85f),
            border = BorderStroke(1.5.dp, colors.primary.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Add, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                Text("Add any widget", color = colors.onBackground, fontSize = 14.sp, modifier = Modifier.padding(start = 8.dp))
            }
        }
        if (!canAdd) Text("This page holds ${WidgetPageLayout.MAX_WIDGETS} widgets at most.", color = colors.muted, fontSize = 12.sp)
    }
}

/** Icon and tint for each suggested fleet widget, in the Settings list's style. */
private fun suggestionIcon(id: String): ImageVector =
    when (id) {
        "pyraclaw" -> Icons.Outlined.Hub
        "victorlinux" -> Icons.Outlined.Computer
        "droidcommand" -> Icons.Outlined.AutoAwesome
        "routervpn" -> Icons.Outlined.VpnKey
        "security" -> Icons.Outlined.Shield
        else -> Icons.Outlined.Widgets
    }

@Composable
private fun SuggestionRow(s: WidgetSuggestion, enabled: Boolean, onAdd: () -> Unit) {
    val colors = LocalFleetColors.current
    val tint =
        when (s.key) {
            "droidcommand", "pyraclaw" -> colors.secondary
            "routervpn" -> colors.stale
            else -> colors.primary
        }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconBadge(suggestionIcon(s.key), tint)
        Column(Modifier.weight(1f)) {
            Text(s.title, color = colors.onBackground, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(s.summary, color = colors.muted, fontSize = 12.sp, maxLines = 2)
        }
        Button(
            onClick = onAdd,
            enabled = enabled,
            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.background),
            contentPadding = PaddingValues(horizontal = 16.dp),
            modifier = Modifier.height(36.dp).semantics { contentDescription = "Add ${s.title}" },
        ) { Text("Add", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun WidgetSlot(
    entry: WidgetPageEntry,
    widgets: WidgetHostHolder,
    first: Boolean,
    last: Boolean,
    locked: Boolean,
    onLockedTap: () -> Unit,
    onResize: (Int) -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
) {
    val colors = LocalFleetColors.current
    var menu by remember { mutableStateOf(false) }
    val info = remember(entry.widgetId) { widgets.manager.getAppWidgetInfo(entry.widgetId) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val name = remember(info) { info?.loadLabel(context.packageManager)?.toString() ?: "Widget" }
    // A widget takes its own touches, so its name and menu sit on a small bar above it.
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(name, color = colors.onBackground, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.weight(1f))
            Box {
                IconButton(
                    onClick = { if (locked) onLockedTap() else menu = true },
                    modifier = Modifier.size(44.dp).semantics { contentDescription = "Edit $name widget" },
                ) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = null, tint = colors.onBackground)
                }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            if (entry.rows < WidgetPageEntry.MAX_ROWS) DropdownMenuItem(text = { Text("Taller") }, onClick = { menu = false; onResize(+1) })
            if (entry.rows > WidgetPageEntry.MIN_ROWS) DropdownMenuItem(text = { Text("Shorter") }, onClick = { menu = false; onResize(-1) })
            if (!first) DropdownMenuItem(text = { Text("Move up") }, onClick = { menu = false; onMove(-1) })
            if (!last) DropdownMenuItem(text = { Text("Move down") }, onClick = { menu = false; onMove(+1) })
            DropdownMenuItem(text = { Text("Remove") }, onClick = { menu = false; onRemove() })
        }
            }
        }
        Box(Modifier.fillMaxWidth().height((entry.rows * ROW_DP).dp)) {
            if (info != null) {
                AndroidView(
                    factory = { ctx -> widgets.host.createView(ctx, entry.widgetId, info) },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                GlassCard(padding = 12.dp) {
                    Text("This widget's app was removed. Use its menu to remove it.", color = colors.muted, fontSize = 13.sp)
                }
            }
        }
    }
}
