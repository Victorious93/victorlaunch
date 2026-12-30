package com.victorious.launch.launcher

import android.appwidget.AppWidgetHostView
import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.onGloballyPositioned
import com.victorious.launch.core.backup.WorkspaceItem
import com.victorious.launch.core.launcher.WidgetEdit
import com.victorious.launch.core.launcher.WidgetGrid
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
    /** Long-press on the widget opens edit mode, like Nova. */
    editing: Boolean? = null,
    onEditingChange: (Boolean) -> Unit = {},
    onLongPress: () -> Unit = {},
    /** Drag after the long press, in pixels from the press point; [done] when the finger lifts. */
    onMoveCell: (WorkspaceItem, Int, Int) -> Unit = { _, _, _ -> },
    /** Cell rectangle after dragging a resize handle. */
    onResizeRect: (WorkspaceItem, WidgetGrid.Rect) -> Unit = { _, _ -> },
    /** The page laid out by cells, for collision checks while resizing. */
    pageLayout: List<WorkspaceItem> = emptyList(),
    gridRows: Int = rows,
    cellX: Int = item.x,
    cellY: Int = item.y,
    onBounds: (androidx.compose.ui.layout.LayoutCoordinates) -> Unit = {},
) {
    val ids = WidgetStacks.ids(item).filter { widgets.manager.getAppWidgetInfo(it) != null }
    if (ids.isEmpty()) return
    val context = LocalContext.current
    val density = LocalDensity.current
    val colors = LocalFleetColors.current
    val heightDp = widgetHeight(item.spanY, rowHeight, rows)
    val pager = rememberPagerState(pageCount = { ids.size })
    var menu by remember { mutableStateOf(false) }
    var editingLocal by remember { mutableStateOf(false) }
    val editing = editing ?: editingLocal
    fun setEditing(value: Boolean) {
        editingLocal = value
        onEditingChange(value)
    }
    var customizeFor by remember { mutableStateOf<Int?>(null) }
    // Bumped when a look is saved, so the card behind another app's widget redraws.
    var styleRev by remember { mutableIntStateOf(0) }
    var drag by remember { mutableStateOf(Offset.Zero) }
    var resizeDrag by remember { mutableStateOf<Offset?>(null) }
    var showHandles by remember { mutableStateOf(true) }
    var handleDrag by remember { mutableStateOf<Pair<WidgetGrid.Handle, Offset>?>(null) }
    val showing = ids[pager.currentPage.coerceIn(0, ids.size - 1)]
    val latestLongPress = androidx.compose.runtime.rememberUpdatedState(onLongPress)
    val latestMoveCell = androidx.compose.runtime.rememberUpdatedState(onMoveCell)
    val latestCellX = androidx.compose.runtime.rememberUpdatedState(cellX)
    val latestCellY = androidx.compose.runtime.rememberUpdatedState(cellY)
    val latestItem = androidx.compose.runtime.rememberUpdatedState(item)
    val cellPxW = with(density) { (cellWidth + HOME_CELL_GAP).toPx() }
    val cellPxH = with(density) { (rowHeight + HOME_CELL_GAP).toPx() }
    val latestCellPx = androidx.compose.runtime.rememberUpdatedState(cellPxW to cellPxH)
    val touch =
        WidgetTouch(
            enabled = !editing,
            onLongPress = {
                setEditing(true)
                latestLongPress.value()
            },
            onDrag = { d, done ->
                if (done) {
                    val it0 = latestItem.value
                    val (tx, ty) =
                        WidgetGrid.dropCell(
                            latestCellX.value,
                            latestCellY.value,
                            d.x,
                            d.y,
                            latestCellPx.value.first,
                            latestCellPx.value.second,
                            it0.spanX.coerceIn(1, columns),
                            it0.spanY.coerceIn(1, WidgetEdit.MAX_SPAN_Y),
                            columns,
                            gridRows,
                        )
                    if (tx != latestCellX.value || ty != latestCellY.value) latestMoveCell.value(it0, tx, ty)
                }
            },
        )
    val own = remember(showing) { WidgetStyler.isOwn(context, showing) }
    val style = remember(showing, styleRev) { widgets.styles.get(showing) }
    // VictorLaunch's own widgets draw their card themselves; another app's gets one only if you chose it.
    val card = if (!own && style.hasCard) Color(WidgetStyles.cardArgb(style, colors.tile.toArgb())) else Color.Transparent
    fun spanXFor(d: Offset?) = d?.let { (item.spanX + WidgetEdit.cellsFor(it.x, cellPxW)).coerceIn(1, WidgetEdit.maxSpanX(columns)) } ?: item.spanX
    fun spanYFor(d: Offset?) = d?.let { (item.spanY + WidgetEdit.cellsFor(it.y, cellPxH)).coerceIn(1, WidgetEdit.maxSpanY(rows)) } ?: item.spanY
    val providerInfo = widgets.manager.getAppWidgetInfo(showing)
    val resizeLimits =
        remember(showing, columns, gridRows, cellWidth, rowHeight, item.spanX, item.spanY) {
            providerLimits(providerInfo, cellWidth.value, rowHeight.value, columns, gridRows, item.spanX, item.spanY)
        }
    val startRect = WidgetGrid.Rect(cellX, cellY, item.spanX.coerceIn(1, columns), item.spanY.coerceIn(1, WidgetEdit.MAX_SPAN_Y))
    fun previewRect(handle: WidgetGrid.Handle, d: Offset): WidgetGrid.Rect =
        WidgetGrid.resizeByHandle(
            laid = pageLayout,
            itemId = item.itemId(),
            start = startRect,
            handle = handle,
            dxCells = WidgetGrid.cellsFor(d.x, cellPxW),
            dyCells = WidgetGrid.cellsFor(d.y, cellPxH),
            limits = resizeLimits,
            columns = columns,
            rows = gridRows,
        )
    val proposedW = spanXFor(resizeDrag)
    val proposedH = spanYFor(resizeDrag)

    Box(
        Modifier
            .fillMaxWidth()
            .height(heightDp)
            .zIndex(if (editing) 1f else 0f)
            .onGloballyPositioned { if (editing) onBounds(it) },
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
                WidgetView(widgets, ids.first(), touch)
            } else {
                VerticalPager(state = pager, modifier = Modifier.fillMaxSize(), key = { ids[it] }, userScrollEnabled = !editing) { page ->
                    WidgetView(widgets, ids[page], touch)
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
                        .border(3.dp, neonRing(), RoundedCornerShape(16.dp)),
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
                                val (tx, ty) =
                                    WidgetGrid.dropCell(
                                        cellX,
                                        cellY,
                                        moved.x,
                                        moved.y,
                                        cellPxW,
                                        cellPxH,
                                        item.spanX.coerceIn(1, columns),
                                        item.spanY.coerceIn(1, WidgetEdit.MAX_SPAN_Y),
                                        columns,
                                        gridRows,
                                    )
                                if (tx != cellX || ty != cellY) onMoveCell(item, tx, ty)
                                else onDrop(item, moved)
                            },
                            onDragCancel = { drag = Offset.Zero },
                        )
                    }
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
                    setEditing(false)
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
            WidgetEditMenu(
                canReconfigure = configureIntent(context, widgets, showing) != null,
                canResize = resizeLimits.horizontal || resizeLimits.vertical,
                onRemove = {
                    setEditing(false)
                    onRemoveSlot(item)
                },
                onResize = { showHandles = true },
                onReconfigure = {
                    configureIntent(context, widgets, showing)?.let { intent ->
                        runCatching { context.startActivity(intent) }
                    }
                },
                onDone = {
                    setEditing(false)
                    drag = Offset.Zero
                    resizeDrag = null
                },
                modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
            )
            if (showHandles && (resizeLimits.horizontal || resizeLimits.vertical)) {
                ResizeHandles(
                    limits = resizeLimits,
                    onDrag = { handle, d -> handleDrag = handle to d },
                    onEnd = { handle, d ->
                        handleDrag = null
                        val rect = previewRect(handle, d)
                        if (rect != startRect) onResizeRect(item, rect)
                    },
                )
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
                            setEditing(true)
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

private class WidgetTouch(
    val enabled: Boolean,
    val onLongPress: () -> Unit,
    val onDrag: (Offset, Boolean) -> Unit,
)

@Composable
private fun WidgetView(widgets: WidgetHostHolder, id: Int, touch: WidgetTouch) {
    val info = widgets.manager.getAppWidgetInfo(id) ?: return
    // The size last sent to the widget's app, so it's told only when it changes.
    val sent = remember(id) { IntArray(2) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth.value.toInt()
        val h = maxHeight.value.toInt()
        AndroidView(
            factory = { ctx ->
                val frame = WidgetTouchFrame(ctx)
                frame.addView(
                    widgets.host.createView(ctx, id, info),
                    android.widget.FrameLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    ),
                )
                frame
            },
            update = { frame ->
                frame.longPressEnabled = touch.enabled
                frame.onLongPress = touch.onLongPress
                frame.onDrag = { dx, dy -> touch.onDrag(Offset(dx, dy), false) }
                frame.onDragEnd = { dx, dy -> touch.onDrag(Offset(dx, dy), true) }
                frame.onDragCancel = { touch.onDrag(Offset.Zero, true) }
                (frame.getChildAt(0) as? AppWidgetHostView)?.let { tellSize(it, w, h, sent) }
            },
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

/** Cyan-to-magenta ring used for the widget edit outline. */
internal fun neonRing(): androidx.compose.ui.graphics.Brush =
    androidx.compose.ui.graphics.Brush.linearGradient(
        listOf(Color(0xFF00E5FF), Color(0xFFFF2BD6)),
    )

private fun providerLimits(
    info: android.appwidget.AppWidgetProviderInfo?,
    cellWidthDp: Float,
    cellHeightDp: Float,
    columns: Int,
    rows: Int,
    spanX: Int,
    spanY: Int,
): WidgetGrid.Limits {
    if (info == null) {
        return WidgetGrid.Limits(1, 1, columns, WidgetEdit.maxSpanY(rows), true, true)
    }
    val api31 = android.os.Build.VERSION.SDK_INT >= 31
    val minW = if (api31 && info.minResizeWidth > 0) info.minResizeWidth else info.minWidth
    val minH = if (api31 && info.minResizeHeight > 0) info.minResizeHeight else info.minHeight
    val maxW = if (api31) info.maxResizeWidth else 0
    val maxH = if (api31) info.maxResizeHeight else 0
    val density = android.content.res.Resources.getSystem().displayMetrics.density
    fun dp(px: Int): Int = if (px <= 0) 0 else (px / density).toInt()
    // minWidth is in px on older providers; minResize is px too. Convert to dp.
    return WidgetGrid.limits(
        resizeMode = info.resizeMode,
        minResizeWidthDp = dp(minW),
        minResizeHeightDp = dp(minH),
        maxResizeWidthDp = dp(maxW),
        maxResizeHeightDp = dp(maxH),
        cellWidthDp = cellWidthDp,
        cellHeightDp = cellHeightDp,
        gapDp = HOME_CELL_GAP.value,
        columns = columns,
        rows = rows,
        currentSpanX = spanX,
        currentSpanY = spanY,
    )
}

private fun configureIntent(
    context: android.content.Context,
    widgets: WidgetHostHolder,
    id: Int,
): Intent? {
    val configure = widgets.manager.getAppWidgetInfo(id)?.configure ?: return null
    return Intent(android.appwidget.AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
        component = configure
        putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, id)
    }
}

@Composable
private fun WidgetEditMenu(
    canReconfigure: Boolean,
    canResize: Boolean,
    onRemove: () -> Unit,
    onResize: () -> Unit,
    onReconfigure: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalFleetColors.current
    Row(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.background.copy(alpha = 0.88f))
            .border(1.dp, neonRing(), RoundedCornerShape(14.dp))
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onRemove) { Text("Remove", color = colors.primary, fontSize = 12.sp) }
        if (canResize) TextButton(onClick = onResize) { Text("Resize", color = colors.primary, fontSize = 12.sp) }
        if (canReconfigure) TextButton(onClick = onReconfigure) { Text("Reconfigure", color = colors.primary, fontSize = 12.sp) }
        TextButton(onClick = onDone) { Text("Done", color = colors.secondary, fontSize = 12.sp) }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.ResizeHandles(
    limits: WidgetGrid.Limits,
    onDrag: (WidgetGrid.Handle, Offset) -> Unit,
    onEnd: (WidgetGrid.Handle, Offset) -> Unit,
) {
    val handles = buildList {
        if (limits.horizontal) {
            add(WidgetGrid.Handle.LEFT to Alignment.CenterStart)
            add(WidgetGrid.Handle.RIGHT to Alignment.CenterEnd)
        }
        if (limits.vertical) {
            add(WidgetGrid.Handle.TOP to Alignment.TopCenter)
            add(WidgetGrid.Handle.BOTTOM to Alignment.BottomCenter)
        }
        if (limits.horizontal && limits.vertical) {
            add(WidgetGrid.Handle.TOP_LEFT to Alignment.TopStart)
            add(WidgetGrid.Handle.TOP_RIGHT to Alignment.TopEnd)
            add(WidgetGrid.Handle.BOTTOM_LEFT to Alignment.BottomStart)
            add(WidgetGrid.Handle.BOTTOM_RIGHT to Alignment.BottomEnd)
        }
    }
    handles.forEach { (handle, align) ->
        var acc by remember(handle) { mutableStateOf(Offset.Zero) }
        Box(
            Modifier
                .align(align)
                .size(28.dp)
                .clip(CircleShape)
                .background(Color(0xFF00E5FF))
                .border(2.dp, Color(0xFFFF2BD6), CircleShape)
                .pointerInput(handle) {
                    detectDragGestures(
                        onDragStart = { acc = Offset.Zero },
                        onDrag = { change, amount ->
                            change.consume()
                            acc += amount
                            onDrag(handle, acc)
                        },
                        onDragEnd = { onEnd(handle, acc) },
                        onDragCancel = { onEnd(handle, Offset.Zero) },
                    )
                },
        )
    }
}
