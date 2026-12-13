package com.example.casiobortman.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.example.casiobortman.protocol.ActivityLog3515Decoder
import com.example.casiobortman.protocol.ActivityLogProtocol
import com.example.casiobortman.protocol.AlarmCodec
import com.example.casiobortman.protocol.AllFeaturesOpcode
import com.example.casiobortman.protocol.CasioUuids
import com.example.casiobortman.protocol.HexFormat
import com.example.casiobortman.protocol.LifelogProtocol
import com.example.casiobortman.protocol.NotificationCategory
import com.example.casiobortman.protocol.NotificationCodec
import com.example.casiobortman.protocol.NotificationManagerStatus
import com.example.casiobortman.protocol.TimeSyncCodec
import com.example.casiobortman.protocol.WatchAlarm
import com.example.casiobortman.protocol.WatchNotification
import jp.co.casio.crc.CrcCalculator
import jp.co.casio.crc.NativeCasioCrcCalculator
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.time.ZonedDateTime
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * High-level Casio G-SHOCK DW-H5600-1 BLE controller orchestrating pairing/re-pair,
 * All-Features multiplexer I/O, alarms, time sync, direct watch notifications, and Lifelog download.
 */
@SuppressLint("MissingPermission")
class CasioBleManager(
    context: Context,
    private val crcCalculator: CrcCalculator = NativeCasioCrcCalculator()
) {
    private val appContext: Context = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bluetoothManager: BluetoothManager? =
        appContext.getSystemService(BluetoothManager::class.java)
    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val appIdStorage = AppIdStorage(appContext)
    private val lifelogStorage = LifelogDumpStorage(appContext)
    private val workoutStorage = WorkoutDumpStorage(appContext)

    private val logIdCounter = AtomicLong(0L)
    private val allFeaturesMutex = Mutex()
    private val connectMutex = Mutex()
    private val notificationSendMutex = Mutex()

    @Volatile
    private var lastAutoConnectFailureMillis: Long = 0L

    @Volatile
    private var pendingAllFeaturesRead: Pair<Byte, CompletableDeferred<ByteArray>>? = null

    @Volatile
    private var pendingCtmWritePrompt: CompletableDeferred<Unit>? = null

    @Volatile
    private var lastNotificationManagerStatus: NotificationManagerStatus? = null

    private var notificationCollectorJob: Job? = null
    private var disconnectCollectorJob: Job? = null
    private var activeScanCallback: ScanCallback? = null

    private val _connectionSnapshot = MutableStateFlow(WatchConnectionSnapshot())
    val connectionSnapshot: StateFlow<WatchConnectionSnapshot> = _connectionSnapshot.asStateFlow()

    private val _bondedDevices = MutableStateFlow<List<WatchDeviceSummary>>(emptyList())
    val bondedDevices: StateFlow<List<WatchDeviceSummary>> = _bondedDevices.asStateFlow()

    private val _scannedDevices = MutableStateFlow<List<WatchDeviceSummary>>(emptyList())
    val scannedDevices: StateFlow<List<WatchDeviceSummary>> = _scannedDevices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _bleLogs = MutableStateFlow<List<BleLogEntry>>(emptyList())
    val bleLogs: StateFlow<List<BleLogEntry>> = _bleLogs.asStateFlow()

    private val _lifelogState = MutableStateFlow(LifelogTransferState())
    val lifelogState: StateFlow<LifelogTransferState> = _lifelogState.asStateFlow()

    private val _savedDumps = MutableStateFlow<List<LifelogDumpSummary>>(emptyList())
    val savedDumps: StateFlow<List<LifelogDumpSummary>> = _savedDumps.asStateFlow()

    private val _workoutTransferState = MutableStateFlow(WorkoutTransferState())
    val workoutTransferState: StateFlow<WorkoutTransferState> = _workoutTransferState.asStateFlow()

    private val _savedWorkoutDumps = MutableStateFlow<List<WorkoutDumpSummary>>(emptyList())
    val savedWorkoutDumps: StateFlow<List<WorkoutDumpSummary>> = _savedWorkoutDumps.asStateFlow()

    private val _sentNotificationIds = MutableStateFlow<List<Int>>(emptyList())
    val sentNotificationIds: StateFlow<List<Int>> = _sentNotificationIds.asStateFlow()

    private val _notificationManagerStatus = MutableStateFlow<NotificationManagerStatus?>(null)
    val notificationManagerStatus: StateFlow<NotificationManagerStatus?> =
        _notificationManagerStatus.asStateFlow()

    private val transport = CasioGattTransport(appContext) { dir, tag, summary, payload ->
        appendLog(dir, tag, summary, payload)
    }

    init {
        _savedDumps.value = lifelogStorage.listDumps()
        _savedWorkoutDumps.value = workoutStorage.listBundles()
        _sentNotificationIds.value = appIdStorage.getSentNotificationIds()
    }

    fun readDumpBytes(fileName: String): ByteArray? = lifelogStorage.readDumpBytes(fileName)

    fun refreshSavedDumps() {
        _savedDumps.value = lifelogStorage.listDumps()
    }

    fun readWorkoutBundle(dumpId: String): WorkoutRawBundle? = workoutStorage.readBundle(dumpId)

    fun refreshSavedWorkoutDumps() {
        _savedWorkoutDumps.value = workoutStorage.listBundles()
    }

    fun getLastWatchSummary(): WatchDeviceSummary? {
        val mac = appIdStorage.getLastWatchAddress() ?: return null
        val name = appIdStorage.getLastWatchName() ?: "CASIO DW-H5600"
        return WatchDeviceSummary(name = name, address = mac, isBonded = false)
    }

    fun refreshBondedDevices() {
        val adapter = bluetoothAdapter
        if (adapter == null) {
            appendLog(BleLogDirection.WARN, "BT", "Bluetooth-адаптер недоступен")
            _bondedDevices.value = emptyList()
            return
        }
        val list = runCatching {
            adapter.bondedDevices.orEmpty().map { device ->
                WatchDeviceSummary(
                    name = device.name?.takeIf { it.isNotBlank() } ?: "Безымянное устройство",
                    address = device.address,
                    isBonded = true
                )
            }.sortedWith(
                compareByDescending<WatchDeviceSummary> { it.isCasioLikely }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
            )
        }.onFailure { err ->
            appendLog(BleLogDirection.ERROR, "BT", "Ошибка чтения bondedDevices: ${err.message}")
        }.getOrDefault(emptyList())
        _bondedDevices.value = list
    }

    fun startScan() {
        val scanner = bluetoothAdapter?.bluetoothLeScanner
        if (scanner == null) {
            appendLog(BleLogDirection.ERROR, "SCAN", "BLE-сканер недоступен (проверьте Bluetooth)")
            return
        }
        stopScan()
        _scannedDevices.value = emptyList()
        val discovered = LinkedHashMap<String, WatchDeviceSummary>()

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val device = result.device ?: return
                val name = result.scanRecord?.deviceName
                    ?: device.name
                    ?: return
                if (name.isBlank()) return
                val entry = WatchDeviceSummary(
                    name = name,
                    address = device.address,
                    isBonded = device.bondState == BluetoothDevice.BOND_BONDED,
                    rssi = result.rssi
                )
                discovered[device.address] = entry
                _scannedDevices.value = discovered.values.sortedWith(
                    compareByDescending<WatchDeviceSummary> { it.isCasioLikely }
                        .thenByDescending { it.rssi ?: Int.MIN_VALUE }
                )
            }

            override fun onScanFailed(errorCode: Int) {
                appendLog(BleLogDirection.ERROR, "SCAN", "Ошибка BLE-сканирования: code=$errorCode")
                _isScanning.value = false
            }
        }

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        activeScanCallback = callback
        _isScanning.value = true
        appendLog(BleLogDirection.INFO, "SCAN", "Старт BLE-сканирования (переведите часы в [PAIRING])")
        scanner.startScan(null, settings, callback)
    }

    fun stopScan() {
        val callback = activeScanCallback ?: return
        activeScanCallback = null
        _isScanning.value = false
        runCatching { bluetoothAdapter?.bluetoothLeScanner?.stopScan(callback) }
        appendLog(BleLogDirection.INFO, "SCAN", "BLE-сканирование остановлено")
    }

    suspend fun connect(
        address: String,
        displayName: String? = null,
        pairingMode: Boolean = false
    ): Result<Unit> = connectMutex.withLock {
        connectLocked(address = address, displayName = displayName, pairingMode = pairingMode)
    }

    /**
     * Ensures a live BLE connection to the last used or bonded Casio DW-H5600 watch for background
     * notification forwarding. Serialized with [connectMutex] so concurrent notifications share
     * a single connection attempt.
     */
    suspend fun ensureConnectedForAutoForward(): Result<Unit> = connectMutex.withLock {
        if (isCurrentlyConnected()) {
            return@withLock Result.success(Unit)
        }
        val now = System.currentTimeMillis()
        if (now - lastAutoConnectFailureMillis in 0L until AUTO_CONNECT_FAILURE_COOLDOWN_MS) {
            return@withLock Result.failure(
                IllegalStateException("Пауза после неудачного автоподключения к часам")
            )
        }
        if (ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_CONNECT
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return@withLock Result.failure(
                IllegalStateException("Нет разрешения BLUETOOTH_CONNECT для автопересылки")
            )
        }
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            return@withLock Result.failure(
                IllegalStateException("Bluetooth выключен")
            )
        }
        val target = resolveAutoConnectWatch(adapter)
            ?: return@withLock Result.failure(
                IllegalStateException("Нет сохранённых или спаренных часов Casio для автоподключения")
            )

        appendLog(
            BleLogDirection.INFO,
            "AUTO-PUSH",
            "Автоподключение к ${target.name} (${target.address}) для пересылки пуша..."
        )
        val result = connectLocked(
            address = target.address,
            displayName = target.name,
            pairingMode = false
        )
        if (result.isSuccess) {
            lastAutoConnectFailureMillis = 0L
        } else {
            lastAutoConnectFailureMillis = System.currentTimeMillis()
        }
        result
    }

    /**
     * Automatically connects to the saved or bonded Casio watch when the app enters foreground
     * and BLE is currently disconnected. Serialized via [connectMutex] so it never races with
     * manual connects or background notification forwarding.
     *
     * Returns `Result.success(true)` when a new connection was established, `Result.success(false)`
     * when already connected/connecting or no eligible watch/permission/adapter is available.
     */
    suspend fun connectIfDisconnectedForForeground(): Result<Boolean> = connectMutex.withLock {
        if (isCurrentlyConnected() || _connectionSnapshot.value.phase != ConnectionPhase.DISCONNECTED) {
            return@withLock Result.success(false)
        }
        if (ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_CONNECT
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return@withLock Result.success(false)
        }
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            return@withLock Result.success(false)
        }
        val target = resolveAutoConnectWatch(adapter)
            ?: return@withLock Result.success(false)

        appendLog(
            BleLogDirection.INFO,
            "AUTO-CONN",
            "Автоподключение при входе к ${target.name} (${target.address})..."
        )
        connectLocked(
            address = target.address,
            displayName = target.name,
            pairingMode = false
        ).map { true }
    }

    private suspend fun connectLocked(
        address: String,
        displayName: String? = null,
        pairingMode: Boolean = false
    ): Result<Unit> = runCatching {
        stopScan()
        val adapter = bluetoothAdapter ?: error("Bluetooth выключен или недоступен")
        val device = adapter.getRemoteDevice(address)
        val watchName = displayName?.takeIf { it.isNotBlank() }
            ?: device.name?.takeIf { it.isNotBlank() }
            ?: "CASIO DW-H5600"

        _connectionSnapshot.value = WatchConnectionSnapshot(
            phase = if (pairingMode) ConnectionPhase.PAIRING else ConnectionPhase.CONNECTING,
            statusMessage = if (pairingMode) "Пейринг с $watchName..." else "Подключение к $watchName...",
            connectedDevice = WatchDeviceSummary(
                name = watchName,
                address = address,
                isBonded = device.bondState == BluetoothDevice.BOND_BONDED
            )
        )

        lastNotificationManagerStatus = null
        transport.connect(device)

        if (pairingMode && device.bondState != BluetoothDevice.BOND_BONDED) {
            appendLog(BleLogDirection.INFO, "PAIR", "Устройство не спарено в Android — запускаем createBond()")
            _connectionSnapshot.update { it.copy(statusMessage = "Ожидание системного спаривания Bluetooth...") }
            ensureBonded(device)
        }

        val mtu = transport.requestMtu(CasioGattTransport.PREFERRED_MTU)
        _connectionSnapshot.update { it.copy(negotiatedMtu = mtu) }

        val services = transport.discoverServices()
        if (!transport.hasService(CasioUuids.CASIO_WATCH_FEATURES_SERVICE)) {
            error(
                "Сервис CASIO_WATCH_FEATURES_SERVICE (26eb000d) не найден (найдено сервисов: ${services.size})"
            )
        }

        startBackgroundListeners(device)

        transport.setNotificationEnabled(
            CasioUuids.CASIO_WATCH_FEATURES_SERVICE,
            CasioUuids.CASIO_ALL_FEATURES,
            enabled = true
        )
        if (transport.getCharacteristic(
                CasioUuids.CASIO_WATCH_FEATURES_SERVICE,
                CasioUuids.CASIO_MULTIPLE_ALL_FEATURES
            ) != null
        ) {
            runCatching {
                transport.setNotificationEnabled(
                    CasioUuids.CASIO_WATCH_FEATURES_SERVICE,
                    CasioUuids.CASIO_MULTIPLE_ALL_FEATURES,
                    enabled = true
                )
            }
        }

        val localAppId = appIdStorage.getOrCreateAppId()
        if (pairingMode) {
            performPairingHandshake(device, localAppId)
        } else {
            performReconnectHandshake(localAppId)
        }

        appIdStorage.saveLastWatch(address, watchName)
        lastAutoConnectFailureMillis = 0L
        refreshBondedDevices()

        _connectionSnapshot.update { snapshot ->
            snapshot.copy(
                phase = ConnectionPhase.CONNECTED,
                statusMessage = if (pairingMode) "Спарено и подключено" else "Подключено",
                connectedDevice = WatchDeviceSummary(
                    name = watchName,
                    address = address,
                    isBonded = device.bondState == BluetoothDevice.BOND_BONDED
                ),
                negotiatedMtu = transport.negotiatedMtu.value
            )
        }
    }.onFailure { err ->
        appendLog(BleLogDirection.ERROR, "CONN", "Ошибка подключения: ${err.message}")
        cleanupConnection("Ошибка: ${err.message ?: "неизвестная ошибка"}")
    }

    private fun resolveAutoConnectWatch(adapter: BluetoothAdapter): WatchDeviceSummary? {
        val bonded = runCatching {
            adapter.bondedDevices.orEmpty().map { device ->
                WatchDeviceSummary(
                    name = device.name?.takeIf { it.isNotBlank() } ?: "CASIO DW-H5600",
                    address = device.address,
                    isBonded = true
                )
            }
        }.getOrDefault(emptyList())

        val lastAddress = appIdStorage.getLastWatchAddress()
        if (!lastAddress.isNullOrBlank()) {
            val bondedMatch = bonded.firstOrNull { it.address.equals(lastAddress, ignoreCase = true) }
            if (bondedMatch != null) return bondedMatch
            return WatchDeviceSummary(
                name = appIdStorage.getLastWatchName() ?: "CASIO DW-H5600",
                address = lastAddress,
                isBonded = false
            )
        }
        return bonded.firstOrNull { it.isCasioLikely }
    }

    fun disconnect() {
        appendLog(BleLogDirection.INFO, "CONN", "Отключение по запросу пользователя")
        cleanupConnection("Отключено")
    }

    suspend fun readAlarms(): Result<List<WatchAlarm>> = runCatching {
        requireConnected()
        appendLog(BleLogDirection.INFO, "ALM", "Чтение 5 будильников (0x15 + 0x16)")
        val alm1Payload = readAllFeature(AllFeaturesOpcode.SETTING_FOR_ALM_1)
        val alm2Payload = readAllFeature(AllFeaturesOpcode.SETTING_FOR_ALM_2)
        val alarms = AlarmCodec.decodeAllAlarms(alm1Payload, alm2Payload)
        appendLog(
            BleLogDirection.INFO,
            "ALM",
            "Прочитаны будильники: " + alarms.joinToString { a ->
                "#${a.index} ${a.formattedTime()} ${if (!a.enabled) "OFF" else if (a.oneTime) "1x" else "ON"}"
            }
        )
        alarms
    }.onFailure { err ->
        appendLog(BleLogDirection.ERROR, "ALM", "Ошибка чтения будильников: ${err.message}")
    }

    suspend fun writeAlarms(alarms: List<WatchAlarm>): Result<Unit> = runCatching {
        requireConnected()
        require(alarms.size == AlarmCodec.TOTAL_ALARM_COUNT) {
            "Ожидается 5 будильников, передано ${alarms.size}"
        }
        val sorted = alarms.sortedBy { it.index }
        val alm1Payload = AlarmCodec.encodeAlarm1Payload(sorted.first(), applyChange = true)
        val alm2Payload = AlarmCodec.encodeAlarm2Payload(
            sorted.drop(1),
            changedIndices = setOf(2, 3, 4, 5)
        )
        appendLog(BleLogDirection.INFO, "ALM", "Запись будильника #1 (0x15)", alm1Payload)
        writeAllFeature(AllFeaturesOpcode.SETTING_FOR_ALM_1, alm1Payload)
        appendLog(BleLogDirection.INFO, "ALM", "Запись будильников #2–#5 (0x16)", alm2Payload)
        writeAllFeature(AllFeaturesOpcode.SETTING_FOR_ALM_2, alm2Payload)
        appendLog(BleLogDirection.INFO, "ALM", "Все 5 будильников записаны в часы")
    }.onFailure { err ->
        appendLog(BleLogDirection.ERROR, "ALM", "Ошибка записи будильников: ${err.message}")
    }

    suspend fun syncTime(): Result<Unit> = runCatching {
        requireConnected()
        appendLog(BleLogDirection.INFO, "TIME", "Синхронизация времени с телефоном...")

        // Follow TimeAdjustmentServerForAlwaysConnect.runUpdateTimeForced() handshake
        val promptDeferred = CompletableDeferred<Unit>()
        pendingCtmWritePrompt = promptDeferred
        try {
            runCatching {
                writeAllFeature(
                    AllFeaturesOpcode.CURRENT_TIME_MANAGER,
                    byteArrayOf(TimeSyncCodec.CTM_FORCED_TIME_ADJUST_FROM_APP)
                )
                readAllFeature(AllFeaturesOpcode.WATCH_CONDITION)
                writeAllFeature(
                    AllFeaturesOpcode.CURRENT_TIME_MANAGER,
                    byteArrayOf(TimeSyncCodec.CTM_UPDATE_CONNECTION_INTERVAL)
                )
                withTimeout(2_000L) { promptDeferred.await() }
            }.onFailure {
                appendLog(
                    BleLogDirection.INFO,
                    "TIME",
                    "Прямая запись CURRENT_TIME (0x09) без ожидания CTM-триггера"
                )
            }
        } finally {
            pendingCtmWritePrompt = null
        }

        val now = ZonedDateTime.now()
        val timePayload = TimeSyncCodec.encodeCurrentTimePayload(
            dateTime = now,
            adjustReason = TimeSyncCodec.ADJUST_REASON_MANUAL_TIME_UPDATE
        )
        writeAllFeature(AllFeaturesOpcode.CURRENT_TIME, timePayload)
        appendLog(
            BleLogDirection.INFO,
            "TIME",
            "Время синхронизировано: ${now.toLocalDateTime().withNano(0)}",
            timePayload
        )
        runCatching { readWatchConditionAndUpdate() }
        Unit
    }.onFailure { err ->
        appendLog(BleLogDirection.ERROR, "TIME", "Ошибка синхронизации времени: ${err.message}")
    }

    suspend fun refreshNotificationStatus(): Result<NotificationManagerStatus> = runCatching {
        requireConnected()
        readNotificationManagerAndUpdate()
        lastNotificationManagerStatus
            ?: error("Не удалось прочитать статус NotificationManager (0x3d)")
    }.onFailure { err ->
        appendLog(BleLogDirection.ERROR, "NOTIFY", "Ошибка чтения 0x3d: ${err.message}")
    }

    /**
     * Sends a custom text card directly to `CASIO_NOTIFICATION` (`26eb0030`) with bitwise-inverted
     * MTU chunks — without creating any local Android notification in the phone's shade.
     *
     * When [replacePrevious] is true and a previous card ID is tracked, sends `event = 2` deletion
     * for that previous ID first so study cards occupy only 1 of the watch's 10 notification slots.
     */
    suspend fun sendWatchNotification(
        appName: String,
        title: String,
        message: String,
        subtitle: String = "",
        category: NotificationCategory = NotificationCategory.OTHER,
        replacePrevious: Boolean = true
    ): Result<Int> = notificationSendMutex.withLock {
        runCatching {
            requireConnected()

            if (lastNotificationManagerStatus == null) {
                runCatching { readNotificationManagerAndUpdate() }
            }
            val nmStatus = lastNotificationManagerStatus
            if (nmStatus != null && !nmStatus.isActiveOnWatch) {
                appendLog(
                    BleLogDirection.WARN,
                    "NOTIFY",
                    "Внимание: NotificationManager на часах вернул cmd=${nmStatus.command}, turning=${nmStatus.turningSetting}"
                )
            }

            val effectiveMtu = resolveNotificationMtu()
            val previousId = if (replacePrevious) _sentNotificationIds.value.lastOrNull() else null
            if (previousId != null) {
                appendLog(
                    BleLogDirection.INFO,
                    "NOTIFY",
                    "Замена предыдущей карточки: удаление #$previousId (event=2)"
                )
                writeNotificationChunks(
                    NotificationCodec.encodeDeleteChunks(previousId, mtu = effectiveMtu)
                )
                updateTrackedNotificationIds { it.filterNot { id -> id == previousId } }
                delay(NOTIFICATION_ACTION_GAP_MS)
            }

            val newId = appIdStorage.allocateNextNotificationId()
            val notification = WatchNotification(
                id = newId,
                appName = appName.ifBlank { "CasioBortman" },
                title = title,
                subtitle = subtitle,
                message = message,
                category = category,
                cutIn = true
            )
            val chunks = NotificationCodec.encodeChunks(
                notification = notification,
                mtu = effectiveMtu,
                appNameMaxBytes = nmStatus?.appNameMaxBytes ?: -1,
                titleMaxBytes = nmStatus?.titleMaxBytes ?: -1,
                subtitleMaxBytes = nmStatus?.subtitleMaxBytes ?: -1,
                messageMaxBytes = nmStatus?.messageMaxBytes ?: -1
            )
            appendLog(
                BleLogDirection.INFO,
                "NOTIFY",
                "Отправка карточки #$newId (${chunks.size} чанк., MTU=$effectiveMtu): [$appName] $title"
            )

            writeNotificationChunks(chunks)
            updateTrackedNotificationIds { (it + newId).takeLast(NotificationCodec.WATCH_NOTIFICATION_SLOT_CAPACITY * 2) }
            appendLog(BleLogDirection.INFO, "NOTIFY", "Карточка #$newId доставлена на часы")
            newId
        }.onFailure { err ->
            appendLog(BleLogDirection.ERROR, "NOTIFY", "Ошибка отправки карточки: ${err.message}")
        }
    }

    /**
     * Forwards an Android status-bar notification from [com.example.casiobortman.notifications.CasioNotificationListenerService]
     * to the watch using a stable 32-bit [notificationId]. Auto-connects to the saved/bonded watch if disconnected.
     */
    suspend fun forwardSystemNotification(
        notificationId: Int,
        appName: String,
        title: String,
        subtitle: String = "",
        message: String,
        category: NotificationCategory,
        timestampMillis: Long = System.currentTimeMillis(),
        replaceExistingSameId: Boolean = false
    ): Result<Unit> = runCatching {
        if (!isCurrentlyConnected()) {
            ensureConnectedForAutoForward().getOrThrow()
        }
        notificationSendMutex.withLock {
            requireConnected()
            if (lastNotificationManagerStatus == null) {
                runCatching { readNotificationManagerAndUpdate() }
            }
            val nmStatus = lastNotificationManagerStatus
            val effectiveMtu = resolveNotificationMtu()

            if (replaceExistingSameId) {
                appendLog(
                    BleLogDirection.INFO,
                    "AUTO-PUSH",
                    "Обновление уведомления #$notificationId: удаление старой копии (event=2)"
                )
                writeNotificationChunks(
                    NotificationCodec.encodeDeleteChunks(notificationId, mtu = effectiveMtu)
                )
                delay(NOTIFICATION_ACTION_GAP_MS)
            }

            val notification = WatchNotification(
                id = notificationId,
                appName = appName.ifBlank { "Android" },
                title = title,
                subtitle = subtitle,
                message = message,
                category = category,
                cutIn = true,
                event = NotificationCodec.EVENT_ADDED,
                timestampMillis = timestampMillis
            )
            val chunks = NotificationCodec.encodeChunks(
                notification = notification,
                mtu = effectiveMtu,
                appNameMaxBytes = nmStatus?.appNameMaxBytes ?: -1,
                titleMaxBytes = nmStatus?.titleMaxBytes ?: -1,
                subtitleMaxBytes = nmStatus?.subtitleMaxBytes ?: -1,
                messageMaxBytes = nmStatus?.messageMaxBytes ?: -1
            )
            appendLog(
                BleLogDirection.INFO,
                "AUTO-PUSH",
                "Пересылка #$notificationId (${category.name}, ${chunks.size} чанк.): [$appName] $title"
            )
            writeNotificationChunks(chunks)
            appendLog(
                BleLogDirection.INFO,
                "AUTO-PUSH",
                "Уведомление #$notificationId доставлено на часы"
            )
        }
    }.onFailure { err ->
        appendLog(BleLogDirection.WARN, "AUTO-PUSH", "Не удалось переслать пуш #$notificationId: ${err.message}")
    }

    /**
     * Deletes a specific notification ID from the watch (`event = 2`), e.g. when the user dismisses
     * the corresponding notification on the phone.
     */
    suspend fun deleteWatchNotification(
        notificationId: Int,
        reasonTag: String = "AUTO-PUSH",
        autoConnect: Boolean = true
    ): Result<Unit> = runCatching {
        if (!isCurrentlyConnected()) {
            if (!autoConnect) {
                error("Часы не подключены")
            }
            ensureConnectedForAutoForward().getOrThrow()
        }
        notificationSendMutex.withLock {
            requireConnected()
            val effectiveMtu = resolveNotificationMtu()
            appendLog(
                BleLogDirection.INFO,
                reasonTag,
                "Удаление смахнутого уведомления #$notificationId с часов (event=2)"
            )
            writeNotificationChunks(
                NotificationCodec.encodeDeleteChunks(notificationId, mtu = effectiveMtu)
            )
        }
    }.onFailure { err ->
        appendLog(BleLogDirection.WARN, reasonTag, "Пропуск удаления #$notificationId: ${err.message}")
    }

    /**
     * Deletes all manual Pager notifications previously sent by this app from the watch via `event = 2`.
     */
    suspend fun clearSentNotifications(): Result<Int> = notificationSendMutex.withLock {
        runCatching {
            requireConnected()
            val idsToDelete = _sentNotificationIds.value
            if (idsToDelete.isEmpty()) {
                appendLog(BleLogDirection.INFO, "NOTIFY", "Нет отслеживаемых карточек для удаления")
                return@runCatching 0
            }
            val effectiveMtu = resolveNotificationMtu()
            appendLog(
                BleLogDirection.INFO,
                "NOTIFY",
                "Очистка ${idsToDelete.size} карточек с часов (event=2): $idsToDelete"
            )
            idsToDelete.forEachIndexed { index, id ->
                writeNotificationChunks(NotificationCodec.encodeDeleteChunks(id, mtu = effectiveMtu))
                updateTrackedNotificationIds { it.filterNot { tracked -> tracked == id } }
                if (index + 1 < idsToDelete.size) {
                    delay(NOTIFICATION_ACTION_GAP_MS)
                }
            }
            appendLog(BleLogDirection.INFO, "NOTIFY", "Удалено карточек с часов: ${idsToDelete.size}")
            idsToDelete.size
        }.onFailure { err ->
            appendLog(BleLogDirection.ERROR, "NOTIFY", "Ошибка очистки карточек: ${err.message}")
        }
    }

    private fun resolveNotificationMtu(): Int {
        val watchMtu = _connectionSnapshot.value.watchCondition?.watchMtu
            ?.takeIf { it > 23 }
            ?: transport.negotiatedMtu.value
        return minOf(transport.negotiatedMtu.value, watchMtu)
    }

    private suspend fun writeNotificationChunks(chunks: List<ByteArray>) {
        val char = transport.getCharacteristic(
            CasioUuids.CASIO_WATCH_FEATURES_SERVICE,
            CasioUuids.CASIO_NOTIFICATION
        ) ?: error("Характеристика CASIO_NOTIFICATION (26eb0030) не найдена")

        val writeType = if ((char.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) {
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        } else {
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        }

        chunks.forEachIndexed { index, chunk ->
            transport.writeCharacteristic(
                serviceUuid = CasioUuids.CASIO_WATCH_FEATURES_SERVICE,
                characteristicUuid = CasioUuids.CASIO_NOTIFICATION,
                payload = chunk,
                writeType = writeType
            )
            if (index + 1 < chunks.size) {
                delay(NOTIFICATION_CHUNK_INTERVAL_MS)
            }
        }
    }

    private fun updateTrackedNotificationIds(transform: (List<Int>) -> List<Int>) {
        val updated = transform(_sentNotificationIds.value)
        _sentNotificationIds.value = updated
        appIdStorage.saveSentNotificationIds(updated)
    }

    /**
     * Executes the QW3515 / DW-H5600 Lifelog download state machine (`CATEGORIES_LIFELOG = 46`)
     * over `CASIO_DATA_REQUEST_SP` (`26eb0023`) and `CASIO_CONVOY` (`26eb0024`), verifying every
     * <=512-byte block with `CalcCrcApi.crc` and saving each downloaded `.bin` chunk to
     * `filesDir/lifelog_dumps/`.
     *
     * Mirrors `WatchDataForQW3515LifelogReceiver`'s multi-pass restart (`mIsRestartLoadLifelog`):
     * when a pass returns a backlog payload (`>= 450` B — e.g. overnight raw HR in chunk 1),
     * automatically waits `1,200 ms` and performs follow-up `cat=46` passes (up to 4 total) so
     * morning computed Sleep (`0x53`) + Nightly Recharge (`0x5A`) arrive in the same pull.
     */
    suspend fun downloadLifelog(): Result<LifelogDumpSummary> = runCatching {
        requireConnected()
        if (_lifelogState.value.isRunning || _workoutTransferState.value.isRunning) {
            error("Выгрузка данных с часов уже выполняется")
        }

        _lifelogState.value = LifelogTransferState(
            isRunning = true,
            progressPercent = 0,
            statusText = "Подготовка к выгрузке Lifelog..."
        )
        appendLog(BleLogDirection.INFO, "LIFELOG", "Старт выгрузки Lifelog (категория 46 / 0x2e)")

        // Step 1: Read UserProfile (0x45) and PhysicalSettings (0x4F) once before the drain loop
        runCatching { readAllFeature(AllFeaturesOpcode.SETTING_FOR_USER_PROFILE) }
        runCatching { readAllFeature(AllFeaturesOpcode.PHYSICAL_SETTINGS) }

        val downloadedChunks = mutableListOf<LifelogDumpSummary>()

        for (passIndex in 1..LifelogProtocol.LIFELOG_MAX_PASSES) {
            if (passIndex > 1 && !isCurrentlyConnected()) {
                appendLog(
                    BleLogDirection.WARN,
                    "LIFELOG",
                    "Часы отключились перед частью $passIndex — сохраняем уже скачанные части (${downloadedChunks.size})"
                )
                break
            }

            when (val passResult = executeSingleLifelogPass(passIndex)) {
                is SingleLifelogPassResult.Downloaded -> {
                    downloadedChunks.add(passResult.summary)
                    if (LifelogProtocol.shouldContinueLifelogDrain(passIndex, passResult.sizeBytes)) {
                        appendLog(
                            BleLogDirection.INFO,
                            "LIFELOG",
                            "Часть $passIndex содержит бэклог (${passResult.sizeBytes} Б >= ${LifelogProtocol.LIFELOG_BACKLOG_DRAIN_THRESHOLD_BYTES} Б) — ждём ${LifelogProtocol.LIFELOG_MULTI_CHUNK_DELAY_MS} мс и запрашиваем часть ${passIndex + 1}/${LifelogProtocol.LIFELOG_MAX_PASSES}..."
                        )
                        _lifelogState.update {
                            it.copy(
                                isRunning = true,
                                statusText = "Загрузка части ${passIndex + 1}/${LifelogProtocol.LIFELOG_MAX_PASSES} (сон / Nightly Recharge)..."
                            )
                        }
                        delay(LifelogProtocol.LIFELOG_MULTI_CHUNK_DELAY_MS)
                    } else {
                        appendLog(
                            BleLogDirection.INFO,
                            "LIFELOG",
                            "Часть $passIndex завершена (${passResult.sizeBytes} Б) — дозагрузка не требуется"
                        )
                        break
                    }
                }

                is SingleLifelogPassResult.NoMoreData -> {
                    appendLog(
                        BleLogDirection.INFO,
                        "LIFELOG",
                        "Часть $passIndex: данных больше нет (${passResult.reason}) — выгрузка завершена (${downloadedChunks.size} част.)"
                    )
                    break
                }
            }
        }

        val latestSummary = downloadedChunks.lastOrNull()
            ?: error("Нет новых данных Lifelog на часах")
        val totalDownloadedBytes = downloadedChunks.sumOf { it.sizeBytes }
        val doneStatus = if (downloadedChunks.size > 1) {
            "Сохранено ${downloadedChunks.size} част. ($totalDownloadedBytes Б): ${latestSummary.fileName}"
        } else {
            "Сохранено: ${latestSummary.fileName} (${latestSummary.sizeBytes} Б)"
        }
        _lifelogState.value = LifelogTransferState(
            isRunning = false,
            progressPercent = 100,
            statusText = doneStatus,
            receivedBytes = totalDownloadedBytes,
            expectedTotalBytes = totalDownloadedBytes
        )
        latestSummary
    }.onFailure { err ->
        appendLog(BleLogDirection.ERROR, "LIFELOG", "Сбой выгрузки Lifelog: ${err.message}")
        _lifelogState.update {
            it.copy(
                isRunning = false,
                statusText = "Ошибка: ${err.message ?: "сбой передачи"}",
                lastError = err.message
            )
        }
    }

    private sealed class SingleLifelogPassResult {
        data class Downloaded(
            val summary: LifelogDumpSummary,
            val sizeBytes: Int
        ) : SingleLifelogPassResult()

        data class NoMoreData(val reason: String) : SingleLifelogPassResult()
    }

    private suspend fun executeSingleLifelogPass(passIndex: Int): SingleLifelogPassResult {
        val passPrefix = if (passIndex > 1) "Часть $passIndex: " else ""
        val eventChannel = Channel<GattNotification>(Channel.UNLIMITED)
        val collectorJob = scope.launch {
            transport.notifications.collect { notification ->
                if (notification.characteristicUuid == CasioUuids.CASIO_DATA_REQUEST_SP ||
                    notification.characteristicUuid == CasioUuids.CASIO_CONVOY
                ) {
                    eventChannel.trySend(notification)
                }
            }
        }

        val combinedData = ByteArrayOutputStream()
        var transferStarted = false
        var cccsEnabled = false

        try {
            // Enable CCC notifications on DATA_REQUEST_SP and CONVOY
            transport.setNotificationEnabled(
                CasioUuids.CASIO_WATCH_FEATURES_SERVICE,
                CasioUuids.CASIO_DATA_REQUEST_SP,
                enabled = true
            )
            transport.setNotificationEnabled(
                CasioUuids.CASIO_WATCH_FEATURES_SERVICE,
                CasioUuids.CASIO_CONVOY,
                enabled = true
            )
            cccsEnabled = true

            if (passIndex > 1) {
                delay(PRE_START_NOTIFICATION_DRAIN_DELAY_MS)
                drainEventChannel(eventChannel)
            }

            // Request START_TRANSACTION (0, 46, -1, -1) and CONVOY START_STATE
            _lifelogState.update { it.copy(statusText = "${passPrefix}Запрос транзакции Lifelog...") }
            writeDrsp(LifelogProtocol.encodeDrspLifelog(LifelogProtocol.DRSP_CMD_START_TRANSACTION))

            var preparationRetries = 0
            var readyForParams = false
            writeConvoy(LifelogProtocol.convoyStartState())

            while (!readyForParams) {
                val event = receiveWithTimeout(eventChannel, LIFELOG_WAIT_MS, "ожидание START_STATE / DRSP")
                when (event.characteristicUuid) {
                    CasioUuids.CASIO_CONVOY -> {
                        val kind = event.value.firstOrNull() ?: continue
                        if (kind == LifelogProtocol.CONVOY_KIND_START_STATE) {
                            val startState = event.value.getOrNull(1) ?: (-1).toByte()
                            val reason = event.value.getOrNull(2) ?: (-1).toByte()
                            if (startState == 0.toByte()) {
                                appendLog(BleLogDirection.INFO, "LIFELOG", "${passPrefix}START_STATE OK — ждём DRSP START_TRANSACTION")
                            } else if (reason == LifelogProtocol.START_REASON_IN_PREPARATION && preparationRetries < 5) {
                                preparationRetries++
                                appendLog(BleLogDirection.INFO, "LIFELOG", "${passPrefix}Часы готовят Lifelog (попытка $preparationRetries/5)...")
                                delay(2_000L)
                                writeConvoy(LifelogProtocol.convoyStartState())
                            } else if (passIndex >= 2 && LifelogProtocol.isNoMoreDataStartReason(reason)) {
                                return SingleLifelogPassResult.NoMoreData("START_STATE reason=$reason")
                            } else {
                                error(describeStartStateError(reason))
                            }
                        }
                    }

                    CasioUuids.CASIO_DATA_REQUEST_SP -> {
                        val msg = LifelogProtocol.decodeDrspLifelog(event.value)
                        when (msg.command) {
                            LifelogProtocol.DRSP_CMD_START_TRANSACTION -> {
                                readyForParams = true
                            }
                            LifelogProtocol.DRSP_CMD_ABORT_TRANSACTION -> {
                                if (passIndex >= 2) {
                                    return SingleLifelogPassResult.NoMoreData("DRSP ABORT (нет новых данных)")
                                }
                                error("Часы отклонили старт Lifelog (ABORT) — возможно, нет новых данных")
                            }
                        }
                    }
                }
            }

            // Negotiate CONVOY connection parameters & CURRENT_PARAMETER_2
            _lifelogState.update { it.copy(statusText = "${passPrefix}Согласование параметров CONVOY...") }
            writeConvoy(LifelogProtocol.convoyConnectionParameterNotChange())
            awaitConvoyKind(eventChannel, LifelogProtocol.CONVOY_KIND_CONNECTION_PARAMETER)

            writeConvoy(LifelogProtocol.convoyConnectionParameterAndroid(15_000))
            awaitConvoyKind(eventChannel, LifelogProtocol.CONVOY_KIND_CONNECTION_PARAMETER)

            writeConvoy(LifelogProtocol.convoyCurrentParameter2Zero())
            val watchParam2 = awaitConvoyKind(eventChannel, LifelogProtocol.CONVOY_KIND_CURRENT_PARAMETER_2)
            writeConvoy(watchParam2)
            awaitConvoyKind(eventChannel, LifelogProtocol.CONVOY_KIND_CURRENT_PARAMETER_2)

            // Begin sector streaming phase
            transferStarted = true
            _lifelogState.update { it.copy(statusText = "${passPrefix}Скачивание секторов Lifelog...") }
            writeDrsp(LifelogProtocol.encodeDrspLifelog(LifelogProtocol.DRSP_CMD_START_TRANSACTION))

            var currentSectorId: Byte = LifelogProtocol.INVALID_ID
            var currentSectorExpectedLen = 0
            var accumulator: LifelogProtocol.SectorAccumulator? = null
            var grandTotalBytes = 0L
            var receivedTotalBytes = 0L
            var finished = false
            var waitingNextSector = false

            while (!finished) {
                val timeout = if (waitingNextSector) 5_000L else LIFELOG_WAIT_MS
                val event = try {
                    withTimeout(timeout) { eventChannel.receive() }
                } catch (_: TimeoutCancellationException) {
                    if (waitingNextSector) {
                        appendLog(BleLogDirection.WARN, "LIFELOG", "${passPrefix}Повтор LOG_STATUS_MANAGER...")
                        writeConvoy(LifelogProtocol.convoyLogStatusManagerAllZero(14))
                        receiveWithTimeout(eventChannel, LIFELOG_WAIT_MS, "ожидание следующего сектора")
                    } else {
                        error("Таймаут ожидания данных Lifelog от часов")
                    }
                }

                when (event.characteristicUuid) {
                    CasioUuids.CASIO_DATA_REQUEST_SP -> {
                        val msg = LifelogProtocol.decodeDrspLifelog(event.value)
                        when (msg.command) {
                            LifelogProtocol.DRSP_CMD_START_TRANSACTION -> {
                                waitingNextSector = false
                                currentSectorId = msg.id
                                currentSectorExpectedLen = msg.totalLength
                                accumulator = LifelogProtocol.SectorAccumulator(
                                    expectedTotalLength = msg.totalLength,
                                    crcCalculator = crcCalculator
                                )
                                appendLog(
                                    BleLogDirection.INFO,
                                    "LIFELOG",
                                    "${passPrefix}Сектор id=0x${String.format(Locale.US, "%02x", msg.id)}, размер=${msg.totalLength} B"
                                )
                                writeDrsp(
                                    LifelogProtocol.encodeDrspLifelog(
                                        command = LifelogProtocol.DRSP_CMD_START_TRANSACTION,
                                        category = LifelogProtocol.CATEGORY_LIFELOG,
                                        id = msg.id,
                                        totalLength = msg.totalLength
                                    )
                                )
                            }

                            LifelogProtocol.DRSP_CMD_CONFIRMATION_SECTOR_END -> {
                                val acc = accumulator
                                    ?: error("Получен SECTOR_END без активного сектора")
                                if (acc.receivedBytesCount != msg.totalLength) {
                                    error(
                                        "Несовпадение длины сектора: принято ${acc.receivedBytesCount}, ожидалось ${msg.totalLength}"
                                    )
                                }
                                val sectorBytes = acc.decodedData()
                                if (currentSectorId == 0.toByte()) {
                                    LifelogProtocol.extractGrandTotalLengthFromHeaderSector(sectorBytes)
                                        ?.let { grandTotalBytes = it }
                                }
                                combinedData.write(sectorBytes)
                                receivedTotalBytes += sectorBytes.size
                                val pct = if (grandTotalBytes > 0L) {
                                    ((receivedTotalBytes * 100L) / grandTotalBytes).toInt().coerceIn(0, 100)
                                } else {
                                    0
                                }
                                _lifelogState.update {
                                    it.copy(
                                        progressPercent = pct,
                                        receivedBytes = receivedTotalBytes,
                                        expectedTotalBytes = grandTotalBytes,
                                        statusText = "${passPrefix}Скачано $receivedTotalBytes Б ($pct%)"
                                    )
                                }
                                accumulator = null
                                waitingNextSector = true

                                writeDrsp(
                                    LifelogProtocol.encodeDrspLifelog(
                                        command = LifelogProtocol.DRSP_CMD_CONFIRMATION_SECTOR_END,
                                        category = LifelogProtocol.CATEGORY_LIFELOG,
                                        id = msg.id,
                                        totalLength = msg.totalLength
                                    )
                                )
                                writeConvoy(LifelogProtocol.convoyLogStatusManagerAllZero(14))
                            }

                            LifelogProtocol.DRSP_CMD_END_TRANSACTION -> {
                                appendLog(
                                    BleLogDirection.INFO,
                                    "LIFELOG",
                                    "${passPrefix}END_TRANSACTION: всего получено $receivedTotalBytes байт"
                                )
                                finished = true
                            }

                            LifelogProtocol.DRSP_CMD_ABORT_TRANSACTION,
                            LifelogProtocol.DRSP_CMD_CONFIRMATION_SECTOR_FAIL -> {
                                error("Часы прервали передачу Lifelog (cmd=${msg.command})")
                            }
                        }
                    }

                    CasioUuids.CASIO_CONVOY -> {
                        val data = event.value
                        val kind = data.firstOrNull() ?: continue
                        when (kind) {
                            LifelogProtocol.CONVOY_KIND_AIR_DATA -> {
                                val acc = accumulator ?: continue
                                val fragment = data.copyOfRange(1, data.size)
                                when (acc.onAirDataFragment(fragment)) {
                                    LifelogProtocol.SectorReceiveResult.NEED_MORE_DATA -> Unit
                                    LifelogProtocol.SectorReceiveResult.CRC_OK -> {
                                        val liveReceived = receivedTotalBytes + acc.receivedBytesCount
                                        val pct = if (grandTotalBytes > 0L) {
                                            ((liveReceived * 100L) / grandTotalBytes).toInt().coerceIn(0, 99)
                                        } else if (currentSectorExpectedLen > 0) {
                                            ((acc.receivedBytesCount * 100) / currentSectorExpectedLen).coerceIn(0, 99)
                                        } else {
                                            0
                                        }
                                        _lifelogState.update {
                                            it.copy(
                                                progressPercent = pct,
                                                receivedBytes = liveReceived,
                                                expectedTotalBytes = grandTotalBytes,
                                                statusText = "${passPrefix}CRC OK: $liveReceived Б ($pct%)"
                                            )
                                        }
                                    }
                                    LifelogProtocol.SectorReceiveResult.CRC_NG -> {
                                        error("Ошибка CRC блока в секторе id=$currentSectorId")
                                    }
                                    LifelogProtocol.SectorReceiveResult.OVERFLOW -> {
                                        error("Переполнение буфера сектора id=$currentSectorId")
                                    }
                                }
                            }

                            LifelogProtocol.CONVOY_KIND_LOG_STATUS_MANAGER -> {
                                if (accumulator == null && waitingNextSector) {
                                    delay(300L)
                                    writeConvoy(LifelogProtocol.convoyLogStatusManagerAllZero(14))
                                }
                            }
                        }
                    }
                }
            }

            val finalBytes = combinedData.toByteArray()
            val summary = lifelogStorage.saveDump(finalBytes)
            _savedDumps.value = lifelogStorage.listDumps()
            appendLog(
                BleLogDirection.INFO,
                "LIFELOG",
                "${passPrefix}Дамп сохранён: ${summary.fileName} (${summary.sizeBytes} Б), начало: ${summary.previewHex}"
            )
            return SingleLifelogPassResult.Downloaded(summary = summary, sizeBytes = finalBytes.size)
        } catch (t: Throwable) {
            if (transport.isConnected.value && transferStarted) {
                runCatching {
                    writeConvoy(LifelogProtocol.convoyFailReason(noIssue = false))
                    writeDrsp(LifelogProtocol.encodeDrspLifelog(LifelogProtocol.DRSP_CMD_ABORT_TRANSACTION))
                }
            }
            throw t
        } finally {
            if (transport.isConnected.value && cccsEnabled) {
                runCatching {
                    writeConvoy(LifelogProtocol.convoyConnectionParameterNotChange())
                    runCatching {
                        awaitConvoyKind(eventChannel, LifelogProtocol.CONVOY_KIND_CONNECTION_PARAMETER, 2_000L)
                    }
                    writeConvoy(LifelogProtocol.convoyConnectionParameterFinish())
                    runCatching {
                        awaitConvoyKind(eventChannel, LifelogProtocol.CONVOY_KIND_CONNECTION_PARAMETER, 2_000L)
                    }
                }
                runCatching {
                    transport.setNotificationEnabled(
                        CasioUuids.CASIO_WATCH_FEATURES_SERVICE,
                        CasioUuids.CASIO_CONVOY,
                        enabled = false
                    )
                }
                runCatching {
                    transport.setNotificationEnabled(
                        CasioUuids.CASIO_WATCH_FEATURES_SERVICE,
                        CasioUuids.CASIO_DATA_REQUEST_SP,
                        enabled = false
                    )
                }
            }
            collectorJob.cancel()
            eventChannel.close()
        }
    }

    /**
     * Downloads DW-H5600-1 Activity Log workouts (categories `28..32`) over `CASIO_DATA_REQUEST_SP`
     * and `CASIO_CONVOY` in strictly non-destructive read-only mode (never writes
     * `CONVOY_KIND_LOG_STATUS_MANAGER` back to the watch so watch flash remains untouched).
     *
     * When [downloadAllSlots] is `false`, downloads slots with `isEnableLog && !isFinishedForAppTrans`,
     * automatically falling back to all `isEnableLog` slots if all enabled slots were already marked
     * transferred by another app.
     */
    suspend fun downloadWorkouts(downloadAllSlots: Boolean = false): Result<List<WorkoutDumpSummary>> = runCatching {
        requireConnected()
        if (_lifelogState.value.isRunning || _workoutTransferState.value.isRunning) {
            error("Выгрузка данных с часов уже выполняется")
        }

        _workoutTransferState.value = WorkoutTransferState(
            isRunning = true,
            progressPercent = 0,
            statusText = "Открытие сессии Activity Log (cat=28)..."
        )
        appendLog(
            BleLogDirection.INFO,
            "WORKOUT",
            "Старт выгрузки тренировок (cat=28..32, режим=${if (downloadAllSlots) "все слоты 0..99" else "новые тренировки"})"
        )

        val eventChannel = Channel<GattNotification>(Channel.UNLIMITED)
        val collectorJob = scope.launch {
            transport.notifications.collect { notification ->
                if (notification.characteristicUuid == CasioUuids.CASIO_DATA_REQUEST_SP ||
                    notification.characteristicUuid == CasioUuids.CASIO_CONVOY
                ) {
                    eventChannel.trySend(notification)
                }
            }
        }

        var cccsEnabled = false
        var sessionOpened = false
        var changedConnParam = false
        var hadError = false
        val savedBundles = mutableListOf<WorkoutDumpSummary>()

        try {
            // 1. Enable CCC on DATA_REQUEST_SP & CONVOY
            transport.setNotificationEnabled(
                CasioUuids.CASIO_WATCH_FEATURES_SERVICE,
                CasioUuids.CASIO_DATA_REQUEST_SP,
                enabled = true
            )
            transport.setNotificationEnabled(
                CasioUuids.CASIO_WATCH_FEATURES_SERVICE,
                CasioUuids.CASIO_CONVOY,
                enabled = true
            )
            cccsEnabled = true

            // Drain any pre-existing notifications (e.g. lingering 00 01 04 LOW_BUSY after an interrupted transfer)
            delay(PRE_START_NOTIFICATION_DRAIN_DELAY_MS)
            val preDrainedCount = drainEventChannel(eventChannel)
            if (preDrainedCount > 0) {
                appendLog(
                    BleLogDirection.INFO,
                    "WORKOUT",
                    "Сброшено устаревших уведомлений после включения CCC: $preDrainedCount"
                )
            }

            // 2. Open Activity Log session: DRSP(cmd=0, cat=28) + CONVOY START_STATE
            writeDrsp(
                ActivityLogProtocol.encodeDrsp(
                    command = ActivityLogProtocol.DRSP_CMD_START_TRANSACTION,
                    category = ActivityLogProtocol.CATEGORY_SESSION
                )
            )
            writeConvoy(LifelogProtocol.convoyStartState())

            var startStateRetries = 0
            var readyForParams = false
            while (!readyForParams) {
                val event = receiveWithTimeout(eventChannel, LIFELOG_WAIT_MS, "ожидание START_STATE / DRSP(cat=28)")
                when (event.characteristicUuid) {
                    CasioUuids.CASIO_CONVOY -> {
                        val kind = event.value.firstOrNull() ?: continue
                        when (kind) {
                            LifelogProtocol.CONVOY_KIND_START_STATE -> {
                                val startState = event.value.getOrNull(1) ?: (-1).toByte()
                                val reason = event.value.getOrNull(2) ?: (-1).toByte()
                                if (startState == 0.toByte()) {
                                    appendLog(BleLogDirection.INFO, "WORKOUT", "START_STATE OK (cat=28)")
                                } else if (reason == LifelogProtocol.START_REASON_IN_PREPARATION &&
                                    startStateRetries < MAX_START_STATE_RETRIES
                                ) {
                                    startStateRetries++
                                    _workoutTransferState.update {
                                        it.copy(
                                            statusText = "Часы готовят Activity Log ($startStateRetries/$MAX_START_STATE_RETRIES)..."
                                        )
                                    }
                                    appendLog(
                                        BleLogDirection.INFO,
                                        "WORKOUT",
                                        "Часы готовят Activity Log (код 7, попытка $startStateRetries/$MAX_START_STATE_RETRIES) — ждём 3 сек..."
                                    )
                                    delay(START_STATE_RETRY_DELAY_MS)
                                    drainEventChannel(eventChannel)
                                    writeConvoy(LifelogProtocol.convoyStartState())
                                } else if (reason == LifelogProtocol.START_REASON_LOW_BUSY &&
                                    startStateRetries < MAX_START_STATE_RETRIES
                                ) {
                                    startStateRetries++
                                    _workoutTransferState.update {
                                        it.copy(
                                            statusText = "Часы заняты (код 4), сброс транзакции ($startStateRetries/$MAX_START_STATE_RETRIES)..."
                                        )
                                    }
                                    appendLog(
                                        BleLogDirection.WARN,
                                        "WORKOUT",
                                        "START_STATE LOW_BUSY (код 4, попытка $startStateRetries/$MAX_START_STATE_RETRIES) — шлём ABORT(cat=28), ждём 3 сек и повторяем"
                                    )
                                    writeDrsp(
                                        ActivityLogProtocol.encodeDrsp(
                                            command = ActivityLogProtocol.DRSP_CMD_ABORT_TRANSACTION,
                                            category = ActivityLogProtocol.CATEGORY_SESSION
                                        )
                                    )
                                    delay(START_STATE_RETRY_DELAY_MS)
                                    drainEventChannel(eventChannel)
                                    writeDrsp(
                                        ActivityLogProtocol.encodeDrsp(
                                            command = ActivityLogProtocol.DRSP_CMD_START_TRANSACTION,
                                            category = ActivityLogProtocol.CATEGORY_SESSION
                                        )
                                    )
                                    writeConvoy(LifelogProtocol.convoyStartState())
                                } else {
                                    error(describeStartStateError(reason))
                                }
                            }
                            LifelogProtocol.CONVOY_KIND_FAIL_REASON -> {
                                val code = event.value.getOrNull(1)?.toInt()?.and(0xFF) ?: -1
                                error("Часы прервали старт Activity Log (failReason=$code)")
                            }
                        }
                    }

                    CasioUuids.CASIO_DATA_REQUEST_SP -> {
                        val msg = ActivityLogProtocol.decodeDrsp(event.value)
                        when (msg.command) {
                            ActivityLogProtocol.DRSP_CMD_START_TRANSACTION -> {
                                readyForParams = true
                                sessionOpened = true
                            }
                            ActivityLogProtocol.DRSP_CMD_ABORT_TRANSACTION -> {
                                error("Часы отклонили старт Activity Log (ABORT)")
                            }
                        }
                    }
                }
            }

            // 3. Negotiate CONVOY connection parameters + CurrentParameter2
            _workoutTransferState.update { it.copy(statusText = "Согласование параметров CONVOY...") }
            writeConvoy(LifelogProtocol.convoyConnectionParameterNotChange())
            awaitConvoyKind(eventChannel, LifelogProtocol.CONVOY_KIND_CONNECTION_PARAMETER)

            writeConvoy(LifelogProtocol.convoyConnectionParameterAndroid(15_000))
            awaitConvoyKind(eventChannel, LifelogProtocol.CONVOY_KIND_CONNECTION_PARAMETER)
            changedConnParam = true

            writeConvoy(LifelogProtocol.convoyCurrentParameter2Zero())
            val watchParam2 = awaitConvoyKind(eventChannel, LifelogProtocol.CONVOY_KIND_CURRENT_PARAMETER_2)
            writeConvoy(watchParam2)
            val confirmedParam2 = awaitConvoyKind(eventChannel, LifelogProtocol.CONVOY_KIND_CURRENT_PARAMETER_2)
            val paramInfo = ActivityLogProtocol.parseCurrentParameter2(confirmedParam2)
                ?: ActivityLogProtocol.parseCurrentParameter2(watchParam2)
            val sectorSize = paramInfo?.sectorSize ?: ActivityLogProtocol.FLASH_BLOCK_LENGTH
            appendLog(
                BleLogDirection.INFO,
                "WORKOUT",
                "CONVOY параметры: MTU=${paramInfo?.mtuSize ?: -1}, sectorSize=$sectorSize"
            )

            // 4. Read 1024-byte ActLogGroupHeader (cat=29, 4 x 256B non-sector)
            _workoutTransferState.update {
                it.copy(progressPercent = 4, statusText = "Чтение каталога слотов (cat=29)...")
            }
            val groupHeaderStream = ByteArrayOutputStream(ActivityLogProtocol.GROUP_HEADER_TOTAL_SIZE)
            for (chunkIndex in 0 until 4) {
                val offset = chunkIndex * ActivityLogProtocol.GROUP_HEADER_CHUNK_SIZE
                val chunk = receiveActivityLogTransfer(
                    eventChannel = eventChannel,
                    category = ActivityLogProtocol.CATEGORY_GROUP_HEADER,
                    address = offset,
                    length = ActivityLogProtocol.GROUP_HEADER_CHUNK_SIZE,
                    oneDataSize = ActivityLogProtocol.ONE_DATA_SIZE_HEADER,
                    useSector = false,
                    sectorSize = ActivityLogProtocol.GROUP_HEADER_CHUNK_SIZE
                )
                groupHeaderStream.write(chunk)
            }
            val groupHeader = ActivityLogProtocol.ActLogGroupHeaderParser(groupHeaderStream.toByteArray())
            val enabledSlots = groupHeader.enabledSlots()
            val newSlots = groupHeader.newSlots()

            appendLog(
                BleLogDirection.INFO,
                "WORKOUT",
                "Слоты в памяти часов: активных=${enabledSlots.size} ($enabledSlots), новых=${newSlots.size} ($newSlots)"
            )

            val targetSlots = when {
                downloadAllSlots -> enabledSlots
                newSlots.isNotEmpty() -> newSlots
                enabledSlots.isNotEmpty() -> {
                    appendLog(
                        BleLogDirection.INFO,
                        "WORKOUT",
                        "Все активные слоты уже помечены как выгруженные — проверяем ${enabledSlots.size} слотов против локального кэша (сначала свежие)"
                    )
                    enabledSlots
                }
                else -> emptyList()
            }

            if (targetSlots.isEmpty()) {
                _workoutTransferState.value = WorkoutTransferState(
                    isRunning = false,
                    progressPercent = 100,
                    statusText = "В памяти часов нет сохранённых тренировок"
                )
                return@runCatching emptyList()
            }

            // 5. Read 256-byte headers for each target slot (cat=30, non-sector)
            val headerEntries = mutableListOf<ActivityLogProtocol.WorkoutSlotHeaderEntry>()
            targetSlots.forEachIndexed { idx, slotBit ->
                _workoutTransferState.update {
                    it.copy(
                        progressPercent = 5 + ((idx + 1) * 10 / targetSlots.size.coerceAtLeast(1)),
                        currentSlotIndex = idx + 1,
                        totalSlotsToDownload = targetSlots.size,
                        statusText = "Чтение заголовка слота #$slotBit (${idx + 1}/${targetSlots.size})..."
                    )
                }
                val headerBytes = receiveActivityLogTransfer(
                    eventChannel = eventChannel,
                    category = ActivityLogProtocol.CATEGORY_HEADER,
                    address = ActivityLogProtocol.headerAddressForSlot(slotBit),
                    length = ActivityLogProtocol.HEADER_LENGTH,
                    oneDataSize = ActivityLogProtocol.ONE_DATA_SIZE_HEADER,
                    useSector = false,
                    sectorSize = ActivityLogProtocol.HEADER_LENGTH
                )
                val pointers = ActivityLogProtocol.parseHeaderPointers(slotBit, headerBytes)
                val startDt = ActivityLog3515Decoder.parseHeaderDateTime7(headerBytes, 33)
                headerEntries.add(
                    ActivityLogProtocol.WorkoutSlotHeaderEntry(
                        slotBit = slotBit,
                        headerBytes = headerBytes,
                        pointers = pointers,
                        sortKey = ActivityLogProtocol.headerSortKey(slotBit, headerBytes)
                    )
                )
                appendLog(
                    BleLogDirection.INFO,
                    "WORKOUT",
                    "Слот #$slotBit: start=${startDt ?: "?"}, log=${pointers.totalLogDataSize} Б @ 0x${
                        String.format(Locale.US, "%x", pointers.firstLogDataAddress)
                    }, lap=${pointers.totalLapDataSize} Б @ 0x${
                        String.format(Locale.US, "%x", pointers.firstLapDataAddress)
                    }"
                )
            }

            // Sort NEWEST FIRST so today's workouts always download in the first 5-10 seconds
            headerEntries.sortByDescending { it.sortKey }
            val entriesToDownload = ActivityLogProtocol.planWorkoutDownloads(
                headers = headerEntries,
                downloadAllSlots = downloadAllSlots,
                isAlreadyCached = { entry ->
                    workoutStorage.hasCompleteBundle(
                        slotBit = entry.slotBit,
                        headerBytes = entry.headerBytes,
                        expectedLogBytes = entry.pointers.totalLogDataSize,
                        expectedLapBytes = entry.pointers.totalLapDataSize
                    )
                }
            )
            val inspectedCount = if (downloadAllSlots) {
                headerEntries.size
            } else {
                minOf(headerEntries.size, ActivityLogProtocol.MAX_NEW_WORKOUTS_PER_BATCH)
            }
            val skippedCachedCount = (inspectedCount - entriesToDownload.size).coerceAtLeast(0)
            if (skippedCachedCount > 0) {
                appendLog(
                    BleLogDirection.INFO,
                    "WORKOUT",
                    "Кэш тренировок: пропущено уже сохранённых слотов: $skippedCachedCount, к скачиванию (сначала новые): ${entriesToDownload.size}"
                )
            }

            if (entriesToDownload.isEmpty()) {
                val statusMsg = if (skippedCachedCount > 0) {
                    "Все актуальные тренировки уже сохранены локально ($skippedCachedCount в кэше)"
                } else {
                    "Новых тренировок для скачивания не найдено"
                }
                _workoutTransferState.value = WorkoutTransferState(
                    isRunning = false,
                    progressPercent = 100,
                    statusText = statusMsg,
                    currentSlotIndex = skippedCachedCount,
                    totalSlotsToDownload = skippedCachedCount
                )
                return@runCatching emptyList()
            }

            val grandTotalBytes = entriesToDownload.sumOf {
                it.pointers.totalLogDataSize + it.pointers.totalLapDataSize
            }.coerceAtLeast(1L)
            var downloadedTotalBytes = 0L

            // 6. Download telemetry (cat=31) and lap (cat=32) linked flash blocks newest-first
            entriesToDownload.forEachIndexed { idx, entry ->
                val slotBit = entry.slotBit
                val pointers = entry.pointers

                val logBytes = if (pointers.totalLogDataSize > 0L) {
                    downloadLinkedFlashBlocks(
                        eventChannel = eventChannel,
                        category = ActivityLogProtocol.CATEGORY_LOG_DATA,
                        firstAddress = pointers.firstLogDataAddress,
                        totalExpectedBytes = pointers.totalLogDataSize,
                        sectorSize = sectorSize,
                        slotIndex = idx + 1,
                        totalSlots = entriesToDownload.size,
                        slotBit = slotBit,
                        phaseLabel = "телеметрия",
                        baseDownloadedBytes = downloadedTotalBytes,
                        grandTotalBytes = grandTotalBytes
                    ) { added ->
                        downloadedTotalBytes += added
                    }
                } else {
                    ByteArray(0)
                }

                val lapBytes = if (pointers.totalLapDataSize > 0L) {
                    downloadLinkedFlashBlocks(
                        eventChannel = eventChannel,
                        category = ActivityLogProtocol.CATEGORY_LAP_DATA,
                        firstAddress = pointers.firstLapDataAddress,
                        totalExpectedBytes = pointers.totalLapDataSize,
                        sectorSize = sectorSize,
                        slotIndex = idx + 1,
                        totalSlots = entriesToDownload.size,
                        slotBit = slotBit,
                        phaseLabel = "круги",
                        baseDownloadedBytes = downloadedTotalBytes,
                        grandTotalBytes = grandTotalBytes
                    ) { added ->
                        downloadedTotalBytes += added
                    }
                } else {
                    ByteArray(0)
                }

                // NON-DESTRUCTIVE: do NOT send ConvoyData.createFromLogStatusManager (kind=7)!
                val saved = workoutStorage.saveWorkoutBundle(
                    slotBit = slotBit,
                    headerBytes = entry.headerBytes,
                    dataBytes = logBytes.takeIf { it.isNotEmpty() },
                    lapBytes = lapBytes.takeIf { it.isNotEmpty() }
                )
                savedBundles.add(saved)
                _savedWorkoutDumps.value = workoutStorage.listBundles()
                appendLog(
                    BleLogDirection.INFO,
                    "WORKOUT",
                    "Сохранён дамп ${saved.dumpId}: header=${saved.headerSizeBytes} Б, data=${saved.dataSizeBytes} Б, lap=${saved.lapSizeBytes} Б"
                )
            }

            val doneText = if (skippedCachedCount > 0) {
                "Загружено новых: ${savedBundles.size}, пропущено из кэша: $skippedCachedCount (память часов не очищалась)"
            } else {
                "Загружено тренировок: ${savedBundles.size} (память часов не очищалась)"
            }
            _workoutTransferState.value = WorkoutTransferState(
                isRunning = false,
                progressPercent = 100,
                statusText = doneText,
                currentSlotIndex = savedBundles.size,
                totalSlotsToDownload = entriesToDownload.size,
                receivedBytes = downloadedTotalBytes,
                expectedTotalBytes = grandTotalBytes
            )
            savedBundles
        } catch (t: Throwable) {
            hadError = true
            if (transport.isConnected.value && sessionOpened) {
                withContext(NonCancellable) {
                    runCatching {
                        writeConvoy(LifelogProtocol.convoyFailReason(noIssue = false))
                    }
                    // Match Casio WatchDataForQW3515LogReceiver.startCloseSequence (line 2101):
                    // wait 3s so watch halts flash air-data streaming before restoring connection
                    // parameters and sending DRSP(cmd=3, cat=28).
                    delay(CLOSE_SEQUENCE_ERROR_DELAY_MS)
                    drainEventChannel(eventChannel)
                }
            }
            throw t
        } finally {
            if (transport.isConnected.value && cccsEnabled) {
                withContext(NonCancellable) {
                    if (changedConnParam) {
                        runCatching {
                            writeConvoy(LifelogProtocol.convoyConnectionParameterNotChange())
                            runCatching {
                                awaitConvoyKind(eventChannel, LifelogProtocol.CONVOY_KIND_CONNECTION_PARAMETER, 2_000L)
                            }
                            writeConvoy(LifelogProtocol.convoyConnectionParameterFinish())
                            runCatching {
                                awaitConvoyKind(eventChannel, LifelogProtocol.CONVOY_KIND_CONNECTION_PARAMETER, 2_000L)
                            }
                        }
                    }
                    if (sessionOpened) {
                        runCatching {
                            val closeCmd = if (hadError) {
                                ActivityLogProtocol.DRSP_CMD_ABORT_TRANSACTION
                            } else {
                                ActivityLogProtocol.DRSP_CMD_END_TRANSACTION
                            }
                            writeDrsp(
                                ActivityLogProtocol.encodeDrsp(
                                    command = closeCmd,
                                    category = ActivityLogProtocol.CATEGORY_SESSION
                                )
                            )
                        }
                    }
                    runCatching {
                        transport.setNotificationEnabled(
                            CasioUuids.CASIO_WATCH_FEATURES_SERVICE,
                            CasioUuids.CASIO_CONVOY,
                            enabled = false
                        )
                    }
                    runCatching {
                        transport.setNotificationEnabled(
                            CasioUuids.CASIO_WATCH_FEATURES_SERVICE,
                            CasioUuids.CASIO_DATA_REQUEST_SP,
                            enabled = false
                        )
                    }
                }
            }
            collectorJob.cancel()
            eventChannel.close()
        }
    }.onFailure { err ->
        appendLog(BleLogDirection.ERROR, "WORKOUT", "Сбой выгрузки тренировок: ${err.message}")
        _workoutTransferState.update {
            it.copy(
                isRunning = false,
                statusText = "Ошибка: ${err.message ?: "сбой передачи"}",
                lastError = err.message
            )
        }
    }

    private suspend fun downloadLinkedFlashBlocks(
        eventChannel: Channel<GattNotification>,
        category: Byte,
        firstAddress: Int,
        totalExpectedBytes: Long,
        sectorSize: Int,
        slotIndex: Int,
        totalSlots: Int,
        slotBit: Int,
        phaseLabel: String,
        baseDownloadedBytes: Long,
        grandTotalBytes: Long,
        onBlockBytesAdded: (Long) -> Unit
    ): ByteArray {
        val output = ByteArrayOutputStream()
        var accumulatedEnabled = 0L
        var currentAddress = firstAddress
        val visitedAddresses = HashSet<Int>()
        var blockCounter = 0

        while (accumulatedEnabled < totalExpectedBytes && blockCounter < MAX_LINKED_FLASH_BLOCKS) {
            if (!visitedAddresses.add(currentAddress)) {
                appendLog(
                    BleLogDirection.WARN,
                    "WORKOUT",
                    "Обнаружен повтор адреса блока 0x${String.format(Locale.US, "%x", currentAddress)} (cat=$category) — остановка цепочки"
                )
                break
            }
            blockCounter++

            val blockBytes = receiveActivityLogTransfer(
                eventChannel = eventChannel,
                category = category,
                address = currentAddress,
                length = ActivityLogProtocol.FLASH_BLOCK_LENGTH,
                oneDataSize = ActivityLogProtocol.ONE_DATA_SIZE_BLOCK,
                useSector = true,
                sectorSize = sectorSize,
                hasNextBlockPredicate = { rawBlock ->
                    val parser = ActivityLogProtocol.BlockDataParser(rawBlock)
                    (accumulatedEnabled + parser.enabledSize) < totalExpectedBytes && parser.hasNextBlock
                }
            )

            val parser = ActivityLogProtocol.BlockDataParser(blockBytes)
            val enabledData = parser.enabledData()
            output.write(enabledData)
            accumulatedEnabled += enabledData.size
            onBlockBytesAdded(enabledData.size.toLong())

            val liveTotal = baseDownloadedBytes + accumulatedEnabled
            val pct = (15 + ((liveTotal * 84L) / grandTotalBytes.coerceAtLeast(1L))).toInt().coerceIn(15, 99)
            _workoutTransferState.update {
                it.copy(
                    progressPercent = pct,
                    currentSlotIndex = slotIndex,
                    totalSlotsToDownload = totalSlots,
                    receivedBytes = liveTotal,
                    expectedTotalBytes = grandTotalBytes,
                    statusText = "Слот #$slotBit ($slotIndex/$totalSlots): $phaseLabel • $accumulatedEnabled/$totalExpectedBytes Б ($pct%)"
                )
            }

            if (accumulatedEnabled >= totalExpectedBytes || !parser.hasNextBlock) {
                break
            }
            currentAddress = parser.nextBlockAddress
        }

        val allEnabled = output.toByteArray()
        val targetLen = totalExpectedBytes.coerceAtMost(allEnabled.size.toLong()).toInt()
        return if (targetLen in 0 until allEnabled.size) {
            allEnabled.copyOf(targetLen)
        } else {
            allEnabled
        }
    }

    /**
     * Executes a single `WatchDataForQW3515LogReceiver.startReceiveData` sub-transaction
     * for `cat = 29, 30, 31, 32` with CRC16 verification, sector restart retries, and
     * exact `hasNextBlock` transition semantics.
     */
    private suspend fun receiveActivityLogTransfer(
        eventChannel: Channel<GattNotification>,
        category: Byte,
        address: Int,
        length: Int,
        oneDataSize: Int,
        useSector: Boolean,
        sectorSize: Int,
        hasNextBlockPredicate: (ByteArray) -> Boolean = { false }
    ): ByteArray {
        writeDrsp(
            ActivityLogProtocol.encodeDrsp(
                command = ActivityLogProtocol.DRSP_CMD_START_TRANSACTION,
                category = category,
                address = address,
                length = length
            )
        )

        var accumulator: ActivityLogProtocol.ActivityLogReceiveAccumulator? = null
        var mismatchCrcCount = 0
        var mismatchSectorCount = 0
        var mismatchSizeCount = 0
        var waitingRestart = false

        while (true) {
            val event = receiveWithTimeout(
                eventChannel,
                LIFELOG_WAIT_MS,
                "cat=$category @ 0x${String.format(Locale.US, "%x", address)}"
            )
            when (event.characteristicUuid) {
                CasioUuids.CASIO_DATA_REQUEST_SP -> {
                    val msg = ActivityLogProtocol.decodeDrsp(event.value)
                    when (msg.command) {
                        ActivityLogProtocol.DRSP_CMD_START_TRANSACTION -> {
                            waitingRestart = false
                            accumulator = ActivityLogProtocol.ActivityLogReceiveAccumulator(
                                totalLength = length,
                                sectorSize = if (useSector) sectorSize else length,
                                oneDataSize = oneDataSize,
                                useSector = useSector,
                                crcCalculator = crcCalculator
                            )
                        }

                        ActivityLogProtocol.DRSP_CMD_RESTART_SECTOR -> {
                            val acc = accumulator ?: error("RESTART_SECTOR без активного буфера (cat=$category)")
                            waitingRestart = false
                            acc.onRestartSector()
                        }

                        ActivityLogProtocol.DRSP_CMD_CONFIRMATION_SECTOR_END -> {
                            val acc = accumulator ?: error("SECTOR_END без активного буфера (cat=$category)")
                            if (!acc.onSectorEnd()) {
                                mismatchSectorCount++
                                writeDrsp(ActivityLogProtocol.encodeDrsp(ActivityLogProtocol.DRSP_CMD_CONFIRMATION_SECTOR_FAIL, category))
                                if (mismatchSectorCount >= 2) {
                                    error("Ошибка размера сектора (cat=$category)")
                                }
                                waitingRestart = true
                                writeDrsp(ActivityLogProtocol.encodeDrsp(ActivityLogProtocol.DRSP_CMD_RESTART_SECTOR, category))
                            } else {
                                mismatchCrcCount = 0
                                mismatchSectorCount = 0
                                writeDrsp(ActivityLogProtocol.encodeDrsp(ActivityLogProtocol.DRSP_CMD_CONFIRMATION_SECTOR_END, category))
                                if (acc.isReceivedAllData) {
                                    val blockData = acc.allData()
                                    if (useSector && hasNextBlockPredicate(blockData)) {
                                        // Casio moves straight to the next block without cmd=4 when hasNextBlock is true
                                        return blockData
                                    }
                                    writeDrsp(ActivityLogProtocol.encodeDrsp(ActivityLogProtocol.DRSP_CMD_END_TRANSACTION, category))
                                    return blockData
                                }
                            }
                        }

                        ActivityLogProtocol.DRSP_CMD_CONFIRMATION_ALL_DATA -> {
                            val acc = accumulator ?: error("CONFIRMATION_ALL_DATA без буфера (cat=$category)")
                            if (!acc.isSectorEnd) {
                                acc.onSectorEnd()
                            }
                            if (acc.isReceivedAllData) {
                                writeDrsp(ActivityLogProtocol.encodeDrsp(ActivityLogProtocol.DRSP_CMD_CONFIRMATION_ALL_DATA, category))
                                writeDrsp(ActivityLogProtocol.encodeDrsp(ActivityLogProtocol.DRSP_CMD_END_TRANSACTION, category))
                                return acc.allData()
                            } else {
                                if (useSector) {
                                    error("Неполный блок данных (cat=$category, получено ${acc.receivedBytesCount}/$length)")
                                }
                                mismatchSizeCount++
                                if (mismatchSizeCount >= 2) {
                                    error("Несовпадение размера данных (cat=$category, получено ${acc.receivedBytesCount}/$length)")
                                }
                                waitingRestart = true
                                accumulator = null
                                writeDrsp(ActivityLogProtocol.encodeDrsp(ActivityLogProtocol.DRSP_CMD_ABORT_TRANSACTION, category))
                                writeDrsp(
                                    ActivityLogProtocol.encodeDrsp(
                                        command = ActivityLogProtocol.DRSP_CMD_START_TRANSACTION,
                                        category = category,
                                        address = address,
                                        length = length
                                    )
                                )
                            }
                        }

                        ActivityLogProtocol.DRSP_CMD_ABORT_TRANSACTION -> {
                            error("Часы прервали передачу (ABORT, cat=$category)")
                        }
                    }
                }

                CasioUuids.CASIO_CONVOY -> {
                    val data = event.value
                    val kind = data.firstOrNull() ?: continue
                    when (kind) {
                        LifelogProtocol.CONVOY_KIND_AIR_DATA -> {
                            if (waitingRestart) continue
                            val acc = accumulator ?: continue
                            val fragment = data.copyOfRange(1, data.size)
                            when (acc.onAirDataFragment(fragment)) {
                                ActivityLogProtocol.ReceiveChunkResult.NEED_MORE_DATA,
                                ActivityLogProtocol.ReceiveChunkResult.CRC_OK -> Unit

                                ActivityLogProtocol.ReceiveChunkResult.CRC_NG,
                                ActivityLogProtocol.ReceiveChunkResult.OVERFLOW -> {
                                    mismatchCrcCount++
                                    appendLog(
                                        BleLogDirection.WARN,
                                        "WORKOUT",
                                        "Ошибка CRC (cat=$category, попытка $mismatchCrcCount/2)"
                                    )
                                    if (mismatchCrcCount >= 2) {
                                        error("Повторная ошибка CRC при чтении cat=$category")
                                    }
                                    waitingRestart = true
                                    if (useSector) {
                                        writeDrsp(ActivityLogProtocol.encodeDrsp(ActivityLogProtocol.DRSP_CMD_RESTART_SECTOR, category))
                                    } else {
                                        accumulator = null
                                        writeDrsp(ActivityLogProtocol.encodeDrsp(ActivityLogProtocol.DRSP_CMD_ABORT_TRANSACTION, category))
                                        writeDrsp(
                                            ActivityLogProtocol.encodeDrsp(
                                                command = ActivityLogProtocol.DRSP_CMD_START_TRANSACTION,
                                                category = category,
                                                address = address,
                                                length = length
                                            )
                                        )
                                    }
                                }
                            }
                        }

                        LifelogProtocol.CONVOY_KIND_FAIL_REASON -> {
                            val code = data.getOrNull(1)?.toInt()?.and(0xFF) ?: -1
                            error("Часы прервали передачу cat=$category (failReason=$code)")
                        }
                    }
                }
            }
        }
    }

    fun clearLogs() {
        _bleLogs.value = emptyList()
    }

    fun close() {
        stopScan()
        cleanupConnection("Закрыто")
        scope.cancel()
    }

    private suspend fun performPairingHandshake(device: BluetoothDevice, localAppId: ByteArray) {
        appendLog(BleLogDirection.INFO, "PAIR", "Рукопожатие Casio Pairing / Re-pair...")
        runCatching {
            val watchNameRaw = readAllFeature(AllFeaturesOpcode.WATCH_NAME)
            val parsedName = String(watchNameRaw).trimEnd('\u0000')
            appendLog(BleLogDirection.INFO, "PAIR", "WATCH_NAME (0x23): '$parsedName'")
        }
        runCatching {
            val bleFeature = readAllFeature(AllFeaturesOpcode.BLE_FEATURE)
            val kinds = if (bleFeature.size > 7) bleFeature[7].toInt() and 0xFF else -1
            appendLog(BleLogDirection.INFO, "PAIR", "BLE_FEATURE (0x10): kindsOfConnection=$kinds")
        }

        if (device.bondState != BluetoothDevice.BOND_BONDED) {
            ensureBonded(device)
        }

        val appInfoPayload = TimeSyncCodec.encodeAppInformationPayload(localAppId)
        appendLog(BleLogDirection.INFO, "PAIR", "Запись APP_INFORMATION (0x22, Android=0x02)", appInfoPayload)
        writeAllFeature(AllFeaturesOpcode.APP_INFORMATION, appInfoPayload)
        _connectionSnapshot.update { it.copy(appIdMatchesWatch = true) }

        readPostHandshakeInfo()
        syncTime()
    }

    private suspend fun performReconnectHandshake(localAppId: ByteArray) {
        appendLog(BleLogDirection.INFO, "CONN", "Рукопожатие Casio Reconnect...")
        runCatching {
            val appInfo = readAllFeature(AllFeaturesOpcode.APP_INFORMATION)
            val matches = TimeSyncCodec.isMatchingAppInformation(appInfo, localAppId)
            _connectionSnapshot.update { it.copy(appIdMatchesWatch = matches) }
            appendLog(
                if (matches) BleLogDirection.INFO else BleLogDirection.WARN,
                "APP_ID",
                if (matches) {
                    "APP_INFORMATION совпадает с локальным AppId"
                } else {
                    "AppId на часах отличается (вероятно, от CASIO WATCHES) — для привязки используйте «Спарить / Рипейр»"
                },
                appInfo
            )
        }
        runCatching {
            val bleFeature = readAllFeature(AllFeaturesOpcode.BLE_FEATURE)
            val kinds = if (bleFeature.size > 7) bleFeature[7].toInt() and 0xFF else -1
            appendLog(BleLogDirection.INFO, "CONN", "BLE_FEATURE (0x10): kindsOfConnection=$kinds")
        }
        readPostHandshakeInfo()
    }

    private suspend fun readPostHandshakeInfo() {
        runCatching {
            val moduleId = readAllFeature(AllFeaturesOpcode.MODULE_ID)
            val moduleHex = HexFormat.toHexString(moduleId, separator = "")
            _connectionSnapshot.update { it.copy(moduleIdHex = moduleHex) }
            appendLog(BleLogDirection.INFO, "INFO", "MODULE_ID (0x26): $moduleHex")
        }
        runCatching { readWatchConditionAndUpdate() }
        runCatching { readNotificationManagerAndUpdate() }
    }

    private suspend fun readWatchConditionAndUpdate() {
        val raw = readAllFeature(AllFeaturesOpcode.WATCH_CONDITION)
        val info = TimeSyncCodec.decodeWatchCondition(raw)
        _connectionSnapshot.update { it.copy(watchCondition = info) }
        appendLog(
            BleLogDirection.INFO,
            "COND",
            "Батарея=${info.batteryLevel}, T=${info.temperatureCelsius}°C, watchMTU=${info.watchMtu}, lifelog=${info.hasLifelogData}"
        )
    }

    private suspend fun readNotificationManagerAndUpdate() {
        val raw = readAllFeature(
            AllFeaturesOpcode.NOTIFICATION_MANAGER,
            byteArrayOf(NotificationCodec.NOTIFICATION_MANAGER_READ_ARG)
        )
        val status = NotificationCodec.parseNotificationManagerPayload(raw)
        lastNotificationManagerStatus = status
        _notificationManagerStatus.value = status
        _connectionSnapshot.update { it.copy(notificationsEnabledOnWatch = status.isActiveOnWatch) }
        appendLog(
            BleLogDirection.INFO,
            "NOTIFY",
            "NOTIFICATION_MANAGER (0x3d): cmd=${status.command}, режим=${status.turningSetting}, max=(app=${status.appNameMaxBytes}, title=${status.titleMaxBytes}, sub=${status.subtitleMaxBytes}, msg=${status.messageMaxBytes})"
        )
    }

    private suspend fun readAllFeature(
        opcode: Byte,
        args: ByteArray? = null,
        timeoutMs: Long = 8_000L
    ): ByteArray = allFeaturesMutex.withLock {
        val deferred = CompletableDeferred<ByteArray>()
        pendingAllFeaturesRead = opcode to deferred
        val requestBytes = if (args == null || args.isEmpty()) {
            byteArrayOf(opcode)
        } else {
            byteArrayOf(opcode) + args
        }
        try {
            transport.writeCharacteristic(
                serviceUuid = CasioUuids.CASIO_WATCH_FEATURES_SERVICE,
                characteristicUuid = CasioUuids.CASIO_READ_REQUEST_FOR_ALL_FEATURES,
                payload = requestBytes,
                writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            )
            withTimeout(timeoutMs) { deferred.await() }
        } finally {
            if (pendingAllFeaturesRead?.second === deferred) {
                pendingAllFeaturesRead = null
            }
        }
    }

    private suspend fun writeAllFeature(opcode: Byte, payload: ByteArray) = allFeaturesMutex.withLock {
        val packetLength = minOf(payload.size + 1, 20)
        val packet = ByteArray(packetLength)
        packet[0] = opcode
        System.arraycopy(payload, 0, packet, 1, packetLength - 1)
        transport.writeCharacteristic(
            serviceUuid = CasioUuids.CASIO_WATCH_FEATURES_SERVICE,
            characteristicUuid = CasioUuids.CASIO_ALL_FEATURES,
            payload = packet,
            writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        )
    }

    private suspend fun writeDrsp(payload: ByteArray) {
        transport.writeCharacteristic(
            serviceUuid = CasioUuids.CASIO_WATCH_FEATURES_SERVICE,
            characteristicUuid = CasioUuids.CASIO_DATA_REQUEST_SP,
            payload = payload,
            writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        )
    }

    private suspend fun writeConvoy(payload: ByteArray) {
        transport.writeCharacteristic(
            serviceUuid = CasioUuids.CASIO_WATCH_FEATURES_SERVICE,
            characteristicUuid = CasioUuids.CASIO_CONVOY,
            payload = payload,
            writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        )
    }

    private fun startBackgroundListeners(device: BluetoothDevice) {
        notificationCollectorJob?.cancel()
        disconnectCollectorJob?.cancel()

        notificationCollectorJob = scope.launch {
            transport.notifications.collect { event ->
                if (event.characteristicUuid == CasioUuids.CASIO_ALL_FEATURES) {
                    handleAllFeaturesNotification(device, event.value)
                }
            }
        }

        disconnectCollectorJob = scope.launch {
            transport.unexpectedDisconnections.collect { status ->
                cleanupConnection("Соединение разорвано (status=$status)")
            }
        }
    }

    private fun handleAllFeaturesNotification(device: BluetoothDevice, value: ByteArray) {
        if (value.isEmpty()) return
        val opcode = value[0]
        val payload = value.copyOfRange(1, value.size)

        val pending = pendingAllFeaturesRead
        if (pending != null) {
            if (opcode == AllFeaturesOpcode.ERROR_RESPONSE) {
                val errCode = payload.firstOrNull()?.toInt()?.and(0xFF) ?: 6
                pending.second.completeExceptionally(
                    IllegalStateException(
                        "Часы вернули ошибку 0x${String.format(Locale.US, "%02x", errCode)} на opcode 0x${
                            String.format(Locale.US, "%02x", pending.first)
                        }"
                    )
                )
                return
            }
            if (opcode == pending.first) {
                pending.second.complete(payload)
                return
            }
        }

        // Asynchronous watch-initiated events on CASIO_ALL_FEATURES
        when (opcode) {
            AllFeaturesOpcode.CONNECTION_CHECK -> {
                if (payload.firstOrNull() == 0x00.toByte()) {
                    appendLog(BleLogDirection.INFO, "KEEPALIVE", "CONNECTION_CHECK (0x49 00) -> ответ 0x49 01")
                    scope.launch {
                        runCatching {
                            writeAllFeature(AllFeaturesOpcode.CONNECTION_CHECK, byteArrayOf(0x01))
                        }
                    }
                }
            }

            AllFeaturesOpcode.SERVICE_DISCOVERY_MANAGER -> {
                val cmd = payload.firstOrNull() ?: return
                appendLog(BleLogDirection.INFO, "SDM", "SERVICE_DISCOVERY_MANAGER (0x47): cmd=$cmd")
                if (cmd == 0x02.toByte()) {
                    scope.launch {
                        runCatching {
                            if (device.bondState != BluetoothDevice.BOND_BONDED) {
                                device.createBond()
                            }
                            writeAllFeature(AllFeaturesOpcode.LINK_LOSS_ALERT_LEVEL, byteArrayOf(0x01))
                        }
                    }
                }
            }

            AllFeaturesOpcode.CURRENT_TIME_MANAGER -> {
                val cmd = payload.firstOrNull() ?: return
                appendLog(BleLogDirection.INFO, "CTM", "CURRENT_TIME_MANAGER (0x39): cmd=$cmd")
                if (cmd == TimeSyncCodec.CTM_WRITE) {
                    pendingCtmWritePrompt?.complete(Unit)
                }
            }

            AllFeaturesOpcode.NOTIFICATION_MANAGER -> {
                val status = NotificationCodec.parseNotificationManagerPayload(payload)
                lastNotificationManagerStatus = status
                _notificationManagerStatus.value = status
                _connectionSnapshot.update { it.copy(notificationsEnabledOnWatch = status.isActiveOnWatch) }
            }

            AllFeaturesOpcode.WATCH_CONDITION -> {
                val info = TimeSyncCodec.decodeWatchCondition(payload)
                _connectionSnapshot.update { it.copy(watchCondition = info) }
            }
        }
    }

    private suspend fun ensureBonded(device: BluetoothDevice, timeoutMs: Long = 45_000L) {
        if (device.bondState == BluetoothDevice.BOND_BONDED) return
        val bondResult = CompletableDeferred<Unit>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action != BluetoothDevice.ACTION_BOND_STATE_CHANGED) return
                val changedDevice = intent.getParcelableExtra(
                    BluetoothDevice.EXTRA_DEVICE,
                    BluetoothDevice::class.java
                ) ?: return
                if (!changedDevice.address.equals(device.address, ignoreCase = true)) return
                val state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR)
                val prev = intent.getIntExtra(BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE, BluetoothDevice.ERROR)
                appendLog(BleLogDirection.INFO, "BOND", "Bond state: $prev -> $state")
                when (state) {
                    BluetoothDevice.BOND_BONDED -> bondResult.complete(Unit)
                    BluetoothDevice.BOND_NONE -> {
                        if (prev == BluetoothDevice.BOND_BONDING) {
                            bondResult.completeExceptionally(
                                IllegalStateException("Спаривание отклонено или прервано")
                            )
                        }
                    }
                }
            }
        }

        val filter = IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        ContextCompat.registerReceiver(appContext, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        try {
            if (device.bondState == BluetoothDevice.BOND_NONE) {
                val started = device.createBond()
                if (!started && device.bondState != BluetoothDevice.BOND_BONDED) {
                    error("BluetoothDevice.createBond() вернул false")
                }
            }
            if (device.bondState != BluetoothDevice.BOND_BONDED) {
                withTimeout(timeoutMs) { bondResult.await() }
            }
        } finally {
            runCatching { appContext.unregisterReceiver(receiver) }
        }
    }

    private suspend fun awaitConvoyKind(
        channel: Channel<GattNotification>,
        expectedKind: Byte,
        timeoutMs: Long = LIFELOG_WAIT_MS
    ): ByteArray {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (true) {
            val remaining = (deadline - System.currentTimeMillis()).coerceAtLeast(1L)
            val event = withTimeout(remaining) { channel.receive() }
            if (event.characteristicUuid == CasioUuids.CASIO_CONVOY &&
                event.value.firstOrNull() == expectedKind
            ) {
                return event.value
            }
            if (event.characteristicUuid == CasioUuids.CASIO_DATA_REQUEST_SP) {
                val msg = LifelogProtocol.decodeDrspLifelog(event.value)
                if (msg.command == LifelogProtocol.DRSP_CMD_ABORT_TRANSACTION) {
                    error("Часы прервали Lifelog (ABORT)")
                }
            }
        }
    }

    private suspend fun receiveWithTimeout(
        channel: Channel<GattNotification>,
        timeoutMs: Long,
        stage: String
    ): GattNotification = try {
        withTimeout(timeoutMs) { channel.receive() }
    } catch (_: TimeoutCancellationException) {
        error("Таймаут на этапе: $stage")
    }

    private fun drainEventChannel(channel: Channel<GattNotification>): Int {
        var count = 0
        while (channel.tryReceive().isSuccess) {
            count++
        }
        return count
    }

    private fun describeStartStateError(reason: Byte): String =
        LifelogProtocol.describeStartStateError(reason)

    private fun isCurrentlyConnected(): Boolean =
        transport.isConnected.value && _connectionSnapshot.value.phase == ConnectionPhase.CONNECTED

    private fun requireConnected() {
        check(isCurrentlyConnected()) {
            "Сначала подключитесь к часам"
        }
    }

    private fun cleanupConnection(message: String) {
        notificationCollectorJob?.cancel()
        notificationCollectorJob = null
        disconnectCollectorJob?.cancel()
        disconnectCollectorJob = null
        pendingAllFeaturesRead?.second?.completeExceptionally(IllegalStateException(message))
        pendingAllFeaturesRead = null
        pendingCtmWritePrompt?.completeExceptionally(IllegalStateException(message))
        pendingCtmWritePrompt = null
        transport.disconnectAndClose()
        _connectionSnapshot.update { prev ->
            WatchConnectionSnapshot(
                phase = ConnectionPhase.DISCONNECTED,
                statusMessage = message,
                connectedDevice = prev.connectedDevice
            )
        }
    }

    fun appendSyncLog(
        direction: BleLogDirection,
        tag: String,
        summary: String
    ) {
        appendLog(direction = direction, tag = tag, summary = summary)
    }

    private fun appendLog(
        direction: BleLogDirection,
        tag: String,
        summary: String,
        payload: ByteArray? = null
    ) {
        val timestamp = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
        val hex = if (payload != null && payload.isNotEmpty()) {
            HexFormat.toHexString(payload)
        } else {
            ""
        }
        val entry = BleLogEntry(
            id = logIdCounter.incrementAndGet(),
            timestamp = timestamp,
            direction = direction,
            tag = tag,
            summary = summary,
            hexPayload = hex
        )
        _bleLogs.update { current ->
            val updated = current + entry
            if (updated.size > MAX_LOG_ENTRIES) {
                updated.takeLast(MAX_LOG_ENTRIES)
            } else {
                updated
            }
        }
    }

    companion object {
        private const val MAX_LOG_ENTRIES = 200
        private const val LIFELOG_WAIT_MS = 10_000L
        private const val PRE_START_NOTIFICATION_DRAIN_DELAY_MS = 150L
        private const val START_STATE_RETRY_DELAY_MS = 3_000L
        private const val CLOSE_SEQUENCE_ERROR_DELAY_MS = 3_000L
        private const val MAX_START_STATE_RETRIES = 5
        private const val NOTIFICATION_CHUNK_INTERVAL_MS = 40L
        private const val NOTIFICATION_ACTION_GAP_MS = 250L
        private const val AUTO_CONNECT_FAILURE_COOLDOWN_MS = 10_000L
        private const val MAX_LINKED_FLASH_BLOCKS = 4096
    }
}
