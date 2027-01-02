package com.guildgain.app.ui.components

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import com.guildgain.app.core.prefs.UnitSystem
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withTimeoutOrNull

private const val UndoShownMs = 8_000L

/** A log just saved, which can still be taken back. */
data class LoggedEntry(val activityId: String, val message: String, val competitionId: String? = null)

fun loggedMetric(value: Double?, metricType: String, unitLabel: String?): String =
    if (value == null) "Progress logged" else "Logged ${formatMetricValue(value, metricType, unitLabel)}"

fun loggedStrength(
    exerciseName: String,
    sets: Int,
    reps: Int,
    weightKg: Double,
    unitSystem: UnitSystem = UnitSystem.METRIC,
): String = "Logged $exerciseName, $sets \u00d7 $reps at ${formatMetricValue(weightKg, "VOLUME_KG", unitSystem = unitSystem)}"

/**
 * Offers Undo for the log just saved. [held] keeps it back while a dialog covers the screen,
 * so the time to react only starts once it can be seen.
 */
@Composable
fun UndoLogSnackbarEffect(
    entry: LoggedEntry?,
    snackbarHostState: SnackbarHostState,
    onUndo: (LoggedEntry) -> Unit,
    onConsumed: () -> Unit,
    held: Boolean = false,
) {
    val latest by rememberUpdatedState(entry.takeUnless { held })
    val undo by rememberUpdatedState(onUndo)
    val consume by rememberUpdatedState(onConsumed)
    LaunchedEffect(snackbarHostState) {
        snapshotFlow { latest }.collectLatest { current ->
            if (current == null) return@collectLatest
            val result = withTimeoutOrNull(UndoShownMs) {
                snackbarHostState.showSnackbar(
                    message = current.message,
                    actionLabel = "Undo",
                    withDismissAction = true,
                    duration = SnackbarDuration.Indefinite,
                )
            }
            consume()
            if (result == SnackbarResult.ActionPerformed) undo(current)
        }
    }
}
