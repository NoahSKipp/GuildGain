package com.guildgain.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun SparklineChart(
    points: List<Float>,
    modifier: Modifier = Modifier,
    height: Dp = 64.dp,
    lineColor: Color = MaterialTheme.colorScheme.primary,
) {
    val safePoints = if (points.size >= 2) points else listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
    ) {
        val maxVal = safePoints.maxOrNull()?.coerceAtLeast(1f) ?: 1f
        val stepX = size.width / (safePoints.size - 1).coerceAtLeast(1)
        val verticalPadding = 8.dp.toPx()
        val usableHeight = (size.height - verticalPadding * 2).coerceAtLeast(1f)

        val coords = safePoints.mapIndexed { index, value ->
            val x = index * stepX
            val y = verticalPadding + usableHeight * (1f - (value / maxVal).coerceIn(0f, 1f))
            Offset(x, y)
        }

        val linePath = Path().apply {
            moveTo(coords.first().x, coords.first().y)
            for (i in 1 until coords.size) {
                val prev = coords[i - 1]
                val curr = coords[i]
                val midX = (prev.x + curr.x) / 2f
                cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
            }
        }

        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(coords.last().x, size.height)
            lineTo(coords.first().x, size.height)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0.0f)),
            ),
        )

        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        coords.lastOrNull()?.let { last ->
            drawCircle(color = lineColor, radius = 4.dp.toPx(), center = last)
        }
    }
}
