package com.victorious.launch.core

import com.victorious.launch.core.launcher.FolderPreviews
import com.victorious.launch.core.launcher.FolderShape
import com.victorious.launch.core.launcher.FolderStyle
import com.victorious.launch.core.launcher.HomeLayoutConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderStyleTest {
    @Test
    fun defaultsMatchTheOldLookAndAreStored() {
        val d = HomeLayoutConfig()
        assertEquals(FolderStyle.GRID, d.folderStyle)
        assertEquals(FolderShape.ROUNDED, d.folderShape)
        assertEquals(FolderStyle.GRID, HomeLayoutConfig.decode("dockIcons=5").folderStyle)
        assertEquals(FolderStyle.GRID, FolderStyle.fromName("SPIRAL"))
        val c = HomeLayoutConfig(folderStyle = FolderStyle.FAN, folderShape = FolderShape.CIRCLE)
        val back = HomeLayoutConfig.decode(c.encode())
        assertEquals(FolderStyle.FAN, back.folderStyle)
        assertEquals(FolderShape.CIRCLE, back.folderShape)
    }

    @Test
    fun everySlotStaysInsideTheBox() {
        FolderStyle.entries.forEach { s ->
            for (n in 0..6) {
                val slots = FolderPreviews.slots(s, n)
                assertEquals("$s $n", minOf(n, FolderPreviews.MAX), slots.size)
                slots.forEach { p ->
                    assertTrue("$s $n $p", p.x >= 0f && p.y >= 0f && p.x + p.size <= 1.0001f && p.y + p.size <= 1.0001f)
                }
            }
        }
    }

    @Test
    fun gridIsTwoByTwoAndStackDrawsTheFirstAppLast() {
        val g = FolderPreviews.slots(FolderStyle.GRID, 4)
        assertEquals(listOf(0f, 0.5f, 0f, 0.5f), g.map { it.x })
        assertEquals(listOf(0f, 0f, 0.5f, 0.5f), g.map { it.y })
        val s = FolderPreviews.slots(FolderStyle.STACK, 3)
        // Drawn in list order; the first app (front) comes last, at the top-left.
        assertEquals(0f, s.last().x, 0.0001f)
    }
}
