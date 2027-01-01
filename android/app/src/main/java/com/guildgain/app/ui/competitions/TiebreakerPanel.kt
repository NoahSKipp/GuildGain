package com.guildgain.app.ui.competitions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.guildgain.app.core.network.dto.CompetitionDetailDto
import com.guildgain.app.core.network.dto.TiebreakerDto
import com.guildgain.app.core.network.dto.TiebreakerRuleDto
import com.guildgain.app.ui.components.SharedQuickMetricLogSheet
import com.guildgain.app.ui.components.TitledSection
import com.guildgain.app.ui.components.formatMetricValue
import com.guildgain.app.ui.components.rememberClock
import com.guildgain.app.ui.components.selectedChipColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun instant(iso: String?): Instant? = iso?.let { runCatching { Instant.parse(it) }.getOrNull() }

@Composable
private fun moment(iso: String?): String {
    val at = instant(iso)?.atZone(ZoneId.systemDefault()) ?: return "soon"
    return at.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)) + ", " + at.format(rememberClock())
}

@Composable
private fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Everything about a tie for 1st: who wants to play it off, the ideas, the vote, the play-off and the result. */
@Composable
fun TiebreakerPanel(comp: CompetitionDetailDto, tiebreaker: TiebreakerDto, viewerId: String, viewModel: CompetitionsViewModel) {
    val names = comp.participants.associate { it.userId to if (it.userId == viewerId) "You" else it.username }
    fun name(id: String) = names[id] ?: "Player"
    fun answer(choices: List<String>) = viewModel.answerTiebreaker(comp.id, tiebreaker.phase, tiebreaker.round, choices)

    val title = if (tiebreaker.phase == "VOTE" && tiebreaker.round > 1) {
        "Tiebreaker · vote ${tiebreaker.round} of ${tiebreaker.maxRounds}"
    } else {
        "Tiebreaker"
    }
    TitledSection(title) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val tied = tiebreaker.playerIds.joinToString(", ") { name(it) }
            if (tiebreaker.phase != "DONE") {
                Text("Tied for 1st: $tied", style = MaterialTheme.typography.bodyMedium)
            }
            tiebreaker.chosen?.let {
                Text(it, style = MaterialTheme.typography.titleMedium)
            }
            when (tiebreaker.phase) {
                "CONSENT" -> Consent(tiebreaker, money = comp.stakeType == "MONEY", onAnswer = { answer(listOf(it)) })
                "SUGGEST" -> Suggest(
                    tiebreaker = tiebreaker,
                    viewerId = viewerId,
                    name = ::name,
                    defaults = TiebreakerFormInput(
                        metricType = comp.metricType.takeIf { m -> TIEBREAKER_METRICS.any { it.first == m } } ?: "REPS",
                        exercise = comp.rulesConfig?.exerciseFilter.orEmpty(),
                    ),
                    onSuggest = { viewModel.suggestTiebreaker(comp.id, it) },
                )
                "VOTE" -> Vote(tiebreaker, ::name, onVote = ::answer)
                "PLAY" -> Play(tiebreaker, ::name) { exercise, value ->
                    viewModel.logManualMetricForCompetition(comp.id, tiebreaker.metricType ?: "REPS", value, exercise)
                }
                "JUDGE" -> Judge(tiebreaker, ::name, onVote = { answer(listOf(it)) })
                "DONE" -> {
                    Text(
                        tiebreaker.outcome ?: "Decided",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Standings(tiebreaker, ::name)
                }
            }
            if (tiebreaker.phase != "DONE") {
                if (tiebreaker.phase != "PLAY") {
                    Note("${tiebreaker.answeredIds.size} of ${tiebreaker.playerIds.size} answered · closes ${moment(tiebreaker.deadline)}")
                }
                Note("XP and prizes are paid out once this is decided.")
            }
        }
    }
}

@Composable
private fun Consent(tiebreaker: TiebreakerDto, money: Boolean, onAnswer: (String) -> Unit) {
    Text("Play a tiebreaker, or split 1st place evenly?", style = MaterialTheme.typography.titleMedium)
    Note(
        if (money) {
            "Money is at stake and the losers of a tiebreaker have to pay, so everyone must say yes."
        } else {
            "${tiebreaker.needed} of ${tiebreaker.playerIds.size} must say yes. Not answering counts as no."
        },
    )
    if (!tiebreaker.isPlayer) return
    val mine = tiebreaker.myChoices.firstOrNull()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { onAnswer("YES") }, enabled = mine != "YES", shape = MaterialTheme.shapes.small) {
            Text(if (mine == "YES") "You said yes" else "Play it off")
        }
        OutlinedButton(onClick = { onAnswer("NO") }, enabled = mine != "NO", shape = MaterialTheme.shapes.small) {
            Text(if (mine == "NO") "You said split" else "Split evenly")
        }
    }
}

@Composable
private fun Suggest(
    tiebreaker: TiebreakerDto,
    viewerId: String,
    name: (String) -> String,
    defaults: TiebreakerFormInput,
    onSuggest: (TiebreakerRuleDto?) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Text("How should it be settled?", style = MaterialTheme.typography.titleMedium)
    Note("Everyone in the tie can suggest one tiebreaker. Then you vote.")
    tiebreaker.options.forEach { option ->
        Column {
            Text(option.label, style = MaterialTheme.typography.bodyMedium)
            option.userId?.let { Note(name(it)) }
        }
    }
    if (tiebreaker.isPlayer) {
        val mine = tiebreaker.options.any { it.userId == viewerId }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { open = true }, shape = MaterialTheme.shapes.small) {
                Text(if (mine) "Change my idea" else "Suggest one")
            }
            if (!mine && "SKIP" !in tiebreaker.myChoices) {
                OutlinedButton(onClick = { onSuggest(null) }, shape = MaterialTheme.shapes.small) { Text("No idea, skip") }
            }
        }
    }
    if (open) {
        SuggestTiebreakerDialog(
            defaults = defaults,
            onSubmit = {
                open = false
                onSuggest(it)
            },
            onDismiss = { open = false },
        )
    }
}

@Composable
private fun Vote(tiebreaker: TiebreakerDto, name: (String) -> String, onVote: (List<String>) -> Unit) {
    var picked by remember(tiebreaker.round, tiebreaker.myChoices) { mutableStateOf(tiebreaker.myChoices.toSet()) }
    Text("Tick every option you would accept", style = MaterialTheme.typography.titleMedium)
    Note(
        if (tiebreaker.round > 1) {
            "The last vote tied. If it ties ${tiebreaker.maxRounds} times, 1st place is split evenly."
        } else {
            "The most ticks win. Votes stay hidden until everyone is done."
        },
    )
    tiebreaker.options.filter { it.active }.forEach { option ->
        val toggle = { picked = if (option.id in picked) picked - option.id else picked + option.id }
        Row(
            modifier = Modifier.fillMaxWidth().clickable(enabled = tiebreaker.isPlayer, onClick = toggle),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (tiebreaker.isPlayer) Checkbox(checked = option.id in picked, onCheckedChange = { toggle() })
            Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                Text(option.label, style = MaterialTheme.typography.bodyMedium)
                val by = option.userId?.let(name)
                val before = option.votes?.let { "$it last time" }
                listOfNotNull(by, before).takeIf { it.isNotEmpty() }?.let { Note(it.joinToString(" · ")) }
            }
        }
    }
    if (tiebreaker.isPlayer) {
        val voted = tiebreaker.myChoices.isNotEmpty()
        Button(
            onClick = { onVote(picked.toList()) },
            enabled = picked.isNotEmpty() && picked != tiebreaker.myChoices.toSet(),
            shape = MaterialTheme.shapes.small,
        ) { Text(if (voted) "Change my vote" else "Vote") }
    }
}

@Composable
private fun Play(tiebreaker: TiebreakerDto, name: (String) -> String, onLog: (String?, Double) -> Unit) {
    var logging by remember { mutableStateOf(false) }
    val now = Instant.now()
    val start = instant(tiebreaker.playStart)
    val end = instant(tiebreaker.playEnd)
    val metric = tiebreaker.metricType ?: "REPS"
    if (start != null && now < start) {
        Note("Starts ${moment(tiebreaker.playStart)}. Nothing logged before then counts.")
        return
    }
    tiebreaker.todayTarget?.let {
        Text("Today: at least ${formatMetricValue(it, metric)}", style = MaterialTheme.typography.bodyMedium)
    }
    Standings(tiebreaker, name)
    if (end != null && now >= end) {
        Note("Time is up. Waiting for the last steps and distance to sync.")
        return
    }
    if (tiebreaker.todayTarget == null) Note("Ends ${moment(tiebreaker.playEnd)}")
    if (tiebreaker.isPlayer) {
        Button(onClick = { logging = true }, shape = MaterialTheme.shapes.small) { Text("Log for the tiebreaker") }
    }
    if (logging) {
        SharedQuickMetricLogSheet(
            metricType = metric,
            unitLabel = null,
            defaultExercise = tiebreaker.exercise,
            defaultValue = tiebreaker.todayTarget,
            onDismiss = { logging = false },
            onSubmit = onLog,
        )
    }
}

@Composable
private fun Standings(tiebreaker: TiebreakerDto, name: (String) -> String) {
    tiebreaker.standings.forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val color = if (row.out) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
            Text(name(row.userId) + if (row.out) " · out" else "", style = MaterialTheme.typography.bodyMedium, color = color)
            Text(
                formatMetricValue(row.value, tiebreaker.metricType ?: "REPS"),
                style = MaterialTheme.typography.bodyMedium,
                color = color,
            )
        }
    }
}

@Composable
private fun Judge(tiebreaker: TiebreakerDto, name: (String) -> String, onVote: (String) -> Unit) {
    Text("Who won it?", style = MaterialTheme.typography.titleMedium)
    Note("Once it is done, pick the winner. ${tiebreaker.needed} votes for the same player decide it; otherwise it is an even split.")
    tiebreaker.playerIds.forEach { id ->
        Row(
            modifier = Modifier.fillMaxWidth().clickable(enabled = tiebreaker.isPlayer) { onVote(id) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (tiebreaker.isPlayer) RadioButton(selected = id in tiebreaker.myChoices, onClick = { onVote(id) })
            Text(name(id), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 4.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SuggestTiebreakerDialog(
    defaults: TiebreakerFormInput,
    onSubmit: (TiebreakerRuleDto) -> Unit,
    onDismiss: () -> Unit,
) {
    var input by remember { mutableStateOf(defaults) }
    val rule = buildTiebreakerRule(input)
    val numeric = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Suggest a tiebreaker") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TiebreakerKind.entries.forEach { kind ->
                        FilterChip(
                            colors = selectedChipColors(),
                            selected = input.kind == kind,
                            onClick = {
                                val metrics = tiebreakerMetrics(kind)
                                input = input.copy(
                                    kind = kind,
                                    metricType = input.metricType.takeIf { m -> metrics.isEmpty() || metrics.any { it.first == m } } ?: "REPS",
                                )
                            },
                            label = { Text(kind.label) },
                        )
                    }
                }
                Note(input.kind.hint)
                if (input.kind == TiebreakerKind.CUSTOM) {
                    OutlinedTextField(
                        value = input.text,
                        onValueChange = { input = input.copy(text = it.take(200)) },
                        label = { Text("What do you do? (e.g. best form on video)") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        tiebreakerMetrics(input.kind).forEach { (metric, label) ->
                            FilterChip(
                                colors = selectedChipColors(),
                                selected = input.metricType == metric,
                                onClick = { input = input.copy(metricType = metric) },
                                label = { Text(label) },
                            )
                        }
                    }
                    if (input.metricType != "STEPS") {
                        OutlinedTextField(
                            value = input.exercise,
                            onValueChange = { input = input.copy(exercise = it.take(80)) },
                            label = { Text("Exercise (blank for any)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                val death = input.kind == TiebreakerKind.SUDDEN_DEATH
                if (death || input.kind == TiebreakerKind.FIRST_TO) {
                    OutlinedTextField(
                        value = input.targetText,
                        onValueChange = { input = input.copy(targetText = it.take(9)) },
                        label = { Text(if (death) "Quota on day 1" else "Number to reach") },
                        keyboardOptions = numeric,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (death) {
                    OutlinedTextField(
                        value = input.stepText,
                        onValueChange = { input = input.copy(stepText = it.take(9)) },
                        label = { Text("Added every day") },
                        keyboardOptions = numeric,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (input.kind == TiebreakerKind.MOST) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Over the next weekend", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(checked = input.weekend, onCheckedChange = { input = input.copy(weekend = it) })
                    }
                }
                if (!death && !(input.kind == TiebreakerKind.MOST && input.weekend)) {
                    OutlinedTextField(
                        value = input.daysText,
                        onValueChange = { input = input.copy(daysText = it.filter(Char::isDigit).take(2)) },
                        label = { Text("Days (1 to ${maxTiebreakerDays(input.kind)})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(shape = MaterialTheme.shapes.small, enabled = rule != null, onClick = { rule?.let(onSubmit) }) { Text("Suggest") }
        },
        dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Whether a tie for 1st is played off. [onChange] is null for anyone who cannot change it. */
@Composable
fun TiebreakerSwitch(enabled: Boolean, modifier: Modifier = Modifier, onChange: ((Boolean) -> Unit)?) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Tiebreaker", style = MaterialTheme.typography.titleSmall)
            Note(
                if (enabled) {
                    "If 1st place is tied at the end, the tied players can vote to play it off."
                } else {
                    "Off: if 1st place is tied at the end, it is split evenly."
                },
            )
        }
        if (onChange != null) Switch(checked = enabled, onCheckedChange = onChange)
    }
}
