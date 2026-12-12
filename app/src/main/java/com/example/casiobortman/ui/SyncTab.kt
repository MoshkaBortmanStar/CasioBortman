package com.example.casiobortman.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.casiobortman.ble.BleAutoPullConfig
import com.example.casiobortman.ble.BleLogDirection
import com.example.casiobortman.ble.BleLogEntry
import com.example.casiobortman.ble.LifelogDumpSummary
import com.example.casiobortman.ble.LifelogTransferState
import com.example.casiobortman.ble.WorkoutDumpSummary
import com.example.casiobortman.ble.WorkoutTransferState
import com.example.casiobortman.protocol.ActivityLog3515Decoder
import com.example.casiobortman.protocol.DecodedLifelogDump
import com.example.casiobortman.protocol.DecodedWorkout
import com.example.casiobortman.protocol.LifelogDailyDigest
import com.example.casiobortman.sync.CasioMcpSyncConfig
import com.example.casiobortman.ui.theme.CrimsonSashRed
import com.example.casiobortman.ui.theme.EnmaRemViolet
import com.example.casiobortman.ui.theme.IvoryTextPrimary
import com.example.casiobortman.ui.theme.IvoryTextSecondary
import com.example.casiobortman.ui.theme.KatanaGold
import com.example.casiobortman.ui.theme.KatanaGoldBorder
import com.example.casiobortman.ui.theme.TrackDarkMuted
import com.example.casiobortman.ui.theme.ZoroEmerald
import com.example.casiobortman.ui.theme.ZoroFrostedSurfaceInner
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SyncTab(
    transferState: LifelogTransferState,
    workoutTransferState: WorkoutTransferState,
    bleAutoPullConfig: BleAutoPullConfig,
    savedDumps: List<LifelogDumpSummary>,
    savedWorkoutDumps: List<WorkoutDumpSummary>,
    decodedWorkouts: List<DecodedWorkout>,
    inspectedDumps: Map<String, DecodedLifelogDump>,
    logs: List<BleLogEntry>,
    mcpConfig: CasioMcpSyncConfig,
    activeRealDigest: LifelogDailyDigest?,
    isServerSyncBusy: Boolean,
    serverHealthStatus: String?,
    serverHealthIsOk: Boolean?,
    serverLastSyncStatus: String?,
    serverLastSyncIsOk: Boolean?,
    workoutSyncStatus: String?,
    workoutSyncIsOk: Boolean?,
    canDownloadLifelog: Boolean,
    canDownloadWorkouts: Boolean,
    bottomContentPadding: Dp,
    onAutoPullOnOpenChange: (Boolean) -> Unit,
    onDownloadLifelog: () -> Unit,
    onDownloadNewWorkouts: () -> Unit,
    onDownloadAllWorkouts: () -> Unit,
    onMcpBaseUrlChange: (String) -> Unit,
    onMcpBearerTokenChange: (String) -> Unit,
    onMcpAutoSyncChange: (Boolean) -> Unit,
    onCheckMcpHealth: () -> Unit,
    onSyncDayToMcp: () -> Unit,
    onSyncWorkoutsToMcp: () -> Unit,
    onInspectDump: (String) -> Unit,
    onOpenInDashboard: (String) -> Unit,
    onOpenWorkoutDump: (String) -> Unit,
    onClearLogs: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = bottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        BleAutoPullOnOpenCard(
            config = bleAutoPullConfig,
            onToggleEnabled = onAutoPullOnOpenChange
        )

        BleLifelogDownloadCard(
            transferState = transferState,
            canDownloadLifelog = canDownloadLifelog,
            onDownloadLifelog = onDownloadLifelog
        )

        BleWorkoutsDownloadCard(
            transferState = workoutTransferState,
            canDownloadWorkouts = canDownloadWorkouts,
            onDownloadNewWorkouts = onDownloadNewWorkouts,
            onDownloadAllWorkouts = onDownloadAllWorkouts
        )

        CasioMcpServerSyncCard(
            config = mcpConfig,
            activeRealDigest = activeRealDigest,
            realWorkoutsCount = decodedWorkouts.size,
            isBusy = isServerSyncBusy,
            healthStatus = serverHealthStatus,
            healthIsOk = serverHealthIsOk,
            lastSyncStatus = serverLastSyncStatus,
            lastSyncIsOk = serverLastSyncIsOk,
            workoutSyncStatus = workoutSyncStatus,
            workoutSyncIsOk = workoutSyncIsOk,
            onBaseUrlChange = onMcpBaseUrlChange,
            onBearerTokenChange = onMcpBearerTokenChange,
            onAutoSyncChange = onMcpAutoSyncChange,
            onCheckHealth = onCheckMcpHealth,
            onSyncDay = onSyncDayToMcp,
            onSyncWorkouts = onSyncWorkoutsToMcp
        )

        SavedWorkoutDumpsCard(
            savedWorkoutDumps = savedWorkoutDumps,
            decodedWorkouts = decodedWorkouts,
            onOpenWorkoutDump = onOpenWorkoutDump
        )

        SavedDumpsInspectorCard(
            savedDumps = savedDumps,
            inspectedDumps = inspectedDumps,
            onInspectDump = onInspectDump,
            onOpenInDashboard = onOpenInDashboard
        )

        LiveSyncAndBleLogCard(
            logs = logs,
            onClear = onClearLogs
        )
    }
}

@Composable
private fun BleAutoPullOnOpenCard(
    config: BleAutoPullConfig,
    onToggleEnabled: (Boolean) -> Unit
) {
    val lang = LocalAppLanguage.current
    val timeFmt = remember(lang) {
        val pattern = lang.pick("MMM d, yyyy HH:mm", "dd.MM.yyyy HH:mm")
        SimpleDateFormat(pattern, lang.locale)
    }

    ZoroGlassCard(borderColor = KatanaGoldBorder) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = tr(
                            en = "Auto-pull from watch on app open",
                            ru = "Авто-выгрузка с часов при входе"
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = IvoryTextPrimary
                    )
                    Text(
                        text = tr(
                            en = "Pulls Lifelog & new workouts if > 30 min since last pull (pairs with casio-mcp auto-sync)",
                            ru = "Скачивает Lifelog и новые тренировки, если прошло > 30 мин (работает в связке с авто-отправкой в casio-mcp)"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = IvoryTextSecondary
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = config.autoPullOnOpenEnabled,
                    onCheckedChange = onToggleEnabled
                )
            }

            if (config.lastBlePullEpochMs > 0L) {
                val formatted = timeFmt.format(Date(config.lastBlePullEpochMs))
                Text(
                    text = tr(
                        en = "Last BLE pull: $formatted",
                        ru = "Последняя BLE-выгрузка: $formatted"
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = KatanaGold
                )
            }
        }
    }
}

@Composable
private fun BleWorkoutsDownloadCard(
    transferState: WorkoutTransferState,
    canDownloadWorkouts: Boolean,
    onDownloadNewWorkouts: () -> Unit,
    onDownloadAllWorkouts: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val bytesUnit = tr("B", "Б")
    ZoroGlassCard(borderColor = CrimsonSashRed.copy(alpha = 0.50f)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = tr("Watch Workouts (Activity Log)", "Тренировки с часов (Activity Log)"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = IvoryTextPrimary
                )
                Text(
                    text = localizeBleStatusText(transferState.statusText, lang),
                    style = MaterialTheme.typography.bodySmall,
                    color = IvoryTextSecondary
                )
            }

            if (transferState.isRunning || transferState.progressPercent > 0) {
                LinearProgressIndicator(
                    progress = { (transferState.progressPercent / 100f).coerceIn(0f, 1f) },
                    color = CrimsonSashRed,
                    trackColor = TrackDarkMuted,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
                val slotCaption = if (transferState.totalSlotsToDownload > 0) {
                    tr(
                        " • slot ${transferState.currentSlotIndex}/${transferState.totalSlotsToDownload}",
                        " • слот ${transferState.currentSlotIndex}/${transferState.totalSlotsToDownload}"
                    )
                } else {
                    ""
                }
                Text(
                    text = "${tr("Progress", "Прогресс")}: ${transferState.progressPercent}%$slotCaption (${transferState.receivedBytes} $bytesUnit)",
                    style = MaterialTheme.typography.labelSmall,
                    color = KatanaGold
                )
            }

            Button(
                onClick = onDownloadNewWorkouts,
                enabled = canDownloadWorkouts,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (transferState.isRunning) {
                        tr("Downloading workouts...", "Идёт выгрузка тренировок...")
                    } else {
                        tr("Download new workouts", "Скачать новые тренировки")
                    }
                )
            }

            OutlinedButton(
                onClick = onDownloadAllWorkouts,
                enabled = canDownloadWorkouts,
                border = BorderStroke(1.dp, KatanaGoldBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = tr("Download all memory slots (0..99)", "Выгрузить все слоты памяти (0..99)"),
                    color = KatanaGold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = tr(
                    "Read-only transfer (cat=28..32): workouts stored on the watch are never erased.",
                    "Безопасное чтение (cat=28..32): память тренировок на часах не очищается."
                ),
                style = MaterialTheme.typography.labelSmall,
                color = IvoryTextSecondary
            )
        }
    }
}

@Composable
private fun BleLifelogDownloadCard(
    transferState: LifelogTransferState,
    canDownloadLifelog: Boolean,
    onDownloadLifelog: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val bytesUnit = tr("B", "Б")
    ZoroGlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = tr("Watch Lifelog Download (BLE / CONVOY)", "Выгрузка Lifelog с часов (BLE / CONVOY)"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = IvoryTextPrimary
            )
            Text(
                text = localizeBleStatusText(transferState.statusText, lang),
                style = MaterialTheme.typography.bodySmall,
                color = IvoryTextSecondary
            )

            if (transferState.isRunning || transferState.progressPercent > 0) {
                LinearProgressIndicator(
                    progress = { (transferState.progressPercent / 100f).coerceIn(0f, 1f) },
                    color = ZoroEmerald,
                    trackColor = TrackDarkMuted,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
                Text(
                    text = "${tr("Progress", "Прогресс")}: ${transferState.progressPercent}% (${transferState.receivedBytes} $bytesUnit)",
                    style = MaterialTheme.typography.labelSmall,
                    color = ZoroEmerald
                )
            }

            Button(
                onClick = onDownloadLifelog,
                enabled = canDownloadLifelog,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (transferState.isRunning) {
                        tr("Downloading from watch...", "Идёт выгрузка с часов...")
                    } else {
                        tr("Download new dump from watch", "Скачать новый дамп с часов")
                    }
                )
            }
        }
    }
}

@Composable
private fun CasioMcpServerSyncCard(
    config: CasioMcpSyncConfig,
    activeRealDigest: LifelogDailyDigest?,
    realWorkoutsCount: Int,
    isBusy: Boolean,
    healthStatus: String?,
    healthIsOk: Boolean?,
    lastSyncStatus: String?,
    lastSyncIsOk: Boolean?,
    workoutSyncStatus: String?,
    workoutSyncIsOk: Boolean?,
    onBaseUrlChange: (String) -> Unit,
    onBearerTokenChange: (String) -> Unit,
    onAutoSyncChange: (Boolean) -> Unit,
    onCheckHealth: () -> Unit,
    onSyncDay: () -> Unit,
    onSyncWorkouts: () -> Unit
) {
    val lang = LocalAppLanguage.current
    var tokenVisible by remember { mutableStateOf(false) }

    ZoroGlassCard(borderColor = EnmaRemViolet.copy(alpha = 0.50f)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = tr("casio-mcp Server Sync", "Синхронизация с сервером casio-mcp"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = IvoryTextPrimary
                )
                Text(
                    text = tr(
                        "Uploads decoded Lifelog reports (steps, heart rate, sleep, Nightly Recharge) to your HTTPS server",
                        "Отправка расшифрованного дня Lifelog (шаги, пульс, сон, Nightly Recharge) на ваш HTTPS-сервер"
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = IvoryTextSecondary
                )
            }

            OutlinedTextField(
                value = config.baseUrl,
                onValueChange = onBaseUrlChange,
                label = { Text(tr("casio-mcp Server URL", "URL сервера casio-mcp")) },
                placeholder = { Text("https://sync.moshkabortman.dev:8443/casio") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = config.bearerToken,
                onValueChange = onBearerTokenChange,
                label = { Text(tr("Bearer token", "Bearer-токен")) },
                singleLine = true,
                visualTransformation = if (tokenVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    TextButton(onClick = { tokenVisible = !tokenVisible }) {
                        Text(
                            text = if (tokenVisible) tr("Hide", "Скрыть") else tr("Show", "Показать"),
                            style = MaterialTheme.typography.labelSmall,
                            color = KatanaGold
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("Auto-sync after BLE download", "Авто-отправка после BLE-выгрузки"),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = IvoryTextPrimary
                    )
                    Text(
                        text = if (config.hasToken) {
                            tr(
                                "Automatically pushes the latest day to casio-mcp right after a CONVOY dump",
                                "Сразу пушит свежий день на casio-mcp после успешного CONVOY-дампа"
                            )
                        } else {
                            tr(
                                "Enter a Bearer token to enable auto-sync",
                                "Введите Bearer-токен, чтобы включить авто-синхронизацию"
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = IvoryTextSecondary
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = config.autoSyncAfterBleDownload,
                    enabled = config.hasToken,
                    onCheckedChange = onAutoSyncChange
                )
            }

            if (isBusy) {
                LinearProgressIndicator(
                    color = EnmaRemViolet,
                    trackColor = TrackDarkMuted,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onCheckHealth,
                    enabled = !isBusy && config.trimmedBaseUrl.isNotBlank(),
                    border = BorderStroke(1.dp, KatanaGoldBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(tr("Check Health", "Проверить связь"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = onSyncDay,
                    enabled = !isBusy && activeRealDigest != null && config.hasToken,
                    modifier = Modifier.weight(1.25f)
                ) {
                    Text(tr("Sync Day", "Отправить день"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            OutlinedButton(
                onClick = onSyncWorkouts,
                enabled = !isBusy && realWorkoutsCount > 0 && config.hasToken,
                border = BorderStroke(1.dp, ZoroEmerald.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = tr(
                        "Sync workouts to server ($realWorkoutsCount)",
                        "Отправить тренировки на сервер ($realWorkoutsCount)"
                    ),
                    color = if (!isBusy && realWorkoutsCount > 0 && config.hasToken) {
                        ZoroEmerald
                    } else {
                        IvoryTextSecondary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val targetCaption = if (activeRealDigest != null) {
                tr(
                    "Ready to sync day: ${formatLocalizedDate(activeRealDigest.date, lang)} (steps: ${activeRealDigest.totalSteps}, kcal: ${activeRealDigest.totalCaloriesKcal})",
                    "Готов к отправке день: ${formatLocalizedDate(activeRealDigest.date, lang)} (шаги: ${activeRealDigest.totalSteps}, ккал: ${activeRealDigest.totalCaloriesKcal})"
                )
            } else {
                tr(
                    "No Lifelog dump ready to sync — download from your watch first.",
                    "Нет дампа Lifelog для отправки — сначала скачайте данные с часов."
                )
            }
            Text(
                text = targetCaption,
                style = MaterialTheme.typography.labelSmall,
                color = IvoryTextSecondary
            )

            healthStatus?.let { status ->
                val color = if (healthIsOk == true) ZoroEmerald else CrimsonSashRed
                Surface(
                    color = color.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Health: $status",
                        style = MaterialTheme.typography.labelSmall,
                        color = color,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }

            lastSyncStatus?.let { status ->
                val color = if (lastSyncIsOk == true) ZoroEmerald else CrimsonSashRed
                Surface(
                    color = color.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Sync: $status",
                        style = MaterialTheme.typography.labelSmall,
                        color = color,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }

            workoutSyncStatus?.let { status ->
                val color = if (workoutSyncIsOk == true) ZoroEmerald else CrimsonSashRed
                Surface(
                    color = color.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "${tr("Workouts", "Тренировки")}: $status",
                        style = MaterialTheme.typography.labelSmall,
                        color = color,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedWorkoutDumpsCard(
    savedWorkoutDumps: List<WorkoutDumpSummary>,
    decodedWorkouts: List<DecodedWorkout>,
    onOpenWorkoutDump: (String) -> Unit
) {
    val lang = LocalAppLanguage.current
    val bytesUnit = tr("B", "Б")
    val decodedById = remember(decodedWorkouts) { decodedWorkouts.associateBy { it.dumpId } }

    ZoroGlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = tr(
                    "Workout dumps workout_dumps (${savedWorkoutDumps.size})",
                    "Дампы тренировок workout_dumps (${savedWorkoutDumps.size})"
                ),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = IvoryTextPrimary
            )

            if (savedWorkoutDumps.isEmpty()) {
                Text(
                    text = tr(
                        "Folder filesDir/workout_dumps is empty.",
                        "Папка filesDir/workout_dumps пока пуста."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = IvoryTextSecondary
                )
            } else {
                savedWorkoutDumps.forEach { dump ->
                    val decoded = decodedById[dump.dumpId]
                    val accent = decoded?.let { workoutSportAccentColor(it.sportType) } ?: KatanaGold

                    Surface(
                        color = ZoroFrostedSurfaceInner,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenWorkoutDump(dump.dumpId) }
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = decoded?.let {
                                        "${localizedWorkoutTitle(it, lang)} • ${ActivityLog3515Decoder.formatDurationCasio(it.durationSeconds)}"
                                    } ?: dump.dumpId,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = IvoryTextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${dump.totalSizeBytes} $bytesUnit",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = ZoroEmerald
                                )
                            }
                            Text(
                                text = "${dump.dumpId} (hdr ${dump.headerSizeBytes} / data ${dump.dataSizeBytes} / lap ${dump.lapSizeBytes} $bytesUnit)",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = IvoryTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (decoded != null) {
                                Text(
                                    text = "${formatLocalizedWorkoutTimestamp(decoded, lang)} • ${decoded.caloriesKcal} kcal • ${tr("HR", "ЧСС")} ${decoded.hrAvgBpm ?: "—"}/${decoded.hrMaxBpm ?: "—"} • ${tr("pts", "точек")} ${decoded.hrTimeline.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedDumpsInspectorCard(
    savedDumps: List<LifelogDumpSummary>,
    inspectedDumps: Map<String, DecodedLifelogDump>,
    onInspectDump: (String) -> Unit,
    onOpenInDashboard: (String) -> Unit
) {
    val lang = LocalAppLanguage.current
    val bytesUnit = tr("B", "Б")
    val timeFmt = remember(lang) {
        val pattern = lang.pick("MMM d, yyyy HH:mm:ss", "dd.MM.yyyy HH:mm:ss")
        SimpleDateFormat(pattern, lang.locale)
    }

    ZoroGlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = tr("Local .bin dumps (${savedDumps.size})", "Локальные дампы .bin (${savedDumps.size})"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = IvoryTextPrimary
                )
            }

            if (savedDumps.isEmpty()) {
                Text(
                    text = tr(
                        "Folder filesDir/lifelog_dumps is empty.",
                        "Папка filesDir/lifelog_dumps пока пуста."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = IvoryTextSecondary
                )
            } else {
                savedDumps.forEach { dump ->
                    var expanded by remember(dump.fileName) { mutableStateOf(false) }
                    val decoded = inspectedDumps[dump.fileName]

                    Surface(
                        color = ZoroFrostedSurfaceInner,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, KatanaGoldBorder.copy(alpha = 0.4f)),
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
                                    color = IvoryTextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${dump.sizeBytes} $bytesUnit",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = ZoroEmerald
                                )
                            }
                            Text(
                                text = timeFmt.format(Date(dump.timestampMillis)),
                                style = MaterialTheme.typography.labelSmall,
                                color = IvoryTextSecondary
                            )
                            if (dump.previewHex.isNotEmpty()) {
                                Text(
                                    text = "HEX: ${dump.previewHex}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = IvoryTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            AnimatedVisibility(visible = expanded) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(top = 6.dp)
                                ) {
                                    HorizontalDivider(color = TrackDarkMuted)
                                    if (decoded == null) {
                                        Text(
                                            text = tr("Parsing sections...", "Разбор секций..."),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = IvoryTextSecondary
                                        )
                                    } else {
                                        Text(
                                            text = tr(
                                                "Header: steps=${decoded.headerSteps}, kcal=${decoded.headerCaloriesKcal}, sections=${decoded.sections.size}",
                                                "Заголовок: шаги=${decoded.headerSteps}, ккал=${decoded.headerCaloriesKcal}, секций=${decoded.sections.size}"
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = KatanaGold
                                        )
                                        decoded.sections.forEach { sec ->
                                            Text(
                                                text = "• [0x${String.format(Locale.US, "%03x", sec.offset)}] ${sec.tagName} (${sec.totalLength} $bytesUnit): ${sec.detail}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = FontFamily.Monospace,
                                                color = IvoryTextPrimary.copy(alpha = 0.9f)
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { onOpenInDashboard(dump.fileName) },
                                            border = BorderStroke(1.dp, ZoroEmerald.copy(alpha = 0.6f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(tr("Open in Dashboard", "Открыть в Дашборде"), color = ZoroEmerald)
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
private fun LiveSyncAndBleLogCard(
    logs: List<BleLogEntry>,
    onClear: () -> Unit
) {
    ZoroGlassCard(contentPadding = PaddingValues(0.dp)) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text(
                    text = tr("Live BLE / Sync Log (${logs.size})", "Живой BLE / Sync лог (${logs.size})"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = IvoryTextPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (logs.isNotEmpty()) {
                    TextButton(onClick = onClear) {
                        Text(tr("Clear", "Очистить"), color = KatanaGold)
                    }
                }
            }

            if (logs.isEmpty()) {
                Text(
                    text = tr(
                        "Log is empty — connect to your watch or check casio-mcp server health.",
                        "Лог пока пуст — подключитесь к часам или проверьте связь с casio-mcp."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = IvoryTextSecondary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                )
            } else {
                LazyColumn(
                    reverseLayout = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 210.dp, max = 360.dp)
                        .background(Color(0x59070B12))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(logs.asReversed(), key = { it.id }) { entry ->
                        val dirColor = when (entry.direction) {
                            BleLogDirection.TX -> EnmaRemViolet
                            BleLogDirection.RX -> ZoroEmerald
                            BleLogDirection.INFO -> IvoryTextPrimary
                            BleLogDirection.WARN -> KatanaGold
                            BleLogDirection.ERROR -> CrimsonSashRed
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
                                    color = IvoryTextSecondary,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    lineHeight = 13.sp,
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
}
