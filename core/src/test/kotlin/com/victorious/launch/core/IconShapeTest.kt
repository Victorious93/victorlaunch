package com.victorious.launch.core

import com.victorious.launch.core.launcher.HomeLayoutConfig
import com.victorious.launch.core.launcher.IconShape
import com.victorious.launch.core.launcher.IconShapes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class IconShapeTest {
    @Test
    fun defaultIsCircleAndUnknownFallsBack() {
        assertEquals(IconShape.CIRCLE, HomeLayoutConfig().iconShape)
        assertEquals(IconShape.CIRCLE, IconShape.fromName("BLOB"))
        assertEquals(IconShape.CIRCLE, IconShape.fromName(null))
        assertEquals(IconShape.TEARDROP, IconShape.fromName("TEARDROP"))
    }

    @Test
    fun roundTripsThroughLayoutConfig() {
        IconShape.entries.forEach { shape ->
            val cfg = HomeLayoutConfig(iconShape = shape)
            assertEquals(shape, HomeLayoutConfig.decode(cfg.encode()).iconShape)
        }
        assertEquals(IconShape.CIRCLE, HomeLayoutConfig.decode("iconShape=nope").iconShape)
    }

    @Test
    fun radiiStayInRange() {
        IconShape.entries.forEach { s ->
            listOf(s.topStartPct, s.topEndPct, s.bottomEndPct, s.bottomStartPct).forEach { assertTrue(it in 0..50) }
        }
        assertEquals(4.0, IconShape.SQUIRCLE.superellipse, 0.0)
    }

    @Test
    fun superellipseFillsTheBoxSymmetrically() {
        val pts = IconShapes.superellipse(4.0, 100f, points = 64)
        assertEquals(64, pts.size)
        pts.forEach { (x, y) ->
            assertTrue(x in -0.01f..100.01f && y in -0.01f..100.01f)
        }
        // Touches the middle of each side.
        assertEquals(100f, pts[0].first, 0.01f)
        assertEquals(50f, pts[0].second, 0.01f)
        assertEquals(100f, pts[16].second, 0.01f)
        assertEquals(0f, pts[32].first, 0.01f)
        // At 45 degrees a squircle reaches about 0.84 of the half-size, a circle only 0.71.
        val (cx, cy) = pts[8]
        assertTrue(abs(cx - 50f) > 35.4f && abs(cy - 50f) > 35.4f)
    }
}
