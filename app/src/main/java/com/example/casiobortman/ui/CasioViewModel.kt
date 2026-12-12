package com.example.casiobortman.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.casiobortman.CasioAppContainer
import com.example.casiobortman.ble.BleAutoPullConfig
import com.example.casiobortman.ble.BleAutoPullPolicy
import com.example.casiobortman.ble.BleLogDirection
import com.example.casiobortman.ble.BleLogEntry
import com.example.casiobortman.ble.ConnectionPhase
import com.example.casiobortman.ble.LifelogDumpSummary
import com.example.casiobortman.ble.LifelogTransferState
import com.example.casiobortman.ble.WatchConnectionSnapshot
import com.example.casiobortman.ble.WatchDeviceSummary
import com.example.casiobortman.ble.WorkoutDumpSummary
import com.example.casiobortman.ble.WorkoutTransferState
import com.example.casiobortman.notifications.CasioNotificationListenerService
import com.example.casiobortman.notifications.NotificationForwardingPrefs
import com.example.casiobortman.protocol.ActivityLog3515Decoder
import com.example.casiobortman.protocol.AlarmCodec
import com.example.casiobortman.protocol.DecodedLifelogDump
import com.example.casiobortman.protocol.DecodedWorkout
import com.example.casiobortman.protocol.LifelogDailyDigest
import com.example.casiobortman.protocol.LifelogDecoder
import com.example.casiobortman.protocol.NotificationManagerStatus
import com.example.casiobortman.protocol.WatchAlarm
import com.example.casiobortman.sync.CasioMcpSyncConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

enum class CasioMainTab(
    val titleEn: String,
    val titleRu: String
) {
    DASHBOARD("Dashboard", "Дашборд"),
    WATCH("Watch", "Часы"),
    PAGER("Pager", "Пейджер"),
    SYNC("Sync", "Синхронизация");

    fun title(lang: AppLanguage): String = lang.pick(titleEn, titleRu)
}

data class QuickFormulaPreset(
    val chipLabel: String,
    val titleEn: String,
    val titleRu: String,
    val message: String
) {
    fun title(lang: AppLanguage): String = lang.pick(titleEn, titleRu)
}

data class CasioUiState(
    val selectedTab: CasioMainTab = CasioMainTab.DASHBOARD,
    val selectedWatch: WatchDeviceSummary? = null,
    val alarms: List<WatchAlarm> = AlarmCodec.defaultAlarms(),
    val alarmsLoadedFromWatch: Boolean = false,
    val notificationSource: String = "Math",
    val notificationTitle: String = "Derivative",
    val notificationMessage: String = "(ln(sin x))' = cot(x)",
    val replacePreviousNotification: Boolean = true,
    val isNotificationAccessGranted: Boolean = false,
    val isOfficialCasioListenerActive: Boolean = false,
    val selectedDumpFileName: String? = null,
    val decodedDump: DecodedLifelogDump? = null,
    val selectedDate: LocalDate = LocalDate.now(),
    val mergedDailyDigests: Map<LocalDate, LifelogDailyDigest> = emptyMap(),
    val mergedDumpCountByDate: Map<LocalDate, Int> = emptyMap(),
    val decodedWorkouts: List<DecodedWorkout> = emptyList(),
    val selectedWorkoutForDetail: DecodedWorkout? = null,
    val showAllWorkoutsOnDashboard: Boolean = false,
    val inspectedDumpSections: Map<String, DecodedLifelogDump> = emptyMap(),
    val isServerSyncBusy: Boolean = false,
    val serverHealthStatus: String? = null,
    val serverHealthIsOk: Boolean? = null,
    val serverLastSyncStatus: String? = null,
    val serverLastSyncIsOk: Boolean? = null,
    val workoutSyncStatus: String? = null,
    val workoutSyncIsOk: Boolean? = null,
    val isBusy: Boolean = false,
    val bannerMessage: String? = null,
    val isPairingDialogOpen: Boolean = false
)

class CasioViewModel(application: Application) : AndroidViewModel(application) {
    private val container = CasioAppContainer.get(application)
    private val bleManager = container.bleManager
    private val bleAutoPullPrefs = container.bleAutoPullPrefs
    private val forwardingPrefs = container.forwardingPrefs
    private val mcpSyncPrefs = container.mcpSyncPrefs
    private val mcpSyncClient = container.mcpSyncClient
    private val uiPrefs = container.uiPrefs
    private val clock: () -> Long = { System.currentTimeMillis() }

    val appLanguage: StateFlow<AppLanguage> = uiPrefs.language
    val connectionSnapshot: StateFlow<WatchConnectionSnapshot> = bleManager.connectionSnapshot
    val bondedDevices: StateFlow<List<WatchDeviceSummary>> = bleManager.bondedDevices
    val scannedDevices: StateFlow<List<WatchDeviceSummary>> = bleManager.scannedDevices
    val isScanning: StateFlow<Boolean> = bleManager.isScanning
    val bleLogs: StateFlow<List<BleLogEntry>> = bleManager.bleLogs
    val lifelogState: StateFlow<LifelogTransferState> = bleManager.lifelogState
    val savedDumps: StateFlow<List<LifelogDumpSummary>> = bleManager.savedDumps
    val workoutTransferState: StateFlow<WorkoutTransferState> = bleManager.workoutTransferState
    val savedWorkoutDumps: StateFlow<List<WorkoutDumpSummary>> = bleManager.savedWorkoutDumps
    val sentNotificationIds: StateFlow<List<Int>> = bleManager.sentNotificationIds
    val notificationManagerStatus: StateFlow<NotificationManagerStatus?> =
        bleManager.notificationManagerStatus
    val isAutoForwardingEnabled: StateFlow<Boolean> = forwardingPrefs.isEnabled
    val isListenerServiceBound: StateFlow<Boolean> = CasioNotificationListenerService.isServiceBound
    val activeForwardedCount: StateFlow<Int> = CasioNotificationListenerService.activeForwardedCount
    val lastForwardedSummary: StateFlow<String?> = CasioNotificationListenerService.lastForwardedSummary
    val mcpSyncConfig: StateFlow<CasioMcpSyncConfig> = mcpSyncPrefs.config
    val bleAutoPullConfig: StateFlow<BleAutoPullConfig> = bleAutoPullPrefs.config

    private val initialLang: AppLanguage = uiPrefs.language.value

    private val _uiState = MutableStateFlow(
        CasioUiState(
            selectedWatch = bleManager.getLastWatchSummary(),
            notificationSource = initialLang.pick("Math", "Математика"),
            notificationTitle = initialLang.pick("Derivative", "Производная"),
            isNotificationAccessGranted = NotificationForwardingPrefs.isNotificationListenerAccessGranted(application),
            isOfficialCasioListenerActive = NotificationForwardingPrefs.isOfficialCasioListenerEnabled(application)
        )
    )
    val uiState: StateFlow<CasioUiState> = _uiState.asStateFlow()

    private val decodeWorkoutsMutex = Mutex()
    private val mcpSyncMutex = Mutex()
    private var decodedWorkoutsCache: Map<WorkoutDumpSummary, DecodedWorkout> = emptyMap()
    private var userHasManuallySelectedDate: Boolean = false
    private var isAppInForeground: Boolean = false
    private var isAutoPullRunning: Boolean = false
    private var lastAutoPullFailureEpochMs: Long = 0L
    private var autoConnectJob: Job? = null

    val quickFormulaPresets: List<QuickFormulaPreset> = listOf(
        QuickFormulaPreset(
            chipLabel = "(ln(sin x))' = cot(x)",
            titleEn = "Derivative",
            titleRu = "Производная",
            message = "(ln(sin x))' = cot(x)"
        ),
        QuickFormulaPreset(
            chipLabel = "∫ x·e^x dx = (x-1)e^x + C",
            titleEn = "Integral",
            titleRu = "Интеграл",
            message = "∫ x·e^x dx = (x-1)e^x + C"
        ),
        QuickFormulaPreset(
            chipLabel = "lim (sin x)/x = 1",
            titleEn = "Notable Limit",
            titleRu = "Замечательный предел",
            message = "lim(x→0) (sin x)/x = 1"
        ),
        QuickFormulaPreset(
            chipLabel = "e^(iπ) + 1 = 0",
            titleEn = "Euler's Identity",
            titleRu = "Тождество Эйлера",
            message = "e^(iπ) + 1 = 0"
        )
    )

    private val currentLang: AppLanguage
        get() = uiPrefs.language.value

    private fun msg(en: String, ru: String): String = currentLang.pick(en, ru)

    init {
        loadLatestDumpIfAvailable()
        observeSavedWorkoutDumps()
        loadSavedWorkouts()
        observeConnectionForAutoPull()
    }

    fun toggleLanguage() {
        val next = uiPrefs.toggleLanguage()
        _uiState.update { state ->
            val updatedSource = when (state.notificationSource) {
                "Math", "Математика" -> next.pick("Math", "Математика")
                else -> state.notificationSource
            }
            val updatedTitle = when (state.notificationTitle) {
                "Derivative", "Производная" -> next.pick("Derivative", "Производная")
                "Integral", "Интеграл" -> next.pick("Integral", "Интеграл")
                "Notable Limit", "Замечательный предел" -> next.pick("Notable Limit", "Замечательный предел")
                "Euler's Identity", "Тождество Эйлера" -> next.pick("Euler's Identity", "Тождество Эйлера")
                else -> state.notificationTitle
            }
            state.copy(
                notificationSource = updatedSource,
                notificationTitle = updatedTitle
            )
        }
    }

    fun selectTab(tab: CasioMainTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun onPermissionsGranted() {
        refreshBondedDevices()
        if (isAppInForeground) {
            autoConnectForForegroundIfNeeded()
            maybeTriggerAutoPull()
        }
    }

    fun onAppForegrounded() {
        isAppInForeground = true
        if (!hasBlePermissions()) return
        refreshBondedDevices()
        autoConnectForForegroundIfNeeded()
        maybeTriggerAutoPull()
    }

    fun onAppBackgrounded() {
        isAppInForeground = false
    }

    fun updateAutoPullOnOpenEnabled(enabled: Boolean) {
        bleAutoPullPrefs.setAutoPullOnOpenEnabled(enabled)
    }

    fun refreshBondedDevices() {
        bleManager.refreshBondedDevices()
        val bonded = bleManager.bondedDevices.value
        _uiState.update { state ->
            val current = state.selectedWatch
            val resolved = when {
                current != null -> bonded.firstOrNull { it.address.equals(current.address, true) } ?: current
                else -> bonded.firstOrNull { it.isCasioLikely } ?: bonded.firstOrNull()
            }
            state.copy(selectedWatch = resolved)
        }
    }

    fun selectWatch(device: WatchDeviceSummary) {
        _uiState.update { it.copy(selectedWatch = device, bannerMessage = null) }
    }

    fun connectSelected() {
        val target = _uiState.value.selectedWatch
        if (target == null) {
            setBanner(
                msg(
                    "Select a watch from bonded devices or open \"Pair / Re-pair\"",
                    "Выберите часы из списка спаренных или откройте «Спарить / Рипейр»"
                )
            )
            return
        }
        runAction(msg("Connecting...", "Подключение...")) {
            bleManager.connect(
                address = target.address,
                displayName = target.name,
                pairingMode = false
            ).fold(
                onSuccess = {
                    setBanner(msg("Connected to ${target.name}", "Подключено к ${target.name}"))
                },
                onFailure = {
                    setBanner(msg("Connection error: ${it.message}", "Ошибка подключения: ${it.message}"))
                }
            )
        }
    }

    fun openPairingDialog() {
        _uiState.update { it.copy(isPairingDialogOpen = true) }
        bleManager.startScan()
    }

    fun closePairingDialog() {
        bleManager.stopScan()
        _uiState.update { it.copy(isPairingDialogOpen = false) }
    }

    fun restartScan() {
        bleManager.startScan()
    }

    fun stopScan() {
        bleManager.stopScan()
    }

    fun pairWithDevice(device: WatchDeviceSummary) {
        bleManager.stopScan()
        _uiState.update {
            it.copy(
                selectedWatch = device,
                isPairingDialogOpen = false
            )
        }
        runAction(msg("Pairing...", "Пейринг...")) {
            bleManager.connect(
                address = device.address,
                displayName = device.name,
                pairingMode = true
            ).fold(
                onSuccess = {
                    setBanner(
                        msg(
                            "${device.name} paired and time synced",
                            "Часы ${device.name} успешно спарены и время синхронизировано"
                        )
                    )
                },
                onFailure = {
                    setBanner(msg("Pairing error: ${it.message}", "Ошибка пейринга: ${it.message}"))
                }
            )
        }
    }

    fun disconnect() {
        bleManager.disconnect()
        setBanner(msg("Disconnected from watch", "Отключено от часов"))
    }

    fun syncTime() {
        runAction(msg("Syncing time...", "Синхронизация времени...")) {
            bleManager.syncTime().fold(
                onSuccess = {
                    setBanner(msg("Exact time sent to watch", "Точное время отправлено на часы"))
                },
                onFailure = {
                    setBanner(msg("Time sync error: ${it.message}", "Ошибка синхронизации времени: ${it.message}"))
                }
            )
        }
    }

    fun updateNotificationSource(value: String) {
        _uiState.update { it.copy(notificationSource = value) }
    }

    fun updateNotificationTitle(value: String) {
        _uiState.update { it.copy(notificationTitle = value) }
    }

    fun updateNotificationMessage(value: String) {
        _uiState.update { it.copy(notificationMessage = value) }
    }

    fun toggleReplacePreviousNotification(enabled: Boolean) {
        _uiState.update { it.copy(replacePreviousNotification = enabled) }
    }

    fun refreshNotificationAccessStatus() {
        val app = getApplication<Application>()
        _uiState.update {
            it.copy(
                isNotificationAccessGranted = NotificationForwardingPrefs.isNotificationListenerAccessGranted(app),
                isOfficialCasioListenerActive = NotificationForwardingPrefs.isOfficialCasioListenerEnabled(app)
            )
        }
    }

    fun setAutoForwardingEnabled(enabled: Boolean) {
        forwardingPrefs.setEnabled(enabled)
    }

    fun applyFormulaPreset(preset: QuickFormulaPreset) {
        val lang = currentLang
        _uiState.update {
            it.copy(
                notificationSource = it.notificationSource.ifBlank { lang.pick("Math", "Математика") },
                notificationTitle = preset.title(lang),
                notificationMessage = preset.message
            )
        }
    }

    fun refreshNotificationStatus() {
        runAction(msg("Checking notification mode (0x3D)...", "Проверка режима уведомлений (0x3D)...")) {
            bleManager.refreshNotificationStatus().fold(
                onSuccess = { status ->
                    setBanner(
                        msg(
                            "Watch notifications: ${status.turningSetting} (cmd=${status.command})",
                            "Уведомления на часах: ${status.turningSetting} (cmd=${status.command})"
                        )
                    )
                },
                onFailure = {
                    setBanner(msg("0x3D check error: ${it.message}", "Ошибка проверки 0x3D: ${it.message}"))
                }
            )
        }
    }

    fun sendNotification() {
        val state = _uiState.value
        runAction(msg("Sending card...", "Отправка карточки...")) {
            bleManager.sendWatchNotification(
                appName = state.notificationSource,
                title = state.notificationTitle,
                message = state.notificationMessage,
                replacePrevious = state.replacePreviousNotification
            ).fold(
                onSuccess = { id ->
                    val modeText = if (state.replacePreviousNotification) {
                        msg(" (replaced previous)", " (с заменой предыдущей)")
                    } else {
                        ""
                    }
                    setBanner(
                        msg(
                            "Card #$id sent to watch$modeText",
                            "Карточка #$id отправлена на часы$modeText"
                        )
                    )
                },
                onFailure = {
                    setBanner(msg("Failed to send card: ${it.message}", "Ошибка отправки карточки: ${it.message}"))
                }
            )
        }
    }

    fun clearSentNotifications() {
        runAction(msg("Clearing cards on watch...", "Очистка карточек на часах...")) {
            bleManager.clearSentNotifications().fold(
                onSuccess = { count ->
                    if (count == 0) {
                        setBanner(msg("No sent cards to clear", "Нет отправленных карточек для удаления"))
                    } else {
                        setBanner(
                            msg(
                                "Cleared cards from watch (event=2): $count",
                                "Удалено карточек с часов (event=2): $count"
                            )
                        )
                    }
                },
                onFailure = {
                    setBanner(msg("Clear error: ${it.message}", "Ошибка очистки карточек: ${it.message}"))
                }
            )
        }
    }

    fun readAlarms() {
        runAction(msg("Reading alarms...", "Чтение будильников...")) {
            bleManager.readAlarms().fold(
                onSuccess = { alarms ->
                    _uiState.update {
                        it.copy(
                            alarms = alarms,
                            alarmsLoadedFromWatch = true,
                            bannerMessage = msg("Read 5 alarms from watch", "Прочитаны 5 будильников с часов")
                        )
                    }
                },
                onFailure = {
                    setBanner(msg("Alarm read error: ${it.message}", "Ошибка чтения будильников: ${it.message}"))
                }
            )
        }
    }

    fun updateAlarm(updated: WatchAlarm) {
        _uiState.update { state ->
            state.copy(
                alarms = state.alarms.map { if (it.index == updated.index) updated else it }
            )
        }
    }

    fun saveAlarms() {
        val currentAlarms = _uiState.value.alarms
        runAction(msg("Saving alarms...", "Сохранение будильников...")) {
            bleManager.writeAlarms(currentAlarms).fold(
                onSuccess = {
                    setBanner(msg("Alarms (1–5) saved to watch", "Будильники (1–5) сохранены в часы"))
                },
                onFailure = {
                    setBanner(msg("Alarm save error: ${it.message}", "Ошибка записи будильников: ${it.message}"))
                }
            )
        }
    }

    fun downloadLifelog() {
        runAction(msg("Downloading Lifelog...", "Выгрузка Lifelog...")) {
            pullLifelogAndAutoSync(
                triggerLabel = msg("Auto-sync", "Авто-синхронизация"),
                updateBannerOnLocalOnly = true
            ).fold(
                onSuccess = {
                    bleAutoPullPrefs.recordBlePullCompleted(clock())
                    lastAutoPullFailureEpochMs = 0L
                },
                onFailure = {
                    setBanner(msg("Lifelog download error: ${it.message}", "Ошибка выгрузки Lifelog: ${it.message}"))
                }
            )
        }
    }

    fun downloadWorkouts(downloadAllSlots: Boolean = false) {
        val label = if (downloadAllSlots) {
            msg("Downloading all workouts (slots 0..99)...", "Выгрузка всех тренировок (слоты 0..99)...")
        } else {
            msg("Downloading new workouts from watch...", "Скачивание новых тренировок с часов...")
        }
        runAction(label) {
            pullWorkoutsAndAutoSync(
                downloadAllSlots = downloadAllSlots,
                triggerLabel = msg("Workout auto-sync", "Авто-синхронизация тренировок"),
                syncCachedIfUnsynced = false,
                updateBannerOnLocalOnly = true
            ).fold(
                onSuccess = {
                    bleAutoPullPrefs.recordBlePullCompleted(clock())
                    lastAutoPullFailureEpochMs = 0L
                },
                onFailure = { err ->
                    val totalLocalWorkouts = _uiState.value.decodedWorkouts.size
                    val suffix = if (totalLocalWorkouts > 0) {
                        msg(
                            " ($totalLocalWorkouts decoded locally)",
                            " (расшифровано локально: $totalLocalWorkouts)"
                        )
                    } else {
                        ""
                    }
                    setBanner(
                        msg(
                            "Workout download error: ${err.message}$suffix",
                            "Ошибка выгрузки тренировок: ${err.message}$suffix"
                        )
                    )
                }
            )
        }
    }

    private suspend fun pullLifelogAndAutoSync(
        triggerLabel: String,
        updateBannerOnLocalOnly: Boolean
    ): Result<LifelogDumpSummary> {
        val result = bleManager.downloadLifelog()
        result.onSuccess { dump ->
            decodeAllAndSelectDump(dump.fileName, forceSelectDumpDate = true)
            val syncCfg = mcpSyncPrefs.config.value
            if (syncCfg.autoSyncAfterBleDownload && syncCfg.hasToken) {
                setBanner(
                    msg(
                        "Lifelog saved (${dump.sizeBytes} B) — auto-syncing to casio-mcp...",
                        "Lifelog сохранён (${dump.sizeBytes} Б) — авто-отправка на casio-mcp..."
                    )
                )
                pushActiveRealDayToMcpInternal(triggerLabel = triggerLabel)
            } else if (updateBannerOnLocalOnly) {
                setBanner(
                    msg(
                        "Lifelog saved & decoded: ${dump.fileName} (${dump.sizeBytes} B)",
                        "Lifelog сохранён и расшифрован: ${dump.fileName} (${dump.sizeBytes} Б)"
                    )
                )
            }
        }
        return result
    }

    private suspend fun pullWorkoutsAndAutoSync(
        downloadAllSlots: Boolean,
        triggerLabel: String,
        syncCachedIfUnsynced: Boolean,
        updateBannerOnLocalOnly: Boolean
    ): Result<List<WorkoutDumpSummary>> {
        val result = bleManager.downloadWorkouts(downloadAllSlots = downloadAllSlots)
        result.fold(
            onSuccess = { downloaded ->
                decodeAllSavedWorkoutsInternal()
                val realWorkouts = _uiState.value.decodedWorkouts.filterNot { it.isDemo }
                val totalLocalWorkouts = _uiState.value.decodedWorkouts.size
                val syncCfg = mcpSyncPrefs.config.value
                val shouldAutoSync = syncCfg.autoSyncAfterBleDownload && syncCfg.hasToken && (
                    downloaded.isNotEmpty() ||
                        (syncCachedIfUnsynced && hasUnsyncedCachedWorkouts(syncCfg, realWorkouts))
                    )
                if (shouldAutoSync) {
                    val syncBanner = if (downloaded.isNotEmpty()) {
                        msg(
                            "Downloaded ${downloaded.size} workouts — auto-syncing to casio-mcp...",
                            "Скачано тренировок: ${downloaded.size} — авто-отправка на casio-mcp..."
                        )
                    } else {
                        msg(
                            "Syncing ${realWorkouts.size} cached workouts to casio-mcp...",
                            "Отправка сохранённых тренировок (${realWorkouts.size}) на casio-mcp..."
                        )
                    }
                    setBanner(syncBanner)
                    pushRealWorkoutsToMcpInternal(triggerLabel = triggerLabel)
                } else if (updateBannerOnLocalOnly) {
                    if (downloaded.isEmpty()) {
                        if (totalLocalWorkouts > 0) {
                            setBanner(
                                msg(
                                    "No new workouts found — $totalLocalWorkouts already cached locally",
                                    "Новых тренировок не найдено — в локальном кэше уже $totalLocalWorkouts тренировок"
                                )
                            )
                        } else {
                            setBanner(
                                msg(
                                    "No saved workouts found in watch memory",
                                    "В памяти часов не найдено сохранённых тренировок"
                                )
                            )
                        }
                    } else {
                        setBanner(
                            msg(
                                "Downloaded & decoded ${downloaded.size} workouts ($totalLocalWorkouts total cached)",
                                "Загружено и расшифровано тренировок: ${downloaded.size} (всего в кэше: $totalLocalWorkouts)"
                            )
                        )
                    }
                }
            },
            onFailure = {
                decodeAllSavedWorkoutsInternal()
            }
        )
        return result
    }

    private fun observeConnectionForAutoPull() {
        viewModelScope.launch {
            bleManager.connectionSnapshot
                .map { it.phase }
                .distinctUntilChanged()
                .collect { phase ->
                    if (phase == ConnectionPhase.CONNECTED) {
                        maybeTriggerAutoPull()
                    }
                }
        }
    }

    private fun autoConnectForForegroundIfNeeded() {
        if (!isAppInForeground) return
        val state = _uiState.value
        if (state.isPairingDialogOpen || state.isBusy || isAutoPullRunning) return
        if (bleManager.connectionSnapshot.value.phase != ConnectionPhase.DISCONNECTED) return
        if (autoConnectJob?.isActive == true) return
        if (!hasBlePermissions()) return

        autoConnectJob = viewModelScope.launch {
            bleManager.connectIfDisconnectedForForeground().onSuccess { connectedNow ->
                if (connectedNow) {
                    val connectedWatch = bleManager.connectionSnapshot.value.connectedDevice
                    if (connectedWatch != null) {
                        _uiState.update { current ->
                            current.copy(selectedWatch = connectedWatch)
                        }
                    }
                }
            }
        }
    }

    private fun isTransferOrPairingRunning(): Boolean {
        val state = _uiState.value
        val phase = bleManager.connectionSnapshot.value.phase
        return state.isBusy ||
            isAutoPullRunning ||
            state.isPairingDialogOpen ||
            phase == ConnectionPhase.PAIRING ||
            phase == ConnectionPhase.CONNECTING ||
            bleManager.lifelogState.value.isRunning ||
            bleManager.workoutTransferState.value.isRunning ||
            bleManager.isScanning.value
    }

    private fun maybeTriggerAutoPull() {
        val shouldPull = BleAutoPullPolicy.shouldAutoPull(
            autoPullOnOpenEnabled = bleAutoPullPrefs.autoPullOnOpenEnabled,
            isAppInForeground = isAppInForeground,
            isBleReady = bleManager.connectionSnapshot.value.phase == ConnectionPhase.CONNECTED,
            isTransferOrPairingRunning = isTransferOrPairingRunning(),
            lastBlePullEpochMs = bleAutoPullPrefs.lastBlePullEpochMs,
            lastFailureEpochMs = lastAutoPullFailureEpochMs,
            nowEpochMs = clock()
        )
        if (!shouldPull) return

        isAutoPullRunning = true
        _uiState.update {
            it.copy(
                isBusy = true,
                bannerMessage = msg(
                    "Auto-pulling Lifelog from watch...",
                    "Авто-выгрузка Lifelog с часов..."
                )
            )
        }

        viewModelScope.launch {
            try {
                executeSequentialAutoPull()
            } finally {
                isAutoPullRunning = false
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    private suspend fun executeSequentialAutoPull() {
        bleManager.appendSyncLog(
            BleLogDirection.INFO,
            "AUTO-PULL",
            "Старт авто-выгрузки при входе: Lifelog (cat=46) → пауза 1.5с → новые тренировки (cat=28..32)"
        )

        // Step 1: Download Lifelog (cat=46), merge daily report, and chain existing casio-mcp auto-sync
        val lifelogDump = pullLifelogAndAutoSync(
            triggerLabel = msg("Auto-pull Lifelog sync", "Авто-выгрузка Lifelog"),
            updateBannerOnLocalOnly = false
        ).getOrElse { err ->
            lastAutoPullFailureEpochMs = clock()
            val message = msg(
                "Auto-pull Lifelog error: ${err.message}",
                "Ошибка авто-выгрузки Lifelog: ${err.message}"
            )
            bleManager.appendSyncLog(BleLogDirection.ERROR, "AUTO-PULL", message)
            setBanner(message)
            return
        }

        // Step 2: Delay 1.5s so watch CONVOY flash state machine closes cleanly without LOW_BUSY
        setBanner(
            msg(
                "Lifelog updated (${lifelogDump.sizeBytes} B) — checking new workouts...",
                "Lifelog обновлён (${lifelogDump.sizeBytes} Б) — проверка новых тренировок..."
            )
        )
        delay(AUTO_PULL_INTER_TRANSFER_DELAY_MS)

        if (bleManager.connectionSnapshot.value.phase != ConnectionPhase.CONNECTED) {
            lastAutoPullFailureEpochMs = clock()
            val message = msg(
                "Auto-pull paused: watch disconnected before workouts check",
                "Авто-выгрузка прервана: часы отключились до проверки тренировок"
            )
            bleManager.appendSyncLog(BleLogDirection.WARN, "AUTO-PULL", message)
            setBanner(message)
            return
        }

        // Step 3: Download New Workouts (downloadAllSlots = false, cat=28..32) and chain existing auto-sync
        val downloadedWorkouts = pullWorkoutsAndAutoSync(
            downloadAllSlots = false,
            triggerLabel = msg("Auto-pull workouts sync", "Авто-выгрузка тренировок"),
            syncCachedIfUnsynced = true,
            updateBannerOnLocalOnly = false
        ).getOrElse { err ->
            lastAutoPullFailureEpochMs = clock()
            val message = msg(
                "Auto-pull workouts error: ${err.message}",
                "Ошибка авто-выгрузки тренировок: ${err.message}"
            )
            bleManager.appendSyncLog(BleLogDirection.ERROR, "AUTO-PULL", message)
            setBanner(message)
            return
        }

        // Step 4: Record completion timestamp
        bleAutoPullPrefs.recordBlePullCompleted(clock())
        lastAutoPullFailureEpochMs = 0L

        val syncCfg = mcpSyncPrefs.config.value
        val mcpSuffix = if (syncCfg.autoSyncAfterBleDownload && syncCfg.hasToken) {
            val stateAfter = _uiState.value
            if (stateAfter.serverLastSyncIsOk == false || stateAfter.workoutSyncIsOk == false) {
                msg(" • casio-mcp sync failed (saved locally)", " • ошибка отправки в casio-mcp (сохранено локально)")
            } else {
                msg(" • synced to casio-mcp", " • отправлено в casio-mcp")
            }
        } else {
            ""
        }
        val summary = if (downloadedWorkouts.isEmpty()) {
            msg(
                "Auto-pull complete: Lifelog updated, no new workouts$mcpSuffix",
                "Авто-выгрузка завершена: Lifelog обновлён, новых тренировок нет$mcpSuffix"
            )
        } else {
            msg(
                "Auto-pull complete: Lifelog + ${downloadedWorkouts.size} new workout(s)$mcpSuffix",
                "Авто-выгрузка завершена: Lifelog + новых тренировок: ${downloadedWorkouts.size}$mcpSuffix"
            )
        }
        bleManager.appendSyncLog(BleLogDirection.INFO, "AUTO-PULL", summary)
        setBanner(summary)
    }

    private fun hasBlePermissions(): Boolean {
        val app = getApplication<Application>()
        return ContextCompat.checkSelfPermission(app, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(app, Manifest.permission.BLUETOOTH_SCAN) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun buildWorkoutsSyncSignature(
        cfg: CasioMcpSyncConfig,
        workouts: List<DecodedWorkout>
    ): String {
        val ids = workouts.map { it.workoutUid }.sorted().joinToString(",")
        return "${cfg.trimmedBaseUrl}|$ids"
    }

    private fun hasUnsyncedCachedWorkouts(
        cfg: CasioMcpSyncConfig,
        workouts: List<DecodedWorkout>
    ): Boolean {
        if (workouts.isEmpty()) return false
        return bleAutoPullPrefs.getLastSyncedWorkoutsSignature() != buildWorkoutsSyncSignature(cfg, workouts)
    }

    fun openWorkoutDetail(workout: DecodedWorkout) {
        _uiState.update { it.copy(selectedWorkoutForDetail = workout) }
    }

    fun closeWorkoutDetail() {
        _uiState.update { it.copy(selectedWorkoutForDetail = null) }
    }

    fun openWorkoutDumpInDetail(dumpId: String) {
        val existing = _uiState.value.decodedWorkouts.firstOrNull { it.dumpId == dumpId }
        if (existing != null) {
            _uiState.update { it.copy(selectedWorkoutForDetail = existing) }
            return
        }
        viewModelScope.launch {
            val decoded = withContext(Dispatchers.IO) {
                bleManager.readWorkoutBundle(dumpId)?.let { bundle ->
                    ActivityLog3515Decoder.decode(
                        slotBit = bundle.slotBit,
                        headerBytes = bundle.headerBytes,
                        dataBytes = bundle.dataBytes,
                        lapBytes = bundle.lapBytes,
                        dumpId = bundle.dumpId,
                        isDemo = false
                    )
                }
            }
            if (decoded != null) {
                _uiState.update { it.copy(selectedWorkoutForDetail = decoded) }
            }
        }
    }

    fun toggleShowAllWorkoutsOnDashboard(showAll: Boolean) {
        _uiState.update { it.copy(showAllWorkoutsOnDashboard = showAll) }
    }

    fun syncRealWorkoutsToMcp() {
        if (_uiState.value.isServerSyncBusy) return
        viewModelScope.launch {
            pushRealWorkoutsToMcpInternal(triggerLabel = msg("Workout upload", "Отправка тренировок"))
        }
    }

    private suspend fun pushRealWorkoutsToMcpInternal(triggerLabel: String) {
        val state = _uiState.value
        val cfg = mcpSyncPrefs.config.value

        val realWorkouts = state.decodedWorkouts.filterNot { it.isDemo }
        if (realWorkouts.isEmpty()) {
            val message = msg(
                "No saved workouts to sync — download them from your watch first",
                "Нет сохранённых реальных тренировок для отправки — сначала скачайте их с часов"
            )
            _uiState.update {
                it.copy(
                    workoutSyncStatus = message,
                    workoutSyncIsOk = false,
                    bannerMessage = message
                )
            }
            return
        }

        if (!cfg.hasToken) {
            val message = msg(
                "Enter your casio-mcp server Bearer token",
                "Введите Bearer-токен сервера casio-mcp"
            )
            _uiState.update {
                it.copy(
                    workoutSyncStatus = message,
                    workoutSyncIsOk = false,
                    bannerMessage = message
                )
            }
            return
        }

        mcpSyncMutex.withLock {
            _uiState.update { it.copy(isServerSyncBusy = true) }
            try {
                bleManager.appendSyncLog(
                    BleLogDirection.TX,
                    "MCP-WKT",
                    "$triggerLabel: POST ${cfg.trimmedBaseUrl}/api/v1/sync/workouts (count=${realWorkouts.size})"
                )
                mcpSyncClient.syncWorkouts(cfg, realWorkouts).fold(
                    onSuccess = { resp ->
                        bleAutoPullPrefs.setLastSyncedWorkoutsSignature(
                            buildWorkoutsSyncSignature(cfg, realWorkouts)
                        )
                        val timeNow = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"))
                        val message = msg(
                            "Workouts synced at $timeNow: ${resp.receivedCount} received (${resp.insertedCount} new, ${resp.updatedCount} updated, HTTP ${resp.httpCode})",
                            "Тренировки отправлены в $timeNow: принято ${resp.receivedCount} (новых ${resp.insertedCount}, обновл. ${resp.updatedCount}, HTTP ${resp.httpCode})"
                        )
                        bleManager.appendSyncLog(BleLogDirection.RX, "MCP-WKT", message)
                        _uiState.update {
                            it.copy(
                                workoutSyncStatus = message,
                                workoutSyncIsOk = true,
                                bannerMessage = message
                            )
                        }
                    },
                    onFailure = { err ->
                        val message = msg(
                            "Failed to sync workouts to casio-mcp: ${err.message}",
                            "Ошибка отправки тренировок на casio-mcp: ${err.message}"
                        )
                        bleManager.appendSyncLog(BleLogDirection.ERROR, "MCP-WKT", message)
                        _uiState.update {
                            it.copy(
                                workoutSyncStatus = message,
                                workoutSyncIsOk = false,
                                bannerMessage = message
                            )
                        }
                    }
                )
            } finally {
                _uiState.update { it.copy(isServerSyncBusy = false) }
            }
        }
    }

    // ---- Outbound casio-mcp sync ----

    fun updateMcpBaseUrl(url: String) {
        mcpSyncPrefs.updateBaseUrl(url)
    }

    fun updateMcpBearerToken(token: String) {
        mcpSyncPrefs.updateBearerToken(token)
    }

    fun updateMcpAutoSync(enabled: Boolean) {
        mcpSyncPrefs.updateAutoSyncAfterBleDownload(enabled)
    }

    fun checkMcpServerHealth() {
        if (_uiState.value.isServerSyncBusy) return
        val cfg = mcpSyncPrefs.config.value
        viewModelScope.launch {
            _uiState.update { it.copy(isServerSyncBusy = true) }
            bleManager.appendSyncLog(BleLogDirection.TX, "MCP", "GET ${cfg.trimmedBaseUrl}/api/v1/health")
            try {
                mcpSyncClient.checkHealth(cfg.baseUrl).fold(
                    onSuccess = { resp ->
                        val daysInfo = resp.storedDays?.let {
                            msg(" • stored days: $it", " • дней на сервере: $it")
                        }.orEmpty()
                        val summary = msg(
                            "Server online (${resp.status})$daysInfo",
                            "Сервер доступен (${resp.status})$daysInfo"
                        )
                        bleManager.appendSyncLog(BleLogDirection.RX, "MCP", "HTTP ${resp.httpCode}: $summary")
                        _uiState.update {
                            it.copy(
                                serverHealthStatus = summary,
                                serverHealthIsOk = true,
                                bannerMessage = summary
                            )
                        }
                    },
                    onFailure = { err ->
                        val message = msg(
                            "Failed to reach casio-mcp: ${err.message}",
                            "Ошибка связи с casio-mcp: ${err.message}"
                        )
                        bleManager.appendSyncLog(BleLogDirection.ERROR, "MCP", message)
                        _uiState.update {
                            it.copy(
                                serverHealthStatus = message,
                                serverHealthIsOk = false,
                                bannerMessage = message
                            )
                        }
                    }
                )
            } finally {
                _uiState.update { it.copy(isServerSyncBusy = false) }
            }
        }
    }

    fun syncActiveRealDayToMcp() {
        if (_uiState.value.isServerSyncBusy) return
        viewModelScope.launch {
            pushActiveRealDayToMcpInternal(triggerLabel = msg("Daily sync", "Отправка дня"))
        }
    }

    private suspend fun pushActiveRealDayToMcpInternal(triggerLabel: String) {
        val state = _uiState.value
        val cfg = mcpSyncPrefs.config.value

        val realDigest = DashboardCalendarNavigator.strictLifelogReportForDate(
            reportsByDate = state.mergedDailyDigests,
            selectedDate = state.selectedDate
        ) ?: state.mergedDailyDigests.values.firstOrNull()

        if (realDigest == null) {
            val message = msg(
                "No Lifelog dump available to sync — download from your watch first",
                "Нет реального дампа Lifelog для отправки — сначала скачайте данные с часов"
            )
            _uiState.update {
                it.copy(
                    serverLastSyncStatus = message,
                    serverLastSyncIsOk = false,
                    bannerMessage = message
                )
            }
            return
        }

        if (!cfg.hasToken) {
            val message = msg(
                "Enter your casio-mcp server Bearer token",
                "Введите Bearer-токен сервера casio-mcp"
            )
            _uiState.update {
                it.copy(
                    serverLastSyncStatus = message,
                    serverLastSyncIsOk = false,
                    bannerMessage = message
                )
            }
            return
        }

        mcpSyncMutex.withLock {
            _uiState.update { it.copy(isServerSyncBusy = true) }
            try {
                val dumpFileForDate = bleManager.savedDumps.value.firstOrNull { summary ->
                    state.inspectedDumpSections[summary.fileName]?.days?.any { it.date == realDigest.date } == true
                }?.fileName ?: state.selectedDumpFileName
                val rawBytes = withContext(Dispatchers.IO) {
                    dumpFileForDate?.let { bleManager.readDumpBytes(it) }
                }
                val dumpForDate = dumpFileForDate?.let { state.inspectedDumpSections[it] } ?: state.decodedDump
                val tzMinutes = dumpForDate?.timezoneOffsetMinutes ?: 0
                val capturedLocal = dumpForDate?.headerLocalTime

                bleManager.appendSyncLog(
                    BleLogDirection.TX,
                    "MCP",
                    "$triggerLabel: POST ${cfg.trimmedBaseUrl}/api/v1/sync/lifelog (${realDigest.date}, steps=${realDigest.totalSteps})"
                )

                mcpSyncClient.syncLifelogDay(
                    config = cfg,
                    digest = realDigest,
                    timezoneOffsetMinutes = tzMinutes,
                    capturedLocalTime = capturedLocal,
                    rawDumpBytes = rawBytes,
                    isDemoData = false
                ).fold(
                    onSuccess = { resp ->
                        val timeNow = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"))
                        val message = msg(
                            "Synced ${resp.reportDate} at $timeNow (HTTP ${resp.httpCode})",
                            "Отправлено за ${resp.reportDate} в $timeNow (HTTP ${resp.httpCode})"
                        )
                        bleManager.appendSyncLog(BleLogDirection.RX, "MCP", message)
                        _uiState.update {
                            it.copy(
                                serverLastSyncStatus = message,
                                serverLastSyncIsOk = true,
                                bannerMessage = message
                            )
                        }
                    },
                    onFailure = { err ->
                        val message = msg(
                            "Failed to sync to casio-mcp: ${err.message}",
                            "Ошибка отправки на casio-mcp: ${err.message}"
                        )
                        bleManager.appendSyncLog(BleLogDirection.ERROR, "MCP", message)
                        _uiState.update {
                            it.copy(
                                serverLastSyncStatus = message,
                                serverLastSyncIsOk = false,
                                bannerMessage = message
                            )
                        }
                    }
                )
            } finally {
                _uiState.update { it.copy(isServerSyncBusy = false) }
            }
        }
    }

    fun selectDumpForDashboard(fileName: String, switchToDashboard: Boolean = false) {
        viewModelScope.launch {
            decodeAllAndSelectDump(fileName, forceSelectDumpDate = true)
            if (switchToDashboard) {
                _uiState.update { it.copy(selectedTab = CasioMainTab.DASHBOARD) }
            }
        }
    }

    fun inspectDumpSections(fileName: String) {
        if (_uiState.value.inspectedDumpSections.containsKey(fileName)) return
        viewModelScope.launch {
            val decoded = withContext(Dispatchers.IO) {
                bleManager.readDumpBytes(fileName)?.let { LifelogDecoder.decode(it) }
            } ?: return@launch
            _uiState.update { state ->
                state.copy(inspectedDumpSections = state.inspectedDumpSections + (fileName to decoded))
            }
        }
    }

    fun selectDate(date: LocalDate) {
        userHasManuallySelectedDate = true
        _uiState.update { state ->
            val latestDumpForDate = bleManager.savedDumps.value.firstOrNull { summary ->
                state.inspectedDumpSections[summary.fileName]?.days?.any { it.date == date } == true
            }
            state.copy(
                selectedDate = date,
                selectedDumpFileName = latestDumpForDate?.fileName,
                decodedDump = latestDumpForDate?.fileName?.let { state.inspectedDumpSections[it] }
            )
        }
    }

    fun clearLogs() {
        bleManager.clearLogs()
    }

    fun dismissBanner() {
        _uiState.update { it.copy(bannerMessage = null) }
    }

    private fun loadLatestDumpIfAvailable() {
        bleManager.refreshSavedDumps()
        val latest = bleManager.savedDumps.value.firstOrNull() ?: return
        viewModelScope.launch {
            decodeAllAndSelectDump(latest.fileName, forceSelectDumpDate = false)
        }
    }

    private fun observeSavedWorkoutDumps() {
        viewModelScope.launch {
            bleManager.savedWorkoutDumps.collectLatest { bundles ->
                decodeWorkoutSummariesInternal(bundles)
            }
        }
    }

    private fun loadSavedWorkouts() {
        viewModelScope.launch {
            decodeAllSavedWorkoutsInternal()
        }
    }

    private suspend fun decodeAllSavedWorkoutsInternal() {
        bleManager.refreshSavedWorkoutDumps()
        decodeWorkoutSummariesInternal(bleManager.savedWorkoutDumps.value)
    }

    private suspend fun decodeWorkoutSummariesInternal(bundles: List<WorkoutDumpSummary>) {
        decodeWorkoutsMutex.withLock {
            val previousCache = decodedWorkoutsCache
            val (nextCache, decoded) = withContext(Dispatchers.IO) {
                val updatedCache = LinkedHashMap<WorkoutDumpSummary, DecodedWorkout>(bundles.size)
                val list = bundles.mapNotNull { summary ->
                    val workout = previousCache[summary] ?: bleManager.readWorkoutBundle(summary.dumpId)?.let { raw ->
                        ActivityLog3515Decoder.decode(
                            slotBit = raw.slotBit,
                            headerBytes = raw.headerBytes,
                            dataBytes = raw.dataBytes,
                            lapBytes = raw.lapBytes,
                            dumpId = raw.dumpId,
                            isDemo = false
                        )
                    }
                    if (workout != null) {
                        updatedCache[summary] = workout
                    }
                    workout
                }.sortedByDescending { it.startLocalTime }
                updatedCache to list
            }
            decodedWorkoutsCache = nextCache
            _uiState.update { state ->
                val resolvedDate = if (!userHasManuallySelectedDate) {
                    DashboardCalendarNavigator.resolveDefaultDate(
                        lifelogDates = state.mergedDailyDigests.keys,
                        workoutDates = decoded.map { it.workoutDate }.toSet()
                    )
                } else {
                    state.selectedDate
                }
                state.copy(
                    decodedWorkouts = decoded,
                    selectedDate = resolvedDate
                )
            }
        }
    }

    private suspend fun decodeAllAndSelectDump(
        preferredFileName: String,
        forceSelectDumpDate: Boolean
    ) {
        bleManager.refreshSavedDumps()
        val summaries = bleManager.savedDumps.value.take(MAX_MERGED_DUMPS)
        val existingCache = _uiState.value.inspectedDumpSections

        val decodedByFile = withContext(Dispatchers.IO) {
            val map = LinkedHashMap<String, DecodedLifelogDump>(existingCache)
            for (summary in summaries) {
                if (!map.containsKey(summary.fileName)) {
                    bleManager.readDumpBytes(summary.fileName)
                        ?.let { LifelogDecoder.decode(it) }
                        ?.let { map[summary.fileName] = it }
                }
            }
            if (!map.containsKey(preferredFileName)) {
                bleManager.readDumpBytes(preferredFileName)
                    ?.let { LifelogDecoder.decode(it) }
                    ?.let { map[preferredFileName] = it }
            }
            map
        }

        val selectedDecoded = decodedByFile[preferredFileName] ?: return

        val candidateFiles = LinkedHashMap<String, DecodedLifelogDump>()
        for (summary in summaries) {
            decodedByFile[summary.fileName]?.let { candidateFiles[summary.fileName] = it }
        }
        candidateFiles[preferredFileName] = selectedDecoded

        val chronologicalDumps = candidateFiles.entries
            .map { it.key to it.value }
            .sortedWith(
                compareBy<Pair<String, DecodedLifelogDump>> { it.second.headerLocalTime ?: it.second.headerUtcTime }
                    .thenBy { it.first }
            )

        val digestsByDate = LinkedHashMap<LocalDate, MutableList<LifelogDailyDigest>>()
        for ((_, dump) in chronologicalDumps) {
            for (day in dump.days) {
                digestsByDate.getOrPut(day.date) { mutableListOf() }.add(day)
            }
        }

        val mergedMap = LinkedHashMap<LocalDate, LifelogDailyDigest>()
        val countMap = LinkedHashMap<LocalDate, Int>()
        for (date in digestsByDate.keys.sortedDescending()) {
            val reports = digestsByDate[date].orEmpty()
            LifelogDecoder.mergeDailyReports(reports)?.let { merged ->
                mergedMap[date] = merged
                countMap[date] = reports.size
            }
        }

        _uiState.update { state ->
            val workoutDates = state.decodedWorkouts.map { it.workoutDate }.toSet()
            val targetDate = when {
                forceSelectDumpDate -> {
                    userHasManuallySelectedDate = true
                    selectedDecoded.days.firstOrNull()?.date
                        ?: DashboardCalendarNavigator.resolveDefaultDate(mergedMap.keys, workoutDates)
                }
                !userHasManuallySelectedDate -> {
                    DashboardCalendarNavigator.resolveDefaultDate(mergedMap.keys, workoutDates)
                }
                else -> state.selectedDate
            }
            state.copy(
                selectedDumpFileName = preferredFileName,
                decodedDump = selectedDecoded,
                selectedDate = targetDate,
                mergedDailyDigests = mergedMap,
                mergedDumpCountByDate = countMap,
                inspectedDumpSections = decodedByFile
            )
        }
    }

    companion object {
        private const val MAX_MERGED_DUMPS = 30
        private const val AUTO_PULL_INTER_TRANSFER_DELAY_MS = 1_500L
    }

    private fun setBanner(text: String) {
        _uiState.update { it.copy(bannerMessage = text) }
    }

    private fun runAction(label: String, block: suspend () -> Unit) {
        if (_uiState.value.isBusy || isAutoPullRunning) return
        _uiState.update { it.copy(isBusy = true, bannerMessage = label) }
        viewModelScope.launch {
            try {
                block()
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        bleManager.stopScan()
    }
}
