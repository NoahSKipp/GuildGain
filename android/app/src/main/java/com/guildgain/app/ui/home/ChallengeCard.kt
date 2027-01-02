package com.guildgain.app.ui.home

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guildgain.app.core.database.CachedCompetitionEntity
import com.guildgain.app.core.network.dto.CompetitionDetailDto
import com.guildgain.app.core.network.dto.CompetitionParticipantDto
import com.guildgain.app.core.prefs.UnitSystem
import com.guildgain.app.ui.components.AppCard
import com.guildgain.app.ui.components.GuildAvatar
import com.guildgain.app.ui.components.formatMetricValue
import com.guildgain.app.ui.components.sportIcon
import com.guildgain.app.ui.feed.FinishState
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

fun ordinal(n: Int): String = "$n" + when {
    n % 100 in 11..13 -> "th"
    n % 10 == 1 -> "st"
    n % 10 == 2 -> "nd"
    n % 10 == 3 -> "rd"
    else -> "th"
}

/** "3rd", "29d left". A rank means nothing when nobody else is in. */
fun challengeTags(rank: Int?, players: Int, timeLeft: String): List<String> =
    listOfNotNull(rank?.takeIf { players > 1 }?.let(::ordinal), timeLeft)

/** Days by the calendar, so Today and Compete agree; under a day it counts hours. */
fun cardTimeLeft(endIso: String, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): String {
    val end = runCatching { Instant.parse(endIso) }.getOrNull()
    if (end == null || Duration.between(now, end).toDays() < 1) return formatTimeRemaining(endIso, now)
    return "${ChronoUnit.DAYS.between(now.atZone(zone).toLocalDate(), end.atZone(zone).toLocalDate())}d left"
}

/** A daily challenge on personal days ends tonight, by this phone's clock. */
fun cardTimeText(
    personalDaily: Boolean,
    periodLabel: String?,
    endIso: String,
    now: Instant = Instant.now(),
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    if (!personalDaily) return periodLabel ?: cardTimeLeft(endIso, now, zone)
    val midnight = now.atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant()
    val end = runCatching { Instant.parse(endIso) }.getOrNull()
    return formatTimeRemaining((if (end != null && end < midnight) end else midnight).toString(), now)
}

/** How full the ring is. Without a target it measures against the leader. */
fun ringFraction(mine: Double, target: Double?, leader: Double): Float {
    // Banked surplus can leave nothing to do today.
    if (target != null && target <= 0.0) return 1f
    val whole = target ?: leader
    return if (whole > 0.0) (mine / whole).toFloat().coerceIn(0f, 1f) else 0f
}

private fun shortGap(label: String): String? = when {
    label.startsWith("Lead +") -> label.removePrefix("Lead +") + " ahead"
    label == "Leading field" || label == "Join to track" -> null
    else -> label
}

private fun logLabel(metricType: String, unitLabel: String?): String = "Log " + when {
    metricType == "VOLUME_KG" -> "lift"
    !unitLabel.isNullOrBlank() -> unitLabel
    metricType == "DISTANCE_KM" -> "distance"
    metricType == "STEPS" -> "steps"
    metricType == "REPS" -> "reps"
    else -> "progress"
}

/** Side by side totals say nothing about today's quota, so a daily challenge keeps the ring. */
fun showsDuel(headToHead: Boolean, daily: Boolean): Boolean = headToHead && !daily

/** The selected challenge on Today: where you stand, one number, and what you can do about it. */
@Composable
fun ChallengeCard(
    competition: CachedCompetitionEntity,
    detail: CompetitionDetailDto?,
    currentUserId: String?,
    unitSystem: UnitSystem,
    onOpen: () -> Unit,
    onLogMetric: () -> Unit,
    finishState: FinishState,
    onFinish: () -> Unit,
) {
    val unitLabel = detail?.unitLabel ?: detail?.rulesConfig?.unitLabel ?: competition.unitLabel
    fun format(value: Double) = formatMetricValue(value, competition.metricType, unitLabel, unitSystem)

    val standing = remember(competition, detail, currentUserId, unitSystem) {
        computeCompetitionStandingInsight(competition, detail, currentUserId, unitSystem = unitSystem)
    }
    val daily = competition.winCondition == "DAILY_QUOTA_STREAK" || competition.winCondition == "LAST_STANDING"
    val period = detail?.currentPeriod?.takeIf { daily }
    val me = detail?.participants?.find { it.userId == currentUserId }
    val players = maxOf(competition.participantCount, detail?.participants?.size ?: 0)
    val tags = challengeTags(
        rank = me?.rank ?: competition.myRank,
        players = players,
        // The same wording as Compete while a tied 1st place is being decided.
        timeLeft = if (detail?.tiebreaker?.let { it.phase != "DONE" } == true) "tiebreaker on" else cardTimeText(
            personalDaily = detail?.personalDays == true && detail.rulesConfig?.cadence == "DAILY" &&
                detail.status == "ACTIVE" && period != null,
            periodLabel = period?.label,
            endIso = competition.endTime,
        ),
    )

    val duel = detail?.analytics?.headToHead?.takeIf { showsDuel(detail.analytics.mode == "HEAD_TO_HEAD", daily) }
    val left = duel?.let { h -> detail.participants.find { it.userId == h.leftUserId } }
    val right = duel?.let { h -> detail.participants.find { it.userId == h.rightUserId } }

    // The cached total is refreshed by every log; the detail may be older.
    val mine = period?.myValue ?: competition.myCurrentValue
    val target = period?.effectiveTarget ?: competition.targetValue
    val shown = format(mine)
    val number = shown.substringBefore(' ')
    val caption = when {
        period != null && period.effectiveTarget <= 0.0 -> "today, quota already covered"
        period != null -> "of ${format(period.effectiveTarget)}" +
            if (period.label.startsWith("Day")) " today" else " · ${period.label.lowercase()}"
        competition.targetValue != null -> "of ${format(competition.targetValue)}"
        else -> shown.substringAfter(' ', "")
    }
    val faceOff = left != null && right != null
    // The middle row says how far along you are; with no target the ring already has the number.
    val standingLine = when {
        me?.isEliminated == true -> "Disqualified"
        faceOff -> null
        target != null -> "$number $caption".trim()
        else -> shortGap(standing.gapLabel) ?: caption
    }

    AppCard(padding = 14.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!faceOff) {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        progress = { ringFraction(mine, target, competition.leaderValue) },
                        modifier = Modifier.size(68.dp),
                        color = MaterialTheme.colorScheme.secondary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        strokeWidth = 7.dp,
                        strokeCap = StrokeCap.Round,
                        gapSize = 0.dp,
                    )
                    Text(
                        number,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = if (number.length > 5) 13.sp else 18.sp,
                            fontFeatureSettings = "tnum",
                        ),
                        maxLines = 1,
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(competition.name, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                standingLine?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    tags.forEach { Tag(it) }
                }
            }
            Icon(sportIcon(competition.sportCategory), contentDescription = "Open challenge", tint = MaterialTheme.colorScheme.secondary)
        }

        if (left != null && right != null) {
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().clickable(onClick = onOpen), verticalAlignment = Alignment.CenterVertically) {
                Side(left, left.userId == currentUserId, format(left.currentValue), Modifier.weight(1f))
                Text("vs", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Side(right, right.userId == currentUserId, format(right.currentValue), Modifier.weight(1f))
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onLogMetric,
                shape = MaterialTheme.shapes.small,
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                modifier = Modifier.weight(3f).heightIn(min = 44.dp),
            ) {
                Text(
                    logLabel(competition.metricType, unitLabel),
                    style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (finishState != FinishState.HIDDEN) {
                OutlinedButton(
                    onClick = onFinish,
                    enabled = finishState == FinishState.ENABLED,
                    shape = MaterialTheme.shapes.small,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    modifier = Modifier.weight(2f).heightIn(min = 44.dp),
                ) {
                    val word = when {
                        finishState == FinishState.FINISHED -> "Finished"
                        period != null -> "Finish day"
                        else -> "Finish"
                    }
                    Text(word, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun Tag(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        modifier = Modifier
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.extraSmall)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun Side(who: CompetitionParticipantDto, isMe: Boolean, total: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        GuildAvatar(name = who.username, avatarUrl = who.avatarUrl, size = 36.dp)
        Text(
            if (isMe) "You" else who.username,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(total, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
}
