package com.guildgain.app.ui.competitions

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.guildgain.app.core.network.dto.CreateCompetitionRequestDto
import com.guildgain.app.core.network.dto.PreviewXpRequestDto
import com.guildgain.app.core.theme.AmberXp
import com.guildgain.app.ui.components.XpPill

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateCompetitionScreen(
    viewModel: CompetitionsViewModel,
    onBack: () -> Unit,
    onCreated: (String) -> Unit,
) {
    val template by viewModel.selectedTemplateForCreate.collectAsState()
    val guilds by viewModel.guilds.collectAsState()
    val xpPreview by viewModel.xpPreview.collectAsState()

    val sports = listOf("RUNNING", "WALKING", "STRENGTH", "CYCLING", "SWIMMING", "GENERAL_FITNESS")
    val metrics = listOf("DISTANCE_KM", "STEPS", "VOLUME_KG", "ACTIVE_MINUTES", "CALORIES_KCAL", "WORKOUT_COUNT")
    val conditions = listOf("MOST_IN_TIMEFRAME", "FIRST_TO_GOAL", "GOAL_COMPLETION")

    var name by remember(template) { mutableStateOf(template?.name ?: "") }
    var description by remember(template) { mutableStateOf(template?.description ?: "") }
    var sportCategory by remember(template) { mutableStateOf(template?.sportCategory ?: "RUNNING") }
    var metricType by remember(template) { mutableStateOf(template?.metricType ?: "DISTANCE_KM") }
    var winCondition by remember(template) { mutableStateOf(template?.winCondition ?: "FIRST_TO_GOAL") }
    var targetText by remember(template) {
        mutableStateOf(template?.defaultTargetValue?.toString() ?: "10")
    }
    var durationHoursText by remember(template) {
        mutableStateOf(template?.defaultDurationHours?.toString() ?: "168")
    }
    var selectedGuildId by remember { mutableStateOf<String?>(null) }
    var saveAsTemplate by remember { mutableStateOf(false) }

    val parsedTarget = targetText.toDoubleOrNull()
    val parsedDuration = durationHoursText.toIntOrNull() ?: 168

    LaunchedEffect(sportCategory, metricType, winCondition, parsedTarget, parsedDuration) {
        viewModel.previewXp(
            PreviewXpRequestDto(
                sportCategory = sportCategory,
                metricType = metricType,
                winCondition = winCondition,
                targetValue = parsedTarget,
                durationHours = parsedDuration.toDouble(),
                activeParticipants = 4,
            ),
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (template != null) "Launch Preset" else "Create Competition") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Competition name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description (optional)") },
                modifier = Modifier.fillMaxWidth(),
            )

            Text("Sport Category", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                sports.forEach { s ->
                    FilterChip(
                        selected = sportCategory == s,
                        onClick = { sportCategory = s },
                        label = { Text(s.replace("_", " ").lowercase().replaceFirstChar { it.uppercase() }) },
                    )
                }
            }

            Text("Metric Type", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                metrics.forEach { m ->
                    FilterChip(
                        selected = metricType == m,
                        onClick = { metricType = m },
                        label = { Text(m.replace("_", " ").lowercase().replaceFirstChar { it.uppercase() }) },
                    )
                }
            }

            Text("Win Condition", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                conditions.forEach { c ->
                    FilterChip(
                        selected = winCondition == c,
                        onClick = { winCondition = c },
                        label = { Text(c.replace("_", " ").lowercase().replaceFirstChar { it.uppercase() }) },
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it },
                    label = { Text("Target value") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = durationHoursText,
                    onValueChange = { durationHoursText = it.filter(Char::isDigit) },
                    label = { Text("Duration (hrs)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            if (guilds.isNotEmpty()) {
                Text("Scope to Guild (optional)", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = selectedGuildId == null,
                        onClick = { selectedGuildId = null },
                        label = { Text("Friends / Open") },
                    )
                    guilds.forEach { g ->
                        FilterChip(
                            selected = selectedGuildId == g.id,
                            onClick = { selectedGuildId = g.id },
                            label = { Text(g.name) },
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Save to Template Library", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Reuse this competition config with one tap later",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = saveAsTemplate, onCheckedChange = { saveAsTemplate = it })
            }

            xpPreview?.let { preview ->
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Estimated XP Pool (4 players)", style = MaterialTheme.typography.titleSmall)
                            XpPill(preview.poolXp)
                        }
                        if (preview.ineligibleReason != null) {
                            Text(
                                text = preview.ineligibleReason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        } else {
                            Text(
                                text = "1st: ${preview.payoutPreview.firstPlaceXp} XP • 2nd: ${preview.payoutPreview.secondPlaceXp} XP • Effort ${preview.effortScore}×",
                                style = MaterialTheme.typography.bodySmall,
                                color = AmberXp,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = {
                    viewModel.createCompetition(
                        CreateCompetitionRequestDto(
                            templateId = template?.id,
                            guildId = selectedGuildId,
                            name = name.trim(),
                            description = description.trim().ifBlank { null },
                            sportCategory = sportCategory,
                            metricType = metricType,
                            winCondition = winCondition,
                            targetValue = parsedTarget,
                            durationHours = parsedDuration.coerceAtLeast(1),
                            saveAsTemplate = saveAsTemplate,
                        ),
                        onCreated = onCreated,
                    )
                },
                enabled = name.trim().length >= 2 && parsedDuration >= 1,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text("Start Competition")
            }
        }
    }
}
