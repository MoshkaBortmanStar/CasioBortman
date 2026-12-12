package com.example.casiobortman.ble

import com.example.casiobortman.protocol.WatchConditionInfo

data class WatchDeviceSummary(
    val name: String,
    val address: String,
    val isBonded: Boolean,
    val rssi: Int? = null
) {
    val isCasioLikely: Boolean
        get() = name.contains("CASIO", ignoreCase = true) ||
            name.contains("DW-H5600", ignoreCase = true) ||
            name.contains("G-SHOCK", ignoreCase = true)
}

enum class ConnectionPhase {
    DISCONNECTED,
    CONNECTING,
    PAIRING,
    CONNECTED
}

enum class BleLogDirection {
    TX,
    RX,
    INFO,
    WARN,
    ERROR
}

data class BleLogEntry(
    val id: Long,
    val timestamp: String,
    val direction: BleLogDirection,
    val tag: String,
    val summary: String,
    val hexPayload: String = ""
)

data class LifelogDumpSummary(
    val fileName: String,
    val absolutePath: String,
    val sizeBytes: Long,
    val timestampMillis: Long,
    val previewHex: String
)

data class LifelogTransferState(
    val isRunning: Boolean = false,
    val progressPercent: Int = 0,
    val statusText: String = "Готово к выгрузке",
    val receivedBytes: Long = 0L,
    val expectedTotalBytes: Long = 0L,
    val lastError: String? = null
)

data class WorkoutDumpSummary(
    val dumpId: String,
    val slotBit: Int,
    val headerFileName: String,
    val headerSizeBytes: Long,
    val dataSizeBytes: Long,
    val lapSizeBytes: Long,
    val timestampMillis: Long,
    val previewHex: String
) {
    val totalSizeBytes: Long
        get() = headerSizeBytes + dataSizeBytes + lapSizeBytes
}

data class WorkoutTransferState(
    val isRunning: Boolean = false,
    val progressPercent: Int = 0,
    val statusText: String = "Готово к выгрузке тренировок",
    val currentSlotIndex: Int = 0,
    val totalSlotsToDownload: Int = 0,
    val receivedBytes: Long = 0L,
    val expectedTotalBytes: Long = 0L,
    val lastError: String? = null
)

data class WatchConnectionSnapshot(
    val phase: ConnectionPhase = ConnectionPhase.DISCONNECTED,
    val statusMessage: String = "Не подключено",
    val connectedDevice: WatchDeviceSummary? = null,
    val negotiatedMtu: Int = 23,
    val watchCondition: WatchConditionInfo? = null,
    val moduleIdHex: String? = null,
    val appIdMatchesWatch: Boolean? = null,
    val notificationsEnabledOnWatch: Boolean? = null
)
