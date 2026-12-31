package com.guildgain.app.ui.components

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Displays a transient snackbar that clears its backing state immediately and enforces
 * a hard auto-dismiss timeout so accessibility services or re-entering screens never pin
 * messages like "Created <Guild>!" indefinitely.
 */
@Composable
fun TransientSnackbarEffect(
    message: String?,
    snackbarHostState: SnackbarHostState,
    onConsumed: () -> Unit,
    autoDismissMs: Long = 3_000L,
) {
    val latest by rememberUpdatedState(message)
    val consume by rememberUpdatedState(onConsumed)
    // Keyed on the host, not the message: clearing the message must not cancel the snackbar showing it.
    LaunchedEffect(snackbarHostState) {
        snapshotFlow { latest }.filterNotNull().collectLatest { current ->
            consume()
            withTimeoutOrNull(autoDismissMs) {
                snackbarHostState.showSnackbar(
                    message = current,
                    duration = SnackbarDuration.Indefinite,
                    withDismissAction = true,
                )
            }
        }
    }
}
