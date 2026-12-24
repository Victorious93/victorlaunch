package com.victorious.launch.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.victorious.launch.core.backup.WorkspaceItem
import com.victorious.launch.core.launcher.WidgetEdit
import com.victorious.launch.core.launcher.WidgetFont
import com.victorious.launch.core.launcher.WidgetStyle
import com.victorious.launch.core.launcher.WidgetStyles
import com.victorious.launch.prefs.WidgetStyleStore
import com.victorious.launch.theme.LocalFleetColors
import com.victorious.launch.widgets.WidgetStyler

/**
 * ⋮ → Customize look for one widget: its size in cells, the card behind it and, for
 * VictorLaunch's own widgets, the font, text size and text colours. Each change saves at once.
 * Another app's widget draws its own text, so for those only size and card are offered.
 */
@Composable
fun WidgetCustomizeDialog(
    item: WorkspaceItem,
    widgetId: Int,
    own: Boolean,
    appLabel: String?,
    styles: WidgetStyleStore,
    columns: Int,
    rows: Int,
    onResize: (Int, Int) -> Unit,
    onChanged: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalFleetColors.current
    var style by remember(widgetId) { mutableStateOf(styles.get(widgetId)) }
    // The slot's size as last set here; the item passed in is from before the dialog opened.
    var spanX by remember(item.itemId()) { mutableStateOf(item.spanX) }
    var spanY by remember(item.itemId()) { mutableStateOf(item.spanY) }
    fun save(next: WidgetStyle) {
        style = next
        styles.set(widgetId, next)
        if (own) WidgetStyler.redrawOwn(context)
        onChanged()
    }
    fun resize(w: Int, h: Int) {
        val nw = w.coerceIn(1, WidgetEdit.maxSpanX(columns))
        val nh = h.coerceIn(1, WidgetEdit.maxSpanY(rows))
        if (nw == spanX && nh == spanY) return
        spanX = nw
        spanY = nh
        onResize(nw, nh)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Customize widget") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                Section("Size")
                Stepper("Width", "$spanX of ${WidgetEdit.maxSpanX(columns)} columns", { resize(spanX - 1, spanY) }, { resize(spanX + 1, spanY) })
                Stepper("Height", "$spanY of ${WidgetEdit.maxSpanY(rows)} rows", { resize(spanX, spanY - 1) }, { resize(spanX, spanY + 1) })

                Section("Card behind the widget")
                ColorRow(
                    selected = style.cardColor,
                    themeLabel = if (own) "Theme" else "None",
                    onPick = { save(style.copy(cardColor = it)) },
                )
                val alpha = style.cardAlphaPct ?: if (own || style.cardColor != null) null else 0
                Text(
                    "Opacity: " + (alpha?.let { "$it%" } ?: "theme's"),
                    color = colors.muted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
                // Saved when you let go, so dragging doesn't redraw every widget on each step.
                var sliding by remember(widgetId) { mutableStateOf<Float?>(null) }
                Slider(
                    value = sliding ?: (alpha ?: WidgetStyles.DEFAULT_CARD_ALPHA).toFloat(),
                    onValueChange = { sliding = it },
                    onValueChangeFinished = {
                        sliding?.let { save(style.copy(cardAlphaPct = it.toInt().coerceIn(0, 100))) }
                        sliding = null
                    },
                    valueRange = 0f..100f,
                )
                if (style.cardAlphaPct != null) {
                    TextButton(onClick = { save(style.copy(cardAlphaPct = null)) }) { Text("Opacity: back to theme") }
                }

                Section("Text")
                if (!own) {
                    Text(
                        "${appLabel ?: "This widget"} comes from another app, which draws its own text, so a launcher can't change its font or text colours. Size and the card above still work.",
                        color = colors.muted,
                        fontSize = 13.sp,
                    )
                } else {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WidgetFont.entries.forEach { f ->
                            FilterChip(
                                selected = style.font == f,
                                onClick = { save(style.copy(font = f)) },
                                label = { Text(f.label, fontFamily = previewFamily(f)) },
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Bold", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        Switch(checked = style.bold, onCheckedChange = { save(style.copy(bold = it)) })
                    }
                    Stepper(
                        "Text size",
                        "${style.textScalePct}%",
                        { save(style.copy(textScalePct = WidgetStyles.stepScale(style.textScalePct, up = false))) },
                        { save(style.copy(textScalePct = WidgetStyles.stepScale(style.textScalePct, up = true))) },
                    )
                    Text("Title colour", color = colors.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                    ColorRow(selected = style.titleColor, themeLabel = "Theme", onPick = { save(style.copy(titleColor = it)) })
                    Text("Text colour", color = colors.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                    ColorRow(selected = style.textColor, themeLabel = "Theme", onPick = { save(style.copy(textColor = it)) })
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Keep status colours (green, amber, red) on the main line", Modifier.weight(1f), fontSize = 13.sp)
                        Switch(checked = style.keepStatusColor, onCheckedChange = { save(style.copy(keepStatusColor = it)) })
                    }
                }
                if (!style.isDefault) {
                    OutlinedButton(onClick = { save(WidgetStyle()) }, modifier = Modifier.padding(top = 12.dp)) {
                        Text("Reset look")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun Section(title: String) {
    Text(
        title,
        color = LocalFleetColors.current.secondary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
    )
}

@Composable
private fun Stepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label)
            Text(value, color = LocalFleetColors.current.muted, fontSize = 12.sp)
        }
        TextButton(onClick = onMinus) { Text("−", fontSize = 20.sp) }
        TextButton(onClick = onPlus) { Text("+", fontSize = 20.sp) }
    }
}

/** A row of swatches plus a hex box. [selected] null is the theme (or no card). */
@Composable
private fun ColorRow(selected: Int?, themeLabel: String, onPick: (Int?) -> Unit) {
    val colors = LocalFleetColors.current
    var hex by remember(selected) { mutableStateOf(selected?.let { WidgetStyles.hex(it) } ?: "") }
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterChip(selected = selected == null, onClick = { onPick(null) }, label = { Text(themeLabel) })
        WidgetStyles.SWATCHES.forEach { c ->
            val isOn = selected != null && (selected and 0xFFFFFF) == (c and 0xFFFFFF)
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color(c))
                    .border(if (isOn) 3.dp else 1.dp, if (isOn) colors.primary else colors.muted, CircleShape)
                    .clickable { onPick(c) },
            )
        }
        Spacer(Modifier.width(4.dp))
        OutlinedTextField(
            value = hex,
            onValueChange = { v ->
                hex = v.take(9)
                WidgetStyles.parseHex(hex)?.let { onPick(it or (0xFF shl 24)) }
            },
            label = { Text("#hex") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
            modifier = Modifier.width(120.dp),
        )
    }
}

private fun previewFamily(f: WidgetFont): FontFamily =
    when (f) {
        WidgetFont.THEME, WidgetFont.SANS, WidgetFont.MEDIUM, WidgetFont.CONDENSED, WidgetFont.CASUAL -> FontFamily.SansSerif
        WidgetFont.SERIF -> FontFamily.Serif
        WidgetFont.MONO -> FontFamily.Monospace
    }
