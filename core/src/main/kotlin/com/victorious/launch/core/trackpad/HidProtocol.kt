package com.victorious.launch.core.trackpad

import kotlin.math.hypot

/**
 * Launcher side of the Victorious Keyboard HID link.
 *
 * VictorLaunch binds to a Messenger service in Victorious Keyboard (intent action [ACTION]) and
 * sends mouse and key input as `Message.what` codes with the data in the message Bundle. The
 * keyboard turns it into USB or Bluetooth HID reports for the PC. This file holds only the
 * constants, the message shapes and the rules (cert check, batching, gestures), with no Android
 * types, so it can be unit tested on the JVM.
 */
object HidProtocol {
    const val ACTION = "com.victorious.keyboard.action.HID_INPUT"

    /** Release build first, then the debug build the fleet feed ships today. */
    const val PACKAGE_RELEASE = "com.victorious.keyboard"
    const val PACKAGE_DEBUG = "com.victorious.keyboard.debug"
    val PACKAGES: List<String> = listOf(PACKAGE_RELEASE, PACKAGE_DEBUG)

    // Message.what codes.
    const val MSG_MOVE = 1
    const val MSG_CLICK = 2
    const val MSG_SCROLL = 3
    const val MSG_TEXT = 4
    const val MSG_KEY = 5
    const val MSG_STATUS = 6

    // Bundle keys.
    const val KEY_DX = "dx"
    const val KEY_DY = "dy"
    const val KEY_BUTTON = "button"
    const val KEY_DOWN = "down"
    const val KEY_UP = "up"
    const val KEY_WHEEL = "wheel"
    const val KEY_TEXT = "text"
    const val KEY_KEYCODE = "keycode"
    const val KEY_META = "meta"
    const val KEY_TRANSPORT = "transport"
    const val KEY_CONNECTED = "connected"
    const val KEY_ENABLED = "enabled"

    const val BUTTON_LEFT = 1
    const val BUTTON_RIGHT = 2
    const val BUTTON_MIDDLE = 3

    // Android KeyEvent codes, copied so this file stays free of Android types.
    const val KEYCODE_DPAD_UP = 19
    const val KEYCODE_DPAD_DOWN = 20
    const val KEYCODE_DPAD_LEFT = 21
    const val KEYCODE_DPAD_RIGHT = 22
    const val KEYCODE_TAB = 61
    const val KEYCODE_ENTER = 66
    const val KEYCODE_DEL = 67
    const val KEYCODE_ESCAPE = 111
    const val KEYCODE_FORWARD_DEL = 112
    const val KEYCODE_MOVE_HOME = 122
    const val KEYCODE_MOVE_END = 123

    /** Victorious Keyboard's debug signing certificate, SHA-256. */
    const val KEYBOARD_DEBUG_CERT_SHA256 =
        "47:1E:AD:6B:3F:96:7E:F3:C8:63:EF:49:08:74:8B:3B:E3:63:F9:1D:75:0B:FD:B1:E9:28:05:BC:F1:6B:AF:4F"

    /**
     * RELEASE CERT SLOT: Victorious Keyboard has no release signing key yet. When it does, put the
     * release certificate's SHA-256 here (colon-separated, like the debug one). While it is null,
     * no release-signed keyboard is trusted and the link stays off for it.
     */
    val KEYBOARD_RELEASE_CERT_SHA256: String? = null

    /** The keyboard accepts about 250 messages a second; one MOVE per frame is far below that. */
    const val MAX_MESSAGES_PER_SECOND = 250

    fun normalizeCert(cert: String): String = cert.replace(":", "").replace(" ", "").lowercase()

    /** The pinned certificates that count. A blank or "TBD" slot never matches. */
    fun pinnedCerts(): Set<String> =
        listOfNotNull(KEYBOARD_DEBUG_CERT_SHA256, KEYBOARD_RELEASE_CERT_SHA256)
            .filter { it.isNotBlank() && !it.equals("TBD", ignoreCase = true) }
            .map { normalizeCert(it) }
            .filter { it.length == 64 }
            .toSet()

    /**
     * True only for a known keyboard package whose signing certificates include a pinned one.
     * Checked before binding; anything else is treated as "not connected".
     */
    fun isTrustedKeyboard(packageName: String?, certs: List<String>): Boolean {
        if (packageName == null || packageName !in PACKAGES) return false
        val pinned = pinnedCerts()
        if (pinned.isEmpty()) return false
        return certs.any { normalizeCert(it) in pinned }
    }

    /** Picks the keyboard package to bind: release first, then debug, only if trusted. */
    fun choosePackage(installedCerts: Map<String, List<String>>): String? =
        PACKAGES.firstOrNull { pkg -> installedCerts[pkg]?.let { isTrustedKeyboard(pkg, it) } == true }
}

/** One message to the keyboard. [fields] are the Bundle entries (Int, Boolean or String). */
sealed class HidMessage {
    abstract val what: Int
    abstract val fields: Map<String, Any>

    data class Move(val dx: Int, val dy: Int) : HidMessage() {
        override val what get() = HidProtocol.MSG_MOVE
        override val fields get() = mapOf<String, Any>(HidProtocol.KEY_DX to dx, HidProtocol.KEY_DY to dy)
    }

    /**
     * A button. With neither [down] nor [up] it is a full click (press and release). For a drag,
     * send down = true, move, then up = true.
     */
    data class Click(val button: Int, val down: Boolean? = null, val up: Boolean? = null) : HidMessage() {
        override val what get() = HidProtocol.MSG_CLICK
        override val fields
            get() =
                buildMap<String, Any> {
                    put(HidProtocol.KEY_BUTTON, button)
                    if (down != null) put(HidProtocol.KEY_DOWN, down)
                    if (up != null) put(HidProtocol.KEY_UP, up)
                }
    }

    /** Wheel ticks; positive scrolls up (away from the user), like Android's AXIS_VSCROLL. */
    data class Scroll(val wheel: Int) : HidMessage() {
        override val what get() = HidProtocol.MSG_SCROLL
        override val fields get() = mapOf<String, Any>(HidProtocol.KEY_WHEEL to wheel)
    }

    /** Typed characters. Never log [text]. */
    data class Text(val text: String) : HidMessage() {
        override val what get() = HidProtocol.MSG_TEXT
        override val fields get() = mapOf<String, Any>(HidProtocol.KEY_TEXT to text)
        override fun toString(): String = "Text(length=${text.length})"
    }

    data class Key(val keycode: Int, val meta: Int = 0) : HidMessage() {
        override val what get() = HidProtocol.MSG_KEY
        override val fields get() = mapOf<String, Any>(HidProtocol.KEY_KEYCODE to keycode, HidProtocol.KEY_META to meta)
    }

    /** Ask for status; the request carries replyTo and the keyboard answers with what = 6. */
    data object StatusRequest : HidMessage() {
        override val what get() = HidProtocol.MSG_STATUS
        override val fields get() = emptyMap<String, Any>()
    }
}

enum class HidTransport { USB, BLUETOOTH, NONE }

/** The keyboard's answer to STATUS. */
data class HidStatus(
    val transport: HidTransport,
    val connected: Boolean,
    val enabled: Boolean,
    /** True once the launcher is bound to the keyboard's service. */
    val bound: Boolean = true,
) {
    /** Input is sent only when bound, the keyboard says a PC is connected, and the link is switched on. */
    val canSend: Boolean get() = bound && connected && enabled && transport != HidTransport.NONE

    fun label(): String =
        when {
            !bound -> "Victorious Keyboard isn't connected yet"
            !enabled -> "Trackpad link is off in Victorious Keyboard"
            !connected || transport == HidTransport.NONE -> "Victorious Keyboard isn't connected to a PC yet"
            transport == HidTransport.USB -> "USB · connected"
            else -> "Bluetooth · connected"
        }

    companion object {
        val NOT_BOUND = HidStatus(HidTransport.NONE, connected = false, enabled = false, bound = false)

        fun parse(transport: String?, connected: Boolean, enabled: Boolean): HidStatus =
            HidStatus(
                when (transport?.lowercase()) {
                    "usb" -> HidTransport.USB
                    "bluetooth" -> HidTransport.BLUETOOTH
                    else -> HidTransport.NONE
                },
                connected,
                enabled,
            )
    }
}

/**
 * Collects finger movement and gives out at most one MOVE per frame. Leftover fractions carry to
 * the next frame, so slow drags still move the pointer. [sensitivityPct] scales movement
 * (100 = one pointer pixel per finger pixel); [accelerationPct] speeds up fast swipes.
 */
class MoveBatcher(
    sensitivityPct: Int = 100,
    accelerationPct: Int = 0,
) {
    var sensitivityPct: Int = sensitivityPct.coerceIn(SENSITIVITY)
        set(value) {
            field = value.coerceIn(SENSITIVITY)
        }
    var accelerationPct: Int = accelerationPct.coerceIn(ACCELERATION)
        set(value) {
            field = value.coerceIn(ACCELERATION)
        }

    private var accX = 0f
    private var accY = 0f

    fun add(dx: Float, dy: Float) {
        if (dx == 0f && dy == 0f) return
        val gain = gain(hypot(dx, dy))
        accX += dx * gain
        accY += dy * gain
    }

    /** Pointer gain for a finger step of [stepPx] pixels in one event. */
    fun gain(stepPx: Float): Float {
        val base = sensitivityPct / 100f
        // Acceleration grows with speed, capped at 3x so a flick stays controllable.
        val boost = 1f + (accelerationPct / 100f) * (stepPx / 12f).coerceIn(0f, 2f)
        return base * boost
    }

    fun hasPending(): Boolean = accX.toInt() != 0 || accY.toInt() != 0

    /** The MOVE for this frame, or null when less than a whole pixel is pending. */
    fun flush(): HidMessage.Move? {
        val ix = accX.toInt()
        val iy = accY.toInt()
        accX -= ix
        accY -= iy
        return if (ix == 0 && iy == 0) null else HidMessage.Move(ix, iy)
    }

    fun reset() {
        accX = 0f
        accY = 0f
    }

    companion object {
        val SENSITIVITY = 25..300
        val ACCELERATION = 0..100
    }
}

/** Turns two-finger vertical travel into whole wheel ticks, carrying the remainder. */
class ScrollBatcher(private val pxPerTick: Float = 28f) {
    private var acc = 0f

    /** [dy] is finger travel in pixels, positive downward. Fingers moving up scroll up. */
    fun add(dy: Float): HidMessage.Scroll? {
        acc += -dy / pxPerTick
        val ticks = acc.toInt()
        acc -= ticks
        return if (ticks == 0) null else HidMessage.Scroll(ticks)
    }

    fun reset() {
        acc = 0f
    }
}

/** What the pad decided a touch means. */
sealed interface PadOutput {
    data class Move(val dx: Float, val dy: Float) : PadOutput
    data class Scroll(val dy: Float) : PadOutput
    data class Click(val button: Int) : PadOutput
    data object DragStart : PadOutput
    data object DragEnd : PadOutput
}

/**
 * Touch state machine for the pad. Feed it pointer positions (pixels, uptime in ms) and send the
 * [PadOutput]s it returns.
 *
 * - one finger moving: pointer MOVE
 * - one finger tap: left click
 * - two-finger tap: right click
 * - two fingers moving up or down: scroll
 * - tap, then touch again quickly and hold or move: drag (left button down, moves, up on lift)
 * - tap, then tap again quickly and lift: a second left click
 */
class PadGestureRecognizer(
    private val slopPx: Float = 10f,
    private val doubleTapMs: Long = 300L,
    private val tapMaxMs: Long = 300L,
) {
    private enum class Mode { IDLE, ONE, TWO, SECOND, DRAG, IGNORE }

    private var mode = Mode.IDLE
    private var pointers = 0
    private var downMs = 0L
    private var startX = 0f
    private var startY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var moved = false
    private var maxPointers = 0
    private var twoTravel = 0f
    private var lastTapUpMs = -1L
    private var lastTapX = 0f
    private var lastTapY = 0f

    val dragging: Boolean get() = mode == Mode.DRAG

    /** First finger of a new touch. */
    fun down(x: Float, y: Float, tMs: Long): List<PadOutput> {
        pointers = 1
        maxPointers = 1
        downMs = tMs
        startX = x
        startY = y
        lastX = x
        lastY = y
        moved = false
        twoTravel = 0f
        val secondTap =
            lastTapUpMs >= 0 && tMs - lastTapUpMs in 0..doubleTapMs &&
                hypot(x - lastTapX, y - lastTapY) <= slopPx * 4
        mode = if (secondTap) Mode.SECOND else Mode.ONE
        lastTapUpMs = -1L
        return emptyList()
    }

    /** Another finger landed. [cx], [cy] is the centre of all fingers down. */
    fun pointerDown(cx: Float, cy: Float, count: Int): List<PadOutput> {
        pointers = count
        maxPointers = maxOf(maxPointers, count)
        val out = mutableListOf<PadOutput>()
        if (mode == Mode.DRAG) out += PadOutput.DragEnd
        if (mode != Mode.IGNORE) mode = Mode.TWO
        startX = cx
        startY = cy
        lastX = cx
        lastY = cy
        moved = false
        return out
    }

    /**
     * Fingers moved. For one finger, [x], [y] is that finger; for more, the centre of them.
     * [count] is how many fingers are down.
     */
    fun move(x: Float, y: Float, count: Int, tMs: Long): List<PadOutput> {
        val dx = x - lastX
        val dy = y - lastY
        lastX = x
        lastY = y
        pointers = count
        val out = mutableListOf<PadOutput>()
        when (mode) {
            Mode.ONE -> {
                if (!moved && hypot(x - startX, y - startY) > slopPx) moved = true
                if (moved) out += PadOutput.Move(dx, dy)
            }
            Mode.SECOND -> {
                if (!moved && hypot(x - startX, y - startY) > slopPx) {
                    moved = true
                    mode = Mode.DRAG
                    out += PadOutput.DragStart
                    out += PadOutput.Move(x - startX, y - startY)
                }
            }
            Mode.DRAG -> out += PadOutput.Move(dx, dy)
            Mode.TWO -> {
                twoTravel += dy
                if (!moved && (hypot(x - startX, y - startY) > slopPx || kotlin.math.abs(twoTravel) > slopPx)) moved = true
                if (moved && dy != 0f) out += PadOutput.Scroll(dy)
            }
            else -> Unit
        }
        return out
    }

    /** A finger lifted while others stay down. */
    fun pointerUp(count: Int, cx: Float, cy: Float): List<PadOutput> {
        pointers = count
        lastX = cx
        lastY = cy
        return emptyList()
    }

    /** The last finger lifted. */
    fun up(tMs: Long): List<PadOutput> {
        val out = mutableListOf<PadOutput>()
        val quick = tMs - downMs <= tapMaxMs
        when (mode) {
            Mode.ONE ->
                if (!moved && quick) {
                    out += PadOutput.Click(HidProtocol.BUTTON_LEFT)
                    lastTapUpMs = tMs
                    lastTapX = startX
                    lastTapY = startY
                }
            Mode.SECOND ->
                if (!moved) {
                    // Tap then quick tap: a second left click.
                    out += PadOutput.Click(HidProtocol.BUTTON_LEFT)
                }
            Mode.DRAG -> out += PadOutput.DragEnd
            Mode.TWO ->
                if (!moved && quick && maxPointers == 2) out += PadOutput.Click(HidProtocol.BUTTON_RIGHT)
            else -> Unit
        }
        mode = Mode.IDLE
        pointers = 0
        return out
    }

    /** The touch was cancelled (for example the page swiped away). Ends a drag cleanly. */
    fun cancel(): List<PadOutput> {
        val out = if (mode == Mode.DRAG) listOf(PadOutput.DragEnd) else emptyList()
        mode = Mode.IDLE
        pointers = 0
        lastTapUpMs = -1L
        return out
    }

    /** Call once per frame while the second touch is held: holding still past [tapMaxMs] starts a drag. */
    fun holdCheck(tMs: Long): List<PadOutput> {
        if (mode == Mode.SECOND && !moved && tMs - downMs > tapMaxMs) {
            mode = Mode.DRAG
            return listOf(PadOutput.DragStart)
        }
        return emptyList()
    }
}

/** Turns pad decisions into keyboard messages. Moves go through [moves]; the rest map directly. */
object PadMapping {
    fun toMessages(output: PadOutput, moves: MoveBatcher, scroll: ScrollBatcher): List<HidMessage> =
        when (output) {
            is PadOutput.Move -> {
                moves.add(output.dx, output.dy)
                emptyList()
            }
            is PadOutput.Scroll -> listOfNotNull(scroll.add(output.dy))
            is PadOutput.Click -> listOf(HidMessage.Click(output.button))
            PadOutput.DragStart -> listOf(HidMessage.Click(HidProtocol.BUTTON_LEFT, down = true))
            PadOutput.DragEnd -> listOf(HidMessage.Click(HidProtocol.BUTTON_LEFT, up = true))
        }

    fun button(button: Int): HidMessage = HidMessage.Click(button)
}

/**
 * Works out what changed between two versions of the hidden typing field, so typed characters go
 * as TEXT and deletions as Backspace keys. Enter typed on the keyboard arrives as a newline or as
 * an IME action.
 */
object TypingDiff {
    data class Edit(val deleted: Int, val inserted: String)

    fun diff(before: String, after: String): Edit {
        var p = 0
        val max = minOf(before.length, after.length)
        while (p < max && before[p] == after[p]) p++
        // Don't split a surrogate pair.
        if (p > 0 && p < before.length && Character.isLowSurrogate(before[p]) && Character.isHighSurrogate(before[p - 1])) p--
        var s = 0
        while (s < max - p && before[before.length - 1 - s] == after[after.length - 1 - s]) s++
        if (s > 0 && Character.isLowSurrogate(before[before.length - s]) && before.length - s - 1 >= 0 &&
            Character.isHighSurrogate(before[before.length - s - 1])
        ) {
            s--
        }
        val removed = before.substring(p, before.length - s)
        // Count deleted characters, not UTF-16 units, so one emoji is one Backspace.
        return Edit(removed.codePointCount(0, removed.length), after.substring(p, after.length - s))
    }

    /** Messages for an edit of the hidden field. */
    fun messages(edit: Edit): List<HidMessage> {
        val out = mutableListOf<HidMessage>()
        repeat(edit.deleted.coerceAtMost(MAX_DELETES)) { out += HidMessage.Key(HidProtocol.KEYCODE_DEL) }
        val text = edit.inserted
        if (text.isEmpty()) return out
        val parts = text.split('\n')
        parts.forEachIndexed { i, part ->
            val clean = part.replace("\r", "")
            if (clean.isNotEmpty()) out += HidMessage.Text(clean)
            if (i < parts.size - 1) out += HidMessage.Key(HidProtocol.KEYCODE_ENTER)
        }
        return out
    }

    private const val MAX_DELETES = 200
}
