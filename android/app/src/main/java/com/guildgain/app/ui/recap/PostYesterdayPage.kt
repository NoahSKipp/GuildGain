package com.guildgain.app.ui.recap

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.guildgain.app.core.network.dto.DayWindowDto
import com.guildgain.app.core.prefs.UnitSystem
import com.guildgain.app.ui.components.AppCard
import com.guildgain.app.ui.feed.FinishDayDialog
import com.guildgain.app.ui.feed.FinishDayViewModel
import com.guildgain.app.ui.feed.formatSessionCount
import com.guildgain.app.ui.feed.formatTotals

/** "Share yesterday": wraps up, and posts, any day that was never finished. */
@Composable
internal fun PostYesterdayPage(
    window: DayWindowDto,
    items: List<UnpostedItem>,
    unitSystem: UnitSystem,
    onPosted: (String) -> Unit,
    onDone: () -> Unit,
    finishViewModel: FinishDayViewModel = hiltViewModel(),
) {
    val finishUi by finishViewModel.ui.collectAsState()
    val message by finishViewModel.message.collectAsState()

    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 12.dp)) {
        Text(
            "Finish yesterday",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(vertical = 8.dp),
        )
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items.forEach { item ->
                AppCard(padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(item.challenge.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                formatTotals(item.status.totals, item.challenge.unitLabel, unitSystem) + " in " +
                                    formatSessionCount(item.status.sessionCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedButton(
                            shape = MaterialTheme.shapes.small,
                            onClick = {
                                // A day with nothing left to post drops off the list.
                                finishViewModel.open(item.challenge.id, optional = true, window = window) {
                                    onPosted(item.challenge.id)
                                }
                            },
                        ) { Text("Post") }
                    }
                }
            }
        }
        message?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
        Button(
            shape = MaterialTheme.shapes.small,
            onClick = {
                finishViewModel.clearMessage()
                onDone()
            },
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        ) { Text("See the recap", fontWeight = FontWeight.Bold) }
    }

    finishUi?.let { ui ->
        val challenge = items.find { it.challenge.id == ui.competitionId }?.challenge
        FinishDayDialog(
            challengeName = challenge?.name.orEmpty(),
            unitLabel = challenge?.unitLabel,
            ui = ui,
            onPost = { text, photo -> finishViewModel.post(text, photo) { onPosted(ui.competitionId) } },
            onDismiss = finishViewModel::dismiss,
            unitSystem = unitSystem,
            title = "Done for yesterday",
        )
    }
}
