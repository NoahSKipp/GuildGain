package com.guildgain.app.ui.components

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    LaunchedEffect(message) {
        val current = message ?: return@LaunchedEffect
        onConsumed()
        snackbarHostState.currentSnackbarData?.dismiss()
        val dismissJob = launch {
            delay(autoDismissMs)
            snackbarHostState.currentSnackbarData?.dismiss()
        }
        try {
            snackbarHostState.showSnackbar(
                message = current,
                duration = SnackbarDuration.Short,
                withDismissAction = true,
            )
        } finally {
            dismissJob.cancel()
        }
    }
}
