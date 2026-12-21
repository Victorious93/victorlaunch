package com.victorious.launch.core

import com.victorious.launch.core.launcher.HomeLayoutConfig
import com.victorious.launch.core.launcher.PageTransform
import com.victorious.launch.core.launcher.ScrollEffect
import com.victorious.launch.core.launcher.ScrollEffects
import org.junit.Assert.assertEquals
import org.junit.Test

class ScrollEffectTest {
    @Test
    fun pageInViewIsUntouchedForEveryEffect() {
        ScrollEffect.entries.forEach { e ->
            val t = ScrollEffects.transform(e, 0f)
            assertEquals(1f, t.alpha, 0f)
            assertEquals(1f, t.scale, 0f)
            assertEquals(0f, t.rotationY, 0f)
            assertEquals(0f, t.translationXFraction, 0f)
        }
    }

    @Test
    fun slideChangesNothing() {
        assertEquals(PageTransform(), ScrollEffects.transform(ScrollEffect.SLIDE, 0.6f))
    }

    @Test
    fun cubeTurnsAboutTheSharedEdge() {
        val right = ScrollEffects.transform(ScrollEffect.CUBE, 0.5f)
        assertEquals(45f, right.rotationY, 0.001f)
        assertEquals(0f, right.pivotXFraction, 0f)
        val left = ScrollEffects.transform(ScrollEffect.CUBE, -1f)
        assertEquals(-90f, left.rotationY, 0.001f)
        assertEquals(1f, left.pivotXFraction, 0f)
    }

    @Test
    fun fadeCrossFadesInPlace() {
        val t = ScrollEffects.transform(ScrollEffect.FADE, 0.25f)
        assertEquals(0.75f, t.alpha, 0.001f)
        assertEquals(-0.25f, t.translationXFraction, 0.001f)
        assertEquals(0f, ScrollEffects.transform(ScrollEffect.FADE, 3f).alpha, 0.001f)
    }

    @Test
    fun zoomShrinksAndDims() {
        val t = ScrollEffects.transform(ScrollEffect.ZOOM, -1f)
        assertEquals(0.85f, t.scale, 0.001f)
        assertEquals(0.5f, t.alpha, 0.001f)
    }

    @Test
    fun storedInLayoutConfig() {
        assertEquals(ScrollEffect.SLIDE, HomeLayoutConfig().scrollEffect)
        ScrollEffect.entries.forEach { e ->
            assertEquals(e, HomeLayoutConfig.decode(HomeLayoutConfig(scrollEffect = e).encode()).scrollEffect)
        }
        assertEquals(ScrollEffect.SLIDE, HomeLayoutConfig.decode("scrollEffect=SPIN").scrollEffect)
    }
}
