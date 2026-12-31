package com.guildgain.app.ui.recap

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.guildgain.app.core.network.dto.PersonDto

private const val ROAST_MAX = 140

private fun presets(name: String) = listOf(
    "Couch 1, $name 0.",
    "Zero reps. Bold strategy.",
    "Did your arms take the day off?",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoastSheet(
    target: PersonDto,
    sending: Boolean,
    error: String?,
    onSend: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable(target.id) { mutableStateOf("") }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column {
                Text(
                    "Roast ${target.displayName}",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    "The whole guild can see it",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            presets(target.displayName).forEach { preset ->
                OutlinedButton(
                    onClick = { text = preset.take(ROAST_MAX) },
                    enabled = !sending,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(preset) }
            }
            OutlinedTextField(
                value = text,
                onValueChange = { if (it.length <= ROAST_MAX) text = it },
                placeholder = { Text("Or write your own") },
                supportingText = { Text("${text.length}/$ROAST_MAX") },
                enabled = !sending,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
            if (error != null) {
                Text(error, color = MaterialTheme.colorScheme.error)
            }
            Button(
                onClick = { onSend(text) },
                enabled = !sending && text.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Send roast") }
        }
    }
}
