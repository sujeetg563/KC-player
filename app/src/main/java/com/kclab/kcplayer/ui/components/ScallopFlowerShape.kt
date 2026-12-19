package com.kclab.kcplayer.ui.components

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 12-lobed flower/scalloped shape that matches the iconic Play/Pause button in the design image.
 * Uses continuous parametric polar equation for smooth, organic curvature.
 */
class ScallopFlowerShape(private val petals: Int = 12) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path()
        val cx = size.width / 2f
        val cy = size.height / 2f
        val baseR = minOf(cx, cy) * 0.88f
        val amp = minOf(cx, cy) * 0.12f
        val stepCount = petals * 12
        for (i in 0 until stepCount) {
            val theta = (i.toFloat() / stepCount) * (2f * PI.toFloat())
            val r = baseR + amp * cos(theta * petals)
            val x = cx + r * cos(theta)
            val y = cy + r * sin(theta)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}
