package com.example.casiobortman.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import com.example.casiobortman.protocol.CasioUuids
import com.example.casiobortman.protocol.HexFormat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import java.util.UUID

data class GattNotification(
    val characteristicUuid: UUID,
    val value: ByteArray
)

/**
 * Serialized Android BLE GATT transport.
 *
 * Android's `BluetoothGatt` stack permits only one in-flight GATT operation at a time.
 * Every operation here acquires [operationMutex] and suspends on a [CompletableDeferred]
 * completed from [BluetoothGattCallback], guarded by explicit timeouts.
 */
@SuppressLint("MissingPermission")
class CasioGattTransport(
    private val context: Context,
    private val onLog: (BleLogDirection, String, String, ByteArray?) -> Unit
) {
    private val operationMutex = Mutex()

    @Volatile
    private var bluetoothGatt: BluetoothGatt? = null

    @Volatile
    private var pendingConnect: CompletableDeferred<Unit>? = null

    @Volatile
    private var pendingMtu: CompletableDeferred<Int>? = null

    @Volatile
    private var pendingServices: CompletableDeferred<List<BluetoothGattService>>? = null

    @Volatile
    private var pendingDescriptorWrite: CompletableDeferred<Int>? = null

    @Volatile
    private var pendingCharacteristicWrite: CompletableDeferred<Int>? = null

    @Volatile
    private var pendingCharacteristicRead: CompletableDeferred<Pair<Int, ByteArray>>? = null

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _negotiatedMtu = MutableStateFlow(DEFAULT_MTU)
    val negotiatedMtu: StateFlow<Int> = _negotiatedMtu.asStateFlow()

    private val _notifications = MutableSharedFlow<GattNotification>(
        replay = 0,
        extraBufferCapacity = 256
    )
    val notifications: SharedFlow<GattNotification> = _notifications.asSharedFlow()

    private val _unexpectedDisconnections = MutableSharedFlow<Int>(
        replay = 0,
        extraBufferCapacity = 8
    )
    val unexpectedDisconnections: SharedFlow<Int> = _unexpectedDisconnections.asSharedFlow()

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                _isConnected.value = true
                onLog(BleLogDirection.INFO, "GATT", "Подключено (status=$status)", null)
                pendingConnect?.complete(Unit)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                val wasConnected = _isConnected.value
                _isConnected.value = false
                _negotiatedMtu.value = DEFAULT_MTU
                onLog(BleLogDirection.WARN, "GATT", "Отключено (status=$status)", null)
                failAllPending(IllegalStateException("GATT disconnected (status=$status)"))
                if (wasConnected) {
                    _unexpectedDisconnections.tryEmit(status)
                }
            } else if (status != BluetoothGatt.GATT_SUCCESS) {
                onLog(BleLogDirection.ERROR, "GATT", "Ошибка состояния соединения (status=$status, state=$newState)", null)
                pendingConnect?.completeExceptionally(
                    IllegalStateException("GATT connection failed (status=$status)")
                )
            }
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            val effectiveMtu = if (status == BluetoothGatt.GATT_SUCCESS) mtu else DEFAULT_MTU
            _negotiatedMtu.value = effectiveMtu
            onLog(BleLogDirection.INFO, "MTU", "MTU согласован: $effectiveMtu (status=$status)", null)
            pendingMtu?.complete(effectiveMtu)
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                val services = gatt.services ?: emptyList()
                onLog(BleLogDirection.INFO, "GATT", "Обнаружено сервисов: ${services.size}", null)
                pendingServices?.complete(services)
            } else {
                pendingServices?.completeExceptionally(
                    IllegalStateException("Service discovery failed (status=$status)")
                )
            }
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int
        ) {
            pendingDescriptorWrite?.complete(status)
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            pendingCharacteristicWrite?.complete(status)
        }

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int
        ) {
            onLog(BleLogDirection.RX, shortUuid(characteristic.uuid), "READ status=$status", value)
            pendingCharacteristicRead?.complete(status to value.copyOf())
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            val copy = value.copyOf()
            onLog(BleLogDirection.RX, shortUuid(characteristic.uuid), "NOTIFY (${copy.size} B)", copy)
            _notifications.tryEmit(GattNotification(characteristic.uuid, copy))
        }
    }

    suspend fun connect(device: BluetoothDevice, timeoutMs: Long = 15_000L) {
        disconnectAndClose()
        val deferred = CompletableDeferred<Unit>()
        pendingConnect = deferred
        onLog(BleLogDirection.INFO, "GATT", "connectGatt -> ${device.address}", null)
        val gatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
            ?: throw IllegalStateException("connectGatt returned null")
        bluetoothGatt = gatt
        try {
            withTimeout(timeoutMs) { deferred.await() }
        } catch (t: Throwable) {
            disconnectAndClose()
            throw t
        } finally {
            pendingConnect = null
        }
    }

    suspend fun requestMtu(mtu: Int = PREFERRED_MTU, timeoutMs: Long = 5_000L): Int =
        operationMutex.withLock {
            val gatt = requireGatt()
            val deferred = CompletableDeferred<Int>()
            pendingMtu = deferred
            try {
                if (!gatt.requestMtu(mtu)) {
                    onLog(BleLogDirection.WARN, "MTU", "requestMtu($mtu) отклонён, используем $_negotiatedMtu", null)
                    return _negotiatedMtu.value
                }
                withTimeout(timeoutMs) { deferred.await() }
            } catch (_: TimeoutCancellationException) {
                onLog(BleLogDirection.WARN, "MTU", "Таймаут requestMtu($mtu), продолжаем с ${_negotiatedMtu.value}", null)
                _negotiatedMtu.value
            } finally {
                pendingMtu = null
            }
        }

    suspend fun discoverServices(timeoutMs: Long = 10_000L): List<BluetoothGattService> =
        operationMutex.withLock {
            val gatt = requireGatt()
            val deferred = CompletableDeferred<List<BluetoothGattService>>()
            pendingServices = deferred
            try {
                if (!gatt.discoverServices()) {
                    throw IllegalStateException("BluetoothGatt.discoverServices() returned false")
                }
                withTimeout(timeoutMs) { deferred.await() }
            } finally {
                pendingServices = null
            }
        }

    fun getCharacteristic(serviceUuid: UUID, characteristicUuid: UUID): BluetoothGattCharacteristic? {
        return bluetoothGatt?.getService(serviceUuid)?.getCharacteristic(characteristicUuid)
    }

    fun hasService(serviceUuid: UUID): Boolean = bluetoothGatt?.getService(serviceUuid) != null

    suspend fun setNotificationEnabled(
        serviceUuid: UUID,
        characteristicUuid: UUID,
        enabled: Boolean,
        timeoutMs: Long = 5_000L
    ) = operationMutex.withLock {
        val gatt = requireGatt()
        val characteristic = gatt.getService(serviceUuid)?.getCharacteristic(characteristicUuid)
            ?: throw IllegalStateException("Characteristic not found: $characteristicUuid")
        if (!gatt.setCharacteristicNotification(characteristic, enabled)) {
            throw IllegalStateException("setCharacteristicNotification($enabled) failed for $characteristicUuid")
        }
        val cccDescriptor = characteristic.getDescriptor(CasioUuids.CLIENT_CHARACTERISTIC_CONFIG)
            ?: throw IllegalStateException("CCC descriptor 0x2902 not found on $characteristicUuid")
        val value = if (enabled) {
            BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        } else {
            BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE
        }
        val deferred = CompletableDeferred<Int>()
        pendingDescriptorWrite = deferred
        try {
            onLog(
                BleLogDirection.TX,
                shortUuid(characteristicUuid),
                "CCC ${if (enabled) "ENABLE" else "DISABLE"}",
                value
            )
            val resultCode = gatt.writeDescriptor(cccDescriptor, value)
            if (resultCode != BluetoothStatusCodes.SUCCESS) {
                throw IllegalStateException("writeDescriptor failed immediately (code=$resultCode)")
            }
            val status = withTimeout(timeoutMs) { deferred.await() }
            if (status != BluetoothGatt.GATT_SUCCESS) {
                throw IllegalStateException("writeDescriptor callback failed (status=$status)")
            }
        } finally {
            pendingDescriptorWrite = null
        }
    }

    suspend fun writeCharacteristic(
        serviceUuid: UUID,
        characteristicUuid: UUID,
        payload: ByteArray,
        writeType: Int = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT,
        timeoutMs: Long = 5_000L
    ) = operationMutex.withLock {
        val gatt = requireGatt()
        val characteristic = gatt.getService(serviceUuid)?.getCharacteristic(characteristicUuid)
            ?: throw IllegalStateException("Characteristic not found: $characteristicUuid")
        val deferred = CompletableDeferred<Int>()
        pendingCharacteristicWrite = deferred
        val typeLabel = if (writeType == BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE) {
            "WRITE_NR"
        } else {
            "WRITE"
        }
        try {
            onLog(BleLogDirection.TX, shortUuid(characteristicUuid), "$typeLabel (${payload.size} B)", payload)
            val resultCode = gatt.writeCharacteristic(characteristic, payload, writeType)
            if (resultCode != BluetoothStatusCodes.SUCCESS) {
                throw IllegalStateException("writeCharacteristic($characteristicUuid) rejected (code=$resultCode)")
            }
            val status = withTimeout(timeoutMs) { deferred.await() }
            if (status != BluetoothGatt.GATT_SUCCESS) {
                throw IllegalStateException("writeCharacteristic($characteristicUuid) failed (status=$status)")
            }
        } finally {
            pendingCharacteristicWrite = null
        }
    }

    suspend fun readCharacteristic(
        serviceUuid: UUID,
        characteristicUuid: UUID,
        timeoutMs: Long = 5_000L
    ): ByteArray = operationMutex.withLock {
        val gatt = requireGatt()
        val characteristic = gatt.getService(serviceUuid)?.getCharacteristic(characteristicUuid)
            ?: throw IllegalStateException("Characteristic not found: $characteristicUuid")
        val deferred = CompletableDeferred<Pair<Int, ByteArray>>()
        pendingCharacteristicRead = deferred
        try {
            if (!gatt.readCharacteristic(characteristic)) {
                throw IllegalStateException("readCharacteristic($characteristicUuid) returned false")
            }
            val (status, value) = withTimeout(timeoutMs) { deferred.await() }
            if (status != BluetoothGatt.GATT_SUCCESS) {
                throw IllegalStateException("readCharacteristic($characteristicUuid) failed (status=$status)")
            }
            value
        } finally {
            pendingCharacteristicRead = null
        }
    }

    fun disconnectAndClose() {
        val gatt = bluetoothGatt
        bluetoothGatt = null
        _isConnected.value = false
        _negotiatedMtu.value = DEFAULT_MTU
        failAllPending(IllegalStateException("GATT closed"))
        if (gatt != null) {
            runCatching { gatt.disconnect() }
            runCatching { gatt.close() }
        }
    }

    private fun requireGatt(): BluetoothGatt =
        bluetoothGatt ?: throw IllegalStateException("Нет активного GATT-соединения")

    private fun failAllPending(error: Throwable) {
        pendingConnect?.completeExceptionally(error)
        pendingMtu?.completeExceptionally(error)
        pendingServices?.completeExceptionally(error)
        pendingDescriptorWrite?.completeExceptionally(error)
        pendingCharacteristicWrite?.completeExceptionally(error)
        pendingCharacteristicRead?.completeExceptionally(error)
    }

    companion object {
        const val DEFAULT_MTU = 23
        const val PREFERRED_MTU = 517

        fun shortUuid(uuid: UUID): String {
            val str = uuid.toString()
            return if (str.startsWith("26eb")) str.substring(4, 8) else str.substring(0, 8)
        }
    }
}
