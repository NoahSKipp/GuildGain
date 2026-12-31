package com.guildgain.app.ui.home

import androidx.compose.foundation.background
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
import androidx.compose.ui.text.TextStyle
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

fun ordinal(n: Int): String = "$n" + when {
    n % 100 in 11..13 -> "th"
    n % 10 == 1 -> "st"
    n % 10 == 2 -> "nd"
    n % 10 == 3 -> "rd"
    else -> "th"
}

/** "1st · 1.1 km ahead · 2d left". A rank means nothing when nobody else is in. */
fun challengeSubtitle(rank: Int?, players: Int, gap: String?, timeLeft: String): String =
    listOfNotNull(rank?.takeIf { players > 1 }?.let(::ordinal), gap, timeLeft).joinToString(" · ")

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
    val subtitle = challengeSubtitle(
        rank = me?.rank ?: competition.myRank,
        players = players,
        gap = if (me?.isEliminated == true) "Disqualified" else shortGap(standing.gapLabel),
        timeLeft = period?.label?.replaceFirstChar { it.lowercase() } ?: formatTimeRemaining(competition.endTime),
    )

    val duel = detail?.analytics?.headToHead?.takeIf { showsDuel(detail.analytics.mode == "HEAD_TO_HEAD", daily) }
    val left = duel?.let { h -> detail.participants.find { it.userId == h.leftUserId } }
    val right = duel?.let { h -> detail.participants.find { it.userId == h.rightUserId } }

    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f).clickable(onClick = onOpen)) {
                Text(competition.name, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box(
                Modifier.size(44.dp).background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.13f), MaterialTheme.shapes.small),
                contentAlignment = Alignment.Center,
            ) {
                Icon(sportIcon(competition.sportCategory), contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
            }
        }
        Spacer(Modifier.height(20.dp))

        if (left != null && right != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Side(left, left.userId == currentUserId, format(left.currentValue), Modifier.weight(1f))
                Text("vs", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Side(right, right.userId == currentUserId, format(right.currentValue), Modifier.weight(1f))
            }
        } else {
            // The cached total is refreshed by every log; the detail may be older.
            val mine = period?.myValue ?: competition.myCurrentValue
            val target = period?.effectiveTarget ?: competition.targetValue
            val shown = format(mine)
            val caption = when {
                period != null && period.effectiveTarget <= 0.0 -> "today, quota already covered"
                period != null -> "of ${format(period.effectiveTarget)}" +
                    if (period.label.startsWith("Day")) " today" else " · ${period.label.lowercase()}"
                competition.targetValue != null -> "of ${format(competition.targetValue)}"
                else -> shown.substringAfter(' ', "")
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { ringFraction(mine, target, competition.leaderValue) },
                    modifier = Modifier.size(196.dp),
                    color = MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    strokeWidth = 14.dp,
                    strokeCap = StrokeCap.Round,
                    gapSize = 0.dp,
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 24.dp)) {
                    val number = shown.substringBefore(' ')
                    Text(
                        number,
                        style = TextStyle(
                            fontFamily = MaterialTheme.typography.titleLarge.fontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = if (number.length > 5) 40.sp else 52.sp,
                            letterSpacing = (-1.5).sp,
                            fontFeatureSettings = "tnum",
                        ),
                        maxLines = 1,
                    )
                    Text(
                        caption,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onLogMetric,
                shape = MaterialTheme.shapes.medium,
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                modifier = Modifier.weight(3f).heightIn(min = 52.dp),
            ) {
                Text(
                    logLabel(competition.metricType, unitLabel),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (finishState != FinishState.HIDDEN) {
                OutlinedButton(
                    onClick = onFinish,
                    enabled = finishState == FinishState.ENABLED,
                    shape = MaterialTheme.shapes.medium,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    modifier = Modifier.weight(2f).heightIn(min = 52.dp),
                ) {
                    val word = when {
                        finishState == FinishState.FINISHED -> "Finished"
                        period != null -> "Finish day"
                        else -> "Finish"
                    }
                    Text(word, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Text(
            if (left != null && right != null) "Full matchup" else "See standings",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(top = 16.dp, bottom = 4.dp),
        )
    }
}

@Composable
private fun Side(who: CompetitionParticipantDto, isMe: Boolean, total: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        GuildAvatar(name = who.displayName, avatarUrl = who.avatarUrl, size = 56.dp)
        Text(
            if (isMe) "You" else who.displayName.substringBefore(' '),
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(total, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    }
}
