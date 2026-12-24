package com.victorious.launch.core

import com.victorious.launch.core.backup.WorkspaceItem
import com.victorious.launch.core.launcher.WidgetEdit
import com.victorious.launch.core.launcher.WidgetFont
import com.victorious.launch.core.launcher.WidgetStyle
import com.victorious.launch.core.launcher.WidgetStyles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetEditTest {
    private val app = WorkspaceItem("a.a", 0, 0, page = 0)
    private val widget = WorkspaceItem("", 1, 0, kind = WorkspaceItem.KIND_WIDGET, page = 0, widgetId = 9, spanX = 2, spanY = 2)
    private val other = WorkspaceItem("a.b", 3, 0, page = 0)
    private val elsewhere = WorkspaceItem("a.c", 0, 0, page = 1)
    private val home = listOf(app, widget, other, elsewhere)

    @Test
    fun resizeKeepsInsideTheGrid() {
        val out = WidgetEdit.resize(home, widget.itemId(), 9, 9, columns = 4, rows = 5)
        val w = out.single { it.kind == WorkspaceItem.KIND_WIDGET }
        assertEquals(4, w.spanX)
        assertEquals(5, w.spanY)
        val small = WidgetEdit.resize(home, widget.itemId(), 0, -3, columns = 4, rows = 5).single { it.kind == WorkspaceItem.KIND_WIDGET }
        assertEquals(1, small.spanX)
        assertEquals(1, small.spanY)
    }

    @Test
    fun resizeByStepsAndLeavesAppsAlone() {
        val w = WidgetEdit.resizeBy(home, widget.itemId(), 1, -1, columns = 4).single { it.kind == WorkspaceItem.KIND_WIDGET }
        assertEquals(3, w.spanX)
        assertEquals(1, w.spanY)
        assertSame(home, WidgetEdit.resizeBy(home, app.itemId(), 1, 1, columns = 4))
        assertSame(home, WidgetEdit.resize(home, widget.itemId(), 2, 2, columns = 4))
    }

    @Test
    fun rowsCapAtSix() {
        assertEquals(6, WidgetEdit.maxSpanY(8))
        assertEquals(6, WidgetEdit.maxSpanX(9))
    }

    @Test
    fun dragNeedsHalfACell() {
        assertEquals(0, WidgetEdit.cellsFor(40f, 100f))
        assertEquals(1, WidgetEdit.cellsFor(60f, 100f))
        assertEquals(-2, WidgetEdit.cellsFor(-180f, 100f))
        assertEquals(0, WidgetEdit.cellsFor(500f, 0f))
    }

    @Test
    fun droppingOnALaterItemPutsItAfterAndOnAnEarlierOneBefore() {
        assertEquals(listOf(app, other, widget, elsewhere), WidgetEdit.moveTo(home, widget.itemId(), other.itemId()))
        assertEquals(listOf(widget, app, other, elsewhere), WidgetEdit.moveTo(home, widget.itemId(), app.itemId()))
    }

    @Test
    fun noMoveAcrossPagesOrOntoItself() {
        assertSame(home, WidgetEdit.moveTo(home, widget.itemId(), elsewhere.itemId()))
        assertSame(home, WidgetEdit.moveTo(home, widget.itemId(), widget.itemId()))
        assertSame(home, WidgetEdit.moveTo(home, "missing", app.itemId()))
    }

    @Test
    fun styleRoundTrips() {
        val style =
            WidgetStyle(
                font = WidgetFont.MONO,
                bold = true,
                textScalePct = 120,
                titleColor = 0xFFE840FF.toInt(),
                textColor = 0xFFFFFFFF.toInt(),
                keepStatusColor = false,
                cardColor = 0xFF000000.toInt(),
                cardAlphaPct = 40,
            )
        assertEquals(style, WidgetStyles.decode(WidgetStyles.encode(style)))
        assertEquals("", WidgetStyles.encode(WidgetStyle()))
        assertTrue(WidgetStyles.decode("").isDefault)
    }

    @Test
    fun decodeSkipsJunkAndClamps() {
        val s = WidgetStyles.decode("font=COMIC;scale=999;alpha=-4;title=zz;what=ever;bold")
        assertEquals(WidgetFont.THEME, s.font)
        assertEquals(WidgetStyles.TEXT_SCALE.last, s.textScalePct)
        assertEquals(0, s.cardAlphaPct)
        assertNull(s.titleColor)
        assertFalse(s.bold)
    }

    @Test
    fun cardUsesThemeUnlessChosen() {
        val tile = 0xCC112233.toInt()
        assertEquals(tile, WidgetStyles.cardArgb(WidgetStyle(), tile))
        assertEquals(0xCCFF0000.toInt(), WidgetStyles.cardArgb(WidgetStyle(cardColor = 0xFFFF0000.toInt()), tile))
        assertEquals(0x00112233, WidgetStyles.cardArgb(WidgetStyle(cardAlphaPct = 0), tile))
        assertEquals(0xFF112233.toInt(), WidgetStyles.cardArgb(WidgetStyle(cardAlphaPct = 100), tile))
    }

    @Test
    fun hexParsing() {
        assertEquals(0xFF00E5FF.toInt(), WidgetStyles.parseHex("#00e5ff"))
        assertEquals(0x8000E5FF.toInt(), WidgetStyles.parseHex("8000E5FF"))
        assertNull(WidgetStyles.parseHex("#12345"))
        assertNull(WidgetStyles.parseHex("#GGGGGG"))
        assertEquals("#00E5FF", WidgetStyles.hex(0xFF00E5FF.toInt()))
    }

    @Test
    fun textScaleSteps() {
        assertEquals(110, WidgetStyles.stepScale(100, up = true))
        assertEquals(WidgetStyles.TEXT_SCALE.first, WidgetStyles.stepScale(WidgetStyles.TEXT_SCALE.first, up = false))
        assertEquals(13f * 1.5f, WidgetStyles.scaledSp(13f, 150), 0.001f)
    }
}
