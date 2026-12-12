package com.example.casiobortman.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.casiobortman.ble.ConnectionPhase
import com.example.casiobortman.ble.WatchDeviceSummary
import com.example.casiobortman.protocol.WatchAlarm
import java.util.Locale

private val REQUIRED_BLE_PERMISSIONS = arrayOf(
    Manifest.permission.BLUETOOTH_SCAN,
    Manifest.permission.BLUETOOTH_CONNECT
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CasioBortmanScreen(viewModel: CasioViewModel) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val connection by viewModel.connectionSnapshot.collectAsState()
    val bondedDevices by viewModel.bondedDevices.collectAsState()
    val scannedDevices by viewModel.scannedDevices.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val bleLogs by viewModel.bleLogs.collectAsState()
    val lifelogState by viewModel.lifelogState.collectAsState()
    val savedDumps by viewModel.savedDumps.collectAsState()
    val sentNotificationIds by viewModel.sentNotificationIds.collectAsState()
    val notificationStatus by viewModel.notificationManagerStatus.collectAsState()
    val isAutoForwardingEnabled by viewModel.isAutoForwardingEnabled.collectAsState()
    val isListenerServiceBound by viewModel.isListenerServiceBound.collectAsState()
    val activeForwardedCount by viewModel.activeForwardedCount.collectAsState()
    val lastForwardedSummary by viewModel.lastForwardedSummary.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshNotificationAccessStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var hasBlePermissions by remember {
        mutableStateOf(
            REQUIRED_BLE_PERMISSIONS.all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = REQUIRED_BLE_PERMISSIONS.all { grants[it] == true }
        hasBlePermissions = granted
        if (granted) {
            viewModel.onPermissionsGranted()
        }
    }

    LaunchedEffect(hasBlePermissions) {
        if (hasBlePermissions) {
            viewModel.onPermissionsGranted()
        }
    }

    var editingAlarm by remember { mutableStateOf<WatchAlarm?>(null) }

    val isConnected = connection.phase == ConnectionPhase.CONNECTED
    val controlsEnabled = hasBlePermissions && !uiState.isBusy

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "CasioBortman",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        val subtitle = if (isConnected) {
                            "${connection.connectedDevice?.name ?: "DW-H5600"} • В сети (MTU ${connection.negotiatedMtu})"
                        } else {
                            "G-SHOCK DW-H5600-1 • ${connection.statusMessage}"
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                CasioMainTab.entries.forEach { tab ->
                    val badgeText = when (tab) {
                        CasioMainTab.DASHBOARD -> "📊"
                        CasioMainTab.WATCH_CONTROL -> "⌚"
                        CasioMainTab.LOGS_AND_DUMPS -> "🧾"
                    }
                    NavigationBarItem(
                        selected = uiState.selectedTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        icon = { Text(badgeText) },
                        label = { Text(tab.titleRu) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (!hasBlePermissions) {
                BoxPaddingWrapper {
                    PermissionCard(
                        onRequestPermissions = {
                            permissionLauncher.launch(REQUIRED_BLE_PERMISSIONS)
                        }
                    )
                }
            }

            uiState.bannerMessage?.let { message ->
                BoxPaddingWrapper {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { viewModel.dismissBanner() }) {
                                Text("OK")
                            }
                        }
                    }
                }
            }

            when (uiState.selectedTab) {
                CasioMainTab.DASHBOARD -> DashboardTab(
                    decodedDump = uiState.decodedDump,
                    mergedDailyDigests = uiState.mergedDailyDigests,
                    mergedDumpCountByDate = uiState.mergedDumpCountByDate,
                    selectedDumpFileName = uiState.selectedDumpFileName,
                    selectedDate = uiState.selectedDate,
                    isDemoPreviewEnabled = uiState.isDemoPreviewEnabled,
                    demoDecodedDump = uiState.demoDecodedDump,
                    savedDumps = savedDumps,
                    transferState = lifelogState,
                    canSyncWatch = controlsEnabled && isConnected && !lifelogState.isRunning,
                    onRefreshFromWatch = { viewModel.downloadLifelog() },
                    onToggleDemoPreview = { viewModel.toggleDemoPreview(it) },
                    onSelectDump = { viewModel.selectDumpForDashboard(it) },
                    onSelectDate = { viewModel.selectDate(it) }
                )

                CasioMainTab.WATCH_CONTROL -> WatchControlTab(
                    uiState = uiState,
                    connection = connection,
                    bondedDevices = bondedDevices,
                    sentNotificationIds = sentNotificationIds,
                    notificationStatus = notificationStatus,
                    isAutoForwardingEnabled = isAutoForwardingEnabled,
                    isListenerServiceBound = isListenerServiceBound,
                    activeForwardedCount = activeForwardedCount,
                    lastForwardedSummary = lastForwardedSummary,
                    presets = viewModel.quickFormulaPresets,
                    controlsEnabled = controlsEnabled,
                    isConnected = isConnected,
                    onRefreshBonded = { viewModel.refreshBondedDevices() },
                    onSelectWatch = { viewModel.selectWatch(it) },
                    onConnect = { viewModel.connectSelected() },
                    onDisconnect = { viewModel.disconnect() },
                    onSyncTime = { viewModel.syncTime() },
                    onOpenPairing = { viewModel.openPairingDialog() },
                    onOpenNotificationAccessSettings = {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                    onToggleAutoForwarding = { viewModel.setAutoForwardingEnabled(it) },
                    onSourceChange = { viewModel.updateNotificationSource(it) },
                    onTitleChange = { viewModel.updateNotificationTitle(it) },
                    onMessageChange = { viewModel.updateNotificationMessage(it) },
                    onToggleReplacePrevious = { viewModel.toggleReplacePreviousNotification(it) },
                    onSelectPreset = { viewModel.applyFormulaPreset(it) },
                    onRefreshNotificationStatus = { viewModel.refreshNotificationStatus() },
                    onSendNotification = { viewModel.sendNotification() },
                    onClearSentNotifications = { viewModel.clearSentNotifications() },
                    onReadAlarms = { viewModel.readAlarms() },
                    onSaveAlarms = { viewModel.saveAlarms() },
                    onToggleAlarmEnabled = { alarm, enabled ->
                        viewModel.updateAlarm(alarm.copy(enabled = enabled))
                    },
                    onToggleAlarmOneTime = { alarm, oneTime ->
                        viewModel.updateAlarm(alarm.copy(oneTime = oneTime))
                    },
                    onEditAlarmTime = { alarm -> editingAlarm = alarm }
                )

                CasioMainTab.LOGS_AND_DUMPS -> LogsAndDumpsTab(
                    transferState = lifelogState,
                    savedDumps = savedDumps,
                    inspectedDumps = uiState.inspectedDumpSections,
                    logs = bleLogs,
                    canDownloadLifelog = controlsEnabled && isConnected && !lifelogState.isRunning,
                    onDownloadLifelog = { viewModel.downloadLifelog() },
                    onInspectDump = { viewModel.inspectDumpSections(it) },
                    onOpenInDashboard = { viewModel.selectDumpForDashboard(it, switchToDashboard = true) },
                    onClearLogs = { viewModel.clearLogs() }
                )
            }
        }
    }

    if (uiState.isPairingDialogOpen) {
        PairingScannerDialog(
            selectedWatch = uiState.selectedWatch,
            scannedDevices = scannedDevices,
            isScanning = isScanning,
            onRescan = { viewModel.restartScan() },
            onStopScan = { viewModel.stopScan() },
            onPairDevice = { viewModel.pairWithDevice(it) },
            onDismiss = { viewModel.closePairingDialog() }
        )
    }

    editingAlarm?.let { alarm ->
        AlarmTimeEditDialog(
            alarm = alarm,
            onDismiss = { editingAlarm = null },
            onConfirm = { hour, minute ->
                viewModel.updateAlarm(alarm.copy(hour = hour, minute = minute))
                editingAlarm = null
            }
        )
    }
}

@Composable
private fun BoxPaddingWrapper(content: @Composable () -> Unit) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        content()
    }
}

@Composable
private fun PermissionCard(onRequestPermissions: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Требуются разрешения Bluetooth",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                text = "Для поиска часов и подключения по BLE выдайте BLUETOOTH_SCAN и BLUETOOTH_CONNECT (геолокация не требуется).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Button(onClick = onRequestPermissions) {
                Text("Выдать разрешения BLE")
            }
        }
    }
}

@Composable
private fun PairingScannerDialog(
    selectedWatch: WatchDeviceSummary?,
    scannedDevices: List<WatchDeviceSummary>,
    isScanning: Boolean,
    onRescan: () -> Unit,
    onStopScan: () -> Unit,
    onPairDevice: (WatchDeviceSummary) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Спарить / Рипейр часов") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Переведите DW-H5600 в режим [PAIRING] (удержание нижней левой кнопки / Настройки → Pairing), затем выберите часы из списка.",
                    style = MaterialTheme.typography.bodySmall
                )

                if (selectedWatch != null) {
                    FilledTonalButton(
                        onClick = { onPairDevice(selectedWatch) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Рипейр текущих: ${selectedWatch.name}")
                    }
                }

                if (isScanning) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                if (scannedDevices.isEmpty()) {
                    Text(
                        text = if (isScanning) "Поиск BLE-устройств рядом..." else "Устройства не найдены.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(scannedDevices, key = { it.address }) { device ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (device.isCasioLikely) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPairDevice(device) }
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = device.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${device.address}  •  RSSI: ${device.rssi ?: "?"} dBm",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = if (isScanning) onStopScan else onRescan) {
                Text(if (isScanning) "Стоп" else "Искать снова")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть")
            }
        }
    )
}

@Composable
private fun AlarmTimeEditDialog(
    alarm: WatchAlarm,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    var hour by remember(alarm) { mutableIntStateOf(alarm.hour) }
    var minute by remember(alarm) { mutableIntStateOf(alarm.minute) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Будильник #${alarm.index}") },
        text = {
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                TimeStepperColumn(
                    label = "Часы",
                    value = hour,
                    onIncrement = { hour = (hour + 1) % 24 },
                    onDecrement = { hour = (hour + 23) % 24 }
                )
                Text(
                    text = ":",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                TimeStepperColumn(
                    label = "Минуты",
                    value = minute,
                    onIncrement = { minute = (minute + 1) % 60 },
                    onDecrement = { minute = (minute + 59) % 60 },
                    onIncrementFast = { minute = (minute + 5) % 60 },
                    onDecrementFast = { minute = (minute + 55) % 60 }
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(hour, minute) }) {
                Text("Применить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}

@Composable
private fun TimeStepperColumn(
    label: String,
    value: Int,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    onIncrementFast: (() -> Unit)? = null,
    onDecrementFast: (() -> Unit)? = null
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = label, style = MaterialTheme.typography.labelSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedButton(onClick = onIncrement) { Text("+1") }
            if (onIncrementFast != null) {
                OutlinedButton(onClick = onIncrementFast) { Text("+5") }
            }
        }
        Text(
            text = String.format(Locale.US, "%02d", value),
            style = MaterialTheme.typography.headlineMedium,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedButton(onClick = onDecrement) { Text("-1") }
            if (onDecrementFast != null) {
                OutlinedButton(onClick = onDecrementFast) { Text("-5") }
            }
        }
    }
}
