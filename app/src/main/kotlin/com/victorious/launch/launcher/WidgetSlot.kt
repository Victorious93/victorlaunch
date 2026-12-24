package com.victorious.launch.launcher

import android.appwidget.AppWidgetHostView
import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import com.victorious.launch.core.backup.WorkspaceItem
import com.victorious.launch.core.launcher.WidgetEdit
import com.victorious.launch.core.launcher.WidgetStacks
import com.victorious.launch.core.launcher.WidgetStyles
import com.victorious.launch.theme.LocalFleetColors
import com.victorious.launch.widgets.WidgetStyler
import com.victorious.launch.ui.FitDropdownMenu

/** Space between home cells, the same as the workspace grid's spacing. */
internal val HOME_CELL_GAP = 12.dp

/** Height of a widget [spanY] home rows tall, gaps between those rows included. */
internal fun widgetHeight(spanY: Int, rowHeight: Dp, rows: Int): Dp {
    val h = spanY.coerceIn(1, WidgetEdit.maxSpanY(rows))
    return rowHeight * h + HOME_CELL_GAP * (h - 1)
}

/**
 * One widget slot on the workspace. A slot with more than one widget is a stack: swipe up or
 * down inside it to move between widgets (dots on the right show where you are). The ⋮ button
 * adds a widget to the stack, removes the one showing, moves or resizes the slot, or opens
 * Customize for the widget showing.
 *
 * "Move or resize" puts the slot in edit mode: drag the widget onto another item on the page to
 * move it there, drag the corner handle to change its size in cells, then tap the check mark.
 */
@Composable
fun WidgetSlot(
    item: WorkspaceItem,
    widgets: WidgetHostHolder,
    onAddToStack: (WorkspaceItem) -> Unit,
    onRemoveWidget: (WorkspaceItem, Int) -> Unit,
    onRemoveSlot: (WorkspaceItem) -> Unit,
    columns: Int = 4,
    rows: Int = 5,
    cellWidth: Dp = 80.dp,
    rowHeight: Dp = 80.dp,
    moves: List<Pair<String, () -> Unit>> = emptyList(),
    onResize: (WorkspaceItem, Int, Int) -> Unit = { _, _, _ -> },
    onDrop: (WorkspaceItem, Offset) -> Unit = { _, _ -> },
) {
    val ids = WidgetStacks.ids(item).filter { widgets.manager.getAppWidgetInfo(it) != null }
    if (ids.isEmpty()) return
    val context = LocalContext.current
    val density = LocalDensity.current
    val colors = LocalFleetColors.current
    val heightDp = widgetHeight(item.spanY, rowHeight, rows)
    val pager = rememberPagerState(pageCount = { ids.size })
    var menu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var customizeFor by remember { mutableStateOf<Int?>(null) }
    // Bumped when a look is saved, so the card behind another app's widget redraws.
    var styleRev by remember { mutableIntStateOf(0) }
    var drag by remember { mutableStateOf(Offset.Zero) }
    var resizeDrag by remember { mutableStateOf<Offset?>(null) }
    val showing = ids[pager.currentPage.coerceIn(0, ids.size - 1)]
    val own = remember(showing) { WidgetStyler.isOwn(context, showing) }
    val style = remember(showing, styleRev) { widgets.styles.get(showing) }
    // VictorLaunch's own widgets draw their card themselves; another app's gets one only if you chose it.
    val card = if (!own && style.hasCard) Color(WidgetStyles.cardArgb(style, colors.tile.toArgb())) else Color.Transparent
    val cellPxW = with(density) { (cellWidth + HOME_CELL_GAP).toPx() }
    val cellPxH = with(density) { (rowHeight + HOME_CELL_GAP).toPx() }
    fun spanXFor(d: Offset?) = d?.let { (item.spanX + WidgetEdit.cellsFor(it.x, cellPxW)).coerceIn(1, WidgetEdit.maxSpanX(columns)) } ?: item.spanX
    fun spanYFor(d: Offset?) = d?.let { (item.spanY + WidgetEdit.cellsFor(it.y, cellPxH)).coerceIn(1, WidgetEdit.maxSpanY(rows)) } ?: item.spanY
    val proposedW = spanXFor(resizeDrag)
    val proposedH = spanYFor(resizeDrag)

    Box(
        Modifier
            .fillMaxWidth()
            .height(heightDp)
            .zIndex(if (editing) 1f else 0f),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = drag.x
                    translationY = drag.y
                }
                .clip(RoundedCornerShape(16.dp))
                .background(card),
        ) {
            if (ids.size == 1) {
                WidgetView(widgets, ids.first())
            } else {
                VerticalPager(state = pager, modifier = Modifier.fillMaxSize(), key = { ids[it] }, userScrollEnabled = !editing) { page ->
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
            if (editing) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(colors.primary.copy(alpha = 0.14f))
                        .border(2.dp, colors.primary, RoundedCornerShape(16.dp)),
                ) {
                    Text(
                        "Drag to move · corner to resize\n$proposedW × $proposedH",
                        color = colors.onBackground,
                        fontSize = 11.sp,
                        modifier =
                            Modifier
                                .align(Alignment.Center)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.background.copy(alpha = 0.75f))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
        if (editing) {
            // Takes every touch while editing, so the widget underneath doesn't react and the
            // home pager doesn't turn the page while you drag. It doesn't move with the drag, so
            // the drag distance it reads stays true.
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(item.itemId()) {
                        detectDragGestures(
                            onDrag = { change, amount ->
                                change.consume()
                                drag += amount
                            },
                            onDragEnd = {
                                val moved = drag
                                drag = Offset.Zero
                                onDrop(item, moved)
                            },
                            onDragCancel = { drag = Offset.Zero },
                        )
                    },
            )
            // The size you're dragging to, drawn from the slot's top-left corner; it may reach past the slot.
            if (resizeDrag != null) {
                val w = cellWidth * proposedW + HOME_CELL_GAP * (proposedW - 1)
                val h = widgetHeight(proposedH, rowHeight, rows)
                Box(
                    Modifier
                        .layout { measurable, constraints ->
                            val p = measurable.measure(Constraints.fixed(w.roundToPx(), h.roundToPx()))
                            layout(constraints.maxWidth, constraints.maxHeight) { p.place(0, 0) }
                        }
                        .border(2.dp, colors.secondary, RoundedCornerShape(16.dp)),
                )
            }
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.primary)
                    .pointerInput(item.itemId(), item.spanX, item.spanY, cellPxW, cellPxH) {
                        detectDragGestures(
                            onDragStart = { resizeDrag = Offset.Zero },
                            onDrag = { change, amount ->
                                change.consume()
                                resizeDrag = (resizeDrag ?: Offset.Zero) + amount
                            },
                            onDragEnd = {
                                val d = resizeDrag
                                resizeDrag = null
                                val w = spanXFor(d)
                                val h = spanYFor(d)
                                if (w != item.spanX || h != item.spanY) onResize(item, w, h)
                            },
                            onDragCancel = { resizeDrag = null },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.OpenInFull, contentDescription = "Drag to resize", tint = colors.background, modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = {
                    editing = false
                    drag = Offset.Zero
                    resizeDrag = null
                },
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(colors.primary),
            ) {
                Icon(Icons.Outlined.Check, contentDescription = "Done moving and resizing", tint = colors.background)
            }
        } else {
            Box(Modifier.align(Alignment.TopEnd)) {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "Widget options", tint = colors.muted)
                }
                FitDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Move or resize") },
                        onClick = {
                            menu = false
                            editing = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Customize look…") },
                        onClick = {
                            menu = false
                            customizeFor = showing
                        },
                    )
                    moves.forEach { (label, run) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                menu = false
                                run()
                            },
                        )
                    }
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
                                onRemoveWidget(item, showing)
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
    customizeFor?.let { id ->
        WidgetCustomizeDialog(
            item = item,
            widgetId = id,
            own = WidgetStyler.isOwn(context, id),
            appLabel = widgets.manager.getAppWidgetInfo(id)?.loadLabel(widgets.packageManager),
            styles = widgets.styles,
            columns = columns,
            rows = rows,
            onResize = { w, h -> onResize(item, w, h) },
            onChanged = { styleRev++ },
            onDismiss = { customizeFor = null },
        )
    }
}

@Composable
private fun WidgetView(widgets: WidgetHostHolder, id: Int) {
    val info = widgets.manager.getAppWidgetInfo(id) ?: return
    // The size last sent to the widget's app, so it's told only when it changes.
    val sent = remember(id) { IntArray(2) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth.value.toInt()
        val h = maxHeight.value.toInt()
        AndroidView(
            factory = { ctx -> widgets.host.createView(ctx, id, info) },
            update = { view -> tellSize(view, w, h, sent) },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * Tells the widget's app how big its slot is, in dp, so a widget that lays itself out by size
 * (most do) redraws for its new size after a resize.
 */
@Suppress("DEPRECATION")
private fun tellSize(view: AppWidgetHostView, widthDp: Int, heightDp: Int, sent: IntArray) {
    if (widthDp <= 0 || heightDp <= 0) return
    if (sent[0] == widthDp && sent[1] == heightDp) return
    sent[0] = widthDp
    sent[1] = heightDp
    runCatching { view.updateAppWidgetSize(Bundle(), widthDp, heightDp, widthDp, heightDp) }
}
