package com.guildgain.app.ui.recap

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.guildgain.app.core.network.dto.DayWindowDto
import com.guildgain.app.core.network.dto.PersonDto
import com.guildgain.app.core.network.dto.RecapChallengeDto
import com.guildgain.app.core.network.dto.RecapDto
import com.guildgain.app.core.network.dto.RecapMemberDto
import com.guildgain.app.core.network.dto.RecapSessionDto
import com.guildgain.app.core.prefs.UnitSystem
import com.guildgain.app.ui.components.AppCard
import com.guildgain.app.ui.components.GuildAvatar
import com.guildgain.app.ui.components.formatMetricValue
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DATE = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)
private val TIME = DateTimeFormatter.ofPattern("h:mm", Locale.US)

/** Yesterday in each of the viewer's guilds, over whatever screen is open. */
@Composable
fun RecapDialog(viewModel: RecapViewModel, onStartToday: () -> Unit) {
    val state by viewModel.state.collectAsState()
    if (!state.visible) return

    Dialog(
        onDismissRequest = viewModel::dismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.systemBarsPadding().padding(horizontal = 16.dp)) {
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
                        onRoast = viewModel::startRoast,
                        onDeleteRoast = viewModel::deleteRoast,
                    )
                }

                Button(
                    onClick = {
                        viewModel.dismiss()
                        onStartToday()
                    },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                ) { Text("Start today's sets", fontWeight = FontWeight.Bold) }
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
    onRoast: (PersonDto) -> Unit,
    onDeleteRoast: (String) -> Unit,
) {
    var open by remember(recap.guild.id, recap.localDate) { mutableStateOf(emptySet<String>()) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(modifier = Modifier.padding(top = 4.dp)) {
                Text(
                    "${recap.score.done} of ${recap.score.total} got it done",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                )
                val streak = recap.streak
                if (streak.days > 0) {
                    val days = if (streak.days == 1) "1 day" else "${streak.days} days"
                    Text(
                        if (streak.broken) "$days full-guild streak lost" else "$days full-guild streak",
                        color = if (streak.broken) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        items(recap.challenges, key = { it.id }) { challenge ->
            ChallengeCard(
                challenge, window, myUserId, canRoast, unitSystem, open,
                onToggle = { key -> open = if (key in open) open - key else open + key },
                onRoast, onDeleteRoast,
            )
        }
    }
}

@Composable
private fun ChallengeCard(
    challenge: RecapChallengeDto,
    window: DayWindowDto,
    myUserId: String?,
    canRoast: Boolean,
    unitSystem: UnitSystem,
    open: Set<String>,
    onToggle: (String) -> Unit,
    onRoast: (PersonDto) -> Unit,
    onDeleteRoast: (String) -> Unit,
) {
    fun amount(value: Double) =
        formatMetricValue(value, challenge.metricType, challenge.unitLabel, unitSystem)

    AppCard(padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(challenge.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            challenge.goal?.takeIf { it.period == "DAY" }?.let {
                Text(
                    amount(it.value),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        challenge.members.forEach { member ->
            val isMe = member.user.id == myUserId
            val key = "${challenge.id}:${member.user.id}"
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(top = 10.dp),
            )
            MemberRow(
                member, window, isMe, canRoast && !isMe, key in open, { onToggle(key) },
                ::amount, onRoast, onDeleteRoast,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MemberRow(
    member: RecapMemberDto,
    window: DayWindowDto,
    isMe: Boolean,
    canRoast: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    amount: (Double) -> String,
    onRoast: (PersonDto) -> Unit,
    onDeleteRoast: (String) -> Unit,
) {
    val done = member.status == "DONE"
    val timed = member.sessions.filter { it.recordedAt != null }
    val tone = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error

    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (timed.isEmpty()) Modifier else Modifier.clickable(onClick = onToggle))
                .padding(top = 10.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GuildAvatar(member.user.displayName, member.user.avatarUrl, size = 36.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    if (isMe) "You" else member.user.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (done) Icon(Icons.Rounded.Check, contentDescription = null, tint = tone, modifier = Modifier.size(14.dp))
                    Text(statusLine(member, timed), style = MaterialTheme.typography.bodySmall, color = tone)
                }
            }
            Text(amount(member.total), style = MaterialTheme.typography.titleMedium)
        }
        if (!done && canRoast) {
            TextButton(onClick = { onRoast(member.user) }, modifier = Modifier.padding(start = 36.dp)) { Text("Roast") }
        }

        if (expanded && timed.isNotEmpty()) {
            Column(
                modifier = Modifier.padding(start = 48.dp, top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Timeline(member, window)
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    listOf("6am", "12pm", "6pm", "10pm").forEach {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    timed.forEach { session ->
                        Text(
                            "${amount(session.value)} · ${clock(session.recordedAt!!)}",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        member.roasts.forEach { roast ->
            Row(
                modifier = Modifier.padding(start = 48.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${roast.author.displayName}: ${roast.text}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (roast.canDelete) {
                    IconButton(onClick = { onDeleteRoast(roast.id) }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, "Remove roast", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

/** A dot for each session with a real time, on a line from 6am to 10pm. */
@Composable
private fun Timeline(member: RecapMemberDto, window: DayWindowDto) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(10.dp)) {
        val track = maxWidth - 10.dp
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .height(2.dp)
                .background(MaterialTheme.colorScheme.outlineVariant),
        )
        member.sessions.mapNotNull { it.recordedAt }.forEach { at ->
            Box(
                modifier = Modifier
                    .offset(x = track * timelinePosition(at, window))
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

private fun statusLine(member: RecapMemberDto, timed: List<RecapSessionDto>): String {
    val status = when (member.status) {
        "DONE" -> "Done"
        "SHORT" -> "Short"
        else -> "Nothing logged"
    }
    val tags = member.tags.mapNotNull {
        when (it) {
            "FIRST_IN" -> "first in"
            "CUTTING_IT_CLOSE" -> "cutting it close"
            "ONE_GO" -> "done in one go"
            else -> null
        }
    }
    return recapLine(status, tags, timed.map { it.recordedAt!! }.sorted().map(::clock))
}

/** "7:10am", in the viewer's time. */
private fun clock(recordedAt: String): String {
    val time = Instant.parse(recordedAt).atZone(ZoneId.systemDefault())
    return time.format(TIME) + if (time.hour < 12) "am" else "pm"
}
