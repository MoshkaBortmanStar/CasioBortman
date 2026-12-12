package com.example.casiobortman.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.casiobortman.protocol.NotificationManagerStatus
import com.example.casiobortman.protocol.NotificationTurningSetting
import com.example.casiobortman.ui.theme.CrimsonSashRed
import com.example.casiobortman.ui.theme.IvoryTextPrimary
import com.example.casiobortman.ui.theme.IvoryTextSecondary
import com.example.casiobortman.ui.theme.KatanaGold
import com.example.casiobortman.ui.theme.KatanaGoldBorder
import com.example.casiobortman.ui.theme.ZoroEmerald
import com.example.casiobortman.ui.theme.ZoroFrostedSurfaceInner

@Composable
fun PagerTab(
    uiState: CasioUiState,
    sentNotificationIds: List<Int>,
    notificationStatus: NotificationManagerStatus?,
    isAutoForwardingEnabled: Boolean,
    isListenerServiceBound: Boolean,
    activeForwardedCount: Int,
    lastForwardedSummary: String?,
    presets: List<QuickFormulaPreset>,
    canSend: Boolean,
    bottomContentPadding: Dp,
    onOpenNotificationAccessSettings: () -> Unit,
    onToggleAutoForwarding: (Boolean) -> Unit,
    onSourceChange: (String) -> Unit,
    onTitleChange: (String) -> Unit,
    onMessageChange: (String) -> Unit,
    onToggleReplacePrevious: (Boolean) -> Unit,
    onSelectPreset: (QuickFormulaPreset) -> Unit,
    onRefreshNotificationStatus: () -> Unit,
    onSendNotification: () -> Unit,
    onClearSentNotifications: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = bottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ManualPagerCard(
            source = uiState.notificationSource,
            title = uiState.notificationTitle,
            message = uiState.notificationMessage,
            replacePrevious = uiState.replacePreviousNotification,
            sentNotificationIds = sentNotificationIds,
            notificationStatus = notificationStatus,
            presets = presets,
            canSend = canSend,
            onSourceChange = onSourceChange,
            onTitleChange = onTitleChange,
            onMessageChange = onMessageChange,
            onToggleReplacePrevious = onToggleReplacePrevious,
            onSelectPreset = onSelectPreset,
            onRefreshStatus = onRefreshNotificationStatus,
            onSend = onSendNotification,
            onClearSent = onClearSentNotifications
        )

        PhoneNotificationAutoForwardingCard(
            isAccessGranted = uiState.isNotificationAccessGranted,
            isOfficialCasioListenerActive = uiState.isOfficialCasioListenerActive,
            isServiceBound = isListenerServiceBound,
            isEnabled = isAutoForwardingEnabled,
            activeForwardedCount = activeForwardedCount,
            lastForwardedSummary = lastForwardedSummary,
            onOpenSettings = onOpenNotificationAccessSettings,
            onToggleEnabled = onToggleAutoForwarding
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManualPagerCard(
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
    ZoroGlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = tr("Watch MIP Screen Pager", "Пейджер на MIP-экран часов"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = IvoryTextPrimary
                )
                Text(
                    text = tr(
                        "Send a card, note, or math formula directly to your DW-H5600",
                        "Прямая отправка карточки, заметки или математической формулы на DW-H5600"
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = IvoryTextSecondary
                )
            }

            ZoroInnerPanel(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    val (statusLabel, statusColor) = when (notificationStatus?.turningSetting) {
                        NotificationTurningSetting.ENABLE ->
                            tr("Watch notifications: ON", "Приём уведомлений на часах: ВКЛ") to ZoroEmerald
                        NotificationTurningSetting.DISABLE_DURING_ACTIVITY ->
                            tr(
                                "Notifications: ON (paused during workout)",
                                "Уведомления: ВКЛ (пауза в тренировке)"
                            ) to ZoroEmerald
                        NotificationTurningSetting.OFF ->
                            tr(
                                "Watch notifications OFF (enable in watch menu)",
                                "Уведомления на часах ВЫКЛ (включите в меню часов)"
                            ) to CrimsonSashRed
                        null ->
                            tr("0x3D status not checked", "Статус 0x3D не проверен") to IvoryTextSecondary
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = statusColor,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = tr(
                                "Tracked cards in watch memory: ${sentNotificationIds.size} of 10 slots",
                                "Отслежено карточек в памяти часов: ${sentNotificationIds.size} из 10 слотов"
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = IvoryTextSecondary
                        )
                    }
                    TextButton(onClick = onRefreshStatus, enabled = canSend) {
                        Text("0x3D", color = KatanaGold, fontWeight = FontWeight.Bold)
                    }
                }
            }

            OutlinedTextField(
                value = source,
                onValueChange = onSourceChange,
                label = { Text(tr("Source", "Источник")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = title,
                onValueChange = onTitleChange,
                label = { Text(tr("Title", "Заголовок")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = message,
                onValueChange = onMessageChange,
                label = { Text(tr("Text / formula", "Текст / формула")) },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = tr("Quick 1-tap formulas:", "Быстрые формулы в 1 тап:"),
                style = MaterialTheme.typography.labelMedium,
                color = IvoryTextSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                presets.forEach { preset ->
                    AssistChip(
                        onClick = { onSelectPreset(preset) },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = ZoroFrostedSurfaceInner,
                            labelColor = KatanaGold
                        ),
                        border = BorderStroke(1.dp, KatanaGoldBorder),
                        label = {
                            Text(
                                text = preset.chipLabel,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("Replace previous card", "Заменять предыдущую карточку"),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = IvoryTextPrimary
                    )
                    Text(
                        text = tr(
                            "Sends event=2 for the previous ID before each new card to keep the 10 watch slots clean",
                            "Перед новой карточкой шлёт event=2 со старым ID, чтобы не забивать 10 слотов часов"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = IvoryTextSecondary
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
                Text(tr("Send card to watch", "Отправить карточку на часы"))
            }

            OutlinedButton(
                onClick = onClearSent,
                enabled = canSend && sentNotificationIds.isNotEmpty(),
                border = BorderStroke(1.dp, KatanaGoldBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (sentNotificationIds.isEmpty()) {
                        tr("Clear sent cards (event=2)", "Очистить отправленные карточки (event=2)")
                    } else {
                        tr(
                            "Clear sent cards (${sentNotificationIds.size})",
                            "Очистить отправленные карточки (${sentNotificationIds.size})"
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun PhoneNotificationAutoForwardingCard(
    isAccessGranted: Boolean,
    isOfficialCasioListenerActive: Boolean,
    isServiceBound: Boolean,
    isEnabled: Boolean,
    activeForwardedCount: Int,
    lastForwardedSummary: String?,
    onOpenSettings: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit
) {
    ZoroGlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = tr("Phone Notification Auto-Forwarding", "Автопересылка уведомлений телефона"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = IvoryTextPrimary
            )

            val accessColor = if (isAccessGranted) ZoroEmerald else CrimsonSashRed
            val accessLabel = when {
                isAccessGranted && isServiceBound ->
                    tr("Access granted • Service active", "Доступ выдан • Сервис активен")
                isAccessGranted ->
                    tr("Access granted", "Доступ выдан")
                else ->
                    tr("Grant Notification Access in Android settings", "Нужно выдать доступ в настройках Android")
            }

            Surface(
                color = accessColor.copy(alpha = 0.14f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, accessColor.copy(alpha = 0.45f)),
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
                            tr(
                                "Official CASIO WATCHES notification access is still enabled — disable it in Notification Access settings to avoid duplicate alerts!",
                                "Обнаружен включённый доступ у старого CASIO WATCHES — отключите его в настройках доступа к уведомлениям, чтобы пуши не приходили дважды!"
                            )
                        } else {
                            tr(
                                "Tip: disable notification access for the official CASIO WATCHES app so alerts are not duplicated on your watch.",
                                "Совет: отключите доступ к уведомлениям у старого CASIO WATCHES, чтобы пуши не дублировались на часах."
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isOfficialCasioListenerActive) CrimsonSashRed else IvoryTextSecondary
                    )
                }
            }

            FilledTonalButton(
                onClick = onOpenSettings,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(tr("Open Notification Access settings", "Открыть настройки доступа к уведомлениям"))
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("Forward notifications to watch", "Пересылать уведомления на часы"),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = IvoryTextPrimary
                    )
                    Text(
                        text = tr(
                            "Forwards standard status-bar alerts and dismisses them on the watch (event=2) when swiped away",
                            "Шлёт обычные пуши из шторки и стирает их на часах (event=2) после смахивания"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = IvoryTextSecondary
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = isEnabled,
                    onCheckedChange = onToggleEnabled
                )
            }

            if (lastForwardedSummary != null || activeForwardedCount > 0) {
                ZoroInnerPanel(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = tr(
                                "Active on watch from phone: $activeForwardedCount",
                                "Активно на часах из шторки: $activeForwardedCount"
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = ZoroEmerald
                        )
                        lastForwardedSummary?.let { last ->
                            Text(
                                text = tr("Last push: $last", "Последний пуш: $last"),
                                style = MaterialTheme.typography.labelSmall,
                                color = IvoryTextSecondary,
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
