package com.guildgain.app.ui.feed

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.guildgain.app.core.network.dto.TotalDto
import com.guildgain.app.core.prefs.UnitSystem
import com.guildgain.app.ui.components.formatMetricValue

/** Chalk "Finish" in a top bar, or a small outlined one inside a card. */
@Composable
fun FinishButton(
    state: FinishState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    outlined: Boolean = false,
) {
    if (state == FinishState.HIDDEN) return
    val label = if (state == FinishState.FINISHED) "Finished" else "Finish"
    val shape = MaterialTheme.shapes.small
    val padding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
    val enabled = state == FinishState.ENABLED
    if (outlined) {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            shape = MaterialTheme.shapes.small,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = if (enabled) 1f else 0.4f)),
            contentPadding = padding,
            modifier = modifier.height(32.dp),
        ) { Text(label, style = MaterialTheme.typography.labelLarge) }
    } else {
        Button(
            onClick = onClick,
            enabled = enabled,
            shape = MaterialTheme.shapes.small,
            contentPadding = padding,
            modifier = modifier.height(36.dp),
        ) { Text(label, fontWeight = FontWeight.Bold) }
    }
}

/** "1.5 km", or one value per metric when a challenge counts several. */
fun formatTotals(
    totals: List<TotalDto>,
    unitLabel: String?,
    unitSystem: UnitSystem = UnitSystem.METRIC,
): String = totals.joinToString(", ") {
    // A custom unit only makes sense for a single metric.
    val unit = unitLabel?.takeIf { label -> label.isNotBlank() && totals.size == 1 }
    when {
        unit == null && it.metricType == "DURATION_SECONDS" -> formatSeconds(it.value)
        unit == null && it.metricType == "WORKOUT_COUNT" && it.value == 1.0 -> "1 workout"
        else -> formatMetricValue(it.value, it.metricType, unit, unitSystem)
    }
}

fun formatSessionCount(count: Int): String = if (count == 1) "1 session" else "$count sessions"

/**
 * Shown after Finish. Swiping and Back do nothing: posting is the way out, except when the app
 * offered the post itself, which adds "Not now".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinishDayDialog(
    challengeName: String,
    unitLabel: String?,
    ui: FinishUi,
    onPost: (text: String, photo: Uri?) -> Unit,
    onDismiss: () -> Unit,
    unitSystem: UnitSystem = UnitSystem.METRIC,
    title: String = "Done for today",
) {
    var text by rememberSaveable { mutableStateOf("") }
    var photo by rememberSaveable { mutableStateOf<Uri?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) photo = uri
    }

    // Refusing the Hidden state blocks swipe-down and taps outside; Back is switched off below.
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden },
    )
    ModalBottomSheet(
        onDismissRequest = {},
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        dragHandle = null,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
    ) {
        Column(
            modifier = Modifier
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, top = 24.dp, bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    "$challengeName: ${formatTotals(ui.status.totals, unitLabel, unitSystem)} in " +
                        formatSessionCount(ui.status.sessionCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedTextField(
                value = text,
                onValueChange = { if (it.length <= 1000) text = it },
                placeholder = { Text("How did it go?") },
                enabled = !ui.sending,
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth(),
            )
            if (photo != null) {
                AsyncImage(
                    model = photo,
                    contentDescription = "Photo for this post",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(MaterialTheme.shapes.small),
                )
                TextButton(shape = MaterialTheme.shapes.small, onClick = { photo = null }, enabled = !ui.sending) { Text("Remove photo") }
            } else {
                OutlinedButton(
                    onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    enabled = !ui.sending,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text("Add photo") }
            }
            ui.error?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            Button(
                onClick = { onPost(text, photo) },
                enabled = !ui.sending,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Text(
                    when {
                        ui.sending -> "Posting…"
                        ui.error != null -> "Retry"
                        else -> "Post"
                    },
                    fontWeight = FontWeight.Bold,
                )
            }
            if (ui.optional) {
                TextButton(onClick = onDismiss, enabled = !ui.sending, modifier = Modifier.fillMaxWidth()) {
                    Text("Not now")
                }
            }
        }
    }
}
