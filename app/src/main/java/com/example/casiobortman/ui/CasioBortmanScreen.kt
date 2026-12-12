package com.example.casiobortman.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.casiobortman.R
import com.example.casiobortman.ble.ConnectionPhase
import com.example.casiobortman.ble.WatchDeviceSummary
import com.example.casiobortman.protocol.WatchAlarm
import com.example.casiobortman.ui.theme.BottomBarGlassBackground
import com.example.casiobortman.ui.theme.BottomBarGoldHairline
import com.example.casiobortman.ui.theme.CrimsonSashRed
import com.example.casiobortman.ui.theme.IvoryTextPrimary
import com.example.casiobortman.ui.theme.IvoryTextSecondary
import com.example.casiobortman.ui.theme.KatanaGold
import com.example.casiobortman.ui.theme.KatanaGoldBorder
import com.example.casiobortman.ui.theme.ZoroDialogSurface
import com.example.casiobortman.ui.theme.ZoroEmerald
import com.example.casiobortman.ui.theme.ZoroEmeraldContainer
import com.example.casiobortman.ui.theme.ZoroEmeraldGlassBorder
import com.example.casiobortman.ui.theme.ZoroFrostedCardElevated
import com.example.casiobortman.ui.theme.ZoroGold
import com.example.casiobortman.ui.theme.ZoroGreen
import com.example.casiobortman.ui.theme.ZoroGreenPill
import com.example.casiobortman.ui.theme.ZoroGreenPillBorder
import com.example.casiobortman.ui.theme.ZoroWallpaperScrimBottom
import com.example.casiobortman.ui.theme.ZoroWallpaperScrimCenter
import com.example.casiobortman.ui.theme.ZoroWallpaperScrimTop
import java.util.Locale

private val REQUIRED_BLE_PERMISSIONS = arrayOf(
    Manifest.permission.BLUETOOTH_SCAN,
    Manifest.permission.BLUETOOTH_CONNECT
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CasioBortmanScreen(viewModel: CasioViewModel) {
    val context = LocalContext.current
    val appLanguage by viewModel.appLanguage.collectAsState()
    val uiState by viewModel.uiState.collectAsState()
    val connection by viewModel.connectionSnapshot.collectAsState()
    val bondedDevices by viewModel.bondedDevices.collectAsState()
    val scannedDevices by viewModel.scannedDevices.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val bleLogs by viewModel.bleLogs.collectAsState()
    val lifelogState by viewModel.lifelogState.collectAsState()
    val savedDumps by viewModel.savedDumps.collectAsState()
    val workoutTransferState by viewModel.workoutTransferState.collectAsState()
    val savedWorkoutDumps by viewModel.savedWorkoutDumps.collectAsState()
    val sentNotificationIds by viewModel.sentNotificationIds.collectAsState()
    val notificationStatus by viewModel.notificationManagerStatus.collectAsState()
    val isAutoForwardingEnabled by viewModel.isAutoForwardingEnabled.collectAsState()
    val isListenerServiceBound by viewModel.isListenerServiceBound.collectAsState()
    val activeForwardedCount by viewModel.activeForwardedCount.collectAsState()
    val lastForwardedSummary by viewModel.lastForwardedSummary.collectAsState()
    val mcpSyncConfig by viewModel.mcpSyncConfig.collectAsState()
    val bleAutoPullConfig by viewModel.bleAutoPullConfig.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.refreshNotificationAccessStatus()
                    viewModel.onAppForegrounded()
                }
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP -> {
                    viewModel.onAppBackgrounded()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.onAppBackgrounded()
        }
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
    var isArtViewMode by remember { mutableStateOf(false) }

    val isConnected = connection.phase == ConnectionPhase.CONNECTED
    val controlsEnabled = hasBlePermissions && !uiState.isBusy

    // For SyncTab: prefer the currently selected date's digest if available, otherwise latest stored day
    val activeRealDigest = DashboardCalendarNavigator.strictLifelogReportForDate(
        reportsByDate = uiState.mergedDailyDigests,
        selectedDate = uiState.selectedDate
    ) ?: uiState.mergedDailyDigests.values.firstOrNull()

    val scrimAlpha by animateFloatAsState(
        targetValue = if (isArtViewMode) 0f else 1f,
        animationSpec = tween(durationMillis = 280),
        label = "zoroWallpaperScrimAlpha"
    )

    CompositionLocalProvider(LocalAppLanguage provides appLanguage) {
        // Edge-to-edge full-screen Roronoa Zoro background wallpaper + ultra-light vertical vignette
        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                painter = painterResource(id = R.drawable.bg_zoro_wallpaper),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = 1.0f,
                colorFilter = null,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = scrimAlpha }
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.00f to ZoroWallpaperScrimTop,
                                0.16f to ZoroWallpaperScrimCenter,
                                0.82f to ZoroWallpaperScrimCenter,
                                1.00f to ZoroWallpaperScrimBottom
                            )
                        )
                    )
            )

            Scaffold(
                containerColor = Color.Transparent,
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent,
                            scrolledContainerColor = Color.Transparent,
                            titleContentColor = IvoryTextPrimary
                        ),
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(end = 10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .then(
                                            if (isArtViewMode) {
                                                Modifier.clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null
                                                ) { isArtViewMode = false }
                                            } else {
                                                Modifier
                                            }
                                        )
                                ) {
                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = !isArtViewMode,
                                        enter = fadeIn(tween(240)),
                                        exit = fadeOut(tween(180))
                                    ) {
                                        Column {
                                            Text(
                                                text = "CasioBortman",
                                                style = MaterialTheme.typography.titleLarge.copy(
                                                    shadow = ZoroFloatingTextShadow
                                                ),
                                                fontWeight = FontWeight.ExtraBold,
                                                color = IvoryTextPrimary,
                                                letterSpacing = 0.4.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val subtitle = if (isConnected) {
                                                val devName = connection.connectedDevice?.name ?: "DW-H5600"
                                                "$devName • ${tr("Online", "В сети")} (MTU ${connection.negotiatedMtu})"
                                            } else {
                                                "G-SHOCK DW-H5600-1 • ${localizeBleStatusText(connection.statusMessage, appLanguage)}"
                                            }
                                            Text(
                                                text = subtitle,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    shadow = ZoroFloatingTextShadow
                                                ),
                                                color = if (isConnected) ZoroEmerald else IvoryTextPrimary.copy(alpha = 0.86f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                AnimatedVisibility(
                                    visible = !isArtViewMode,
                                    enter = fadeIn(tween(240)),
                                    exit = fadeOut(tween(180))
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        LanguageTogglePill(
                                            language = appLanguage,
                                            onClick = { viewModel.toggleLanguage() }
                                        )
                                        TopConnectionBadge(phase = connection.phase)
                                    }
                                }

                                ArtModeTogglePill(
                                    isArtViewMode = isArtViewMode,
                                    onClick = { isArtViewMode = !isArtViewMode }
                                )
                            }
                        }
                    )
                },
                bottomBar = {
                    AnimatedVisibility(
                        visible = !isArtViewMode,
                        enter = fadeIn(tween(240)) + slideInVertically(tween(240)) { it / 2 },
                        exit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { it / 2 }
                    ) {
                        ZoroTransparentBottomBar(
                            selectedTab = uiState.selectedTab,
                            onSelectTab = { viewModel.selectTab(it) }
                        )
                    }
                }
            ) { innerPadding ->
                val bottomClearance = innerPadding.calculateBottomPadding()
                Box(modifier = Modifier.fillMaxSize()) {
                    AnimatedVisibility(
                        visible = !isArtViewMode,
                        enter = fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 16 },
                        exit = fadeOut(tween(200)) + slideOutVertically(tween(200)) { it / 16 },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = innerPadding.calculateTopPadding())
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
                                        color = Color(0xA312221B),
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, KatanaGoldBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = message,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = IvoryTextPrimary,
                                                modifier = Modifier.weight(1f)
                                            )
                                            TextButton(onClick = { viewModel.dismissBanner() }) {
                                                Text("OK", color = KatanaGold, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }

                            Box(modifier = Modifier.weight(1f)) {
                                when (uiState.selectedTab) {
                                    CasioMainTab.DASHBOARD -> DashboardTab(
                                        mergedDailyDigests = uiState.mergedDailyDigests,
                                        mergedDumpCountByDate = uiState.mergedDumpCountByDate,
                                        selectedDate = uiState.selectedDate,
                                        workouts = uiState.decodedWorkouts,
                                        showAllWorkouts = uiState.showAllWorkoutsOnDashboard,
                                        transferState = lifelogState,
                                        canSyncWatch = controlsEnabled && isConnected && !lifelogState.isRunning && !workoutTransferState.isRunning,
                                        bottomContentPadding = bottomClearance + 32.dp,
                                        onRefreshFromWatch = { viewModel.downloadLifelog() },
                                        onSelectDate = { viewModel.selectDate(it) },
                                        onToggleShowAllWorkouts = { viewModel.toggleShowAllWorkoutsOnDashboard(it) },
                                        onSelectWorkout = { viewModel.openWorkoutDetail(it) }
                                    )

                                    CasioMainTab.WATCH -> WatchTab(
                                        uiState = uiState,
                                        connection = connection,
                                        bondedDevices = bondedDevices,
                                        controlsEnabled = controlsEnabled,
                                        isConnected = isConnected,
                                        bottomContentPadding = bottomClearance + 32.dp,
                                        onRefreshBonded = { viewModel.refreshBondedDevices() },
                                        onSelectWatch = { viewModel.selectWatch(it) },
                                        onConnect = { viewModel.connectSelected() },
                                        onDisconnect = { viewModel.disconnect() },
                                        onSyncTime = { viewModel.syncTime() },
                                        onOpenPairing = { viewModel.openPairingDialog() },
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

                                    CasioMainTab.PAGER -> PagerTab(
                                        uiState = uiState,
                                        sentNotificationIds = sentNotificationIds,
                                        notificationStatus = notificationStatus,
                                        isAutoForwardingEnabled = isAutoForwardingEnabled,
                                        isListenerServiceBound = isListenerServiceBound,
                                        activeForwardedCount = activeForwardedCount,
                                        lastForwardedSummary = lastForwardedSummary,
                                        presets = viewModel.quickFormulaPresets,
                                        canSend = controlsEnabled && isConnected,
                                        bottomContentPadding = bottomClearance + 32.dp,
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
                                        onClearSentNotifications = { viewModel.clearSentNotifications() }
                                    )

                                    CasioMainTab.SYNC -> SyncTab(
                                        transferState = lifelogState,
                                        workoutTransferState = workoutTransferState,
                                        bleAutoPullConfig = bleAutoPullConfig,
                                        savedDumps = savedDumps,
                                        savedWorkoutDumps = savedWorkoutDumps,
                                        decodedWorkouts = uiState.decodedWorkouts,
                                        inspectedDumps = uiState.inspectedDumpSections,
                                        logs = bleLogs,
                                        mcpConfig = mcpSyncConfig,
                                        activeRealDigest = activeRealDigest,
                                        isServerSyncBusy = uiState.isServerSyncBusy,
                                        serverHealthStatus = uiState.serverHealthStatus,
                                        serverHealthIsOk = uiState.serverHealthIsOk,
                                        serverLastSyncStatus = uiState.serverLastSyncStatus,
                                        serverLastSyncIsOk = uiState.serverLastSyncIsOk,
                                        workoutSyncStatus = uiState.workoutSyncStatus,
                                        workoutSyncIsOk = uiState.workoutSyncIsOk,
                                        canDownloadLifelog = controlsEnabled && isConnected && !lifelogState.isRunning && !workoutTransferState.isRunning,
                                        canDownloadWorkouts = controlsEnabled && isConnected && !lifelogState.isRunning && !workoutTransferState.isRunning,
                                        bottomContentPadding = bottomClearance + 32.dp,
                                        onAutoPullOnOpenChange = { viewModel.updateAutoPullOnOpenEnabled(it) },
                                        onDownloadLifelog = { viewModel.downloadLifelog() },
                                        onDownloadNewWorkouts = { viewModel.downloadWorkouts(downloadAllSlots = false) },
                                        onDownloadAllWorkouts = { viewModel.downloadWorkouts(downloadAllSlots = true) },
                                        onMcpBaseUrlChange = { viewModel.updateMcpBaseUrl(it) },
                                        onMcpBearerTokenChange = { viewModel.updateMcpBearerToken(it) },
                                        onMcpAutoSyncChange = { viewModel.updateMcpAutoSync(it) },
                                        onCheckMcpHealth = { viewModel.checkMcpServerHealth() },
                                        onSyncDayToMcp = { viewModel.syncActiveRealDayToMcp() },
                                        onSyncWorkoutsToMcp = { viewModel.syncRealWorkoutsToMcp() },
                                        onInspectDump = { viewModel.inspectDumpSections(it) },
                                        onOpenInDashboard = { viewModel.selectDumpForDashboard(it, switchToDashboard = true) },
                                        onOpenWorkoutDump = { viewModel.openWorkoutDumpInDetail(it) },
                                        onClearLogs = { viewModel.clearLogs() }
                                    )
                                }
                            }
                        }
                    }

                    // Full-screen tap target in Art Preview mode: tap anywhere to bring cards right back
                    if (isArtViewMode) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { isArtViewMode = false },
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Surface(
                                color = ZoroFrostedCardElevated,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, KatanaGoldBorder),
                                modifier = Modifier
                                    .navigationBarsPadding()
                                    .padding(bottom = 18.dp)
                            ) {
                                Text(
                                    text = tr(
                                        "Tap anywhere to restore cards",
                                        "Нажмите в любом месте, чтобы вернуть карточки"
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = IvoryTextPrimary.copy(alpha = 0.92f),
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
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

        uiState.selectedWorkoutForDetail?.let { workout ->
            WorkoutDetailSheet(
                workout = workout,
                onDismiss = { viewModel.closeWorkoutDetail() }
            )
        }
    }
}

@Composable
private fun LanguageTogglePill(
    language: AppLanguage,
    onClick: () -> Unit
) {
    Surface(
        color = ZoroFrostedCardElevated,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, KatanaGoldBorder),
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = language.label,
            style = MaterialTheme.typography.labelSmall,
            color = KatanaGold,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.5.sp,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ArtModeTogglePill(
    isArtViewMode: Boolean,
    onClick: () -> Unit
) {
    val accent = if (isArtViewMode) ZoroEmerald else KatanaGold
    Surface(
        color = if (isArtViewMode) ZoroFrostedCardElevated else Color(0x990C121C),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (isArtViewMode) ZoroEmeraldGlassBorder else KatanaGoldBorder
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ZoroEyeIcon(
                isWallpaperOnly = isArtViewMode,
                tint = accent,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = tr("Art", "Арт"),
                style = MaterialTheme.typography.labelSmall,
                color = if (isArtViewMode) ZoroEmerald else IvoryTextPrimary,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun TopConnectionBadge(phase: ConnectionPhase) {
    val dotColor = when (phase) {
        ConnectionPhase.CONNECTED -> ZoroEmerald
        ConnectionPhase.CONNECTING, ConnectionPhase.PAIRING -> KatanaGold
        ConnectionPhase.DISCONNECTED -> ZoroGold.copy(alpha = 0.78f)
    }
    Surface(
        color = ZoroFrostedCardElevated,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.50f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = when (phase) {
                    ConnectionPhase.CONNECTED -> "BLE"
                    ConnectionPhase.CONNECTING -> "…"
                    ConnectionPhase.PAIRING -> "PAIR"
                    ConnectionPhase.DISCONNECTED -> "OFF"
                },
                style = MaterialTheme.typography.labelSmall,
                color = dotColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private val BottomBarLabelShadow = Shadow(
    color = Color(0xCC000000),
    offset = Offset(0f, 1.5f),
    blurRadius = 4f
)

/**
 * Light, ultra-transparent frosted bottom navigation dock (~28% alpha, 1.dp subtle antique-gold
 * top hairline) so Zoro's robe and katana artwork clearly show through behind the bar.
 * Active tab renders in Zoro Emerald Green (`#49D67E`) inside a subtle emerald highlight pill with
 * a 1.dp emerald border; inactive tabs render in Zoro Katana Gold (`#D9AE48`), with crisp dark
 * text shadows keeping tab labels razor-sharp over bright parts of the wallpaper.
 */
@Composable
private fun ZoroTransparentBottomBar(
    selectedTab: CasioMainTab,
    onSelectTab: (CasioMainTab) -> Unit
) {
    val lang = LocalAppLanguage.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(BottomBarGlassBackground)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(BottomBarGoldHairline)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CasioMainTab.entries.forEach { tab ->
                val isSelected = selectedTab == tab
                val tabColor = if (isSelected) ZoroGreen else ZoroGold
                val pillShape = RoundedCornerShape(14.dp)

                Surface(
                    color = if (isSelected) ZoroGreenPill else Color.Transparent,
                    shape = pillShape,
                    border = if (isSelected) BorderStroke(1.dp, ZoroGreenPillBorder) else null,
                    modifier = Modifier
                        .weight(1f)
                        .clip(pillShape)
                        .clickable { onSelectTab(tab) }
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp)
                    ) {
                        ZoroTabNavIcon(
                            tab = tab,
                            tint = tabColor
                        )
                        Text(
                            text = tab.title(lang),
                            color = tabColor,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                shadow = BottomBarLabelShadow
                            ),
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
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
    ZoroGlassCard(
        borderColor = CrimsonSashRed.copy(alpha = 0.65f),
        containerColor = Color(0xA32B1115),
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = tr("Bluetooth permissions required", "Требуются разрешения Bluetooth"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = IvoryTextPrimary
            )
            Text(
                text = tr(
                    "Grant BLUETOOTH_SCAN and BLUETOOTH_CONNECT to discover and connect to your watch over BLE (location is not required).",
                    "Для поиска часов и подключения по BLE выдайте BLUETOOTH_SCAN и BLUETOOTH_CONNECT (геолокация не требуется)."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = IvoryTextSecondary
            )
            Button(onClick = onRequestPermissions) {
                Text(tr("Grant BLE permissions", "Выдать разрешения BLE"))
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
        containerColor = ZoroDialogSurface,
        title = { Text(tr("Pair / Re-pair Watch", "Спарить / Рипейр часов"), color = IvoryTextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = tr(
                        "Put DW-H5600 into [PAIRING] mode (hold lower-left button / Settings → Pairing), then select your watch below.",
                        "Переведите DW-H5600 в режим [PAIRING] (удержание нижней левой кнопки / Настройки → Pairing), затем выберите часы из списка."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = IvoryTextSecondary
                )

                if (selectedWatch != null) {
                    FilledTonalButton(
                        onClick = { onPairDevice(selectedWatch) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(tr("Re-pair current: ${selectedWatch.name}", "Рипейр текущих: ${selectedWatch.name}"))
                    }
                }

                if (isScanning) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = ZoroEmerald)
                }

                if (scannedDevices.isEmpty()) {
                    Text(
                        text = if (isScanning) {
                            tr("Scanning nearby BLE devices...", "Поиск BLE-устройств рядом...")
                        } else {
                            tr("No devices found.", "Устройства не найдены.")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = IvoryTextSecondary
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
                                shape = RoundedCornerShape(10.dp),
                                color = if (device.isCasioLikely) {
                                    ZoroEmeraldContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (device.isCasioLikely) ZoroEmerald.copy(alpha = 0.5f) else KatanaGoldBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPairDevice(device) }
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = device.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = IvoryTextPrimary
                                    )
                                    Text(
                                        text = "${device.address}  •  RSSI: ${device.rssi ?: "?"} dBm",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = IvoryTextSecondary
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
                Text(
                    text = if (isScanning) tr("Stop", "Стоп") else tr("Scan again", "Искать снова"),
                    color = ZoroEmerald
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Close", "Закрыть"), color = IvoryTextSecondary)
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
        containerColor = ZoroDialogSurface,
        title = { Text(tr("Alarm #${alarm.index}", "Будильник #${alarm.index}"), color = IvoryTextPrimary) },
        text = {
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                TimeStepperColumn(
                    label = tr("Hours", "Часы"),
                    value = hour,
                    onIncrement = { hour = (hour + 1) % 24 },
                    onDecrement = { hour = (hour + 23) % 24 }
                )
                Text(
                    text = ":",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = KatanaGold,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                TimeStepperColumn(
                    label = tr("Minutes", "Минуты"),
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
                Text(tr("Apply", "Применить"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Cancel", "Отмена"), color = IvoryTextSecondary)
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
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = IvoryTextSecondary)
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
            fontWeight = FontWeight.Bold,
            color = IvoryTextPrimary
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedButton(onClick = onDecrement) { Text("-1") }
            if (onDecrementFast != null) {
                OutlinedButton(onClick = onDecrementFast) { Text("-5") }
            }
        }
    }
}
