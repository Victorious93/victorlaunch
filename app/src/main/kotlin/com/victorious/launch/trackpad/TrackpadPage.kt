package com.victorious.launch.trackpad

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import com.victorious.launch.core.trackpad.HidMessage
import com.victorious.launch.core.trackpad.HidProtocol
import com.victorious.launch.core.trackpad.MoveBatcher
import com.victorious.launch.core.trackpad.PadGestureRecognizer
import com.victorious.launch.core.trackpad.PadMapping
import com.victorious.launch.core.trackpad.PadOutput
import com.victorious.launch.core.trackpad.ScrollBatcher
import com.victorious.launch.core.trackpad.TypingDiff
import com.victorious.launch.theme.LocalFleetColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

private val Charcoal = Color(0xFF0B0F1A)
private val NeonCyan = Color(0xFF00E5FF)
private val NeonMagenta = Color(0xFFFF2BD6)

/** Sentinel kept in the hidden typing field so Backspace on an empty field is still seen. */
private const val SENTINEL = "\u200B"

/**
 * Trackpad page on Home: a pad you swipe to, like the Fleet page. Mouse and key input goes to
 * Victorious Keyboard over its HID Messenger service. The pad consumes its own touches, so
 * swiping outside it still changes pages.
 *
 * [onPadTouch] tells Home while a finger is on the pad, so Home's own gestures and infinite
 * scroll leave that touch alone.
 */
@Composable
fun TrackpadPage(
    sensitivityPct: Int,
    accelerationPct: Int,
    onPadTouch: (Boolean) -> Unit,
) {
    val colors = LocalFleetColors.current
    val context = LocalContext.current
    val client = remember { HidClient(context) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> client.bind()
                    Lifecycle.Event.ON_PAUSE -> client.unbind()
                    else -> Unit
                }
            }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) client.bind()
        onDispose {
            lifecycle.removeObserver(observer)
            client.unbind()
            onPadTouch(false)
        }
    }
    // Refresh the status chip while the page is showing.
    LaunchedEffect(Unit) {
        while (true) {
            delay(2_000)
            client.requestStatus()
        }
    }

    val moves = remember { MoveBatcher(sensitivityPct, accelerationPct) }
    moves.sensitivityPct = sensitivityPct
    moves.accelerationPct = accelerationPct
    val scroll = remember { ScrollBatcher() }
    val recognizer = remember { PadGestureRecognizer() }
    val touch = rememberUpdatedState(onPadTouch)

    fun emit(outputs: List<PadOutput>) {
        outputs.forEach { out -> PadMapping.toMessages(out, moves, scroll).forEach { client.send(it) } }
    }

    // One MOVE per frame at most.
    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { }
            moves.flush()?.let { client.send(it) }
        }
    }

    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    var typing by remember { mutableStateOf(false) }
    var field by remember { mutableStateOf(TextFieldValue(SENTINEL, TextRange(SENTINEL.length))) }

    fun sendKey(code: Int, meta: Int = 0) {
        client.send(HidMessage.Key(code, meta))
    }

    Column(
        Modifier.fillMaxSize().imePadding().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Trackpad", color = colors.onBackground, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            StatusChip(client.status.label(), client.status.canSend)
        }
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(28.dp))
                .background(Charcoal)
                .drawBehind {
                    // Soft glow behind the ring.
                    drawRoundRect(
                        brush = Brush.linearGradient(listOf(NeonCyan.copy(alpha = 0.25f), NeonMagenta.copy(alpha = 0.25f))),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(28.dp.toPx()),
                    )
                }
                .border(
                    width = 3.dp,
                    brush = Brush.linearGradient(listOf(NeonCyan, NeonMagenta)),
                    shape = RoundedCornerShape(28.dp),
                )
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        touch.value(true)
                        emit(recognizer.down(down.position.x, down.position.y, down.uptimeMillis))
                        var prevCount = 1
                        var ended = false
                        try {
                            while (true) {
                                // Wake up now and then even if the finger is still, so a held second tap becomes a drag.
                                val event =
                                    withTimeoutOrNull(60) { awaitPointerEvent(PointerEventPass.Main) }
                                if (event == null) {
                                    emit(recognizer.holdCheck(android.os.SystemClock.uptimeMillis()))
                                    continue
                                }
                                val pressed = event.changes.filter { it.pressed }
                                val t = event.changes.maxOf { it.uptimeMillis }
                                event.changes.forEach { it.consume() }
                                if (pressed.isEmpty()) {
                                    val liftedNormally = event.changes.any { it.changedToUp() }
                                    emit(if (liftedNormally) recognizer.up(t) else recognizer.cancel())
                                    ended = true
                                    break
                                }
                                val centre = pressed.fold(Offset.Zero) { acc, c -> acc + c.position } / pressed.size.toFloat()
                                if (pressed.size > prevCount) {
                                    emit(recognizer.pointerDown(centre.x, centre.y, pressed.size))
                                } else if (pressed.size < prevCount) {
                                    recognizer.pointerUp(pressed.size, centre.x, centre.y)
                                } else if (event.changes.any { it.positionChanged() }) {
                                    val p = if (pressed.size == 1) pressed[0].position else centre
                                    emit(recognizer.move(p.x, p.y, pressed.size, t))
                                }
                                emit(recognizer.holdCheck(t))
                                prevCount = pressed.size
                            }
                        } finally {
                            if (!ended) emit(recognizer.cancel())
                            moves.flush()?.let { client.send(it) }
                            touch.value(false)
                        }
                    }
                },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    if (client.status.canSend) "Move, tap to click, two fingers to scroll" else client.status.label(),
                    color = Color(0xFF8A93A6),
                    fontSize = 13.sp,
                )
            }
        }
        // Left, middle and right buttons sit on the pad's bottom edge, outside its gesture area,
        // so pressing one never also counts as a tap on the pad.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PadButton("Left", Modifier.weight(1f)) { client.send(PadMapping.button(HidProtocol.BUTTON_LEFT)) }
            PadButton("Middle", Modifier.weight(1f)) { client.send(PadMapping.button(HidProtocol.BUTTON_MIDDLE)) }
            PadButton("Right", Modifier.weight(1f)) { client.send(PadMapping.button(HidProtocol.BUTTON_RIGHT)) }
        }
        Spacer(Modifier.height(6.dp))
        TextButton(
            onClick = {
                typing = true
                field = TextFieldValue(SENTINEL, TextRange(SENTINEL.length))
                focus.requestFocus()
                keyboard?.show()
            },
        ) {
            Icon(Icons.Outlined.Keyboard, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (typing) "Keyboard" else "Keyboard", color = NeonCyan, fontSize = 14.sp)
        }
        // Hidden typing field: receives the soft keyboard. Its content is never shown or logged.
        BasicTextField(
            value = field,
            onValueChange = { next ->
                val before = field.text.removePrefix(SENTINEL)
                var after = next.text.replace(SENTINEL, "")
                val edit = TypingDiff.diff(before, after)
                TypingDiff.messages(edit).forEach { client.send(it) }
                if (next.text.isEmpty()) after = ""
                field = TextFieldValue(SENTINEL + after, TextRange(SENTINEL.length + after.length))
            },
            keyboardOptions =
                KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Default,
                ),
            modifier =
                Modifier
                    .size(1.dp)
                    .alpha(0f)
                    .focusRequester(focus)
                    .onPreviewKeyEvent { e ->
                        val k = e.nativeKeyEvent
                        if (e.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                        val code = k.keyCode
                        val special =
                            code in
                                setOf(
                                    KeyEvent.KEYCODE_DPAD_UP,
                                    KeyEvent.KEYCODE_DPAD_DOWN,
                                    KeyEvent.KEYCODE_DPAD_LEFT,
                                    KeyEvent.KEYCODE_DPAD_RIGHT,
                                    KeyEvent.KEYCODE_TAB,
                                    KeyEvent.KEYCODE_ESCAPE,
                                    KeyEvent.KEYCODE_FORWARD_DEL,
                                    KeyEvent.KEYCODE_MOVE_HOME,
                                    KeyEvent.KEYCODE_MOVE_END,
                                    KeyEvent.KEYCODE_ENTER,
                                )
                        if (special) {
                            sendKey(code, k.metaState)
                            true
                        } else {
                            false
                        }
                    },
        )
    }
}

@Composable
private fun StatusChip(label: String, live: Boolean) {
    Text(
        label,
        color = if (live) NeonCyan else Color(0xFFB9C0D0),
        fontSize = 11.sp,
        modifier =
            Modifier
                .clip(RoundedCornerShape(50))
                .background(Charcoal)
                .border(1.dp, if (live) NeonCyan else NeonMagenta.copy(alpha = 0.6f), RoundedCornerShape(50))
                .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun PadButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .height(40.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF151B2B))
            .border(1.dp, Brush.horizontalGradient(listOf(NeonCyan.copy(alpha = 0.8f), NeonMagenta.copy(alpha = 0.8f))), RoundedCornerShape(14.dp))
            .pointerInput(label) {
                awaitEachGesture {
                    val d = awaitFirstDown()
                    d.consume()
                    while (true) {
                        val e = awaitPointerEvent()
                        e.changes.forEach { it.consume() }
                        if (e.changes.none { it.pressed }) break
                    }
                    onClick()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color(0xFFE6Faff).let { Color(0xFFE6FAFF) }, fontSize = 13.sp)
    }
}
