package com.example.casiobortman.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.casiobortman.CasioAppContainer
import com.example.casiobortman.ble.BleLogEntry
import com.example.casiobortman.ble.LifelogDumpSummary
import com.example.casiobortman.ble.LifelogTransferState
import com.example.casiobortman.ble.WatchConnectionSnapshot
import com.example.casiobortman.ble.WatchDeviceSummary
import com.example.casiobortman.notifications.CasioNotificationListenerService
import com.example.casiobortman.notifications.NotificationForwardingPrefs
import com.example.casiobortman.protocol.AlarmCodec
import com.example.casiobortman.protocol.DecodedLifelogDump
import com.example.casiobortman.protocol.LifelogDailyDigest
import com.example.casiobortman.protocol.LifelogDecoder
import com.example.casiobortman.protocol.LifelogDemoPayloadBuilder
import com.example.casiobortman.protocol.NotificationManagerStatus
import com.example.casiobortman.protocol.WatchAlarm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

enum class CasioMainTab(val titleRu: String) {
    DASHBOARD("Дашборд"),
    WATCH_CONTROL("Часы и Пейджер"),
    LOGS_AND_DUMPS("Логи и Дампы")
}

data class QuickFormulaPreset(
    val chipLabel: String,
    val title: String,
    val message: String
)

data class CasioUiState(
    val selectedTab: CasioMainTab = CasioMainTab.DASHBOARD,
    val selectedWatch: WatchDeviceSummary? = null,
    val alarms: List<WatchAlarm> = AlarmCodec.defaultAlarms(),
    val alarmsLoadedFromWatch: Boolean = false,
    val notificationSource: String = "Математика",
    val notificationTitle: String = "Производная",
    val notificationMessage: String = "(ln(sin x))' = cot(x)",
    val replacePreviousNotification: Boolean = true,
    val isNotificationAccessGranted: Boolean = false,
    val isOfficialCasioListenerActive: Boolean = false,
    val selectedDumpFileName: String? = null,
    val decodedDump: DecodedLifelogDump? = null,
    val selectedDate: LocalDate? = null,
    val mergedDailyDigests: Map<LocalDate, LifelogDailyDigest> = emptyMap(),
    val mergedDumpCountByDate: Map<LocalDate, Int> = emptyMap(),
    val isDemoPreviewEnabled: Boolean = false,
    val demoDecodedDump: DecodedLifelogDump? = null,
    val inspectedDumpSections: Map<String, DecodedLifelogDump> = emptyMap(),
    val isBusy: Boolean = false,
    val bannerMessage: String? = null,
    val isPairingDialogOpen: Boolean = false
)

class CasioViewModel(application: Application) : AndroidViewModel(application) {
    private val container = CasioAppContainer.get(application)
    private val bleManager = container.bleManager
    private val forwardingPrefs = container.forwardingPrefs

    val connectionSnapshot: StateFlow<WatchConnectionSnapshot> = bleManager.connectionSnapshot
    val bondedDevices: StateFlow<List<WatchDeviceSummary>> = bleManager.bondedDevices
    val scannedDevices: StateFlow<List<WatchDeviceSummary>> = bleManager.scannedDevices
    val isScanning: StateFlow<Boolean> = bleManager.isScanning
    val bleLogs: StateFlow<List<BleLogEntry>> = bleManager.bleLogs
    val lifelogState: StateFlow<LifelogTransferState> = bleManager.lifelogState
    val savedDumps: StateFlow<List<LifelogDumpSummary>> = bleManager.savedDumps
    val sentNotificationIds: StateFlow<List<Int>> = bleManager.sentNotificationIds
    val notificationManagerStatus: StateFlow<NotificationManagerStatus?> =
        bleManager.notificationManagerStatus
    val isAutoForwardingEnabled: StateFlow<Boolean> = forwardingPrefs.isEnabled
    val isListenerServiceBound: StateFlow<Boolean> = CasioNotificationListenerService.isServiceBound
    val activeForwardedCount: StateFlow<Int> = CasioNotificationListenerService.activeForwardedCount
    val lastForwardedSummary: StateFlow<String?> = CasioNotificationListenerService.lastForwardedSummary

    private val _uiState = MutableStateFlow(
        CasioUiState(
            selectedWatch = bleManager.getLastWatchSummary(),
            isNotificationAccessGranted = NotificationForwardingPrefs.isNotificationListenerAccessGranted(application),
            isOfficialCasioListenerActive = NotificationForwardingPrefs.isOfficialCasioListenerEnabled(application)
        )
    )
    val uiState: StateFlow<CasioUiState> = _uiState.asStateFlow()

    val quickFormulaPresets: List<QuickFormulaPreset> = listOf(
        QuickFormulaPreset(
            chipLabel = "(ln(sin x))' = cot(x)",
            title = "Производная",
            message = "(ln(sin x))' = cot(x)"
        ),
        QuickFormulaPreset(
            chipLabel = "∫ x·e^x dx = (x-1)e^x + C",
            title = "Интеграл",
            message = "∫ x·e^x dx = (x-1)e^x + C"
        ),
        QuickFormulaPreset(
            chipLabel = "lim (sin x)/x = 1",
            title = "Замечательный предел",
            message = "lim(x→0) (sin x)/x = 1"
        ),
        QuickFormulaPreset(
            chipLabel = "e^(iπ) + 1 = 0",
            title = "Тождество Эйлера",
            message = "e^(iπ) + 1 = 0"
        )
    )

    init {
        loadLatestDumpIfAvailable()
    }

    fun selectTab(tab: CasioMainTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun onPermissionsGranted() {
        refreshBondedDevices()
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
            setBanner("Выберите часы из списка спаренных или откройте «Спарить / Рипейр»")
            return
        }
        runAction("Подключение...") {
            bleManager.connect(
                address = target.address,
                displayName = target.name,
                pairingMode = false
            ).fold(
                onSuccess = { setBanner("Подключено к ${target.name}") },
                onFailure = { setBanner("Ошибка подключения: ${it.message}") }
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
        runAction("Пейринг...") {
            bleManager.connect(
                address = device.address,
                displayName = device.name,
                pairingMode = true
            ).fold(
                onSuccess = { setBanner("Часы ${device.name} успешно спарены и время синхронизировано") },
                onFailure = { setBanner("Ошибка пейринга: ${it.message}") }
            )
        }
    }

    fun disconnect() {
        bleManager.disconnect()
        setBanner("Отключено от часов")
    }

    fun syncTime() {
        runAction("Синхронизация времени...") {
            bleManager.syncTime().fold(
                onSuccess = { setBanner("Точное время отправлено на часы") },
                onFailure = { setBanner("Ошибка синхронизации времени: ${it.message}") }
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
        _uiState.update {
            it.copy(
                notificationSource = it.notificationSource.ifBlank { "Математика" },
                notificationTitle = preset.title,
                notificationMessage = preset.message
            )
        }
    }

    fun refreshNotificationStatus() {
        runAction("Проверка режима уведомлений (0x3D)...") {
            bleManager.refreshNotificationStatus().fold(
                onSuccess = { status ->
                    setBanner("Уведомления на часах: ${status.turningSetting} (cmd=${status.command})")
                },
                onFailure = { setBanner("Ошибка проверки 0x3D: ${it.message}") }
            )
        }
    }

    fun sendNotification() {
        val state = _uiState.value
        runAction("Отправка карточки...") {
            bleManager.sendWatchNotification(
                appName = state.notificationSource,
                title = state.notificationTitle,
                message = state.notificationMessage,
                replacePrevious = state.replacePreviousNotification
            ).fold(
                onSuccess = { id ->
                    val modeText = if (state.replacePreviousNotification) " (с заменой предыдущей)" else ""
                    setBanner("Карточка #$id отправлена на часы$modeText")
                },
                onFailure = { setBanner("Ошибка отправки карточки: ${it.message}") }
            )
        }
    }

    fun clearSentNotifications() {
        runAction("Очистка карточек на часах...") {
            bleManager.clearSentNotifications().fold(
                onSuccess = { count ->
                    if (count == 0) {
                        setBanner("Нет отправленных карточек для удаления")
                    } else {
                        setBanner("Удалено карточек с часов (event=2): $count")
                    }
                },
                onFailure = { setBanner("Ошибка очистки карточек: ${it.message}") }
            )
        }
    }

    fun readAlarms() {
        runAction("Чтение будильников...") {
            bleManager.readAlarms().fold(
                onSuccess = { alarms ->
                    _uiState.update {
                        it.copy(
                            alarms = alarms,
                            alarmsLoadedFromWatch = true,
                            bannerMessage = "Прочитаны 5 будильников с часов"
                        )
                    }
                },
                onFailure = { setBanner("Ошибка чтения будильников: ${it.message}") }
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
        runAction("Сохранение будильников...") {
            bleManager.writeAlarms(currentAlarms).fold(
                onSuccess = { setBanner("Будильники (1–5) сохранены в часы") },
                onFailure = { setBanner("Ошибка записи будильников: ${it.message}") }
            )
        }
    }

    fun downloadLifelog() {
        runAction("Выгрузка Lifelog...") {
            bleManager.downloadLifelog().fold(
                onSuccess = { dump ->
                    _uiState.update { it.copy(isDemoPreviewEnabled = false) }
                    decodeAllAndSelectDump(dump.fileName)
                    setBanner("Lifelog сохранён и расшифрован: ${dump.fileName} (${dump.sizeBytes} Б)")
                },
                onFailure = { setBanner("Ошибка выгрузки Lifelog: ${it.message}") }
            )
        }
    }

    fun toggleDemoPreview(enabled: Boolean) {
        if (!enabled) {
            _uiState.update { it.copy(isDemoPreviewEnabled = false) }
            return
        }
        viewModelScope.launch {
            val demoDecoded = _uiState.value.demoDecodedDump ?: withContext(Dispatchers.Default) {
                val syntheticBinary = LifelogDemoPayloadBuilder.buildDemoPayload(date = LocalDate.now())
                LifelogDecoder.decode(syntheticBinary)
            }
            _uiState.update {
                it.copy(
                    isDemoPreviewEnabled = true,
                    demoDecodedDump = demoDecoded
                )
            }
        }
    }

    fun selectDumpForDashboard(fileName: String, switchToDashboard: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { it.copy(isDemoPreviewEnabled = false) }
            decodeAllAndSelectDump(fileName)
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
        _uiState.update { state ->
            val latestDumpForDate = bleManager.savedDumps.value.firstOrNull { summary ->
                state.inspectedDumpSections[summary.fileName]?.days?.any { it.date == date } == true
            }
            state.copy(
                selectedDate = date,
                selectedDumpFileName = latestDumpForDate?.fileName ?: state.selectedDumpFileName,
                decodedDump = latestDumpForDate?.fileName?.let { state.inspectedDumpSections[it] } ?: state.decodedDump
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
            decodeAllAndSelectDump(latest.fileName)
        }
    }

    private suspend fun decodeAllAndSelectDump(preferredFileName: String) {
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

        // Sort chronologically oldest -> newest so LifelogDecoder.mergeDailyReports preserves morning
        // Sleep/Nightly Recharge while taking the latest afternoon/evening steps, HR, and zones.
        val chronologicalDumps = summaries
            .mapNotNull { summary -> decodedByFile[summary.fileName]?.let { summary.fileName to it } }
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

        val targetDate = selectedDecoded.days.firstOrNull()?.date ?: mergedMap.keys.firstOrNull()
        _uiState.update { state ->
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
    }

    private fun setBanner(text: String) {
        _uiState.update { it.copy(bannerMessage = text) }
    }

    private fun runAction(label: String, block: suspend () -> Unit) {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, bannerMessage = label) }
            try {
                block()
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        // Process-wide CasioBleManager stays alive for background CasioNotificationListenerService.
        bleManager.stopScan()
    }
}
