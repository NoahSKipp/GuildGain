package com.guildgain.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.LocalDate

@Composable
fun SparklineChart(
    points: List<Float>,
    modifier: Modifier = Modifier,
    height: Dp = 104.dp,
    lineColor: Color = MaterialTheme.colorScheme.primary,
) {
    val safePoints = if (points.size == 7) points else List(7) { 0f }
    val maxVal = (safePoints.maxOrNull() ?: 1f).coerceAtLeast(1f)
    val today = LocalDate.now()
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val labels = (6 downTo 0).map { daysAgo ->
        today.minusDays(daysAgo.toLong()).dayOfWeek.name.first().toString()
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        safePoints.forEachIndexed { idx, value ->
            val isToday = idx == 6
            val fraction = if (value > 0f) (value / maxVal).coerceIn(0.12f, 1f) else 0f

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(22.dp)
                        .height(height)
                        .clip(RoundedCornerShape(50))
                        .background(trackColor),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    if (fraction > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(fraction)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (isToday) lineColor else lineColor.copy(alpha = 0.42f),
                                ),
                        )
                    }
                }
                Text(
                    text = labels[idx],
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                    color = if (isToday) lineColor else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
