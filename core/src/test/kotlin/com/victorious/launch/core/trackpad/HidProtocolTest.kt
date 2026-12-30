package com.victorious.launch.core.trackpad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HidProtocolTest {
    private val debug = HidProtocol.KEYBOARD_DEBUG_CERT_SHA256

    @Test
    fun messageCodesAndFields() {
        assertEquals(1, HidMessage.Move(3, -2).what)
        assertEquals(mapOf("dx" to 3, "dy" to -2), HidMessage.Move(3, -2).fields)
        assertEquals(2, HidMessage.Click(1).what)
        assertEquals(mapOf<String, Any>("button" to 1), HidMessage.Click(1).fields)
        assertEquals(mapOf<String, Any>("button" to 1, "down" to true), HidMessage.Click(1, down = true).fields)
        assertEquals(mapOf<String, Any>("button" to 1, "up" to true), HidMessage.Click(1, up = true).fields)
        assertEquals(mapOf<String, Any>("wheel" to -1), HidMessage.Scroll(-1).fields)
        assertEquals(4, HidMessage.Text("hi").what)
        assertEquals(mapOf<String, Any>("text" to "hi"), HidMessage.Text("hi").fields)
        assertEquals(mapOf<String, Any>("keycode" to 67, "meta" to 0), HidMessage.Key(67).fields)
        assertEquals(6, HidMessage.StatusRequest.what)
        assertEquals("com.victorious.keyboard.action.HID_INPUT", HidProtocol.ACTION)
    }

    @Test
    fun typedTextIsNotInToString() {
        assertFalse(HidMessage.Text("secret words").toString().contains("secret"))
    }

    @Test
    fun certCheck() {
        assertTrue(HidProtocol.isTrustedKeyboard("com.victorious.keyboard.debug", listOf(debug)))
        assertTrue(HidProtocol.isTrustedKeyboard("com.victorious.keyboard", listOf(debug.lowercase().replace(":", ""))))
        assertFalse(HidProtocol.isTrustedKeyboard("com.victorious.keyboard.debug", listOf("00:11:22")))
        assertFalse(HidProtocol.isTrustedKeyboard("com.victorious.keyboard.debug", emptyList()))
        assertFalse(HidProtocol.isTrustedKeyboard("com.example.other", listOf(debug)))
        assertFalse(HidProtocol.isTrustedKeyboard(null, listOf(debug)))
        // No release cert yet, so a "TBD" or blank value can never match.
        assertNull(HidProtocol.KEYBOARD_RELEASE_CERT_SHA256)
        assertFalse(HidProtocol.isTrustedKeyboard("com.victorious.keyboard", listOf("TBD")))
        assertFalse(HidProtocol.isTrustedKeyboard("com.victorious.keyboard", listOf("")))
    }

    @Test
    fun packageChoicePrefersReleaseThenDebug() {
        assertEquals(
            "com.victorious.keyboard.debug",
            HidProtocol.choosePackage(mapOf("com.victorious.keyboard.debug" to listOf(debug))),
        )
        assertNull(HidProtocol.choosePackage(mapOf("com.victorious.keyboard" to listOf("AA:BB"))))
        assertNull(HidProtocol.choosePackage(emptyMap()))
    }

    @Test
    fun statusParsing() {
        val usb = HidStatus.parse("usb", connected = true, enabled = true)
        assertEquals(HidTransport.USB, usb.transport)
        assertTrue(usb.canSend)
        assertEquals("USB · connected", usb.label())
        assertEquals("Bluetooth · connected", HidStatus.parse("bluetooth", true, true).label())
        assertFalse(HidStatus.parse("usb", true, false).canSend)
        assertFalse(HidStatus.parse("none", false, true).canSend)
        assertEquals("Victorious Keyboard isn't connected yet", HidStatus.NOT_BOUND.label())
        assertFalse(HidStatus.NOT_BOUND.canSend)
        assertEquals(HidTransport.NONE, HidStatus.parse("weird", true, true).transport)
    }

    @Test
    fun batchingCarriesFractions() {
        val b = MoveBatcher(sensitivityPct = 100)
        b.add(0.4f, 0f)
        assertNull(b.flush())
        b.add(0.4f, 0f)
        assertNull(b.flush())
        b.add(0.4f, 0f)
        assertEquals(HidMessage.Move(1, 0), b.flush())
        // Negative movement carries too.
        b.add(-0.6f, -0.6f)
        assertNull(b.flush())
        b.add(-0.6f, -0.6f)
        assertEquals(HidMessage.Move(-1, -1), b.flush())
    }

    @Test
    fun batchingOneMovePerFrameAndSensitivity() {
        val b = MoveBatcher(sensitivityPct = 200)
        repeat(5) { b.add(1f, 2f) }
        assertEquals(HidMessage.Move(10, 20), b.flush())
        assertNull(b.flush())
        val slow = MoveBatcher(sensitivityPct = 50)
        slow.add(3f, 0f)
        assertEquals(HidMessage.Move(1, 0), slow.flush())
        slow.add(1f, 0f)
        assertEquals(HidMessage.Move(1, 0), slow.flush())
    }

    @Test
    fun accelerationSpeedsUpFastMoves() {
        val plain = MoveBatcher(100, 0)
        val fast = MoveBatcher(100, 100)
        assertEquals(plain.gain(2f), fast.gain(0f) * 1f, 0.0001f)
        assertTrue(fast.gain(20f) > plain.gain(20f))
        assertTrue(fast.gain(1000f) <= 3f)
    }

    @Test
    fun scrollTicks() {
        val s = ScrollBatcher(pxPerTick = 10f)
        assertNull(s.add(-4f))
        assertEquals(HidMessage.Scroll(1), s.add(-7f))
        // 0.1 carried over, minus 2 ticks of downward travel.
        assertEquals(HidMessage.Scroll(-1), s.add(20f))
    }

    private fun run(r: PadGestureRecognizer, vararg steps: List<PadOutput>): List<PadOutput> = steps.flatMap { it }

    @Test
    fun oneFingerDragMoves() {
        val r = PadGestureRecognizer(slopPx = 5f)
        r.down(100f, 100f, 0)
        assertEquals(emptyList<PadOutput>(), r.move(102f, 100f, 1, 10))
        val moved = r.move(120f, 110f, 1, 20)
        assertEquals(listOf(PadOutput.Move(18f, 10f)), moved)
        assertEquals(listOf(PadOutput.Move(5f, 0f)), r.move(125f, 110f, 1, 30))
        assertEquals(emptyList<PadOutput>(), r.up(40))
    }

    @Test
    fun tapIsLeftClick() {
        val r = PadGestureRecognizer(slopPx = 5f)
        r.down(50f, 50f, 0)
        r.move(51f, 50f, 1, 20)
        assertEquals(listOf(PadOutput.Click(1)), r.up(80))
    }

    @Test
    fun twoFingerTapIsRightClick() {
        val r = PadGestureRecognizer(slopPx = 5f)
        r.down(50f, 50f, 0)
        r.pointerDown(60f, 50f, 2)
        assertEquals(listOf(PadOutput.Click(2)), r.up(90))
    }

    @Test
    fun twoFingerDragScrolls() {
        val r = PadGestureRecognizer(slopPx = 5f)
        r.down(50f, 50f, 0)
        r.pointerDown(60f, 50f, 2)
        val out = r.move(60f, 20f, 2, 50)
        assertEquals(listOf(PadOutput.Scroll(-30f)), out)
        r.pointerUp(1, 60f, 20f)
        assertEquals(emptyList<PadOutput>(), r.up(100))
    }

    @Test
    fun doubleTapHoldDrags() {
        val r = PadGestureRecognizer(slopPx = 5f)
        r.down(50f, 50f, 0)
        assertEquals(listOf(PadOutput.Click(1)), r.up(60))
        r.down(51f, 50f, 150)
        assertEquals(emptyList<PadOutput>(), r.holdCheck(300))
        assertEquals(listOf(PadOutput.DragStart), r.holdCheck(500))
        assertTrue(r.dragging)
        assertEquals(listOf(PadOutput.Move(10f, 5f)), r.move(61f, 55f, 1, 520))
        assertEquals(listOf(PadOutput.DragEnd), r.up(700))
        assertFalse(r.dragging)
    }

    @Test
    fun doubleTapAndMoveDragsWithoutWaiting() {
        val r = PadGestureRecognizer(slopPx = 5f)
        r.down(50f, 50f, 0)
        r.up(60)
        r.down(50f, 50f, 150)
        val out = r.move(70f, 50f, 1, 180)
        assertEquals(PadOutput.DragStart, out.first())
        assertEquals(listOf(PadOutput.DragEnd), r.up(300))
    }

    @Test
    fun doubleTapQuickIsSecondClick() {
        val r = PadGestureRecognizer(slopPx = 5f)
        r.down(50f, 50f, 0)
        r.up(60)
        r.down(50f, 50f, 150)
        assertEquals(listOf(PadOutput.Click(1)), r.up(200))
    }

    @Test
    fun lateSecondTapIsNotADrag() {
        val r = PadGestureRecognizer(slopPx = 5f)
        r.down(50f, 50f, 0)
        r.up(60)
        r.down(50f, 50f, 900)
        assertEquals(emptyList<PadOutput>(), r.holdCheck(2000))
        assertFalse(r.dragging)
    }

    @Test
    fun cancelEndsDrag() {
        val r = PadGestureRecognizer(slopPx = 5f)
        r.down(50f, 50f, 0)
        r.up(60)
        r.down(50f, 50f, 100)
        r.holdCheck(500)
        assertEquals(listOf(PadOutput.DragEnd), r.cancel())
    }

    @Test
    fun mappingToMessages() {
        val m = MoveBatcher()
        val s = ScrollBatcher(10f)
        assertEquals(emptyList<HidMessage>(), PadMapping.toMessages(PadOutput.Move(4f, 1f), m, s))
        assertEquals(HidMessage.Move(4, 1), m.flush())
        assertEquals(listOf(HidMessage.Click(2)), PadMapping.toMessages(PadOutput.Click(2), m, s))
        assertEquals(listOf(HidMessage.Click(1, down = true)), PadMapping.toMessages(PadOutput.DragStart, m, s))
        assertEquals(listOf(HidMessage.Click(1, up = true)), PadMapping.toMessages(PadOutput.DragEnd, m, s))
        assertEquals(listOf(HidMessage.Scroll(-3)), PadMapping.toMessages(PadOutput.Scroll(30f), m, s))
        assertEquals(HidMessage.Click(3), PadMapping.button(HidProtocol.BUTTON_MIDDLE))
    }

    @Test
    fun typingDiff() {
        assertEquals(TypingDiff.Edit(0, "a"), TypingDiff.diff("", "a"))
        assertEquals(TypingDiff.Edit(1, ""), TypingDiff.diff("ab", "a"))
        assertEquals(TypingDiff.Edit(1, "x"), TypingDiff.diff("ab", "ax"))
        assertEquals(listOf(HidMessage.Text("hello")), TypingDiff.messages(TypingDiff.Edit(0, "hello")))
        assertEquals(listOf(HidMessage.Key(67), HidMessage.Key(67)), TypingDiff.messages(TypingDiff.Edit(2, "")))
        assertEquals(
            listOf(HidMessage.Text("a"), HidMessage.Key(66), HidMessage.Text("b")),
            TypingDiff.messages(TypingDiff.Edit(0, "a\nb")),
        )
        // Emoji stays whole.
        val emoji = "\uD83D\uDE00"
        assertEquals(TypingDiff.Edit(0, emoji), TypingDiff.diff("", emoji))
        assertEquals(TypingDiff.Edit(1, ""), TypingDiff.diff(emoji, ""))
    }
}
