package com.victorious.launch.launcher

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Shape
import com.victorious.launch.core.launcher.IconShape
import com.victorious.launch.core.launcher.IconShapes

/** The chosen icon outline, provided by HomeScreen and read by every AppCell. */
val LocalIconShape = compositionLocalOf<Shape> { CircleShape }

private val squircle =
    GenericShape { size, _ ->
        val pts = IconShapes.superellipse(4.0, size.minDimension, points = 96)
        val dx = (size.width - size.minDimension) / 2f
        val dy = (size.height - size.minDimension) / 2f
        pts.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x + dx, y + dy) else lineTo(x + dx, y + dy) }
        close()
    }

fun IconShape.toComposeShape(): Shape =
    when {
        this == IconShape.CIRCLE -> CircleShape
        superellipse > 0.0 -> squircle
        else -> RoundedCornerShape(topStartPct, topEndPct, bottomEndPct, bottomStartPct)
    }
