package com.drdisagree.teledrive.presentation.remote.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.RemoteDownloadRun
import com.drdisagree.teledrive.domain.model.RemoteRunStatus
import com.drdisagree.teledrive.presentation.components.IconTooltip
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.remote_open_logs
import com.drdisagree.teledrive.resources.remote_run_cancel
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun RemoteRunCard(
    run: RemoteDownloadRun,
    cancelling: Boolean,
    onCancel: () -> Unit,
    onOpenLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (statusLabel, statusIcon, statusTint, badgeContainer) = when (run.status) {
        RemoteRunStatus.QUEUED -> StatusStyle(
            "Queued",
            Icons.Filled.Schedule,
            MaterialTheme.colorScheme.onSecondaryContainer,
            MaterialTheme.colorScheme.secondaryContainer
        )
        RemoteRunStatus.IN_PROGRESS -> StatusStyle(
            "Running",
            Icons.Filled.HourglassTop,
            MaterialTheme.colorScheme.onPrimaryContainer,
            MaterialTheme.colorScheme.primaryContainer
        )
        RemoteRunStatus.COMPLETED -> StatusStyle(
            "Completed",
            Icons.Filled.CheckCircle,
            MaterialTheme.colorScheme.onSecondaryContainer,
            MaterialTheme.colorScheme.secondaryContainer
        )
        RemoteRunStatus.FAILED -> StatusStyle(
            run.conclusion?.replace('_', ' ')?.replaceFirstChar(Char::uppercase) ?: "Failed",
            Icons.Filled.ErrorOutline,
            MaterialTheme.colorScheme.onErrorContainer,
            MaterialTheme.colorScheme.errorContainer
        )
        RemoteRunStatus.CANCELLED -> StatusStyle(
            "Cancelled",
            Icons.Filled.Cancel,
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.surfaceContainerHighest
        )
        RemoteRunStatus.UNKNOWN -> StatusStyle(
            "Unknown",
            Icons.Filled.Schedule,
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.surfaceContainerHighest
        )
    }

    ElevatedCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = run.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "#${run.runNumber} • ${formatIsoTimestamp(run.createdAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    color = badgeContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = statusIcon,
                            contentDescription = null,
                            tint = statusTint,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusTint
                        )
                    }
                }
            }

            if (run.isActive) {
                val fraction = run.progressFraction
                if (fraction != null) {
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                val stepLabel = buildString {
                    if (!run.currentStep.isNullOrBlank()) append(run.currentStep)
                    if (run.totalSteps > 0) {
                        if (isNotEmpty()) append(" • ")
                        append("Step ${minOf(run.completedSteps + 1, run.totalSteps)}/${run.totalSteps}")
                    }
                }
                if (stepLabel.isNotEmpty()) {
                    Text(
                        text = stepLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (run.isActive) {
                    IconTooltip(label = stringResource(Res.string.remote_run_cancel)) {
                        IconButton(onClick = onCancel, enabled = !cancelling) {
                            if (cancelling) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.StopCircle,
                                    contentDescription = stringResource(Res.string.remote_run_cancel),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
                if (run.htmlUrl.isNotBlank()) {
                    IconTooltip(label = stringResource(Res.string.remote_open_logs)) {
                        IconButton(onClick = onOpenLogs) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = stringResource(Res.string.remote_open_logs)
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class StatusStyle(
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val tint: androidx.compose.ui.graphics.Color,
    val container: androidx.compose.ui.graphics.Color
)

private fun formatIsoTimestamp(iso: String): String =
    iso.replace('T', ' ').removeSuffix("Z").take(16)
