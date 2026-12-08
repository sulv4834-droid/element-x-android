/*
 * Copyright (c) 2026 TEMA.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.messages.impl.tema

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * Draws the TEMA chat pattern: faint outlined hearts, circles, stars, chat bubbles and crosses,
 * like the doodles of the prototype wallpaper.
 */
fun Modifier.temaDoodles(): Modifier = drawBehind {
    val cell = 84.dp.toPx()
    val s = 22.dp.toPx()
    val stroke = Stroke(width = 1.6.dp.toPx())
    val color = Color.White.copy(alpha = 0.06f)
    var row = 0
    var y = cell / 2
    while (y < size.height + cell) {
        var x = if (row % 2 == 0) cell / 2 else cell
        var col = 0
        while (x < size.width + cell) {
            when ((row * 3 + col) % 5) {
                0 -> heart(Offset(x, y), s, color, stroke)
                1 -> drawCircle(color, radius = s / 2, center = Offset(x, y), style = stroke)
                2 -> star(Offset(x, y), s / 1.6f, color, stroke)
                3 -> bubble(Offset(x, y), s, color, stroke)
                else -> {
                    drawLine(color, Offset(x - s / 3, y - s / 3), Offset(x + s / 3, y + s / 3), stroke.width)
                    drawLine(color, Offset(x + s / 3, y - s / 3), Offset(x - s / 3, y + s / 3), stroke.width)
                }
            }
            x += cell
            col++
        }
        y += cell * 0.8f
        row++
    }
}

private fun DrawScope.heart(c: Offset, s: Float, color: Color, stroke: Stroke) {
    val path = Path().apply {
        moveTo(c.x, c.y + s * 0.42f)
        cubicTo(c.x - s * 0.7f, c.y - s * 0.05f, c.x - s * 0.35f, c.y - s * 0.6f, c.x, c.y - s * 0.2f)
        cubicTo(c.x + s * 0.35f, c.y - s * 0.6f, c.x + s * 0.7f, c.y - s * 0.05f, c.x, c.y + s * 0.42f)
        close()
    }
    drawPath(path, color, style = stroke)
}

private fun DrawScope.star(c: Offset, r: Float, color: Color, stroke: Stroke) {
    val path = Path()
    for (i in 0 until 10) {
        val radius = if (i % 2 == 0) r else r * 0.45f
        val angle = Math.toRadians((-90 + i * 36).toDouble())
        val p = Offset(c.x + (radius * cos(angle)).toFloat(), c.y + (radius * sin(angle)).toFloat())
        if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
    path.close()
    drawPath(path, color, style = stroke)
}

private fun DrawScope.bubble(c: Offset, s: Float, color: Color, stroke: Stroke) {
    val w = s * 1.3f
    val h = s * 0.85f
    drawRoundRect(color, topLeft = Offset(c.x - w / 2, c.y - h / 2), size = Size(w, h), cornerRadius = CornerRadius(h / 3), style = stroke)
    val tail = Path().apply {
        moveTo(c.x - w / 4, c.y + h / 2)
        lineTo(c.x - w / 3, c.y + h / 2 + s * 0.3f)
        lineTo(c.x - w / 10, c.y + h / 2)
    }
    drawPath(tail, color, style = stroke)
}
