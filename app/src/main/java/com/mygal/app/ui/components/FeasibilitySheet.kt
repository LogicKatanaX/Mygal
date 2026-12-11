package com.mygal.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mygal.app.R
import com.mygal.app.model.ExportMode
import com.mygal.app.model.FeasibilityReport
import com.mygal.app.model.FeasibilityStatus

@Composable
fun FeasibilityPill(
    report: FeasibilityReport?,
    exportMode: ExportMode,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = if (report == null) {
        "Feasibility"
    } else {
        val est = FormatUtils.formatBytes(report.estimatedOutputBytes)
        val tag = when (report.status) {
            FeasibilityStatus.BLOCKED -> "Blocked"
            FeasibilityStatus.LOW_STORAGE -> "Low Space"
            FeasibilityStatus.REENCODE_REQUIRED -> if (exportMode == ExportMode.LIGHT) "Light" else "Re-encode"
            FeasibilityStatus.FEASIBLE -> if (report.canFastLosslessTrim) "Fast · $est" else "${exportMode.label} · $est"
        }
        tag
    }

    val containerColor = when (report?.status) {
        FeasibilityStatus.BLOCKED -> MaterialTheme.colorScheme.errorContainer
        FeasibilityStatus.LOW_STORAGE -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.secondaryContainer
    }

    AssistChip(
        onClick = onClick,
        modifier = modifier,
        label = { Text(text = label, maxLines = 1) },
        leadingIcon = {
            Icon(
                painter = painterResource(R.drawable.ic_info),
                contentDescription = "Feasibility",
                modifier = Modifier.size(16.dp)
            )
        },
        colors = AssistChipDefaults.assistChipColors(containerColor = containerColor)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeasibilitySheet(
    report: FeasibilityReport?,
    exportMode: ExportMode,
    onSelectMode: (ExportMode) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Text(
                text = "Export Feasibility & Size",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(12.dp))

            if (report != null) {
                val statusLabel = when (report.status) {
                    FeasibilityStatus.FEASIBLE -> "Feasible"
                    FeasibilityStatus.LOW_STORAGE -> "Tight Storage"
                    FeasibilityStatus.REENCODE_REQUIRED -> "Re-encode Required"
                    FeasibilityStatus.BLOCKED -> "Not Feasible"
                }
                val statusColor = when (report.status) {
                    FeasibilityStatus.BLOCKED -> MaterialTheme.colorScheme.error
                    FeasibilityStatus.LOW_STORAGE -> MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.primary
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Status", style = MaterialTheme.typography.bodyMedium)
                            Text(statusLabel, fontWeight = FontWeight.Bold, color = statusColor)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Estimated Output", style = MaterialTheme.typography.bodyMedium)
                            Text(FormatUtils.formatBytes(report.estimatedOutputBytes), fontWeight = FontWeight.Medium)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Free Storage", style = MaterialTheme.typography.bodyMedium)
                            Text(FormatUtils.formatBytes(report.availableStorageBytes), fontWeight = FontWeight.Medium)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Resolution", style = MaterialTheme.typography.bodyMedium)
                            Text(report.resolutionSummary, fontWeight = FontWeight.Medium)
                        }
                        Text(
                            text = report.codecSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (report.warnings.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    report.warnings.forEach { warn ->
                        Text(
                            text = "• $warn",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider()
            Spacer(Modifier.height(10.dp))

            Text(
                text = "Output Profile",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))

            ExportMode.entries.forEach { mode ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectMode(mode) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = exportMode == mode,
                        onClick = { onSelectMode(mode) }
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(mode.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(
                            mode.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}
