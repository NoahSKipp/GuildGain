package com.guildgain.app.ui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.guildgain.app.core.network.dto.FeedPostDto
import com.guildgain.app.core.prefs.UnitSystem

private val GRAPHIC_HEIGHT = 210.dp
private val LABEL_HEIGHT = 18.dp
/** Above this many sessions there is no room for a number on each bar. */
private const val MAX_LABELLED_BARS = 8

/** The day's challenge: swipe between a bar per session and the total in a ring or disc. */
@Composable
internal fun ChallengeGraphic(post: FeedPostDto, unitSystem: UnitSystem, modifier: Modifier = Modifier) {
    val metric = post.totals.firstOrNull()?.metricType
    // Matching the name runs several patterns, so it is not redone on every redraw.
    val kind = remember(post.competition, metric) {
        post.competition.run { challengeKind(name, unitLabel, metric, sportCategory) }
    }
    val total = formatTotals(post.totals, post.competition.unitLabel, unitSystem)
    val caption = dayCaption(
        post.totals,
        post.goal,
        post.competition.unitLabel,
        post.sessionCount,
        unitSystem,
    )
    // One session has nothing to compare, so it shows the ring alone.
    val pages = if (post.sessionAmounts.size < 2) 1 else 2
    val pager = rememberPagerState { pages }

    Column(
        modifier.fillMaxWidth().background(kind.color.copy(alpha = 0.14f)).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HorizontalPager(pager, Modifier.fillMaxWidth().height(GRAPHIC_HEIGHT)) { page ->
            Box(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                if (page == 0 && pages == 2) {
                    SessionBars(post, kind, total, caption, unitSystem)
                } else {
                    MedalRing(post, kind, total, caption)
                }
            }
        }
        if (pages > 1) {
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(pages) { page ->
                    val alpha = if (page == pager.currentPage) 1f else 0.3f
                    Box(Modifier.size(6.dp).background(kind.color.copy(alpha = alpha), CircleShape))
                }
            }
        }
    }
}

@Composable
private fun ChallengeName(post: FeedPostDto, kind: ChallengeKind, modifier: Modifier = Modifier) {
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(kind.icon, contentDescription = null, tint = kind.color, modifier = Modifier.size(20.dp))
        Text(
            post.competition.name,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = kind.color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SessionBars(
    post: FeedPostDto,
    kind: ChallengeKind,
    total: String,
    caption: String,
    unitSystem: UnitSystem,
) {
    val amounts = remember(post.sessionAmounts) { toBars(post.sessionAmounts) }
    // Different metrics have different scales, so each bar is measured against its own kind.
    val largest = amounts.groupBy { it.metricType }.mapValues { (_, list) -> list.maxOf { it.value } }
    Column(Modifier.fillMaxSize()) {
        ChallengeName(post, kind)
        Text(total, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        Text(
            caption,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp)) {
            val labelled = amounts.size <= MAX_LABELLED_BARS
            // The tallest bar takes all the room left under the text.
            val tallest = maxHeight - if (labelled) LABEL_HEIGHT else 0.dp
            val gap = if (labelled) 8.dp else 2.dp
            Row(
                Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalAlignment = Alignment.Bottom,
            ) {
                // Equal weights, so any number of sessions fills the whole width.
                amounts.forEach { amount ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (labelled) {
                            Text(
                                barLabel(amount, unitSystem),
                                modifier = Modifier.height(LABEL_HEIGHT),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                            )
                        }
                        val share = amount.value / (largest.getValue(amount.metricType).takeIf { it > 0 } ?: 1.0)
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(tallest * share.toFloat().coerceIn(0.06f, 1f))
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(kind.color),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MedalRing(post: FeedPostDto, kind: ChallengeKind, total: String, caption: String) {
    // With no target there is nothing to fill, and a closed ring would read as finished.
    val filled = goalFraction(post.totals, post.goal)?.coerceIn(0f, 1f)
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        ChallengeName(post, kind)
        Box(
            Modifier
                .padding(top = 10.dp)
                .weight(1f)
                .aspectRatio(1f, matchHeightConstraintsFirst = true)
                .drawBehind {
                    if (filled == null) {
                        drawCircle(kind.color.copy(alpha = 0.16f))
                        return@drawBehind
                    }
                    val stroke = Stroke(9.dp.toPx(), cap = StrokeCap.Round)
                    val inset = stroke.width / 2
                    val arc = Size(size.width - stroke.width, size.height - stroke.width)
                    val corner = Offset(inset, inset)
                    drawArc(kind.color.copy(alpha = 0.22f), 0f, 360f, false, corner, arc, style = stroke)
                    drawArc(kind.color, -90f, 360f * filled, false, corner, arc, style = stroke)
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(Modifier.padding(horizontal = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(kind.icon, contentDescription = null, tint = kind.color, modifier = Modifier.size(34.dp))
                Text(
                    total,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                )
            }
        }
        Text(
            caption,
            modifier = Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
