package com.victorious.launch.core.launcher

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/**
 * Icon outlines, Nova and Lawnchair style. Each shape is either four corner radii (percent of the
 * icon's width, 50 = fully round) or a superellipse ("squircle"). The app turns these into Compose
 * shapes; the numbers live here so they can be tested.
 */
enum class IconShape(
    val title: String,
    val topStartPct: Int,
    val topEndPct: Int,
    val bottomEndPct: Int,
    val bottomStartPct: Int,
    /** Superellipse exponent; 0 means "use the corner radii". */
    val superellipse: Double = 0.0,
) {
    CIRCLE("Circle", 50, 50, 50, 50),
    SQUIRCLE("Squircle", 0, 0, 0, 0, superellipse = 4.0),
    ROUNDED("Rounded square", 25, 25, 25, 25),
    SQUARE("Square", 8, 8, 8, 8),
    TEARDROP("Teardrop", 50, 50, 12, 50),
    ;

    companion object {
        val DEFAULT = CIRCLE

        fun fromName(name: String?): IconShape = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

object IconShapes {
    /**
     * [points] points round a superellipse |x|^n + |y|^n = 1, scaled into a [size]×[size] box
     * (0,0 at the top left), starting at the right-hand middle and going round once.
     */
    fun superellipse(n: Double, size: Float, points: Int = 64): List<Pair<Float, Float>> {
        require(n > 0 && points >= 8)
        val half = size / 2f
        return (0 until points).map { i ->
            val t = 2 * PI * i / points
            val c = cos(t)
            val s = sin(t)
            val x = sign(c) * abs(c).pow(2.0 / n)
            val y = sign(s) * abs(s).pow(2.0 / n)
            (half + half * x.toFloat()) to (half + half * y.toFloat())
        }
    }
}
