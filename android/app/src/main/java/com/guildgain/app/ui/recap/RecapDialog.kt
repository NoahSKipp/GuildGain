package com.guildgain.app.ui.recap

import androidx.compose.runtime.derivedStateOf
import com.guildgain.app.ui.components.cardBorder
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.guildgain.app.core.network.dto.DayWindowDto
import com.guildgain.app.core.network.dto.PersonDto
import com.guildgain.app.core.network.dto.RecapChallengeDto
import com.guildgain.app.core.network.dto.RecapDto
import com.guildgain.app.core.network.dto.RecapMemberDto
import com.guildgain.app.core.prefs.UnitSystem
import com.guildgain.app.ui.components.formatMetricValue
import com.guildgain.app.ui.components.playerClockText
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SentimentVeryDissatisfied
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import com.guildgain.app.core.network.dto.RoastDto
import com.guildgain.app.ui.feed.challengeKind
import kotlinx.coroutines.launch
import kotlin.math.max
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DATE = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)
private val TIME = DateTimeFormatter.ofPattern("h:mm", Locale.US)
private const val RISE_MILLIS = 450
private const val REPLAY_MILLIS = 3_000
private const val STAMP_MILLIS = 350
private const val STAMP_STAGGER_MILLIS = 100

/** Yesterday in each of the viewer's guilds, over whatever screen is open. */
@Composable
fun RecapDialog(viewModel: RecapViewModel, onStartToday: () -> Unit) {
    val state by viewModel.state.collectAsState()
    if (!state.visible) return

    val checking = state.due.isNotEmpty()
    val posting = !checking && state.unposted.isNotEmpty()
    Dialog(
        onDismissRequest = when {
            checking -> viewModel::skipCheck
            posting -> viewModel::skipPosting
            else -> viewModel::dismiss
        },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        // The card rises from below the screen while the screen behind it dims.
        val rise = remember { Animatable(0f) }
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        LaunchedEffect(window) {
            val dim = window?.attributes?.dimAmount ?: 0f
            // The system's own dialog animation would play on top of this one.
            window?.setWindowAnimations(0)
            window?.setDimAmount(0f)
            launch { snapshotFlow { rise.value }.collect { window?.setDimAmount(dim * it) } }
            rise.animateTo(1f, tween(RISE_MILLIS, easing = FastOutSlowInEasing))
        }
        // A card over the open screen, which shows dimmed around it.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = (1f - rise.value) * size.height }
                .systemBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.background,
                border = cardBorder(),
            ) {
                val date = state.window
                if (checking && date != null) {
                    CheckOffPage(
                        date = LocalDate.parse(date.localDate).format(DATE),
                        items = state.due,
                        unitSystem = state.unitSystem,
                        logging = state.logging,
                        error = state.error,
                        onDone = viewModel::checkOff,
                        onSkip = viewModel::skipCheck,
                    )
                    return@Surface
                }
                if (posting && date != null) {
                    PostYesterdayPage(
                        window = date,
                        items = state.unposted,
                        unitSystem = state.unitSystem,
                        onPosted = viewModel::posted,
                        onDone = viewModel::skipPosting,
                    )
                    return@Surface
                }
                Column(modifier = Modifier.fillMaxHeight(0.9f).padding(start = 12.dp, end = 12.dp, top = 8.dp)) {
                    // The day plays from 6am (0) to its result (1) as the recap opens, and again on Replay.
                    val day = remember { Animatable(0f) }
                    val stamped = remember { mutableSetOf<String>() }
                    val scope = rememberCoroutineScope()
                    suspend fun play() {
                        stamped.clear()
                        day.snapTo(0f)
                        day.animateTo(1f, tween(REPLAY_MILLIS, easing = LinearEasing))
                    }
                    val loaded = state.recaps.isNotEmpty()
                    // Nothing moves until the card is fully up, or its start is missed.
                    LaunchedEffect(loaded) {
                        if (loaded) {
                            awaitRisen { rise.value }
                            play()
                        }
                    }
                    val position = remember { { day.value } }
                    val pager = rememberPagerState { state.recaps.size }
                    LaunchedEffect(pager.currentPage) { viewModel.showPage(pager.currentPage) }
                    val recap = state.recaps.getOrNull(pager.currentPage)

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
                            Text(
                                listOfNotNull(
                                    "Yesterday".takeIf { state.isYesterday },
                                    recap?.let { LocalDate.parse(it.localDate).format(DATE) },
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                recap?.guild?.name ?: "Daily recap",
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                        TextButton(shape = MaterialTheme.shapes.small, onClick = { scope.launch { play() } }) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("Replay")
                        }
                        IconButton(onClick = viewModel::dismiss) { Icon(Icons.Rounded.Close, "Close") }
                    }
                    // While the roast sheet is up, errors show there instead.
                    state.error?.takeIf { state.roasting == null }?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp))
                    }
                    if (state.recaps.size > 1) {
                        Text(
                            "Guild ${pager.currentPage + 1} of ${state.recaps.size} · swipe for more",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { page ->
                        val shown = state.recaps.getOrNull(page) ?: return@HorizontalPager
                        RecapPage(
                            recap = shown,
                            window = state.window ?: return@HorizontalPager,
                            myUserId = state.myUserId,
                            canRoast = state.isYesterday,
                            unitSystem = state.unitSystem,
                            position = position,
                            stamped = stamped,
                            onRoast = viewModel::startRoast,
                            onDeleteRoast = viewModel::deleteRoast,
                        )
                    }

                    Button(
                        shape = MaterialTheme.shapes.small,
                        onClick = {
                            viewModel.dismiss()
                            onStartToday()
                        },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    ) { Text("Start today's sets", fontWeight = FontWeight.Bold) }
                }
            }
        }
        state.roasting?.let { target ->
            RoastSheet(
                target = target,
                sending = state.sending,
                error = state.error,
                onSend = { viewModel.sendRoast(target.id, it) },
                onDismiss = viewModel::cancelRoast,
            )
        }
    }
}

@Composable
private fun RecapPage(
    recap: RecapDto,
    window: DayWindowDto,
    myUserId: String?,
    canRoast: Boolean,
    unitSystem: UnitSystem,
    position: () -> Float,
    stamped: MutableSet<String>,
    onRoast: (PersonDto) -> Unit,
    onDeleteRoast: (String) -> Unit,
) {
    val sections = remember(recap, window) { recapSections(recap.challenges, window) }
    // Each person keeps one colour down the page.
    val colors = personColors()
    val colorOf = remember(recap, colors) {
        recap.challenges.flatMap { challenge -> challenge.members.map { it.user.id } }
            .distinct().sorted()
            .mapIndexed { index, id -> id to colors[index % colors.size] }
            .toMap()
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        sections.forEachIndexed { number, section ->
            val challenge = section.challenge
            if (number > 0) {
                item(key = "line:${challenge.id}") {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
            item(key = challenge.id) { ChallengeHeading(challenge, unitSystem) }
            itemsIndexed(section.entries, key = { _, entry -> "${challenge.id}:${entry.member.user.id}" }) { index, entry ->
                PersonCard(
                    entry = entry,
                    challenge = challenge,
                    window = window,
                    color = colorOf.getValue(entry.member.user.id),
                    myUserId = myUserId,
                    canRoast = canRoast,
                    unitSystem = unitSystem,
                    position = position,
                    stampKey = "${challenge.id}:${entry.member.user.id}",
                    stampDelay = index * STAMP_STAGGER_MILLIS,
                    stamped = stamped,
                    onRoast = onRoast,
                    onDeleteRoast = onDeleteRoast,
                )
            }
        }
    }
}

@Composable
private fun ChallengeHeading(challenge: RecapChallengeDto, unitSystem: UnitSystem) {
    val kind = challengeKind(challenge.name, challenge.unitLabel, challenge.metricType, challenge.sportCategory)
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 10.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.size(32.dp).clip(MaterialTheme.shapes.medium).background(kind.color),
            contentAlignment = Alignment.Center,
        ) {
            Icon(kind.icon, contentDescription = null, tint = MaterialTheme.colorScheme.background, modifier = Modifier.size(22.dp))
        }
        Text(
            challenge.name,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        dailyGoal(challenge)?.let {
            Text(
                "goal " + formatMetricValue(it, challenge.metricType, challenge.unitLabel, unitSystem),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PersonCard(
    entry: RecapEntry,
    challenge: RecapChallengeDto,
    window: DayWindowDto,
    color: Color,
    myUserId: String?,
    canRoast: Boolean,
    unitSystem: UnitSystem,
    position: () -> Float,
    stampKey: String,
    stampDelay: Int,
    stamped: MutableSet<String>,
    onRoast: (PersonDto) -> Unit,
    onDeleteRoast: (String) -> Unit,
) {
    val member = entry.member
    val isMe = member.user.id == myUserId
    // Read through derived state, so a card redraws while the day plays but only recomposes on a change.
    val over by remember(position) { derivedStateOf { position() >= 1f } }
    val done = entry.stamp == RecapStamp.WELL_DONE
    val noShow = entry.stamp == RecapStamp.NO_SHOW
    val shame = noShow && over
    val error = MaterialTheme.colorScheme.error
    val tone = when (entry.stamp) {
        RecapStamp.WELL_DONE -> color
        RecapStamp.NOT_DONE -> stampColor(RecapStamp.NOT_DONE)
        RecapStamp.NO_SHOW -> error
        RecapStamp.STILL_GOING -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    fun amount(value: Double) =
        formatMetricValue(value, challenge.metricType, challenge.unitLabel, unitSystem)

    val surface = MaterialTheme.colorScheme.surfaceContainer
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = if (shame) lerp(surface, error, 0.09f) else surface,
        border = if (shame) BorderStroke(1.dp, error) else cardBorder(),
    ) {
        Column(Modifier.padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().height(26.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                RankTile(entry, color, over)
                Text(
                    if (isMe) "You" else member.user.username,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    // Capped, not weighted: a weight would leave its unused share empty at the end.
                    modifier = Modifier.widthIn(max = 120.dp),
                )
                if (over && !done) Stamp(entry.stamp, stampKey, stampDelay, stamped)
                Text(
                    if (over) entry.phrase else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = tone,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
                // The server knows whose day has closed; an older one leaves it to the date.
                val open = entry.stamp == RecapStamp.STILL_GOING
                if ((member.canRoast ?: canRoast) && !isMe && !done && !open) RoastButton { onRoast(member.user) }
                val total by remember(member, window, unitSystem, position) {
                    derivedStateOf { amount(if (over) member.total else totalAt(member, window, position())) }
                }
                // A missed card drops the unit to make room; the heading already says it.
                Text(if (done) total else total.substringBefore(' '), style = MaterialTheme.typography.titleSmall)
            }
            // Someone who never showed up has no day to draw, so their roasts take its place.
            if (!(noShow && entry.roasts.isNotEmpty())) {
                DayGraph(member, window, dailyGoal(challenge), color, position, ::amount)
            }
            val offset = member.utcOffsetMinutes
            if (entry.stamp == RecapStamp.STILL_GOING && offset != null) {
                Text(
                    playerClockText(offset),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 2.dp),
                )
            }
            entry.roasts.forEach { roast ->
                RoastLine(roast, isMine = roast.author.id == myUserId, onDeleteRoast)
            }
        }
    }
}

@Composable
private fun RankTile(entry: RecapEntry, color: Color, over: Boolean) {
    val ranked = entry.rank != null && over
    Box(
        Modifier.size(19.dp).clip(RoundedCornerShape(5.dp))
            .background(if (ranked) color else MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        when {
            ranked -> Text(
                "${entry.rank}",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.background,
            )
            over && entry.stamp != RecapStamp.STILL_GOING -> Icon(
                Icons.Rounded.Close,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(13.dp),
            )
        }
    }
}

/** Slams down onto the card the first time it is seen, and again after a replay. */
@Composable
private fun Stamp(stamp: RecapStamp, key: String, delayMillis: Int, stamped: MutableSet<String>) {
    val landed = remember { Animatable(if (key in stamped) 1f else 0f) }
    LaunchedEffect(Unit) {
        stamped.add(key)
        landed.animateTo(1f, tween(STAMP_MILLIS, delayMillis = delayMillis, easing = FastOutLinearInEasing))
    }
    val color = stampColor(stamp)
    Text(
        stamp.label,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = color,
        maxLines = 1,
        modifier = Modifier
            // Clear of the name, tilt included.
            .padding(start = 6.dp)
            .graphicsLayer {
                val scale = 3f - 2f * landed.value
                scaleX = scale
                scaleY = scale
                alpha = landed.value
                rotationZ = -8f
            }
            .border(2.dp, color, RoundedCornerShape(4.dp))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

@Composable
private fun RoastButton(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        color = Color(0xFFB91C1C),
        contentColor = Color(0xFFFFF1F1),
    ) {
        Text(
            "Roast",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun RoastLine(roast: RoastDto, isMine: Boolean, onDeleteRoast: (String) -> Unit) {
    val error = MaterialTheme.colorScheme.error
    HorizontalDivider(color = error.copy(alpha = 0.3f))
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Rounded.SentimentVeryDissatisfied, contentDescription = null, tint = error, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(roast.text, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
            Text(
                if (isMine) "You" else roast.author.username,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (roast.canDelete) {
            IconButton(onClick = { onDeleteRoast(roast.id) }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Close, "Remove roast", modifier = Modifier.size(16.dp))
            }
        }
    }
}

/** One set on the graph: where along the day it falls, and its time as written. */
private data class TimedSet(val at: Float, val clock: String, val value: Double)

/** What they had done as the day went on, from 6am to 10pm, against the goal. */
@Composable
private fun DayGraph(
    member: RecapMemberDto,
    window: DayWindowDto,
    goal: Double?,
    color: Color,
    position: () -> Float,
    amount: (Double) -> String,
) {
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val valueStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurface)
    val timeStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val axis = MaterialTheme.colorScheme.outlineVariant
    val goalLine = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val ground = MaterialTheme.colorScheme.surfaceContainer
    val timeHeight = with(LocalDensity.current) { 16.sp.toDp() }

    // Worked out once: the graph redraws on every frame while the day plays.
    val untimed = remember(member) { member.sessions.filter { it.recordedAt == null }.sumOf { it.value } }
    val timed = remember(member, window) {
        member.sessions
            .mapNotNull { set -> set.recordedAt?.let { it to set.value } }
            .sortedBy { Instant.parse(it.first) }
            .map { (time, value) -> TimedSet(timelinePosition(time, window), clock(time), value) }
    }

    Canvas(Modifier.fillMaxWidth().height(54.dp + timeHeight)) {
        val now = position()
        val goalY = 7.dp.toPx()
        val base = 52.dp.toPx()
        val inset = 5.dp.toPx()
        val width = size.width - inset * 2
        val top = goal ?: member.total
        fun x(at: Float) = inset + width * at
        fun y(total: Double) =
            if (top <= 0.0) base else base - (total / top).coerceIn(0.0, 1.0).toFloat() * (base - goalY)

        if (goal != null) {
            drawLine(
                goalLine, Offset(inset, goalY), Offset(inset + width, goalY), 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
            )
        }
        drawLine(axis, Offset(inset, base), Offset(inset + width, base), 1.dp.toPx())

        val sets = timed.filter { it.at <= now }

        var total = untimed
        val line = Path().apply { moveTo(x(0f), y(total)) }
        val points = sets.map { (position, clock, value) ->
            val at = x(position)
            line.lineTo(at, y(total))
            total += value
            line.lineTo(at, y(total))
            Triple(clock, value, Offset(at, y(total)))
        }
        line.lineTo(x(now), y(total))
        val area = Path().apply {
            addPath(line)
            lineTo(x(now), base)
            lineTo(x(0f), base)
            close()
        }
        drawPath(area, color.copy(alpha = 0.18f))
        drawPath(line, color, style = Stroke(2.5.dp.toPx(), join = StrokeJoin.Round))

        // Labels that would run into the one before are left out, so no card grows.
        val values = points.map { measurer.measure("+" + amount(it.second).substringBefore(' '), valueStyle) }
        val times = points.map { measurer.measure(it.first, timeStyle) }
        val valueLefts = points.mapIndexed { i, (_, _, at) ->
            val right = at.x + 6.dp.toPx()
            if (right + values[i].size.width > size.width) at.x - 6.dp.toPx() - values[i].size.width else right
        }
        val timeLefts = points.mapIndexed { i, (_, _, at) ->
            (at.x - times[i].size.width / 2f).coerceIn(0f, max(0f, size.width - times[i].size.width))
        }
        val valueRows = labelRows(valueLefts, values.maxOfOrNull { it.size.width.toFloat() } ?: 0f)
        val timeRows = labelRows(timeLefts, times.maxOfOrNull { it.size.width.toFloat() } ?: 0f)
        points.forEachIndexed { i, (_, _, at) ->
            drawCircle(ground, 6.dp.toPx(), at)
            drawCircle(color, 4.dp.toPx(), at)
            if (valueRows[i] == 0) {
                val under = minOf(at.y + 2.dp.toPx(), base - values[i].size.height)
                drawText(values[i], topLeft = Offset(valueLefts[i], under))
            }
            if (timeRows[i] == 0) drawText(times[i], topLeft = Offset(timeLefts[i], base + 2.dp.toPx()))
        }

        // Nothing to mark: say why the line is flat, or where it starts from.
        val note = when {
            member.sessions.isEmpty() -> "no sets"
            untimed > 0.0 && points.isEmpty() -> "no time"
            else -> null
        }
        note?.let {
            val text = measurer.measure(it, timeStyle)
            drawText(text, topLeft = Offset((size.width - text.size.width) / 2f, base + 2.dp.toPx()))
        }
    }
}

@Composable
private fun isDark() = MaterialTheme.colorScheme.background.luminance() < 0.5f

/** Muted, and never red, which is kept for misses. */
@Composable
private fun personColors(): List<Color> =
    if (isDark()) {
        listOf(0xFF7FB8A4, 0xFFB5A8D0, 0xFFD9B26F, 0xFF86B8CC, 0xFFC9C27A, 0xFFD7A6C4).map { Color(it) }
    } else {
        listOf(0xFF2F6B59, 0xFF655487, 0xFF8A5A12, 0xFF2F6577, 0xFF66621C, 0xFF8A4470).map { Color(it) }
    }

@Composable
private fun stampColor(stamp: RecapStamp): Color = when (stamp) {
    RecapStamp.WELL_DONE -> if (isDark()) Color(0xFF4ADE80) else Color(0xFF15803D)
    RecapStamp.NOT_DONE -> if (isDark()) Color(0xFFFB923C) else Color(0xFFC2410C)
    RecapStamp.NO_SHOW -> MaterialTheme.colorScheme.error
    RecapStamp.STILL_GOING -> MaterialTheme.colorScheme.onSurfaceVariant
}

/** "7:10am", in the viewer's time. */
private fun clock(recordedAt: String): String {
    val time = Instant.parse(recordedAt).atZone(ZoneId.systemDefault())
    return time.format(TIME) + if (time.hour < 12) "am" else "pm"
}
