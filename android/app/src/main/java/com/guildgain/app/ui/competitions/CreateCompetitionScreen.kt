package com.guildgain.app.ui.competitions

import com.guildgain.app.ui.components.selectedChipColors
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.guildgain.app.ui.components.AppTopBar
import com.guildgain.app.core.network.dto.PreviewXpRequestDto
import com.guildgain.app.core.theme.AmberGold
import com.guildgain.app.core.theme.GuildGainNumericStyles
import com.guildgain.app.ui.components.HairlineSectionCard
import com.guildgain.app.ui.components.XpPill
import com.guildgain.app.ui.components.formatMetricValue
import com.guildgain.app.ui.components.formatWinCondition
import kotlinx.coroutines.launch
import com.guildgain.app.ui.components.DayNote
import com.guildgain.app.ui.components.zoneLabel
import com.guildgain.app.ui.components.usesPersonalDays
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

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
    val isSubmitting by viewModel.isSubmitting.collectAsState()
    val createError by viewModel.createError.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var validationError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.clearCreateError()
        // Reached from Home too, before the Compete tab has loaded anything.
        viewModel.loadGuilds()
    }

    LaunchedEffect(createError) {
        createError?.let { snackbarHostState.showSnackbar(it) }
    }

    val sports = listOf("RUNNING", "WALKING", "STRENGTH", "CYCLING", "SWIMMING", "GENERAL_FITNESS")
    val metrics = listOf(
        "DISTANCE_KM", "STEPS", "VOLUME_KG", "REPS",
        "DURATION_SECONDS", "ACTIVE_MINUTES", "CALORIES_KCAL", "WORKOUT_COUNT", "CUSTOM_POINTS",
    )
    val conditions = listOf(
        "FIRST_TO_GOAL", "MOST_IN_TIMEFRAME", "GOAL_COMPLETION",
        "DAILY_QUOTA_STREAK", "LAST_STANDING", "MULTI_METRIC_POINTS",
    )
    val cadences = listOf("NONE", "DAILY", "WEEKLY")
    val progressions = listOf("FIXED", "LINEAR", "STEP_UP", "MULTIPLICATIVE")
    val carryOvers = listOf("NONE", "BANK_SURPLUS", "ROLLOVER_DEFICIT")

    val initRules = template?.rulesConfig
    var name by remember(template) { mutableStateOf(template?.name ?: "") }
    var description by remember(template) { mutableStateOf(template?.description ?: "") }
    var sportCategory by remember(template) { mutableStateOf(template?.sportCategory ?: "RUNNING") }
    var metricType by remember(template) { mutableStateOf(template?.metricType ?: "DISTANCE_KM") }
    var winCondition by remember(template) { mutableStateOf(template?.winCondition ?: "FIRST_TO_GOAL") }
    var unitLabel by remember(template) { mutableStateOf(template?.unitLabel ?: initRules?.unitLabel ?: "") }
    var exerciseFilter by remember(template) { mutableStateOf(initRules?.exerciseFilter ?: "") }
    var targetText by remember(template) {
        mutableStateOf(
            template?.defaultTargetValue?.toString()
                ?: if (template?.winCondition == "MOST_IN_TIMEFRAME") "" else "10",
        )
    }
    var durationHoursText by remember(template) {
        mutableStateOf(template?.defaultDurationHours?.toString() ?: "168")
    }
    var startDateText by remember { mutableStateOf("") }
    var cadence by remember(template) { mutableStateOf(initRules?.cadence ?: "NONE") }
    var progType by remember(template) { mutableStateOf(initRules?.progression?.type ?: "LINEAR") }
    var baseTargetText by remember(template) {
        mutableStateOf(initRules?.progression?.baseTarget?.toString() ?: "1")
    }
    var incrementText by remember(template) {
        mutableStateOf(initRules?.progression?.increment?.toString() ?: "1")
    }
    var graceText by remember(template) {
        mutableStateOf((initRules?.gracePeriods ?: 0).toString())
    }
    val initDqThreshold = initRules?.maxMissedDays
        ?: if (initRules?.eliminateOnMiss == true || template?.winCondition == "LAST_STANDING") {
            (initRules?.gracePeriods ?: 0) + 1
        } else {
            null
        }
    var dqEnabled by remember(template) {
        mutableStateOf(initDqThreshold != null || template?.winCondition == "LAST_STANDING")
    }
    var maxMissedDaysText by remember(template) {
        mutableStateOf((initDqThreshold ?: 3).toString())
    }
    var missCountMode by remember(template) {
        mutableStateOf(initRules?.missCountMode ?: "TOTAL")
    }
    var carryOverMode by remember(template) { mutableStateOf(initRules?.carryOverMode ?: "NONE") }
    var selectedGuildId by remember { mutableStateOf<String?>(null) }
    var saveAsTemplate by remember { mutableStateOf(false) }
    var photoPolicy by remember { mutableStateOf("NONE") }
    var stakeType by remember { mutableStateOf("XP_ONLY") }
    var prizeText by remember { mutableStateOf("") }
    var penaltyText by remember { mutableStateOf("") }
    var stakeAmountText by remember { mutableStateOf("") }
    var stakeCurrency by remember { mutableStateOf("EUR") }
    var tiebreakerEnabled by remember { mutableStateOf(false) }

    val parsedTarget = targetText.trim().toDoubleOrNull()
    val parsedDuration = durationHoursText.trim().toIntOrNull() ?: 168
    val showCadenceRules = usesCadenceRules(winCondition, cadence)
    val challengeTimezone = remember { ZoneId.systemDefault().id }

    val computedStartIso = remember(startDateText, challengeTimezone) {
        val trimmed = startDateText.trim()
        if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(trimmed)) {
            runCatching { LocalDate.parse(trimmed).atStartOfDay(ZoneId.of(challengeTimezone)).toInstant().toString() }.getOrNull()
        } else {
            null
        }
    }
    val computedEndIso = remember(computedStartIso, parsedDuration) {
        computedStartIso?.let {
            java.time.Instant.parse(it).plus(parsedDuration.coerceAtLeast(1).toLong(), ChronoUnit.HOURS).toString()
        }
    }

    val currentFormInput = CreateCompetitionFormInput(
        templateId = template?.id,
        guildId = selectedGuildId,
        name = name,
        description = description,
        sportCategory = sportCategory,
        metricType = metricType,
        winCondition = winCondition,
        unitLabel = unitLabel,
        exerciseFilter = exerciseFilter,
        targetText = targetText,
        durationHoursText = durationHoursText,
        startDateText = startDateText,
        cadence = cadence,
        progType = progType,
        baseTargetText = baseTargetText,
        incrementText = incrementText,
        graceText = graceText,
        dqEnabled = dqEnabled,
        maxMissedDaysText = maxMissedDaysText,
        missCountMode = missCountMode,
        carryOverMode = carryOverMode,
        saveAsTemplate = saveAsTemplate,
        timezone = challengeTimezone,
        photoPolicy = photoPolicy,
        stakeType = stakeType,
        prizeText = prizeText,
        penaltyText = penaltyText,
        stakeAmountText = stakeAmountText,
        stakeCurrency = stakeCurrency,
        tiebreakerEnabled = tiebreakerEnabled,
    )

    val builtRules = remember(
        cadence, winCondition, unitLabel, exerciseFilter, progType,
        baseTargetText, incrementText, graceText, dqEnabled, maxMissedDaysText,
        missCountMode, carryOverMode, challengeTimezone,
    ) {
        buildRulesConfigForForm(currentFormInput)
    }

    LaunchedEffect(
        sportCategory, metricType, winCondition, parsedTarget, parsedDuration,
        computedStartIso, computedEndIso, unitLabel, builtRules,
    ) {
        viewModel.previewXp(
            PreviewXpRequestDto(
                sportCategory = sportCategory,
                metricType = metricType,
                winCondition = winCondition,
                targetValue = if (!showCadenceRules) parsedTarget?.takeIf { it > 0.0 } else null,
                durationHours = parsedDuration.coerceAtLeast(1).toDouble(),
                activeParticipants = 4,
                startTime = computedStartIso,
                endTime = computedEndIso,
                unitLabel = unitLabel.trim().ifBlank { null },
                rulesConfig = builtRules,
            ),
        )
    }

    val inlineError = validationError ?: createError

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            AppTopBar(
                title = if (template != null) "Launch Preset" else "Create Challenge",
                onBack = onBack,
            )
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .imePadding(),
            ) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (!inlineError.isNullOrBlank()) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.errorContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = inlineError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                    Button(
                        onClick = {
                            validationError = null
                            viewModel.clearCreateError()
                            when (val result = buildCreateCompetitionRequest(currentFormInput)) {
                                is CreateCompetitionFormResult.Invalid -> {
                                    validationError = result.message
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(result.message)
                                    }
                                }
                                is CreateCompetitionFormResult.Valid -> {
                                    viewModel.createCompetition(
                                        result.request,
                                        onCreated = onCreated,
                                    )
                                }
                            }
                        },
                        enabled = !isSubmitting,
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Starting challenge...")
                        } else {
                            Text("Start Challenge")
                        }
                    }
                }
            }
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
            // One-tap recipe shortcuts
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        name = "365 Progressive Pushups"
                        description = "1 pushup Day 1, +1/day all year."
                        sportCategory = "STRENGTH"
                        metricType = "REPS"
                        winCondition = "DAILY_QUOTA_STREAK"
                        unitLabel = "pushups"
                        exerciseFilter = "Pushups"
                        cadence = "DAILY"
                        progType = "LINEAR"
                        baseTargetText = "1"
                        incrementText = "1"
                        graceText = "3"
                        dqEnabled = false
                        maxMissedDaysText = "4"
                        missCountMode = "TOTAL"
                        durationHoursText = "8736"
                        startDateText = "2027-01-01"
                    },
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) { Text("365 Pushups (+1/d)") }
                OutlinedButton(
                    onClick = {
                        name = "Burpee Survival Ladder"
                        description = "10 burpees Day 1, +5/day. 1 grace day."
                        sportCategory = "GENERAL_FITNESS"
                        metricType = "REPS"
                        winCondition = "LAST_STANDING"
                        unitLabel = "burpees"
                        exerciseFilter = "Burpees"
                        cadence = "DAILY"
                        progType = "LINEAR"
                        baseTargetText = "10"
                        incrementText = "5"
                        graceText = "1"
                        dqEnabled = true
                        maxMissedDaysText = "2"
                        missCountMode = "TOTAL"
                        durationHoursText = "696"
                        startDateText = ""
                    },
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) { Text("Burpee Survival") }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Challenge name") },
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
                        colors = selectedChipColors(),
                        selected = sportCategory == s,
                        onClick = { sportCategory = s },
                        label = { Text(s.replace("_", " ").lowercase().replaceFirstChar { it.uppercase() }) },
                    )
                }
            }

            Text("Metric", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                metrics.forEach { m ->
                    FilterChip(
                        colors = selectedChipColors(),
                        selected = metricType == m,
                        onClick = { metricType = m },
                        label = { Text(m.replace("_", " ").lowercase().replaceFirstChar { it.uppercase() }) },
                    )
                }
            }

            Text("Win Rule", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                conditions.forEach { c ->
                    FilterChip(
                        colors = selectedChipColors(),
                        selected = winCondition == c,
                        onClick = {
                            winCondition = c
                            if ((c == "DAILY_QUOTA_STREAK" || c == "LAST_STANDING") && cadence == "NONE") {
                                cadence = "DAILY"
                            }
                            if (c == "MULTI_METRIC_POINTS") {
                                metricType = "CUSTOM_POINTS"
                                if (unitLabel.isBlank()) unitLabel = "pts"
                            }
                        },
                        label = { Text(formatWinCondition(c)) },
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = unitLabel,
                    onValueChange = { unitLabel = it },
                    label = { Text("Custom unit") },
                    placeholder = { Text("pushups") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = exerciseFilter,
                    onValueChange = { exerciseFilter = it },
                    label = { Text("Exercise filter") },
                    placeholder = { Text("Pushups") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            Text("Duration", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("48h" to "48", "7d" to "168", "14d" to "336", "30d" to "696", "365d" to "8736")
                    .forEach { (label, hrs) ->
                        FilterChip(
                            colors = selectedChipColors(),
                            selected = durationHoursText == hrs,
                            onClick = { durationHoursText = hrs },
                            label = { Text(label) },
                        )
                    }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = durationHoursText,
                    onValueChange = { durationHoursText = it.filter(Char::isDigit) },
                    label = { Text("Hours") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = startDateText,
                    onValueChange = { startDateText = it },
                    label = { Text("Start (YYYY-MM-DD)") },
                    placeholder = { Text("Now") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.weight(1f),
                )
            }

            DayNote(
                text = if (usesPersonalDays(winCondition, parsedDuration)) {
                    "Days follow each player's own phone."
                } else {
                    "Days start at midnight ${zoneLabel(ZoneId.of(challengeTimezone), Instant.now())} time for everyone."
                },
            )

            if (!showCadenceRules) {
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it },
                    label = { Text("Target value") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                HairlineSectionCard {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Cadence & Progression", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            cadences.forEach { c ->
                                FilterChip(
                                    colors = selectedChipColors(),
                                    selected = cadence == c,
                                    onClick = { cadence = c },
                                    label = { Text(c.lowercase().replaceFirstChar { it.uppercase() }) },
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            progressions.forEach { p ->
                                FilterChip(
                                    colors = selectedChipColors(),
                                    selected = progType == p,
                                    onClick = { progType = p },
                                    label = { Text(p.replace("_", " ").lowercase().replaceFirstChar { it.uppercase() }) },
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = baseTargetText,
                                onValueChange = { baseTargetText = it },
                                label = { Text("Start target") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            if (progType == "LINEAR" || progType == "STEP_UP") {
                                OutlinedTextField(
                                    value = incrementText,
                                    onValueChange = { incrementText = it },
                                    label = { Text("+ Step") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            carryOvers.forEach { cm ->
                                FilterChip(
                                    colors = selectedChipColors(),
                                    selected = carryOverMode == cm,
                                    onClick = { carryOverMode = cm },
                                    label = { Text(cm.replace("_", " ").lowercase().replaceFirstChar { it.uppercase() }) },
                                )
                            }
                        }
                    }
                }
            }

            // Unified Disqualification / Missed-Day Rule (available for ALL win conditions)
            val dqLockedOn = winCondition == "LAST_STANDING"
            val effectiveDqOn = dqLockedOn || dqEnabled
            val unitWordSingular = if (showCadenceRules && cadence == "WEEKLY") "week" else "day"
            val unitWordPlural = if (showCadenceRules && cadence == "WEEKLY") "weeks" else "days"
            val parsedLimit = maxMissedDaysText.trim().toIntOrNull()?.coerceIn(1, 365) ?: 3
            HairlineSectionCard {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Disqualification rule", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (dqLockedOn) {
                                    "Required for Last Standing challenges"
                                } else {
                                    "Disqualify after missed $unitWordPlural without contribution"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = effectiveDqOn,
                            enabled = !dqLockedOn,
                            onCheckedChange = { dqEnabled = it },
                        )
                    }

                    if (effectiveDqOn) {
                        Text(
                            text = "Missed $unitWordPlural limit",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            listOf("1", "2", "3", "5", "7").forEach { preset ->
                                FilterChip(
                                    colors = selectedChipColors(),
                                    selected = maxMissedDaysText.trim() == preset,
                                    onClick = { maxMissedDaysText = preset },
                                    label = { Text(preset) },
                                )
                            }
                        }
                        OutlinedTextField(
                            value = maxMissedDaysText,
                            onValueChange = { maxMissedDaysText = it.filter(Char::isDigit) },
                            label = { Text("Missed $unitWordPlural before DQ (1–365)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                colors = selectedChipColors(),
                                selected = missCountMode == "TOTAL",
                                onClick = { missCountMode = "TOTAL" },
                                label = { Text("Total") },
                            )
                            FilterChip(
                                colors = selectedChipColors(),
                                selected = missCountMode == "CONSECUTIVE",
                                onClick = { missCountMode = "CONSECUTIVE" },
                                label = { Text("In a row") },
                            )
                        }
                        val modePhrase = if (missCountMode == "CONSECUTIVE") "in a row" else "total"
                        val explanation = when {
                            parsedLimit == 1 && showCadenceRules ->
                                "Missing 1 $unitWordSingular quota disqualifies the player (0 misses allowed)."
                            parsedLimit == 1 ->
                                "1 closed day with zero contribution disqualifies the player."
                            showCadenceRules ->
                                "Missing $parsedLimit $unitWordPlural $modePhrase disqualifies the player (up to ${parsedLimit - 1} allowed)."
                            else ->
                                "$parsedLimit closed days $modePhrase with zero contribution disqualifies the player (up to ${parsedLimit - 1} allowed)."
                        }
                        Text(
                            text = explanation,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (guilds.isNotEmpty()) {
                Text("Scope to Guild (optional)", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        colors = selectedChipColors(),
                        selected = selectedGuildId == null,
                        onClick = { selectedGuildId = null },
                        label = { Text("Friends / Open") },
                    )
                    guilds.forEach { g ->
                        FilterChip(
                            colors = selectedChipColors(),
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

            StakesAndPhotosSection(
                photoPolicy = photoPolicy,
                onPhotoPolicyChange = { photoPolicy = it },
                stakeType = stakeType,
                onStakeTypeChange = { stakeType = it },
                prizeText = prizeText,
                onPrizeTextChange = { prizeText = it },
                penaltyText = penaltyText,
                onPenaltyTextChange = { penaltyText = it },
                stakeAmountText = stakeAmountText,
                onStakeAmountTextChange = { stakeAmountText = it },
                stakeCurrency = stakeCurrency,
                onStakeCurrencyChange = { stakeCurrency = it },
            )
            HairlineSectionCard {
                TiebreakerSwitch(tiebreakerEnabled, Modifier.padding(14.dp)) { tiebreakerEnabled = it }
            }

            xpPreview?.let { preview ->
                HairlineSectionCard {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Estimated XP Pool (4 players)", style = MaterialTheme.typography.titleSmall)
                            XpPill(preview.poolXp)
                        }
                        preview.schedulePreview?.let { sched ->
                            if (sched.summaryText.isNotBlank()) {
                                Text(
                                    text = sched.summaryText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (sched.totalPeriods > 0) {
                                Text(
                                    text = "Total: ${formatMetricValue(sched.cumulativeTarget, metricType, unitLabel.ifBlank { null })}",
                                    style = GuildGainNumericStyles.MetricSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        if (preview.ineligibleReason != null) {
                            Text(
                                text = preview.ineligibleReason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        } else {
                            Text(
                                text = "1st: ${preview.payoutPreview.firstPlaceXp} XP · 2nd: ${preview.payoutPreview.secondPlaceXp} XP · Effort ${preview.effortScore}×",
                                style = GuildGainNumericStyles.MetricSmall,
                                color = AmberGold,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
