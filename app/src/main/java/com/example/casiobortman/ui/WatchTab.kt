package com.example.casiobortman.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.casiobortman.ble.ConnectionPhase
import com.example.casiobortman.ble.WatchConnectionSnapshot
import com.example.casiobortman.ble.WatchDeviceSummary
import com.example.casiobortman.protocol.WatchAlarm
import com.example.casiobortman.ui.theme.EnmaRemViolet
import com.example.casiobortman.ui.theme.IvoryTextPrimary
import com.example.casiobortman.ui.theme.IvoryTextSecondary
import com.example.casiobortman.ui.theme.KatanaGold
import com.example.casiobortman.ui.theme.KatanaGoldBorder
import com.example.casiobortman.ui.theme.TrackDarkMuted
import com.example.casiobortman.ui.theme.ZoroEmerald
import com.example.casiobortman.ui.theme.ZoroEmeraldContainer
import com.example.casiobortman.ui.theme.ZoroFrostedSurfaceInner

@Composable
fun WatchTab(
    uiState: CasioUiState,
    connection: WatchConnectionSnapshot,
    bondedDevices: List<WatchDeviceSummary>,
    controlsEnabled: Boolean,
    isConnected: Boolean,
    bottomContentPadding: Dp,
    onRefreshBonded: () -> Unit,
    onSelectWatch: (WatchDeviceSummary) -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onSyncTime: () -> Unit,
    onOpenPairing: () -> Unit,
    onReadAlarms: () -> Unit,
    onSaveAlarms: () -> Unit,
    onToggleAlarmEnabled: (WatchAlarm, Boolean) -> Unit,
    onToggleAlarmOneTime: (WatchAlarm, Boolean) -> Unit,
    onEditAlarmTime: (WatchAlarm) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = bottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        WatchConnectionCard(
            connection = connection,
            selectedWatch = uiState.selectedWatch,
            bondedDevices = bondedDevices,
            controlsEnabled = controlsEnabled,
            isConnected = isConnected,
            onRefreshBonded = onRefreshBonded,
            onSelectWatch = onSelectWatch,
            onConnect = onConnect,
            onDisconnect = onDisconnect,
            onSyncTime = onSyncTime,
            onOpenPairing = onOpenPairing
        )

        WatchAlarmsCard(
            alarms = uiState.alarms,
            loadedFromWatch = uiState.alarmsLoadedFromWatch,
            canCommunicate = controlsEnabled && isConnected,
            onReadAlarms = onReadAlarms,
            onSaveAlarms = onSaveAlarms,
            onToggleEnabled = onToggleAlarmEnabled,
            onToggleOneTime = onToggleAlarmOneTime,
            onEditTime = onEditAlarmTime
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WatchConnectionCard(
    connection: WatchConnectionSnapshot,
    selectedWatch: WatchDeviceSummary?,
    bondedDevices: List<WatchDeviceSummary>,
    controlsEnabled: Boolean,
    isConnected: Boolean,
    onRefreshBonded: () -> Unit,
    onSelectWatch: (WatchDeviceSummary) -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onSyncTime: () -> Unit,
    onOpenPairing: () -> Unit
) {
    val lang = LocalAppLanguage.current
    ZoroGlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = tr("Connection, Pairing & Time", "Связь, Пейринг и Время"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = IvoryTextPrimary
                )
                WatchStatusPill(phase = connection.phase)
            }

            Text(
                text = localizeBleStatusText(connection.statusMessage, lang),
                style = MaterialTheme.typography.bodySmall,
                color = IvoryTextSecondary
            )

            ZoroInnerPanel(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = selectedWatch?.name ?: tr("No watch selected", "Часы не выбраны"),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = IvoryTextPrimary
                    )
                    Text(
                        text = selectedWatch?.address
                            ?: tr(
                                "Tap \"Pair / Re-pair\" or choose a bonded device",
                                "Нажмите «Спарить / Рипейр» или выберите из спаренных"
                            ),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = IvoryTextSecondary
                    )
                    if (isConnected) {
                        val batteryLabel = tr("Battery", "Батарея")
                        val details = buildList {
                            add("MTU: ${connection.negotiatedMtu}")
                            connection.watchCondition?.let { cond ->
                                if (cond.batteryLevel >= 0) add("$batteryLabel: ${cond.batteryLevel}")
                                add("T: ${cond.temperatureCelsius}°C")
                            }
                            connection.moduleIdHex?.takeIf { it.isNotBlank() }?.let {
                                add("Mod: ${it.take(8)}")
                            }
                        }.joinToString(" • ")
                        Text(
                            text = details,
                            style = MaterialTheme.typography.labelSmall,
                            color = ZoroEmerald,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (bondedDevices.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = tr("Bonded devices", "Спаренные устройства"),
                        style = MaterialTheme.typography.labelMedium,
                        color = IvoryTextSecondary
                    )
                    TextButton(onClick = onRefreshBonded, enabled = controlsEnabled) {
                        Text(tr("Refresh", "Обновить"), color = KatanaGold)
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    bondedDevices.forEach { device ->
                        val isSelected = selectedWatch?.address.equals(device.address, ignoreCase = true)
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectWatch(device) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ZoroEmeraldContainer,
                                selectedLabelColor = ZoroEmerald,
                                containerColor = ZoroFrostedSurfaceInner,
                                labelColor = IvoryTextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = KatanaGoldBorder,
                                selectedBorderColor = ZoroEmerald
                            ),
                            label = {
                                Text(
                                    text = "${device.name} (${device.address.takeLast(5)})",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onConnect,
                    enabled = controlsEnabled && !isConnected && selectedWatch != null
                ) {
                    Text(tr("Connect", "Подключить"))
                }
                OutlinedButton(
                    onClick = onDisconnect,
                    enabled = isConnected || connection.phase == ConnectionPhase.CONNECTING || connection.phase == ConnectionPhase.PAIRING,
                    border = BorderStroke(1.dp, KatanaGoldBorder)
                ) {
                    Text(tr("Disconnect", "Отключить"))
                }
                FilledTonalButton(
                    onClick = onSyncTime,
                    enabled = controlsEnabled && isConnected
                ) {
                    Text(tr("Sync Time", "Синхр. время"))
                }
                OutlinedButton(
                    onClick = onOpenPairing,
                    enabled = controlsEnabled,
                    border = BorderStroke(1.dp, KatanaGold.copy(alpha = 0.55f))
                ) {
                    Text(tr("Pair / Re-pair", "Спарить / Рипейр"), color = KatanaGold)
                }
            }
        }
    }
}

@Composable
private fun WatchStatusPill(phase: ConnectionPhase) {
    val (label, color) = when (phase) {
        ConnectionPhase.CONNECTED -> tr("Online", "В сети") to ZoroEmerald
        ConnectionPhase.CONNECTING -> tr("Connecting", "Подключение") to KatanaGold
        ConnectionPhase.PAIRING -> tr("Pairing", "Пейринг") to EnmaRemViolet
        ConnectionPhase.DISCONNECTED -> tr("Disconnected", "Отключено") to IvoryTextSecondary
    }
    Surface(
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun WatchAlarmsCard(
    alarms: List<WatchAlarm>,
    loadedFromWatch: Boolean,
    canCommunicate: Boolean,
    onReadAlarms: () -> Unit,
    onSaveAlarms: () -> Unit,
    onToggleEnabled: (WatchAlarm, Boolean) -> Unit,
    onToggleOneTime: (WatchAlarm, Boolean) -> Unit,
    onEditTime: (WatchAlarm) -> Unit
) {
    ZoroGlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("Alarms (1–5)", "Будильники (1–5)"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = IvoryTextPrimary
                    )
                    Text(
                        text = if (loadedFromWatch) {
                            tr("Loaded from watch (0x15 + 0x16)", "Загружено с часов (0x15 + 0x16)")
                        } else {
                            tr("Tap \"Read\" before editing", "Нажмите «Прочитать» перед правкой")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = IvoryTextSecondary
                    )
                }
                OutlinedButton(
                    onClick = onReadAlarms,
                    enabled = canCommunicate,
                    border = BorderStroke(1.dp, KatanaGoldBorder)
                ) {
                    Text(tr("Read", "Прочитать"))
                }
            }

            HorizontalDivider(color = TrackDarkMuted)

            alarms.forEachIndexed { idx, alarm ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "#${alarm.index}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = KatanaGold,
                        modifier = Modifier.width(28.dp)
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ZoroFrostedSurfaceInner,
                        border = BorderStroke(1.dp, KatanaGoldBorder),
                        modifier = Modifier.clickable { onEditTime(alarm) }
                    ) {
                        Text(
                            text = alarm.formattedTime(),
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = IvoryTextPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    FilterChip(
                        selected = alarm.oneTime,
                        onClick = { onToggleOneTime(alarm, !alarm.oneTime) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = KatanaGold.copy(alpha = 0.22f),
                            selectedLabelColor = KatanaGold,
                            containerColor = ZoroFrostedSurfaceInner,
                            labelColor = IvoryTextSecondary
                        ),
                        label = {
                            Text(
                                if (alarm.oneTime) tr("One-time", "Разовый") else tr("Daily", "Ежедневно")
                            )
                        }
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Switch(
                        checked = alarm.enabled,
                        onCheckedChange = { onToggleEnabled(alarm, it) }
                    )
                }
                if (idx < alarms.lastIndex) {
                    HorizontalDivider(color = TrackDarkMuted.copy(alpha = 0.65f))
                }
            }

            Button(
                onClick = onSaveAlarms,
                enabled = canCommunicate,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(tr("Save alarms to watch", "Сохранить будильники в часы"))
            }
        }
    }
}
