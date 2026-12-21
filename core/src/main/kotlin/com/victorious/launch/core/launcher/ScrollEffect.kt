package com.victorious.launch.core.launcher

import kotlin.math.abs

/** How home pages move as you swipe between them, Nova style. SLIDE is the plain default. */
enum class ScrollEffect(val title: String) {
    SLIDE("Slide"),
    CUBE("Cube"),
    FADE("Fade"),
    ZOOM("Zoom"),
    ;

    companion object {
        val DEFAULT = SLIDE

        fun fromName(name: String?): ScrollEffect = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

/**
 * Layer values for one page. [translationXFraction] is a share of the page width added on top of
 * the pager's own movement; [pivotXFraction] is 0 for the left edge and 1 for the right.
 */
data class PageTransform(
    val alpha: Float = 1f,
    val scale: Float = 1f,
    val rotationY: Float = 0f,
    val translationXFraction: Float = 0f,
    val pivotXFraction: Float = 0.5f,
)

object ScrollEffects {
    const val CUBE_DEGREES = 90f
    const val ZOOM_MIN = 0.85f

    /**
     * [position] is the page's place relative to the one in view: 0 in view, -1 one page to the
     * left, 1 one page to the right, with fractions in between while swiping.
     */
    fun transform(effect: ScrollEffect, position: Float): PageTransform {
        val p = position.coerceIn(-1f, 1f)
        val a = abs(p)
        return when (effect) {
            ScrollEffect.SLIDE -> PageTransform()
            ScrollEffect.CUBE ->
                PageTransform(rotationY = CUBE_DEGREES * p, pivotXFraction = if (p < 0f) 1f else 0f)
            // Cancel the slide so pages cross-fade in place.
            ScrollEffect.FADE -> PageTransform(alpha = 1f - a, translationXFraction = -p)
            ScrollEffect.ZOOM -> PageTransform(alpha = 1f - a * 0.5f, scale = 1f - (1f - ZOOM_MIN) * a)
        }
    }
}
