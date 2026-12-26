package com.guildgain.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.guildgain.app.core.network.dto.BreakdownRowDto
import com.guildgain.app.core.network.dto.CompetitionAnalyticsDto
import com.guildgain.app.core.network.dto.CompetitionDetailDto
import com.guildgain.app.core.network.dto.CompetitionFeedItemDto
import com.guildgain.app.core.network.dto.CompetitionParticipantDto
import com.guildgain.app.core.network.dto.DailySeriesPointDto
import com.guildgain.app.core.network.dto.HeadToHeadAnalyticsDto
import com.guildgain.app.core.theme.AmberGold
import com.guildgain.app.core.theme.CategoryConsistencyDark
import com.guildgain.app.core.theme.CategoryConsistencyLight
import com.guildgain.app.core.theme.CategoryPeakDark
import com.guildgain.app.core.theme.CategoryPeakLight
import com.guildgain.app.core.theme.CategoryTodayDark
import com.guildgain.app.core.theme.CategoryTodayLight
import com.guildgain.app.core.theme.GuildGainNumericStyles
import com.guildgain.app.core.theme.OpponentSlateDark
import com.guildgain.app.core.theme.OpponentSlateLight
import java.time.Instant
import java.util.Locale

@Composable
private fun isDarkPalette(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

@Composable
private fun opponentAccentColor(): Color =
    if (isDarkPalette()) OpponentSlateDark else OpponentSlateLight

@Composable
private fun categoryAccentColor(category: String): Color {
    val isDark = isDarkPalette()
    return when (category) {
        "TODAY" -> if (isDark) CategoryTodayDark else CategoryTodayLight
        "CONSISTENCY" -> if (isDark) CategoryConsistencyDark else CategoryConsistencyLight
        "PEAK" -> if (isDark) CategoryPeakDark else CategoryPeakLight
        else -> MaterialTheme.colorScheme.primary
    }
}

private fun categoryIcon(category: String): ImageVector = when (category) {
    "TODAY" -> Icons.Rounded.LocalFireDepartment
    "CONSISTENCY" -> Icons.Rounded.CalendarToday
    "PEAK" -> Icons.AutoMirrored.Rounded.TrendingUp
    "TOTAL" -> Icons.Rounded.EmojiEvents
    else -> Icons.AutoMirrored.Rounded.ShowChart
}

private fun compactMetricNumber(value: Double, metricType: String): String {
    if (metricType == "DISTANCE_KM") {
        return if (value % 1.0 == 0.0) String.format(Locale.US, "%.0f", value)
        else String.format(Locale.US, "%.1f", value)
    }
    if (value >= 10_000) return String.format(Locale.US, "%.1fk", value / 1000.0)
    return if (value % 1.0 == 0.0) String.format(Locale.US, "%,.0f", value)
    else String.format(Locale.US, "%.1f", value)
}

private fun formatFeedRelativeTime(iso: String): String {
    val instant = runCatching { Instant.parse(iso) }.getOrNull() ?: return "recently"
    val mins = ((Instant.now().epochSecond - instant.epochSecond) / 60).coerceAtLeast(0)
    return when {
        mins < 1 -> "just now"
        mins < 60 -> "${mins}m ago"
        mins < 1440 -> "${mins / 60}h ago"
        else -> "${mins / 1440}d ago"
    }
}

@Composable
fun AvatarProgressRing(
    name: String,
    avatarUrl: String?,
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 76.dp,
    strokeWidth: Dp = 5.dp,
) {
    val clamped = progress.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = clamped,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "avatar_ring",
    )
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val innerAvatarSize = (size - strokeWidth * 2 - 8.dp).coerceAtLeast(20.dp)

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size)) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
            if (animated > 0f) {
                drawArc(
                    color = color,
                    startAngle = -90f,
                    sweepAngle = 360f * animated,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }
        GuildAvatar(name = name, avatarUrl = avatarUrl, size = innerAvatarSize)
    }
}

@Composable
fun LiveStatusPill(status: String, modifier: Modifier = Modifier) {
    val isLive = status == "ACTIVE"
    val label = when {
        isLive -> "LIVE"
        status == "COMPLETED" -> "FINAL"
        else -> status
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = if (isLive) MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            1.dp,
            if (isLive) MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (isLive) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondary),
                )
            }
            Text(
                text = label,
                style = GuildGainNumericStyles.Eyebrow,
                color = if (isLive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun SplitMomentumBar(
    leadSummary: String,
    label: String,
    leftPct: Int,
    rightPct: Int,
    modifier: Modifier = Modifier,
) {
    val safeLeft = leftPct.coerceIn(0, 100)
    val safeRight = rightPct.coerceIn(0, 100)
    val oppColor = opponentAccentColor()
    val leftWeight = (safeLeft.takeIf { it > 0 } ?: 1).toFloat()
    val rightWeight = (safeRight.takeIf { it > 0 } ?: 1).toFloat()

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = leadSummary,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "$safeLeft%",
                style = GuildGainNumericStyles.MetricSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "$safeRight%",
                style = GuildGainNumericStyles.MetricSmall,
                fontWeight = FontWeight.SemiBold,
                color = oppColor,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (safeLeft > 0) {
                Box(
                    modifier = Modifier
                        .weight(leftWeight)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
            if (safeRight > 0) {
                Box(
                    modifier = Modifier
                        .weight(rightWeight)
                        .fillMaxHeight()
                        .background(oppColor),
                )
            }
        }
    }
}

@Composable
fun HeadToHeadMatchupCard(
    competition: CompetitionDetailDto,
    analytics: CompetitionAnalyticsDto,
    h2h: HeadToHeadAnalyticsDto,
    currentUserId: String?,
    compact: Boolean = false,
    actions: (@Composable () -> Unit)? = null,
) {
    val left = competition.participants.find { it.userId == h2h.leftUserId }
        ?: competition.participants.firstOrNull()
        ?: return
    val right = competition.participants.find { it.userId == h2h.rightUserId }
        ?: competition.participants.getOrNull(1)
        ?: return

    val leftIsMe = currentUserId != null && left.userId == currentUserId
    val rightIsMe = currentUserId != null && right.userId == currentUserId
    val oppColor = opponentAccentColor()

    val body: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (compact) 0.dp else 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = buildString {
                        append(analytics.timeProgress.dayLabel)
                        competition.guildName?.let { append(" · $it") }
                    },
                    style = GuildGainNumericStyles.Eyebrow,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                LiveStatusPill(competition.status)
            }

            // Symmetrical 2-Player Ring Stage
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AvatarProgressRing(
                        name = left.displayName,
                        avatarUrl = left.avatarUrl,
                        progress = (h2h.leftGoalPct / 100.0).toFloat(),
                        color = MaterialTheme.colorScheme.primary,
                        size = if (compact) 68.dp else 78.dp,
                        strokeWidth = 5.dp,
                    )
                    Text(
                        text = if (competition.targetValue != null) "${h2h.leftGoalPct.toInt()}% GOAL" else "TOTAL",
                        style = GuildGainNumericStyles.Eyebrow,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = formatMetricValue(left.currentValue, competition.metricType, competition.unitLabel),
                        style = if (compact) GuildGainNumericStyles.MetricMedium else GuildGainNumericStyles.MetricLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (leftIsMe) "You" else left.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Today ${compactMetricNumber(h2h.leftTodayValue, competition.metricType)}",
                        style = GuildGainNumericStyles.MetricSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                    Text(
                        text = "${h2h.seriesRecord.leftWins}-${h2h.seriesRecord.rightWins}-${h2h.seriesRecord.ties}",
                        style = GuildGainNumericStyles.MetricLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Series",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (competition.calculatedXpPool > 0) {
                        XpPill(competition.calculatedXpPool)
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AvatarProgressRing(
                        name = right.displayName,
                        avatarUrl = right.avatarUrl,
                        progress = (h2h.rightGoalPct / 100.0).toFloat(),
                        color = oppColor,
                        size = if (compact) 68.dp else 78.dp,
                        strokeWidth = 5.dp,
                    )
                    Text(
                        text = if (competition.targetValue != null) "${h2h.rightGoalPct.toInt()}% GOAL" else "TOTAL",
                        style = GuildGainNumericStyles.Eyebrow,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = formatMetricValue(right.currentValue, competition.metricType, competition.unitLabel),
                        style = if (compact) GuildGainNumericStyles.MetricMedium else GuildGainNumericStyles.MetricLarge,
                        color = oppColor,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (rightIsMe) "You" else right.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Today ${compactMetricNumber(h2h.rightTodayValue, competition.metricType)}",
                        style = GuildGainNumericStyles.MetricSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }

            SplitMomentumBar(
                leadSummary = h2h.leadSummary,
                label = h2h.winOutlook.label,
                leftPct = h2h.winOutlook.leftPct,
                rightPct = h2h.winOutlook.rightPct,
            )

            actions?.let {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) { it() }
            }
        }
    }

    if (compact) {
        body()
    } else {
        HairlineSectionCard { body() }
    }
}

@Composable
fun MirroredBreakdownCard(
    leftParticipant: CompetitionParticipantDto,
    rightParticipant: CompetitionParticipantDto,
    rows: List<BreakdownRowDto>,
    title: String = "BREAKDOWN",
) {
    if (rows.isEmpty()) return

    HairlineSectionCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                GuildAvatar(name = leftParticipant.displayName, avatarUrl = leftParticipant.avatarUrl, size = 22.dp)
                Text(
                    text = leftParticipant.displayName,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = title,
                style = GuildGainNumericStyles.Eyebrow,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = rightParticipant.displayName,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                GuildAvatar(name = rightParticipant.displayName, avatarUrl = rightParticipant.avatarUrl, size = 22.dp)
            }
        }

        rows.forEach { row ->
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val denom = row.maxValue.coerceAtLeast(1.0)
            val leftFrac = if (row.leftValue > 0.0) (row.leftValue / denom).toFloat().coerceIn(0.04f, 1f) else 0f
            val rightFrac = if (row.rightValue > 0.0) (row.rightValue / denom).toFloat().coerceIn(0.04f, 1f) else 0f
            val catColor = categoryAccentColor(row.category)
            val leftLeads = row.leftValue > row.rightValue
            val rightLeads = row.rightValue > row.leftValue

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = compactMetricNumber(row.leftValue, row.metricType),
                            style = GuildGainNumericStyles.MetricSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (leftLeads) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        row.capValue?.takeIf { it > 0.0 }?.let { cap ->
                            Text(
                                text = "/${compactMetricNumber(cap, row.metricType)}",
                                style = GuildGainNumericStyles.MetricSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            )
                        }
                    }

                    Text(
                        text = row.label.uppercase(),
                        style = GuildGainNumericStyles.Eyebrow,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = compactMetricNumber(row.rightValue, row.metricType),
                            style = GuildGainNumericStyles.MetricSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (rightLeads) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        row.capValue?.takeIf { it > 0.0 }?.let { cap ->
                            Text(
                                text = "/${compactMetricNumber(cap, row.metricType)}",
                                style = GuildGainNumericStyles.MetricSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            )
                        }
                    }
                }

                // Center-outward mirrored bars
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Left bar radiates leftward from center badge
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        if (leftFrac > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(leftFrac)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(catColor),
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(catColor.copy(alpha = 0.14f))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = categoryIcon(row.category),
                            contentDescription = row.label,
                            tint = catColor,
                            modifier = Modifier.size(14.dp),
                        )
                    }

                    // Right bar radiates rightward from center badge
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (rightFrac > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(rightFrac)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(catColor.copy(alpha = if (rightLeads || !leftLeads) 0.92f else 0.65f)),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProportionalRaceTrack(
    participants: List<CompetitionParticipantDto>,
    metricType: String,
    targetValue: Double?,
    unitLabel: String? = null,
    currentUserId: String? = null,
    elapsedPct: Double? = null,
    dayLabel: String? = null,
    maxMarkers: Int = 6,
) {
    if (participants.isEmpty()) return

    val sorted = participants.sortedBy { it.rank }
    val leaderValue = sorted.firstOrNull()?.currentValue ?: 0.0
    val maxVal = maxOf(targetValue ?: 0.0, sorted.maxOfOrNull { it.currentValue } ?: 0.0, 1.0)
    val markers = sorted.take(maxMarkers)
    val oppColor = opponentAccentColor()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (targetValue != null) "FINISH-LINE RACE TRACK" else "PACE VS. LEADER",
                style = GuildGainNumericStyles.Eyebrow,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = targetValue?.let { "Goal ${formatMetricValue(it, metricType, unitLabel)}" }
                    ?: "Leader ${formatMetricValue(leaderValue, metricType, unitLabel)}",
                style = GuildGainNumericStyles.MetricSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Track with 25/50/75/Goal ticks and positioned avatar initial markers
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val trackWidthDp = maxWidth
            val markerSize = 24.dp
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    // Track rail
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(5.dp)),
                    ) {
                        val leaderFrac = (leaderValue / maxVal).toFloat().coerceIn(0f, 1f)
                        if (leaderFrac > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(leaderFrac)
                                    .fillMaxHeight()
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                            )
                        }
                        listOf(0.25f, 0.5f, 0.75f).forEach { tick ->
                            Box(
                                modifier = Modifier
                                    .offset(x = (trackWidthDp * tick))
                                    .width(1.dp)
                                    .fillMaxHeight()
                                    .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                            )
                        }
                    }

                    // Contender markers
                    markers.reversed().forEach { p ->
                        val frac = (p.currentValue / maxVal).toFloat().coerceIn(0.02f, 0.98f)
                        val isLeader = p.rank == 1
                        val isMe = currentUserId != null && p.userId == currentUserId
                        val ringColor = when {
                            isLeader -> AmberGold
                            isMe -> MaterialTheme.colorScheme.primary
                            else -> oppColor
                        }
                        val offsetX = ((trackWidthDp - markerSize) * frac).coerceAtLeast(0.dp)
                        val initial = (p.displayName.ifBlank { p.username }).take(1).uppercase(Locale.US)
                        Box(
                            modifier = Modifier
                                .offset(x = offsetX)
                                .size(markerSize)
                                .zIndex(if (isLeader) 3f else if (isMe) 2f else 1f)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .border(2.dp, ringColor, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = initial,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    listOf("0%", "25%", "50%", "75%", if (targetValue != null) "Goal" else "Lead").forEach { lbl ->
                        Text(
                            text = lbl,
                            style = GuildGainNumericStyles.MetricSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        if (elapsedPct != null) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = dayLabel ?: "Elapsed",
                        style = GuildGainNumericStyles.Eyebrow,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${elapsedPct.toInt()}% elapsed",
                        style = GuildGainNumericStyles.MetricSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth((elapsedPct / 100.0).toFloat().coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)),
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            markers.forEach { p ->
                val isLeader = p.rank == 1
                val isMe = currentUserId != null && p.userId == currentUserId
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "${p.rank}",
                        style = GuildGainNumericStyles.MetricSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isLeader) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(16.dp),
                    )
                    GuildAvatar(name = p.displayName, avatarUrl = p.avatarUrl, size = 26.dp)
                    HorizontalComparisonBar(
                        label = if (isMe) "${p.displayName} (You)" else p.displayName,
                        valueText = formatMetricValue(p.currentValue, metricType, unitLabel),
                        fraction = (p.currentValue / maxVal).toFloat(),
                        color = when {
                            isLeader -> AmberGold
                            isMe -> MaterialTheme.colorScheme.primary
                            else -> oppColor
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
fun CompetitionTrajectoryChart(
    series: List<DailySeriesPointDto>,
    participants: List<CompetitionParticipantDto>,
    metricType: String,
    unitLabel: String? = null,
    currentUserId: String? = null,
) {
    if (series.isEmpty()) return
    val trackedIds = series.first().values.keys.take(4)
    if (trackedIds.isEmpty()) return

    var mode by remember { mutableStateOf("daily") }
    val participantById = remember(participants) { participants.associateBy { it.userId } }

    val primaryColor = MaterialTheme.colorScheme.primary
    val oppColor = opponentAccentColor()
    val consistencyColor = categoryAccentColor("CONSISTENCY")
    val todayColor = categoryAccentColor("TODAY")
    val hairlineColor = MaterialTheme.colorScheme.outlineVariant
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainer

    fun colorForUser(uid: String, idx: Int): Color {
        if (currentUserId != null && uid == currentUserId) return primaryColor
        if (trackedIds.size == 2) {
            return if (currentUserId != null) oppColor else if (idx == 0) primaryColor else oppColor
        }
        val p = participantById[uid]
        if (p?.rank == 1) return AmberGold
        return listOf(primaryColor, oppColor, consistencyColor, todayColor)[idx % 4]
    }

    val yMax = remember(series, mode) {
        val dataMax = series.maxOfOrNull { pt ->
            val src = if (mode == "daily") pt.values else pt.cumulative
            maxOf(
                trackedIds.maxOfOrNull { src[it] ?: 0.0 } ?: 0.0,
                if (mode == "daily") pt.dailyTarget ?: 0.0 else 0.0,
            )
        } ?: 0.0
        dataMax.coerceAtLeast(1.0)
    }
    val dailyTarget = series.firstOrNull()?.dailyTarget

    HairlineSectionCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "TRAJECTORY",
                style = GuildGainNumericStyles.Eyebrow,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(modifier = Modifier.padding(2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    listOf("daily" to "Daily", "cumulative" to "Cumulative").forEach { (key, label) ->
                        val active = mode == key
                        Surface(
                            onClick = { mode = key },
                            shape = RoundedCornerShape(6.dp),
                            color = if (active) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val colors = trackedIds.mapIndexed { idx, uid -> colorForUser(uid, idx) }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
            ) {
                val w = size.width
                val h = size.height
                val topPad = 8.dp.toPx()
                val innerH = (h - topPad).coerceAtLeast(1f)

                // Mid & bottom hairlines
                drawLine(hairlineColor, Offset(0f, h), Offset(w, h), strokeWidth = 1.dp.toPx())
                drawLine(
                    hairlineColor,
                    Offset(0f, topPad + innerH / 2f),
                    Offset(w, topPad + innerH / 2f),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f)),
                )

                // Daily target guide line
                if (mode == "daily" && dailyTarget != null && dailyTarget > 0.0) {
                    val y = topPad + innerH - (dailyTarget / yMax).toFloat() * innerH
                    drawLine(
                        color = primaryColor.copy(alpha = 0.45f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
                    )
                }

                if (mode == "daily") {
                    val groupW = w / series.size.coerceAtLeast(1)
                    val gap = 3.dp.toPx()
                    val barW = ((groupW * 0.6f - gap * (trackedIds.size - 1)) / trackedIds.size.coerceAtLeast(1))
                        .coerceIn(4.dp.toPx(), 18.dp.toPx())

                    series.forEachIndexed { dayIdx, pt ->
                        val center = groupW * dayIdx + groupW / 2f
                        val totalW = trackedIds.size * barW + (trackedIds.size - 1) * gap
                        val startX = center - totalW / 2f
                        trackedIds.forEachIndexed { uIdx, uid ->
                            val value = pt.values[uid] ?: 0.0
                            val barH = if (value > 0.0) ((value / yMax).toFloat() * innerH).coerceAtLeast(4.dp.toPx()) else 2.dp.toPx()
                            drawRoundRect(
                                color = if (value > 0.0) colors[uIdx] else trackColor,
                                topLeft = Offset(startX + uIdx * (barW + gap), h - barH),
                                size = Size(barW, barH),
                                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                            )
                        }
                    }
                } else {
                    fun xAt(i: Int): Float = if (series.size == 1) w / 2f else (i.toFloat() / (series.size - 1)) * w
                    fun yAt(v: Double): Float = topPad + innerH - (v / yMax).toFloat() * innerH

                    trackedIds.forEachIndexed { uIdx, uid ->
                        val path = Path()
                        series.forEachIndexed { i, pt ->
                            val x = xAt(i)
                            val y = yAt(pt.cumulative[uid] ?: 0.0)
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        if (series.size > 1) {
                            drawPath(
                                path = path,
                                color = colors[uIdx],
                                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )
                        }
                        val lastX = xAt(series.lastIndex)
                        val lastY = yAt(series.last().cumulative[uid] ?: 0.0)
                        drawCircle(color = surfaceColor, radius = 5.5.dp.toPx(), center = Offset(lastX, lastY))
                        drawCircle(color = colors[uIdx], radius = 4.dp.toPx(), center = Offset(lastX, lastY))
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                series.forEach { pt ->
                    Text(
                        text = pt.label,
                        style = GuildGainNumericStyles.MetricSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    trackedIds.forEachIndexed { idx, uid ->
                        val p = participantById[uid] ?: return@forEachIndexed
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(colors[idx]),
                            )
                            Text(
                                text = if (currentUserId != null && uid == currentUserId) "You" else p.displayName.split(" ").first(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
                if (mode == "daily" && dailyTarget != null && dailyTarget > 0.0) {
                    Text(
                        text = "Goal ${compactMetricNumber(dailyTarget, metricType)}/d",
                        style = GuildGainNumericStyles.MetricSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
fun CompetitionLiveFeedCard(
    items: List<CompetitionFeedItemDto>,
    unitLabel: String? = null,
) {
    if (items.isEmpty()) return

    HairlineSectionCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "RECENT ACTIVITY",
                style = GuildGainNumericStyles.Eyebrow,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "${items.size} logs",
                style = GuildGainNumericStyles.MetricSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items.forEach { item ->
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                ) {
                    GuildAvatar(name = item.displayName, avatarUrl = item.avatarUrl, size = 28.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = buildString {
                                append(item.displayName)
                                item.exerciseName?.let { append(" · $it") }
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${if (item.source == "HEALTH_CONNECT") "Health Connect" else "Manual"} · ${formatFeedRelativeTime(item.recordedAt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = "+${formatMetricValue(item.value, item.metricType, unitLabel)}",
                        style = GuildGainNumericStyles.MetricSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    )
                }
            }
        }
    }
}
