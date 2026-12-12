package com.example.casiobortman.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.casiobortman.ble.BleLogDirection
import com.example.casiobortman.ble.BleLogEntry
import com.example.casiobortman.ble.LifelogDumpSummary
import com.example.casiobortman.ble.LifelogTransferState
import com.example.casiobortman.protocol.DecodedLifelogDump
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LogsAndDumpsTab(
    transferState: LifelogTransferState,
    savedDumps: List<LifelogDumpSummary>,
    inspectedDumps: Map<String, DecodedLifelogDump>,
    logs: List<BleLogEntry>,
    canDownloadLifelog: Boolean,
    onDownloadLifelog: () -> Unit,
    onInspectDump: (String) -> Unit,
    onOpenInDashboard: (String) -> Unit,
    onClearLogs: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DumpsInspectorCard(
            transferState = transferState,
            savedDumps = savedDumps,
            inspectedDumps = inspectedDumps,
            canDownloadLifelog = canDownloadLifelog,
            onDownloadLifelog = onDownloadLifelog,
            onInspectDump = onInspectDump,
            onOpenInDashboard = onOpenInDashboard
        )

        LiveBleLogCard(
            logs = logs,
            onClear = onClearLogs
        )

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun DumpsInspectorCard(
    transferState: LifelogTransferState,
    savedDumps: List<LifelogDumpSummary>,
    inspectedDumps: Map<String, DecodedLifelogDump>,
    canDownloadLifelog: Boolean,
    onDownloadLifelog: () -> Unit,
    onInspectDump: (String) -> Unit,
    onOpenInDashboard: (String) -> Unit
) {
    val timeFmt = remember { SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault()) }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Сырые дампы Lifelog (.bin / CONVOY)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = transferState.statusText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (transferState.isRunning || transferState.progressPercent > 0) {
                LinearProgressIndicator(
                    progress = { (transferState.progressPercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Прогресс: ${transferState.progressPercent}% (${transferState.receivedBytes} Б)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Button(
                onClick = onDownloadLifelog,
                enabled = canDownloadLifelog,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (transferState.isRunning) "Идёт выгрузка..." else "Скачать новый дамп с часов")
            }

            if (savedDumps.isEmpty()) {
                Text(
                    text = "Папка filesDir/lifelog_dumps пока пуста.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                HorizontalDivider()
                savedDumps.forEach { dump ->
                    var expanded by remember(dump.fileName) { mutableStateOf(false) }
                    val decoded = inspectedDumps[dump.fileName]

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                expanded = !expanded
                                if (expanded) onInspectDump(dump.fileName)
                            }
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "${if (expanded) "▼" else "▶"} ${dump.fileName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${dump.sizeBytes} Б",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = timeFmt.format(Date(dump.timestampMillis)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (dump.previewHex.isNotEmpty()) {
                                Text(
                                    text = "HEX: ${dump.previewHex}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            AnimatedVisibility(visible = expanded) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(top = 6.dp)
                                ) {
                                    HorizontalDivider()
                                    if (decoded == null) {
                                        Text(
                                            text = "Разбор секций...",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    } else {
                                        Text(
                                            text = "Заголовок: шаги=${decoded.headerSteps}, ккал=${decoded.headerCaloriesKcal}, секций=${decoded.sections.size}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        decoded.sections.forEach { sec ->
                                            Text(
                                                text = "• [0x${String.format(Locale.US, "%03x", sec.offset)}] ${sec.tagName} (${sec.totalLength} Б): ${sec.detail}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { onOpenInDashboard(dump.fileName) },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("Открыть в Дашборде")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveBleLogCard(
    logs: List<BleLogEntry>,
    onClear: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text(
                    text = "Живой BLE-лог (${logs.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (logs.isNotEmpty()) {
                    TextButton(onClick = onClear) {
                        Text("Очистить")
                    }
                }
            }

            if (logs.isEmpty()) {
                Text(
                    text = "Лог пока пуст — подключитесь к часам, чтобы видеть TX/RX hex-пакеты.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    reverseLayout = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 220.dp, max = 380.dp)
                        .background(Color(0xFF101318))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(logs.asReversed(), key = { it.id }) { entry ->
                        val dirColor = when (entry.direction) {
                            BleLogDirection.TX -> Color(0xFF64B5F6)
                            BleLogDirection.RX -> Color(0xFF81C784)
                            BleLogDirection.INFO -> Color(0xFFE0E0E0)
                            BleLogDirection.WARN -> Color(0xFFFFB74D)
                            BleLogDirection.ERROR -> Color(0xFFE57373)
                        }
                        Column {
                            Text(
                                text = "${entry.timestamp} [${entry.direction}/${entry.tag}] ${entry.summary}",
                                color = dirColor,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                lineHeight = 14.sp
                            )
                            if (entry.hexPayload.isNotEmpty()) {
                                Text(
                                    text = "  ${entry.hexPayload}",
                                    color = Color(0xFFB0BEC5),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    lineHeight = 13.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
