package com.guildgain.app.ui.recap

import com.guildgain.app.ui.components.cardBorder
import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.guildgain.app.core.network.dto.DayWindowDto
import com.guildgain.app.core.prefs.UnitSystem
import com.guildgain.app.ui.components.formatMetricValue
import com.guildgain.app.ui.feed.challengeKind
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** "Did you finish these?": tick a challenge to fill in what was really done. */
@Composable
internal fun CheckOffPage(
    date: String,
    items: List<DueItem>,
    unitSystem: UnitSystem,
    logging: Boolean,
    error: String?,
    onDone: (Map<String, CheckEntry>) -> Unit,
    onSkip: () -> Unit,
) {
    val ticked = remember { mutableStateMapOf<String, CheckEntry>() }
    // Any day will do: this only asks whether the numbers are complete.
    val anyDay = DayWindowDto("2000-01-01", "2000-01-01T00:00:00Z", "2000-01-02T00:00:00Z")
    val incomplete = items.any { item ->
        ticked[item.challenge.id]?.let { logRequest(item, it, anyDay, unitSystem) == null } == true
    }
    Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp)) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Text(
                "Yesterday · $date",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Did you finish these?",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            )
        }
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items.forEach { item ->
                val id = item.challenge.id
                CheckCard(
                    item = item,
                    entry = ticked[id],
                    unitSystem = unitSystem,
                    onTick = { on -> if (on) ticked[id] = defaultEntry(item, unitSystem) else ticked.remove(id) },
                    onChange = { ticked[id] = it },
                )
            }
        }
        if (ticked.isNotEmpty()) {
            Text(
                "It counts once your guild approves.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
        if (error != null) {
            TextButton(shape = MaterialTheme.shapes.small, onClick = onSkip, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Skip to the recap")
            }
        }
        Button(
            shape = MaterialTheme.shapes.small,
            onClick = { onDone(ticked.toMap()) },
            enabled = !logging && !incomplete,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        ) {
            val label = when {
                logging -> "Sending…"
                ticked.isEmpty() -> "Continue"
                else -> "Send for approval"
            }
            Text(label, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun CheckCard(
    item: DueItem,
    entry: CheckEntry?,
    unitSystem: UnitSystem,
    onTick: (Boolean) -> Unit,
    onChange: (CheckEntry) -> Unit,
) {
    val challenge = item.challenge
    val kind = challengeKind(challenge.name, challenge.unitLabel, challenge.metricType, challenge.sportCategory)
    val anyDay = DayWindowDto("2000-01-01", "2000-01-01T00:00:00Z", "2000-01-02T00:00:00Z")
    val request = entry?.let { logRequest(item, it, anyDay, unitSystem) }
    val added = request?.let { it.value ?: ((it.sets ?: 0) * (it.reps ?: 0) * (it.weightKg ?: 0.0)) } ?: 0.0
    val total = item.done + added
    val reached = total >= item.goal - 0.005
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = cardBorder(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(32.dp).clip(MaterialTheme.shapes.medium).background(kind.color), Alignment.Center) {
                    Icon(kind.icon, null, tint = MaterialTheme.colorScheme.background, modifier = Modifier.size(22.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(challenge.name, style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (item.needsPhoto) "Needs a photo: log it from the challenge" else {
                            formatMetricValue(total, challenge.metricType, challenge.unitLabel, unitSystem) + " of " +
                                formatMetricValue(item.goal, challenge.metricType, challenge.unitLabel, unitSystem)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val color = if (reached) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                Text(
                    if (reached) "Done" else "Not done",
                    color = color,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.rotate(-8f)
                        .border(BorderStroke(2.dp, color), RoundedCornerShape(4.dp))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                )
                Checkbox(checked = entry != null, onCheckedChange = onTick, enabled = !item.needsPhoto)
            }
            if (entry != null) Fields(item, entry, unitSystem, onChange)
        }
    }
}

@Composable
internal fun Fields(item: DueItem, entry: CheckEntry, unitSystem: UnitSystem, onChange: (CheckEntry) -> Unit) {
    val metric = item.challenge.metricType
    if (metric == "VOLUME_KG") {
        Field("Exercise (optional)", entry.exercise, Modifier.fillMaxWidth(), KeyboardType.Text) {
            onChange(entry.copy(exercise = it))
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        val each = Modifier.weight(1f)
        if (metric == "REPS" || metric == "VOLUME_KG") {
            Field("Sets", entry.sets, each) { onChange(entry.copy(sets = it)) }
            Field("Reps each", entry.reps, each) { onChange(entry.copy(reps = it)) }
            if (metric == "VOLUME_KG") {
                val unit = if (unitSystem == UnitSystem.IMPERIAL) "lb" else "kg"
                Field("Weight ($unit)", entry.weight, each) { onChange(entry.copy(weight = it)) }
            }
        } else {
            val unit = item.challenge.unitLabel?.takeIf { it.isNotBlank() } ?: when (metric) {
                "DISTANCE_KM" -> if (unitSystem == UnitSystem.IMPERIAL) "mi" else "km"
                "STEPS" -> "steps"
                "ACTIVE_MINUTES" -> "minutes"
                "DURATION_SECONDS" -> "seconds"
                "CALORIES_KCAL" -> "kcal"
                "WORKOUT_COUNT" -> "workouts"
                else -> "amount"
            }
            Field(unit.replaceFirstChar { it.uppercase() }, entry.amount, each) { onChange(entry.copy(amount = it)) }
        }
    }
    TimeButton(entry.time) { onChange(entry.copy(time = it)) }
}

@Composable
private fun Field(
    label: String,
    value: String,
    modifier: Modifier,
    keyboard: KeyboardType = KeyboardType.Decimal,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, maxLines = 1) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = modifier,
    )
}

@Composable
private fun TimeButton(time: LocalTime, onPick: (LocalTime) -> Unit) {
    val context = LocalContext.current
    TextButton(
        shape = MaterialTheme.shapes.small,
        onClick = {
            TimePickerDialog(
                context,
                { _, hour, minute -> onPick(LocalTime.of(hour, minute)) },
                time.hour,
                time.minute,
                DateFormat.is24HourFormat(context),
            ).show()
        },
    ) { Text("Done at " + time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))) }
}
