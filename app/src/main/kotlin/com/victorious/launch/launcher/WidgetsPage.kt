package com.victorious.launch.launcher

import android.appwidget.AppWidgetProviderInfo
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
 * widget whose app is installed; + Add widget opens the widget list for any Android widget.
 * Each widget's Edit button offers Taller, Shorter, Move up, Move down and Remove.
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
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Widgets", color = colors.onBackground, fontSize = 22.sp, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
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
            Text(
                "Add the widgets you want here. Android may ask you once to allow VictorLaunch to add each app's widgets.",
                color = colors.muted,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        val canAdd = WidgetPageLayout.canAdd(entries)
        suggestions.forEach { s ->
            SuggestionCard(s, enabled = canAdd) {
                if (locked) {
                    onLockedTap()
                    return@SuggestionCard
                }
                val pkg = s.packageName ?: context.packageName
                providers.firstOrNull { it.provider.packageName == pkg && it.provider.className == s.providerClass }?.let(onAddProvider)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            OutlinedButton(enabled = canAdd, onClick = { if (locked) onLockedTap() else onAddAny() }) { Text("+ Add widget") }
        }
        if (!canAdd) Text("This page holds ${WidgetPageLayout.MAX_WIDGETS} widgets at most.", color = colors.muted, fontSize = 12.sp)
    }
}

@Composable
private fun SuggestionCard(s: WidgetSuggestion, enabled: Boolean, onAdd: () -> Unit) {
    val colors = LocalFleetColors.current
    GlassCard(padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s.title, color = colors.onBackground, fontSize = 15.sp)
                Text(s.summary, color = colors.muted, fontSize = 12.sp)
            }
            TextButton(enabled = enabled, onClick = onAdd) { Text("Add", color = colors.primary) }
        }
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
    // A widget takes its own touches, so its menu sits on a small bar above it.
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Box {
                TextButton(onClick = { if (locked) onLockedTap() else menu = true }) {
                    Text("Edit", color = colors.muted, fontSize = 12.sp)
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
                    Text("This widget's app was removed. Tap Edit to remove it.", color = colors.muted, fontSize = 13.sp)
                }
            }
        }
    }
}
