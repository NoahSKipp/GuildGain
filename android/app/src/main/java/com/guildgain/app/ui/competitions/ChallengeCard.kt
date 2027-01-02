package com.guildgain.app.ui.competitions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.guildgain.app.core.network.dto.CompetitionDetailDto
import com.guildgain.app.core.prefs.UnitSystem
import com.guildgain.app.ui.components.SportCategoryChip
import com.guildgain.app.ui.components.formatMetricValue
import com.guildgain.app.ui.components.formatWinCondition
import com.guildgain.app.core.theme.AmberGold
import com.guildgain.app.core.theme.GuildGainNumericStyles
import java.util.Locale

/** What the challenge is, and what winning it is worth. */
@Composable
fun ChallengeCardHeader(comp: CompetitionDetailDto) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SportCategoryChip(comp.sportCategory)
        Text(
            text = comp.status.lowercase().replaceFirstChar { it.uppercase() },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .background(MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.shapes.extraSmall)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            prizeLabel(comp.payoutBreakdown, comp.status)?.let {
                Text(
                    text = it,
                    style = GuildGainNumericStyles.MetricSmall,
                    color = AmberGold,
                    modifier = Modifier
                        .background(AmberGold.copy(alpha = 0.14f), MaterialTheme.shapes.extraSmall)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

/** The day, and how much of its quota is done, for a running or coming challenge with quotas. */
@Composable
fun TodayBlock(comp: CompetitionDetailDto, unitSystem: UnitSystem) {
    val period = comp.currentPeriod?.takeIf { it.totalPeriods > 0 } ?: return
    if (comp.status == "COMPLETED" || comp.status == "CANCELLED") return
    val counting = comp.joined && comp.status == "ACTIVE"
    val done = counting && quotaMet(period)
    val quota = splitAmount(formatMetricValue(period.effectiveTarget, comp.metricType, comp.unitLabel, unitSystem))
    val mine = splitAmount(formatMetricValue(period.myValue, comp.metricType, comp.unitLabel, unitSystem))
    val span = when (comp.rulesConfig?.cadence) {
        "DAILY" -> "today"
        "WEEKLY" -> "this week"
        else -> "this period"
    }

    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "${period.label} of ${period.totalPeriods}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row {
            Text(
                if (counting) mine.first else quota.first,
                style = GuildGainNumericStyles.MetricLarge.copy(fontSize = 56.sp, lineHeight = 64.sp),
                modifier = Modifier.alignByBaseline(),
            )
            if (counting) {
                Text(
                    " / ${quota.first}",
                    style = GuildGainNumericStyles.MetricMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.alignByBaseline(),
                )
            }
        }
        Text(
            listOfNotNull("${quota.second} $span".trim(), "done".takeIf { done }).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (counting) {
            val fraction = if (period.effectiveTarget > 0) (period.myValue / period.effectiveTarget).toFloat() else 0f
            Box(
                Modifier
                    .padding(top = 14.dp)
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(fraction.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
    }
}

private val MARKER = 22.dp
private val STACK_STEP = 9.dp
// The count is pushed a little further out so its "+" is not covered.
private val COUNT_GAP = 6.dp

/**
 * Everyone on one bar by their total, filled up to where the challenge expects them by now.
 * Icons that would collide overlap; four or more become two and a count that opens the names.
 */
@Composable
fun YearRace(comp: CompetitionDetailDto, viewerId: String?, unitSystem: UnitSystem) {
    val players = comp.participants
    if (players.isEmpty()) return

    val periods = comp.currentPeriod?.takeIf { it.totalPeriods > 0 }
    val goal = comp.targetValue ?: periods?.cumulativeTarget?.takeIf { it > 0 }
    val leader = players.maxOf { it.currentValue }
    val scale = maxOf(goal ?: 0.0, leader, 1.0)
    // By the quotas where there are any, otherwise at a steady pace towards the goal.
    val expected = goal?.let {
        expectedByNow(comp.rulesConfig?.progression, periods?.periodNumber ?: 0)
            ?: comp.analytics?.timeProgress?.elapsedPct?.let { pct -> it * pct / 100.0 }
    }
    val amount = { value: Double -> formatMetricValue(value, comp.metricType, comp.unitLabel, unitSystem) }
    // Without a day's quota above it, nothing else on the card says what is being counted.
    val short = { value: Double -> if (periods != null) splitAmount(amount(value)).first else amount(value) }
    val byId = players.associateBy { it.userId }
    var open by remember(comp.id) { mutableStateOf<List<String>>(emptyList()) }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width0 = maxWidth
        val groups = groupMarkers(
            players.map { it.userId to ((width0 - MARKER).value * (it.currentValue / scale).toFloat().coerceIn(0f, 1f)) },
            closerThan = MARKER.value,
            viewerId = viewerId,
        )
        val mineTied = groups.firstOrNull { viewerId in it.ids }?.ids?.size ?: 0

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                when {
                    periods != null && periods.totalPeriods in 365..366 && periods.label.startsWith("Day") -> "This year"
                    goal != null -> "Race to goal"
                    else -> "Race"
                },
                style = MaterialTheme.typography.titleSmall,
            )
            Box(Modifier.fillMaxWidth().height(MARKER + 6.dp), contentAlignment = Alignment.CenterStart) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                ) {
                    if (expected != null) {
                        Box(
                            Modifier
                                .fillMaxWidth((expected / scale).toFloat().coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .background(MaterialTheme.colorScheme.outline),
                        )
                    }
                }

                groups.forEach { group ->
                    val shown = if (group.ids.size > 3) group.ids.take(2) else group.ids
                    val hidden = group.ids.size - shown.size
                    val icons = shown.size + if (hidden > 0) 1 else 0
                    val width = MARKER + STACK_STEP * (icons - 1) + if (hidden > 0) COUNT_GAP else 0.dp
                    val start = group.position.dp.coerceAtMost(width0 - width)
                    Box(
                        Modifier
                            .offset(x = start)
                            .size(width, MARKER)
                            .then(if (hidden > 0) Modifier.clickable { open = if (open == group.ids) emptyList() else group.ids } else Modifier),
                    ) {
                        shown.forEachIndexed { index, id ->
                            val player = byId.getValue(id)
                            Marker(
                                text = player.username.take(1).uppercase(Locale.US),
                                leading = leader > 0 && player.currentValue == leader,
                                mine = id == viewerId,
                                modifier = Modifier.offset(x = STACK_STEP * index).zIndex((icons - index).toFloat()),
                            )
                        }
                        if (hidden > 0) {
                            Marker(
                            "+$hidden",
                            leading = false,
                            mine = false,
                            modifier = Modifier.offset(x = STACK_STEP * shown.size + COUNT_GAP).zIndex((icons + 1).toFloat()),
                        )
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Footnote(
                    byId[viewerId]?.let {
                        "You: ${short(it.currentValue)}" + if (mineTied > 1) " · $mineTied together" else ""
                    }.orEmpty(),
                )
                Footnote(if (goal != null) "Goal: ${short(goal)}" else "Leader: ${short(leader)}")
            }
            open.forEach { id ->
                val player = byId[id] ?: return@forEach
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (id == viewerId) "${player.username} (you)" else player.username, style = MaterialTheme.typography.bodySmall)
                    Footnote(amount(player.currentValue))
                }
            }
        }
    }
}

@Composable
private fun Footnote(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Marker(text: String, leading: Boolean, mine: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(MARKER)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(
                2.dp,
                when {
                    leading -> AmberGold
                    mine -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.outline
                },
                CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
    }
}

/** The description, how it is won and the way out, folded away until asked for. */
@Composable
fun DescriptionFold(comp: CompetitionDetailDto, onLeave: () -> Unit) {
    var open by rememberSaveable(comp.id) { mutableStateOf(false) }
    val description = comp.description?.takeIf { it.isNotBlank() }
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (description != null) "Description" else "Details",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Icon(
                if (open) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = if (open) "Hide" else "Show",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (open) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                description?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Footnote(formatWinCondition(comp.winCondition))
                if (comp.joined && comp.status != "COMPLETED" && comp.status != "CANCELLED") {
                    // No side padding, so it lines up with the text above it.
                    TextButton(shape = MaterialTheme.shapes.small, contentPadding = PaddingValues(0.dp), onClick = onLeave) {
                        Text("Leave challenge", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}
