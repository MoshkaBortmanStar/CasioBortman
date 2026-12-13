package com.example.casiobortman.protocol

import jp.co.casio.crc.CrcCalculator
import java.io.ByteArrayOutputStream
import kotlin.experimental.inv

/**
 * Pure Kotlin protocol codecs and sector CRC accumulator for Casio DW-H5600 / QW3515 Lifelog
 * transfer over `CASIO_DATA_REQUEST_SP` (`26eb0023`) and `CASIO_CONVOY` (`26eb0024`).
 */
object LifelogProtocol {
    const val CATEGORY_LIFELOG: Byte = 46 // 0x2E
    const val INVALID_ID: Byte = (-1).toByte()
    const val INVALID_TOTAL_LENGTH: Int = -1
    const val CRC_BLOCK_SIZE: Int = 512

    // DATA_REQUEST_SP commands
    const val DRSP_CMD_START_TRANSACTION: Byte = 0
    const val DRSP_CMD_RESTART_TRANSACTION: Byte = 2
    const val DRSP_CMD_ABORT_TRANSACTION: Byte = 3
    const val DRSP_CMD_END_TRANSACTION: Byte = 4
    const val DRSP_CMD_CONFIRMATION_SECTOR_END: Byte = 7
    const val DRSP_CMD_CONFIRMATION_SECTOR_FAIL: Byte = 8

    // CONVOY kindOfData byte (byte 0)
    const val CONVOY_KIND_START_STATE: Byte = 0
    const val CONVOY_KIND_FAIL_REASON: Byte = 3
    const val CONVOY_KIND_CONNECTION_PARAMETER: Byte = 4
    const val CONVOY_KIND_AIR_DATA: Byte = 5
    const val CONVOY_KIND_CURRENT_PARAMETER_2: Byte = 6
    const val CONVOY_KIND_LOG_STATUS_MANAGER: Byte = 7

    // CONVOY START_STATE failure reasons
    const val START_REASON_LOW_BATTERY: Byte = 1
    const val START_REASON_LOW_TEMPERATURE: Byte = 2
    const val START_REASON_FLASH_NOT_ERASED: Byte = 3
    const val START_REASON_LOW_BUSY: Byte = 4
    const val START_REASON_BUSY: Byte = START_REASON_LOW_BUSY
    const val START_REASON_IN_PREPARATION: Byte = 7

    // Multi-chunk morning backlog drain settings (mirrors WatchDataForQW3515LifelogReceiver restart)
    const val LIFELOG_BACKLOG_DRAIN_THRESHOLD_BYTES: Int = 450
    const val LIFELOG_MULTI_CHUNK_DELAY_MS: Long = 1_200L
    const val LIFELOG_MAX_PASSES: Int = 4

    /**
     * In Casio's `WatchDataForQW3515LifelogReceiver` (line 387), `startReason` 1 or 2 signals
     * that the watch has no further Lifelog backlog to transmit on a follow-up `cat=46` pass.
     */
    fun isNoMoreDataStartReason(reason: Byte): Boolean =
        reason == START_REASON_LOW_BATTERY || reason == START_REASON_LOW_TEMPERATURE

    fun shouldContinueLifelogDrain(completedPass: Int, lastPayloadBytes: Int): Boolean =
        completedPass in 1 until LIFELOG_MAX_PASSES &&
            lastPayloadBytes >= LIFELOG_BACKLOG_DRAIN_THRESHOLD_BYTES

    fun describeStartStateError(reason: Byte): String = when (reason) {
        START_REASON_LOW_BATTERY -> "Низкий заряд батареи часов"
        START_REASON_LOW_TEMPERATURE -> "Слишком низкая температура часов"
        START_REASON_FLASH_NOT_ERASED -> "Флеш-память часов не готова"
        START_REASON_LOW_BUSY ->
            "Часы заняты (код 4): выйдите на главный экран времени на часах и повторите через 5 сек"
        START_REASON_IN_PREPARATION -> "Часы ещё готовят данные (код 7) — повторите через пару секунд"
        else -> "Часы отклонили старт передачи (reason=$reason)"
    }

    data class DrspLifelogMessage(
        val command: Byte,
        val category: Byte,
        val id: Byte,
        val totalLength: Int
    )

    fun encodeDrspLifelog(
        command: Byte,
        category: Byte = CATEGORY_LIFELOG,
        id: Byte = INVALID_ID,
        totalLength: Int = INVALID_TOTAL_LENGTH
    ): ByteArray = byteArrayOf(
        command,
        category,
        id,
        (totalLength and 0xFF).toByte(),
        ((totalLength ushr 8) and 0xFF).toByte(),
        ((totalLength ushr 16) and 0xFF).toByte(),
        ((totalLength ushr 24) and 0xFF).toByte()
    )

    fun decodeDrspLifelog(bytes: ByteArray): DrspLifelogMessage {
        val command = if (bytes.isNotEmpty()) bytes[0] else (-1).toByte()
        val category = if (bytes.size > 1) bytes[1] else (-1).toByte()
        val id = if (bytes.size > 2) bytes[2] else 0
        val totalLength = if (bytes.size >= 7) {
            (bytes[3].toInt() and 0xFF) or
                ((bytes[4].toInt() and 0xFF) shl 8) or
                ((bytes[5].toInt() and 0xFF) shl 16) or
                ((bytes[6].toInt() and 0xFF) shl 24)
        } else {
            0
        }
        return DrspLifelogMessage(command, category, id, totalLength)
    }

    fun convoyStartState(): ByteArray = byteArrayOf(CONVOY_KIND_START_STATE, 0x00, 0x00)

    fun convoyConnectionParameterNotChange(): ByteArray = ByteArray(10).apply {
        this[0] = CONVOY_KIND_CONNECTION_PARAMETER
        this[1] = 0x00
    }

    fun convoyConnectionParameterAndroid(supervisionTimeoutMs: Int = 15_000): ByteArray {
        val timeout = supervisionTimeoutMs / 10
        return byteArrayOf(
            CONVOY_KIND_CONNECTION_PARAMETER,
            0x01,
            24,
            0,
            24,
            0,
            0,
            0,
            (timeout and 0xFF).toByte(),
            ((timeout ushr 8) and 0xFF).toByte()
        )
    }

    fun convoyConnectionParameterFinish(
        minIntervalMs: Int = 380,
        maxIntervalMs: Int = 400,
        supervisionTimeoutMs: Int = 15_000
    ): ByteArray {
        val minVal = (minIntervalMs * 100) / 125
        val maxVal = (maxIntervalMs * 100) / 125
        val timeout = supervisionTimeoutMs / 10
        return byteArrayOf(
            CONVOY_KIND_CONNECTION_PARAMETER,
            0x01,
            (minVal and 0xFF).toByte(),
            ((minVal ushr 8) and 0xFF).toByte(),
            (maxVal and 0xFF).toByte(),
            ((maxVal ushr 8) and 0xFF).toByte(),
            4,
            0,
            (timeout and 0xFF).toByte(),
            ((timeout ushr 8) and 0xFF).toByte()
        )
    }

    fun convoyCurrentParameter2Zero(): ByteArray = ByteArray(14).apply {
        this[0] = CONVOY_KIND_CURRENT_PARAMETER_2
    }

    fun convoyLogStatusManagerAllZero(zeroPayloadLen: Int = 14): ByteArray =
        ByteArray(zeroPayloadLen + 1).apply {
            this[0] = CONVOY_KIND_LOG_STATUS_MANAGER
        }

    fun convoyFailReason(noIssue: Boolean): ByteArray = byteArrayOf(
        CONVOY_KIND_FAIL_REASON,
        if (noIssue) 0x00 else 0x01
    )

    /**
     * For sector ID `0x00`, Casio encodes the grand total transfer length at bytes 10..13 (uint32 LE) + 14.
     */
    fun extractGrandTotalLengthFromHeaderSector(headerSectorData: ByteArray): Long? {
        if (headerSectorData.size <= 14) return null
        val bodyLen = (headerSectorData[10].toLong() and 0xFFL) or
            ((headerSectorData[11].toLong() and 0xFFL) shl 8) or
            ((headerSectorData[12].toLong() and 0xFFL) shl 16) or
            ((headerSectorData[13].toLong() and 0xFFL) shl 24)
        return bodyLen + 14L
    }

    enum class SectorReceiveResult {
        NEED_MORE_DATA,
        CRC_OK,
        CRC_NG,
        OVERFLOW
    }

    /**
     * Accumulates `CONVOY` `AIR_DATA` fragments (without the leading `0x05` byte), validates each
     * <=512-byte block with Casio's CRC before bitwise inversion, then inverts (`~byte`) and appends
     * to the sector output buffer. Mirrors `WatchDataForQW3515LifelogReceiver.ReceiveData`.
     */
    class SectorAccumulator(
        private val expectedTotalLength: Int,
        private val crcCalculator: CrcCalculator
    ) {
        private val decodedBuffer = ByteArray(expectedTotalLength)
        private var decodedOffset = 0
        private val blockStream = ByteArrayOutputStream()

        val receivedBytesCount: Int
            get() = decodedOffset

        val isComplete: Boolean
            get() = decodedOffset >= expectedTotalLength

        fun onAirDataFragment(fragmentWithoutKindByte: ByteArray): SectorReceiveResult {
            blockStream.write(fragmentWithoutKindByte)
            val currentBlock = blockStream.toByteArray()
            val payloadLength = currentBlock.size - 2
            val expectedBlockPayload = minOf(CRC_BLOCK_SIZE, expectedTotalLength - decodedOffset)

            if (payloadLength > CRC_BLOCK_SIZE || payloadLength > expectedBlockPayload) {
                return SectorReceiveResult.OVERFLOW
            }
            if (payloadLength < expectedBlockPayload) {
                return SectorReceiveResult.NEED_MORE_DATA
            }

            val computedCrc = crcCalculator.crc(payloadLength, currentBlock)
            val expectedLo = (computedCrc and 0xFF).toByte()
            val expectedHi = ((computedCrc ushr 8) and 0xFF).toByte()
            if (currentBlock[payloadLength] != expectedLo || currentBlock[payloadLength + 1] != expectedHi) {
                return SectorReceiveResult.CRC_NG
            }

            for (i in 0 until payloadLength) {
                decodedBuffer[decodedOffset + i] = currentBlock[i].inv()
            }
            decodedOffset += payloadLength
            blockStream.reset()
            return SectorReceiveResult.CRC_OK
        }

        fun decodedData(): ByteArray = decodedBuffer.copyOfRange(0, decodedOffset)
    }
}
