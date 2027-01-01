package com.guildgain.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.guildgain.app.BuildConfig
import com.guildgain.app.core.theme.GuildGainNumericStyles
import com.guildgain.app.core.update.AppUpdateState
import com.guildgain.app.core.update.ReleaseUpdateInfo
import java.util.Locale

private fun formatMegabytes(bytes: Long): String =
    String.format(Locale.US, "%.1f MB", bytes.coerceAtLeast(0L) / (1024.0 * 1024.0))

@Composable
fun AppUpdateDialog(
    state: AppUpdateState,
    onDownload: (ReleaseUpdateInfo) -> Unit,
    onInstall: () -> Unit,
    onDismiss: () -> Unit,
) {
    when (state) {
        is AppUpdateState.Available -> {
            val info = state.info
            AlertDialog(
                onDismissRequest = onDismiss,
                title = {
                    Text(
                        text = "Update available",
                        fontWeight = FontWeight.Bold,
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE}) → ${info.tagName}" +
                                        (info.remoteBuildCode?.let { " (build $it)" } ?: ""),
                                    style = GuildGainNumericStyles.MetricSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (info.assetSizeBytes > 0L) {
                                        Text(
                                            text = formatMegabytes(info.assetSizeBytes),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    info.remoteCommitSha?.let { sha ->
                                        Text(
                                            text = "commit ${sha.take(7)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                        if (info.releaseNotes.isNotBlank()) {
                            Text(
                                text = info.releaseNotes
                                    .lineSequence()
                                    .map { it.trim() }
                                    .filter { it.isNotBlank() && !it.startsWith("#") && !it.startsWith(">") }
                                    // The dialog shows plain text, so drop the release page's Markdown marks.
                                    .map { it.replace("**", "").replace("`", "").replaceFirst(Regex("^[-*] "), "• ") }
                                    .take(4)
                                    .joinToString("\n"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 6,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            Text(
                                text = "A newer GuildGain APK is ready to download and verify via SHA-256.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { onDownload(info) },
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text("Download & install")
                    }
                },
                dismissButton = {
                    TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) {
                        Text("Later")
                    }
                },
            )
        }

        is AppUpdateState.Downloading -> {
            val progress = if (state.totalBytes > 0L) {
                (state.bytesDownloaded.toFloat() / state.totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            AlertDialog(
                onDismissRequest = { /* Keep visible while downloading */ },
                title = {
                    Text(
                        text = "Downloading ${state.info.tagName}",
                        fontWeight = FontWeight.Bold,
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (state.totalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                text = "${formatMegabytes(state.bytesDownloaded)} / ${formatMegabytes(state.totalBytes)} · ${(progress * 100).toInt()}%",
                                style = GuildGainNumericStyles.MetricSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(
                                text = formatMegabytes(state.bytesDownloaded),
                                style = GuildGainNumericStyles.MetricSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                confirmButton = {},
            )
        }

        is AppUpdateState.ReadyToInstall -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = {
                    Text(
                        text = if (state.needsInstallPermission) "Permission needed" else "Ready to install",
                        fontWeight = FontWeight.Bold,
                    )
                },
                text = {
                    Text(
                        text = if (state.needsInstallPermission) {
                            "Allow GuildGain to install unknown apps to finish installing ${state.info.tagName}."
                        } else {
                            "${state.info.tagName} has been downloaded and verified. Tap below to open the Android installer."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                confirmButton = {
                    Button(
                        onClick = onInstall,
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text(if (state.needsInstallPermission) "Allow & install" else "Install update")
                    }
                },
                dismissButton = {
                    TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) {
                        Text("Later")
                    }
                },
            )
        }

        is AppUpdateState.Error -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = {
                    Text(
                        text = "Update failed",
                        fontWeight = FontWeight.Bold,
                    )
                },
                text = {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                confirmButton = {
                    if (state.info != null) {
                        Button(
                            onClick = { onDownload(state.info) },
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Text("Retry")
                        }
                    } else {
                        TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) {
                            Text("OK")
                        }
                    }
                },
                dismissButton = {
                    if (state.info != null) {
                        TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) {
                            Text("Dismiss")
                        }
                    }
                },
            )
        }

        else -> Unit
    }
}
