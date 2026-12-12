package com.example.casiobortman.ui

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.casiobortman.ble.ConnectionPhase
import com.example.casiobortman.ble.WatchConnectionSnapshot
import com.example.casiobortman.ble.WatchDeviceSummary
import com.example.casiobortman.protocol.NotificationManagerStatus
import com.example.casiobortman.protocol.NotificationTurningSetting
import com.example.casiobortman.protocol.WatchAlarm

@Composable
fun WatchControlTab(
    uiState: CasioUiState,
    connection: WatchConnectionSnapshot,
    bondedDevices: List<WatchDeviceSummary>,
    sentNotificationIds: List<Int>,
    notificationStatus: NotificationManagerStatus?,
    isAutoForwardingEnabled: Boolean,
    isListenerServiceBound: Boolean,
    activeForwardedCount: Int,
    lastForwardedSummary: String?,
    presets: List<QuickFormulaPreset>,
    controlsEnabled: Boolean,
    isConnected: Boolean,
    onRefreshBonded: () -> Unit,
    onSelectWatch: (WatchDeviceSummary) -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onSyncTime: () -> Unit,
    onOpenPairing: () -> Unit,
    onOpenNotificationAccessSettings: () -> Unit,
    onToggleAutoForwarding: (Boolean) -> Unit,
    onSourceChange: (String) -> Unit,
    onTitleChange: (String) -> Unit,
    onMessageChange: (String) -> Unit,
    onToggleReplacePrevious: (Boolean) -> Unit,
    onSelectPreset: (QuickFormulaPreset) -> Unit,
    onRefreshNotificationStatus: () -> Unit,
    onSendNotification: () -> Unit,
    onClearSentNotifications: () -> Unit,
    onReadAlarms: () -> Unit,
    onSaveAlarms: () -> Unit,
    onToggleAlarmEnabled: (WatchAlarm, Boolean) -> Unit,
    onToggleAlarmOneTime: (WatchAlarm, Boolean) -> Unit,
    onEditAlarmTime: (WatchAlarm) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ConnectionAndPairingCard(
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

        AutoForwardingCard(
            isAccessGranted = uiState.isNotificationAccessGranted,
            isOfficialCasioListenerActive = uiState.isOfficialCasioListenerActive,
            isServiceBound = isListenerServiceBound,
            isEnabled = isAutoForwardingEnabled,
            activeForwardedCount = activeForwardedCount,
            lastForwardedSummary = lastForwardedSummary,
            onOpenSettings = onOpenNotificationAccessSettings,
            onToggleEnabled = onToggleAutoForwarding
        )

        PagerCard(
            source = uiState.notificationSource,
            title = uiState.notificationTitle,
            message = uiState.notificationMessage,
            replacePrevious = uiState.replacePreviousNotification,
            sentNotificationIds = sentNotificationIds,
            notificationStatus = notificationStatus,
            presets = presets,
            canSend = controlsEnabled && isConnected,
            onSourceChange = onSourceChange,
            onTitleChange = onTitleChange,
            onMessageChange = onMessageChange,
            onToggleReplacePrevious = onToggleReplacePrevious,
            onSelectPreset = onSelectPreset,
            onRefreshStatus = onRefreshNotificationStatus,
            onSend = onSendNotification,
            onClearSent = onClearSentNotifications
        )

        AlarmsCard(
            alarms = uiState.alarms,
            loadedFromWatch = uiState.alarmsLoadedFromWatch,
            canCommunicate = controlsEnabled && isConnected,
            onReadAlarms = onReadAlarms,
            onSaveAlarms = onSaveAlarms,
            onToggleEnabled = onToggleAlarmEnabled,
            onToggleOneTime = onToggleAlarmOneTime,
            onEditTime = onEditAlarmTime
        )

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConnectionAndPairingCard(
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
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Связь и Пейринг",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                StatusPill(phase = connection.phase)
            }

            Text(
                text = connection.statusMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = selectedWatch?.name ?: "Часы не выбраны",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = selectedWatch?.address ?: "Нажмите «Спарить / Рипейр» или выберите из спаренных",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isConnected) {
                        val details = buildList {
                            add("MTU: ${connection.negotiatedMtu}")
                            connection.watchCondition?.let { cond ->
                                if (cond.batteryLevel >= 0) add("Батарея: ${cond.batteryLevel}")
                                add("T: ${cond.temperatureCelsius}°C")
                            }
                            connection.moduleIdHex?.takeIf { it.isNotBlank() }?.let {
                                add("Mod: ${it.take(8)}")
                            }
                        }.joinToString(" • ")
                        Text(
                            text = details,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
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
                        text = "Спаренные устройства",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = onRefreshBonded, enabled = controlsEnabled) {
                        Text("Обновить")
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    bondedDevices.forEach { device ->
                        FilterChip(
                            selected = selectedWatch?.address.equals(device.address, ignoreCase = true),
                            onClick = { onSelectWatch(device) },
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
                    Text("Подключить")
                }
                OutlinedButton(
                    onClick = onDisconnect,
                    enabled = isConnected || connection.phase == ConnectionPhase.CONNECTING || connection.phase == ConnectionPhase.PAIRING
                ) {
                    Text("Отключить")
                }
                FilledTonalButton(
                    onClick = onSyncTime,
                    enabled = controlsEnabled && isConnected
                ) {
                    Text("Синхр. время")
                }
                OutlinedButton(
                    onClick = onOpenPairing,
                    enabled = controlsEnabled
                ) {
                    Text("Спарить / Рипейр")
                }
            }
        }
    }
}

@Composable
private fun StatusPill(phase: ConnectionPhase) {
    val (label, color) = when (phase) {
        ConnectionPhase.CONNECTED -> "В сети" to Color(0xFF2E7D32)
        ConnectionPhase.CONNECTING -> "Подключение" to Color(0xFFED6C02)
        ConnectionPhase.PAIRING -> "Пейринг" to Color(0xFF1565C0)
        ConnectionPhase.DISCONNECTED -> "Отключено" to Color(0xFF757575)
    }
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(999.dp)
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
private fun AutoForwardingCard(
    isAccessGranted: Boolean,
    isOfficialCasioListenerActive: Boolean,
    isServiceBound: Boolean,
    isEnabled: Boolean,
    activeForwardedCount: Int,
    lastForwardedSummary: String?,
    onOpenSettings: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Уведомления с телефона на часы",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            val accessColor = if (isAccessGranted) Color(0xFF2E7D32) else Color(0xFFC62828)
            val accessLabel = when {
                isAccessGranted && isServiceBound -> "Доступ выдан • Сервис активен"
                isAccessGranted -> "Доступ выдан"
                else -> "Нужно выдать доступ в настройках Android"
            }

            Surface(
                color = accessColor.copy(alpha = 0.12f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(accessColor)
                        )
                        Text(
                            text = accessLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = accessColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = if (isOfficialCasioListenerActive) {
                            "Обнаружен включённый доступ у старого CASIO WATCHES — отключите его в настройках доступа к уведомлениям, чтобы пуши не приходили дважды!"
                        } else {
                            "Совет: отключите доступ к уведомлениям у старого CASIO WATCHES, чтобы пуши не дублировались на часах."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isOfficialCasioListenerActive) {
                            Color(0xFFC62828)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            FilledTonalButton(
                onClick = onOpenSettings,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Открыть настройки доступа к уведомлениям")
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Пересылать уведомления телефона на часы",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Шлёт все обычные уведомления (без постоянных сервисов и пустых групп) и стирает их на часах (event=2) после смахивания",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = isEnabled,
                    onCheckedChange = onToggleEnabled
                )
            }

            if (lastForwardedSummary != null || activeForwardedCount > 0) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Активно на часах из шторки: $activeForwardedCount",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        lastForwardedSummary?.let { last ->
                            Text(
                                text = "Последний пуш: $last",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PagerCard(
    source: String,
    title: String,
    message: String,
    replacePrevious: Boolean,
    sentNotificationIds: List<Int>,
    notificationStatus: NotificationManagerStatus?,
    presets: List<QuickFormulaPreset>,
    canSend: Boolean,
    onSourceChange: (String) -> Unit,
    onTitleChange: (String) -> Unit,
    onMessageChange: (String) -> Unit,
    onToggleReplacePrevious: (Boolean) -> Unit,
    onSelectPreset: (QuickFormulaPreset) -> Unit,
    onRefreshStatus: () -> Unit,
    onSend: () -> Unit,
    onClearSent: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Пейджер",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Прямая отправка любого сообщения или карточки на экран часов",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Watch notification receiver status (0x3D)
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    val (statusLabel, statusColor) = when (notificationStatus?.turningSetting) {
                        NotificationTurningSetting.ENABLE -> "Приём уведомлений на часах: ВКЛ" to Color(0xFF2E7D32)
                        NotificationTurningSetting.DISABLE_DURING_ACTIVITY ->
                            "Уведомления: ВКЛ (пауза в тренировке)" to Color(0xFF2E7D32)
                        NotificationTurningSetting.OFF ->
                            "Уведомления на часах ВЫКЛ (включите в меню часов)" to Color(0xFFC62828)
                        null -> "Статус 0x3D не проверен" to MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = statusColor,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Отслежено карточек в памяти часов: ${sentNotificationIds.size} из 10 слотов",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = onRefreshStatus, enabled = canSend) {
                        Text("0x3D")
                    }
                }
            }

            OutlinedTextField(
                value = source,
                onValueChange = onSourceChange,
                label = { Text("Источник") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = title,
                onValueChange = onTitleChange,
                label = { Text("Заголовок") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = message,
                onValueChange = onMessageChange,
                label = { Text("Текст") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = "Быстрые формулы в 1 тап:",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                presets.forEach { preset ->
                    AssistChip(
                        onClick = { onSelectPreset(preset) },
                        label = { Text(preset.chipLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Заменять предыдущую карточку",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Перед новой карточкой шлёт event=2 со старым ID, чтобы не забивать 10 слотов часов",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = replacePrevious,
                    onCheckedChange = onToggleReplacePrevious
                )
            }

            Button(
                onClick = onSend,
                enabled = canSend && (title.isNotBlank() || message.isNotBlank()),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Отправить на часы")
            }

            OutlinedButton(
                onClick = onClearSent,
                enabled = canSend && sentNotificationIds.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (sentNotificationIds.isEmpty()) {
                        "Очистить отправленные карточки с часов"
                    } else {
                        "Очистить отправленные карточки с часов (${sentNotificationIds.size})"
                    }
                )
            }
        }
    }
}

@Composable
private fun AlarmsCard(
    alarms: List<WatchAlarm>,
    loadedFromWatch: Boolean,
    canCommunicate: Boolean,
    onReadAlarms: () -> Unit,
    onSaveAlarms: () -> Unit,
    onToggleEnabled: (WatchAlarm, Boolean) -> Unit,
    onToggleOneTime: (WatchAlarm, Boolean) -> Unit,
    onEditTime: (WatchAlarm) -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Будильники (1–5)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (loadedFromWatch) "Загружено с часов (0x15 + 0x16)" else "Нажмите «Прочитать с часов» перед правкой",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(onClick = onReadAlarms, enabled = canCommunicate) {
                    Text("Прочитать с часов")
                }
            }

            HorizontalDivider()

            alarms.forEachIndexed { idx, alarm ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "#${alarm.index}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(28.dp)
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clickable { onEditTime(alarm) }
                    ) {
                        Text(
                            text = alarm.formattedTime(),
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    FilterChip(
                        selected = alarm.oneTime,
                        onClick = { onToggleOneTime(alarm, !alarm.oneTime) },
                        label = { Text(if (alarm.oneTime) "Разовый" else "Ежедневно") }
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Switch(
                        checked = alarm.enabled,
                        onCheckedChange = { onToggleEnabled(alarm, it) }
                    )
                }
                if (idx < alarms.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
            }

            Button(
                onClick = onSaveAlarms,
                enabled = canCommunicate,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Сохранить в часы")
            }
        }
    }
}
