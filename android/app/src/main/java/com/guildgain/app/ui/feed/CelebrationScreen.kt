package com.guildgain.app.ui.feed

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.guildgain.app.core.prefs.UnitSystem
import com.guildgain.app.core.theme.AmberGold
import com.guildgain.app.core.theme.GuildGainNumericStyles
import com.guildgain.app.ui.home.ordinal
import kotlinx.coroutines.delay
import java.time.LocalDate

// When each part starts, in milliseconds.
private const val RING_AT = 150
private const val DISC_AT = 1000
private const val TICK_AT = 1150
private const val HEADLINE_AT = 1250
private const val NUMBER_AT = 1500
private const val STATS_AT = 1800
private const val WEEK_AT = 2150
private const val TODAY_AT = 2500
private const val BUTTONS_AT = 2700
private const val END = 3200

/** The longest the screen waits for the streak and place before it starts without them. */
private const val FIGURES_WAIT_MS = 1500L

private val Overshoot = CubicBezierEasing(0.3f, 1.6f, 0.5f, 1f)

/** How far a part that starts at [start] and lasts [length] has got, from 0 to 1. */
private fun at(clock: Float, start: Int, length: Int): Float = ((clock - start) / length).coerceIn(0f, 1f)

private fun Modifier.rise(clock: Float, start: Int): Modifier = graphicsLayer {
    val p = FastOutSlowInEasing.transform(at(clock, start, 450))
    alpha = p
    translationY = (1 - p) * 14.dp.toPx()
}

/** "Nicely done" after posting today: ring, tick and burst, then what the day added up to. */
@Composable
fun CelebrationScreen(
    celebration: Celebration,
    challengeName: String,
    unitLabel: String?,
    unitSystem: UnitSystem,
    onDone: () -> Unit,
    onSeePost: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    // Animations turned off on the phone: show the finished screen straight away.
    val still = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val clockAnimation = remember(celebration.postId) { Animatable(0f) }
    var waited by remember(celebration.postId) { mutableStateOf(false) }
    LaunchedEffect(celebration.postId) {
        delay(FIGURES_WAIT_MS)
        waited = true
    }
    val ready = celebration.loaded || waited
    LaunchedEffect(celebration.postId, ready) {
        if (!ready) return@LaunchedEffect
        if (still) {
            clockAnimation.snapTo(END.toFloat())
        } else {
            clockAnimation.animateTo(END.toFloat(), tween(END, easing = LinearEasing))
        }
    }
    LaunchedEffect(celebration.postId, ready) {
        if (!ready) return@LaunchedEffect
        if (!still) delay(TICK_AT.toLong())
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    val clock = clockAnimation.value
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Dialog(onDismissRequest = onDone, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .systemBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    RingAndTick(clock, ringFraction(celebration.stats))
                    Text(
                        celebrationHeadline(celebration.name),
                        style = MaterialTheme.typography.displaySmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 16.dp).rise(clock, HEADLINE_AT),
                    )
                    Text(
                        celebrationLine(celebration.stats),
                        style = MaterialTheme.typography.bodyLarge,
                        color = muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.rise(clock, HEADLINE_AT + 100),
                    )
                    DayTotal(clock, celebration, unitLabel, unitSystem)
                    Text(
                        listOf(challengeName, formatSessionCount(celebration.sessionCount))
                            .filter { it.isNotBlank() }
                            .joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.rise(clock, NUMBER_AT + 100),
                    )
                    StatTiles(clock, celebration)
                    celebration.streak?.takeIf { it > 0 }?.let { WeekRow(clock, it) }
                    Button(
                        onClick = onDone,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.padding(top = 28.dp).fillMaxWidth().height(52.dp).rise(clock, BUTTONS_AT),
                    ) { Text("Done", fontWeight = FontWeight.Bold) }
                    TextButton(
                        onClick = onSeePost,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.padding(top = 4.dp).rise(clock, BUTTONS_AT),
                    ) { Text("See my post", color = muted) }
                }
            }
        }
    }
}

@Composable
private fun RingAndTick(clock: Float, fraction: Float) {
    val ember = MaterialTheme.colorScheme.secondary
    val ink = MaterialTheme.colorScheme.primary
    val onInk = MaterialTheme.colorScheme.onPrimary
    val track = MaterialTheme.colorScheme.surfaceVariant
    val sparks = listOf(ember, ink, AmberGold)
    val tick = remember { Path() }
    val drawnTick = remember { Path() }
    val measure = remember { PathMeasure() }

    // Bigger than the ring so the burst has room.
    Canvas(Modifier.size(240.dp)) {
        val radius = 66.dp.toPx()
        val width = 10.dp.toPx()
        val box = Size(radius * 2, radius * 2)
        val corner = Offset(center.x - radius, center.y - radius)
        drawCircle(track, radius, style = Stroke(width))
        val sweep = 360f * fraction * FastOutSlowInEasing.transform(at(clock, RING_AT, 1000))
        if (sweep > 0f) {
            drawArc(ember, -90f, sweep, false, corner, box, style = Stroke(width, cap = StrokeCap.Round))
        }

        drawCircle(ink, 48.dp.toPx() * Overshoot.transform(at(clock, DISC_AT, 450)))

        val drawn = at(clock, TICK_AT, 350)
        if (drawn > 0f) {
            tick.reset()
            tick.moveTo(center.x - 20.dp.toPx(), center.y + 2.dp.toPx())
            tick.lineTo(center.x - 6.dp.toPx(), center.y + 16.dp.toPx())
            tick.lineTo(center.x + 22.dp.toPx(), center.y - 14.dp.toPx())
            measure.setPath(tick, false)
            drawnTick.reset()
            measure.getSegment(0f, measure.length * drawn, drawnTick, true)
            drawPath(drawnTick, onInk, style = Stroke(9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }

        // The burst is for a ring that closed.
        val burst = at(clock, TICK_AT - 100, 900)
        if (fraction >= 1f && burst > 0f && burst < 1f) {
            val out = 1 - (1 - burst) * (1 - burst) * (1 - burst)
            val fade = ((1 - burst) / 0.3f).coerceAtMost(1f)
            repeat(18) { i ->
                val reach = (if (i % 2 == 0) 118.dp else 96.dp).toPx()
                val distance = 62.dp.toPx() + (reach - 62.dp.toPx()) * out
                rotate(i * 20f) {
                    drawRoundRect(
                        color = sparks[i % sparks.size].copy(alpha = fade),
                        topLeft = Offset(center.x - 2.dp.toPx(), center.y - distance - 6.dp.toPx()),
                        size = Size(4.dp.toPx(), 12.dp.toPx()),
                        cornerRadius = CornerRadius(2.dp.toPx()),
                    )
                }
            }
        }
    }
}

/** The day's total, counting up. */
@Composable
private fun DayTotal(clock: Float, celebration: Celebration, unitLabel: String?, unitSystem: UnitSystem) {
    val share = FastOutSlowInEasing.transform(at(clock, NUMBER_AT, 900)).toDouble()
    val text = formatTotals(
        celebration.totals.map { if (share >= 1.0) it else it.copy(value = it.value * share) },
        unitLabel,
        unitSystem,
    )
    // One plain figure gets its unit set small beside it; anything longer stays as it is.
    val parts = Regex("""^([\d.,]+) (\D+)$""").matchEntire(text)
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(top = 20.dp).rise(clock, NUMBER_AT),
    ) {
        Text(
            parts?.groupValues?.get(1) ?: text,
            style = GuildGainNumericStyles.MetricLarge.copy(
                fontSize = if (parts != null) 52.sp else 30.sp,
                lineHeight = if (parts != null) 60.sp else 36.sp,
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.alignByBaseline(),
        )
        parts?.let {
            Text(
                it.groupValues[2],
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.alignByBaseline(),
            )
        }
    }
}

@Composable
private fun StatTiles(clock: Float, celebration: Celebration) {
    val stats = celebration.stats
    val tiles = listOfNotNull(
        celebration.streak?.takeIf { it > 0 }?.let { "$it" to "day streak" },
        stats.rank?.let { ordinal(it) to "of ${stats.players} players" },
        stats.percent?.let { "$it%" to "of target" },
    )
    if (tiles.isEmpty()) return
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 22.dp).fillMaxWidth(),
    ) {
        tiles.forEachIndexed { i, (value, label) ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .rise(clock, STATS_AT + i * 100)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                    .padding(horizontal = 4.dp, vertical = 12.dp),
            ) {
                Text(value, style = GuildGainNumericStyles.MetricLarge.copy(fontSize = 20.sp))
                Text(
                    label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** This week, Monday first: the days the streak covers are filled, and today pops in. */
@Composable
private fun WeekRow(clock: Float, streak: Int) {
    val marks = remember(streak) { weekMarks(LocalDate.now(), streak) }
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.padding(top = 22.dp).fillMaxWidth().rise(clock, WEEK_AT),
    ) {
        marks.forEachIndexed { i, mark ->
            val popped = Overshoot.transform(at(clock, TODAY_AT, 500))
            val fill = when (mark) {
                DayMark.DONE -> MaterialTheme.colorScheme.primary
                DayMark.TODAY -> MaterialTheme.colorScheme.secondary
                DayMark.EMPTY -> MaterialTheme.colorScheme.background
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .scale(if (mark == DayMark.TODAY) popped else 1f)
                    .background(fill, CircleShape)
                    .border(
                        1.dp,
                        if (mark == DayMark.EMPTY) MaterialTheme.colorScheme.outline else fill,
                        CircleShape,
                    ),
            ) {
                Text(
                    "MTWTFSS"[i].toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (mark == DayMark.EMPTY) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onPrimary
                    },
                )
            }
        }
    }
}
