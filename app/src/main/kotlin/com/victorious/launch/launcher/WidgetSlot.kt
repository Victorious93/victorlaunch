package com.victorious.launch.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.victorious.launch.core.backup.WorkspaceItem
import com.victorious.launch.core.launcher.WidgetStacks
import com.victorious.launch.theme.LocalFleetColors

/**
 * One widget slot on the workspace. A slot with more than one widget is a stack: swipe up or
 * down inside it to move between widgets (dots on the right show where you are). The ⋮ button
 * adds a widget to the stack, removes the one showing, or removes the whole slot.
 */
@Composable
fun WidgetSlot(
    item: WorkspaceItem,
    widgets: WidgetHostHolder,
    onAddToStack: (WorkspaceItem) -> Unit,
    onRemoveWidget: (WorkspaceItem, Int) -> Unit,
    onRemoveSlot: (WorkspaceItem) -> Unit,
) {
    val ids = WidgetStacks.ids(item).filter { widgets.manager.getAppWidgetInfo(it) != null }
    if (ids.isEmpty()) return
    val colors = LocalFleetColors.current
    val heightDp = (item.spanY.coerceIn(1, 4) * 80).dp
    val pager = rememberPagerState(pageCount = { ids.size })
    var menu by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().height(heightDp)) {
        if (ids.size == 1) {
            WidgetView(widgets, ids.first())
        } else {
            VerticalPager(state = pager, modifier = Modifier.fillMaxSize(), key = { ids[it] }) { page ->
                WidgetView(widgets, ids[page])
            }
            Column(Modifier.align(Alignment.CenterEnd).padding(end = 2.dp)) {
                ids.indices.forEach { i ->
                    Box(
                        Modifier
                            .padding(vertical = 2.dp)
                            .size(if (i == pager.currentPage) 6.dp else 4.dp)
                            .clip(CircleShape)
                            .background(if (i == pager.currentPage) colors.primary else colors.muted),
                    )
                }
            }
        }
        Box(Modifier.align(Alignment.TopEnd)) {
            IconButton(onClick = { menu = true }, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Outlined.MoreVert, contentDescription = "Widget options", tint = colors.muted)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                if (WidgetStacks.canAdd(item)) {
                    DropdownMenuItem(
                        text = { Text(if (ids.size == 1) "Make a stack: add a widget" else "Add a widget to this stack") },
                        onClick = {
                            menu = false
                            onAddToStack(item)
                        },
                    )
                }
                if (ids.size > 1) {
                    DropdownMenuItem(
                        text = { Text("Remove the widget showing") },
                        onClick = {
                            menu = false
                            onRemoveWidget(item, ids[pager.currentPage.coerceIn(0, ids.size - 1)])
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text(if (ids.size > 1) "Remove the whole stack" else "Remove widget") },
                    onClick = {
                        menu = false
                        onRemoveSlot(item)
                    },
                )
            }
        }
    }
}

@Composable
private fun WidgetView(widgets: WidgetHostHolder, id: Int) {
    val info = widgets.manager.getAppWidgetInfo(id) ?: return
    AndroidView(
        factory = { ctx -> widgets.host.createView(ctx, id, info) },
        modifier = Modifier.fillMaxSize(),
    )
}
