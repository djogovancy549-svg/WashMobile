package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AttendanceLog
import com.example.data.model.AttendanceRecordType

private enum class HistoryFilter(
    val label: String,
    val icon: ImageVector,
    val accentColor: Color
) {
    ALL("Semua", Icons.Rounded.Apps, Color(0xFF3B82F6)),
    HADIR("Absen Awal", Icons.Rounded.CheckCircle, Color(0xFF10B981)),
    IJIN("Ijin / Sakit", Icons.Rounded.EventBusy, Color(0xFFF59E0B)),
    TRACKING("Tracking GPS", Icons.Rounded.MyLocation, Color(0xFF8B5CF6))
}

@Composable
fun HistoryScreen(
    logs: List<AttendanceLog>,
    isBusy: Boolean,
    onRefreshSheets: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedFilter by remember { mutableStateOf(HistoryFilter.ALL) }
    val royalBlueColor = Color(0xFF3B82F6)
    val emeraldColor = Color(0xFF10B981)
    val amberColor = Color(0xFFF59E0B)
    val violetColor = Color(0xFF8B5CF6)
    val tealColor = Color(0xFF14B8A6)

    val filteredLogs = remember(logs, selectedFilter) {
        when (selectedFilter) {
            HistoryFilter.ALL -> logs
            HistoryFilter.HADIR -> logs.filter { it.resolvedType() == AttendanceRecordType.HADIR }
            HistoryFilter.IJIN -> logs.filter { it.resolvedType() == AttendanceRecordType.IJIN_SAKIT }
            HistoryFilter.TRACKING -> logs.filter { it.resolvedType() == AttendanceRecordType.TRACKING }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Riwayat Pribadi Saya",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Hanya menampilkan catatan absen, ijin/sakit, dan GPS milik Anda",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = royalBlueColor.copy(alpha = 0.14f)
                ) {
                    IconButton(
                        onClick = onRefreshSheets,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("history_sync_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = "Sinkronkan Google Sheet",
                            tint = royalBlueColor
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HistoryFilter.entries.forEach { filter ->
                    val isSelected = selectedFilter == filter
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedFilter = filter },
                        leadingIcon = {
                            Icon(
                                imageVector = filter.icon,
                                contentDescription = null,
                                tint = filter.accentColor,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = {
                            Text(
                                text = filter.label,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = filter.accentColor.copy(alpha = 0.18f),
                            selectedLabelColor = filter.accentColor,
                            selectedLeadingIconColor = filter.accentColor
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            selectedBorderColor = filter.accentColor.copy(alpha = 0.6f)
                        ),
                        modifier = Modifier.testTag("history_filter_${filter.name.lowercase()}")
                    )
                }
            }

            if (filteredLogs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Belum ada catatan pada filter ini.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredLogs, key = { "${it.logId}_${it.dateKey}_${it.timeText}" }) { item ->
                        val type = item.resolvedType()
                        val icon = when (type) {
                            AttendanceRecordType.HADIR -> Icons.Rounded.CheckCircle
                            AttendanceRecordType.IJIN_SAKIT -> Icons.Rounded.EventBusy
                            AttendanceRecordType.TRACKING -> Icons.Rounded.MyLocation
                        }
                        val tint = when (type) {
                            AttendanceRecordType.HADIR -> emeraldColor
                            AttendanceRecordType.IJIN_SAKIT -> amberColor
                            AttendanceRecordType.TRACKING -> violetColor
                        }
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, tint.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = tint.copy(alpha = 0.16f),
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = type.label,
                                            tint = tint
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${type.label} • ${item.officerName}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = item.timeText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tint,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = "${item.targetLocation} • ${item.dateKey}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (item.note.isNotBlank()) {
                                        Text(
                                            text = item.note,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (item.syncedToSheet) Icons.Rounded.CloudDone else Icons.Rounded.CloudQueue,
                                            contentDescription = null,
                                            tint = if (item.syncedToSheet) tealColor else amberColor,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = if (item.syncedToSheet) "Terkirim ke Google Sheet" else "Tersimpan di perangkat",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (item.syncedToSheet) tealColor else amberColor,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(24.dp)) }
                }
            }
        }
    }
}
