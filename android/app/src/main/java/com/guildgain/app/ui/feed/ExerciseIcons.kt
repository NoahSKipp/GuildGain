package com.guildgain.app.ui.feed

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

// Material Icons has no push-up, squat or pull-up, so these are drawn as stick figures.

internal val PushUpIcon = stickFigure("PushUp", headX = 19f, headY = 8.5f) {
    moveTo(3f, 17f); lineTo(15.5f, 11.5f) // body
    lineTo(15.5f, 18f) // arm
    moveTo(2f, 20.5f); lineTo(22f, 20.5f) // floor
}

internal val SquatIcon = stickFigure("Squat", headX = 10f, headY = 4.5f) {
    moveTo(10f, 8.5f); lineTo(7.5f, 14f); lineTo(15f, 14f); lineTo(13f, 21f) // back, thigh, shin
    moveTo(9.5f, 10f); lineTo(18f, 10f) // arms out
}

internal val PullUpIcon = stickFigure("PullUp", headX = 12f, headY = 6.5f) {
    moveTo(3f, 2.5f); lineTo(21f, 2.5f) // bar
    moveTo(6f, 2.5f); lineTo(7.5f, 9.5f); lineTo(12f, 11.5f); lineTo(16.5f, 9.5f); lineTo(18f, 2.5f) // bent arms, clear of the head
    moveTo(12f, 11.5f); lineTo(12f, 16f); lineTo(9f, 21f) // body and one leg
    moveTo(12f, 16f); lineTo(15f, 21f)
}

private fun stickFigure(name: String, headX: Float, headY: Float, lines: PathBuilder.() -> Unit) =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = lines,
        )
        path(fill = SolidColor(Color.Black)) {
            moveTo(headX - 2.2f, headY)
            arcToRelative(2.2f, 2.2f, 0f, true, true, 4.4f, 0f)
            arcToRelative(2.2f, 2.2f, 0f, true, true, -4.4f, 0f)
        }
    }.build()
