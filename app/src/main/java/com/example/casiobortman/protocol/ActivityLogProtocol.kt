package com.example.casiobortman.protocol

import jp.co.casio.crc.CrcCalculator
import java.io.ByteArrayOutputStream
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.experimental.inv

/**
 * Pure Kotlin BLE protocol codec and block/sector accumulator for Casio DW-H5600-1 (QW3515/3516)
 * Activity Log (Workouts) transfer over `CASIO_DATA_REQUEST_SP` (`26eb0023`) and `CASIO_CONVOY` (`26eb0024`).
 *
 * Mirrors `WatchDataForQW3515LogReceiver.java` for categories `28..32` in strictly read-only mode
 * (never writes `ConvoyData.createFromLogStatusManager` back to the watch).
 */
object ActivityLogProtocol {
    const val CATEGORY_SESSION: Byte = 28
    const val CATEGORY_GROUP_HEADER: Byte = 29
    const val CATEGORY_HEADER: Byte = 30
    const val CATEGORY_LOG_DATA: Byte = 31
    const val CATEGORY_LAP_DATA: Byte = 32

    const val DRSP_CMD_START_TRANSACTION: Byte = 0
    const val DRSP_CMD_ABORT_TRANSACTION: Byte = 3
    const val DRSP_CMD_END_TRANSACTION: Byte = 4
    const val DRSP_CMD_RESTART_SECTOR: Byte = 6
    const val DRSP_CMD_CONFIRMATION_SECTOR_END: Byte = 7
    const val DRSP_CMD_CONFIRMATION_SECTOR_FAIL: Byte = 8
    const val DRSP_CMD_CONFIRMATION_ALL_DATA: Byte = 9

    const val GROUP_HEADER_CHUNK_SIZE: Int = 256
    const val GROUP_HEADER_TOTAL_SIZE: Int = 1024
    const val HEADER_FIRST_ADDRESS: Int = 4096
    const val HEADER_LENGTH: Int = 256
    const val FLASH_BLOCK_LENGTH: Int = 4096
    const val ONE_DATA_SIZE_HEADER: Int = 256
    const val ONE_DATA_SIZE_BLOCK: Int = 512
    const val MAX_WORKOUT_SLOTS: Int = 100
    const val MAX_NEW_WORKOUTS_PER_BATCH: Int = 10

    private val SORT_KEY_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss", Locale.US)

    data class WorkoutSlotHeaderEntry(
        val slotBit: Int,
        val headerBytes: ByteArray,
        val pointers: ActLogHeaderPointerInfo,
        val sortKey: String
    )

    fun headerSortKey(slotBit: Int, headerBytes: ByteArray): String {
        val startDt = ActivityLog3515Decoder.parseHeaderDateTime7(headerBytes, 33)
        return if (startDt != null) {
            "${startDt.format(SORT_KEY_FORMATTER)}_${String.format(Locale.US, "%03d", slotBit)}"
        } else {
            String.format(Locale.US, "0000-00-00T00:00:00_%03d", slotBit)
        }
    }

    /**
     * Sorts workout headers newest-first by [WorkoutSlotHeaderEntry.sortKey] and selects which
     * slots require flash block download (`cat=31`/`cat=32`), skipping slots already cached on disk.
     *
     * When [downloadAllSlots] is `false`, inspects at most the [maxNewBatchSize] newest slots so
     * incremental syncs finish quickly and never re-download older history.
     */
    fun planWorkoutDownloads(
        headers: List<WorkoutSlotHeaderEntry>,
        downloadAllSlots: Boolean,
        maxNewBatchSize: Int = MAX_NEW_WORKOUTS_PER_BATCH,
        isAlreadyCached: (WorkoutSlotHeaderEntry) -> Boolean
    ): List<WorkoutSlotHeaderEntry> {
        val newestFirst = headers.sortedByDescending { it.sortKey }
        val candidates = if (downloadAllSlots) {
            newestFirst
        } else {
            newestFirst.take(maxNewBatchSize)
        }
        return candidates.filterNot(isAlreadyCached)
    }

    data class DrspActivityMessage(
        val command: Byte,
        val category: Byte,
        val addressOrLength: Int,
        val extra: Int
    )

    data class CurrentParameter2Info(
        val mtuSize: Int,
        val sectorSize: Int,
        val crcDataSize: Int
    )

    /**
     * 10-byte `CASIO_DATA_REQUEST_SP` frame used by `WatchDataForQW3515LogReceiver`
     * (`writeCasioDataRequestSP(cmd, cat, addr, len)`).
     */
    fun encodeDrsp(
        command: Byte,
        category: Byte,
        address: Int = 0,
        length: Int = 0
    ): ByteArray {
        val effectiveCategory = if (command == DRSP_CMD_ABORT_TRANSACTION &&
            (category == CATEGORY_LOG_DATA || category == CATEGORY_LAP_DATA)
        ) {
            CATEGORY_SESSION
        } else {
            category
        }
        return byteArrayOf(
            command,
            effectiveCategory,
            (address and 0xFF).toByte(),
            ((address ushr 8) and 0xFF).toByte(),
            ((address ushr 16) and 0xFF).toByte(),
            ((address ushr 24) and 0xFF).toByte(),
            (length and 0xFF).toByte(),
            ((length ushr 8) and 0xFF).toByte(),
            ((length ushr 16) and 0xFF).toByte(),
            ((length ushr 24) and 0xFF).toByte()
        )
    }

    fun decodeDrsp(bytes: ByteArray): DrspActivityMessage {
        val command = if (bytes.isNotEmpty()) bytes[0] else (-1).toByte()
        val category = if (bytes.size > 1) bytes[1] else (-1).toByte()
        val value = when {
            bytes.size >= 10 -> readUint32Le(bytes, 6).toInt()
            bytes.size >= 6 -> readUint32Le(bytes, 2).toInt()
            bytes.size >= 5 -> (bytes[2].toInt() and 0xFF) or
                ((bytes[3].toInt() and 0xFF) shl 8) or
                ((bytes[4].toInt() and 0xFF) shl 16)
            else -> 0
        }
        val extra = if (bytes.size >= 7 && bytes.size < 10) {
            (bytes[5].toInt() and 0xFF) or ((bytes[6].toInt() and 0xFF) shl 8)
        } else {
            0
        }
        return DrspActivityMessage(command, category, value, extra)
    }

    fun headerAddressForSlot(slotBit: Int): Int = (slotBit * HEADER_LENGTH) + HEADER_FIRST_ADDRESS

    /**
     * Parses `CONVOY` `CURRENT_PARAMETER_2` (`kind = 6`, 14 bytes).
     * Mirrors `RemoteCasioWatchFeaturesService.ConvoyData`.
     */
    fun parseCurrentParameter2(bytes: ByteArray): CurrentParameter2Info? {
        if (bytes.size < 7 || bytes[0] != LifelogProtocol.CONVOY_KIND_CURRENT_PARAMETER_2) {
            return null
        }
        val mtu = (bytes[1].toInt() and 0xFF) or ((bytes[2].toInt() and 0xFF) shl 8)
        val sectorSize = (bytes[3].toInt() and 0xFF) or
            ((bytes[4].toInt() and 0xFF) shl 8) or
            ((bytes[5].toInt() and 0xFF) shl 16) or
            ((bytes[6].toInt() and 0xFF) shl 24)
        val crcSize = if (bytes.size >= 14) {
            (bytes[12].toInt() and 0xFF) or ((bytes[13].toInt() and 0xFF) shl 8)
        } else {
            ONE_DATA_SIZE_BLOCK
        }
        return CurrentParameter2Info(
            mtuSize = mtu,
            sectorSize = if (sectorSize > 0) sectorSize else FLASH_BLOCK_LENGTH,
            crcDataSize = if (crcSize > 0) crcSize else ONE_DATA_SIZE_BLOCK
        )
    }

    /**
     * Parses the 1024-byte Activity Log Group Header (`cat = 29`, 4 × 256B chunks).
     * Active-low bitmaps (`bit == 0` means enabled / already transferred).
     */
    class ActLogGroupHeaderParser(private val data: ByteArray) {
        fun isEnableLog(bit: Int): Boolean {
            if (bit !in 0 until MAX_WORKOUT_SLOTS) return false
            val byteIndex = bit / 8
            val bitIndex = bit % 8
            return data.size > byteIndex && (data[byteIndex].toInt() and (1 shl bitIndex)) == 0
        }

        fun isFinishedForAppTrans(bit: Int): Boolean {
            if (bit !in 0 until MAX_WORKOUT_SLOTS) return false
            val byteIndex = (bit / 8) + 525
            val bitIndex = bit % 8
            return data.size > byteIndex && (data[byteIndex].toInt() and (1 shl bitIndex)) == 0
        }

        fun enabledSlots(): List<Int> = (0 until MAX_WORKOUT_SLOTS).filter { isEnableLog(it) }

        fun newSlots(): List<Int> =
            (0 until MAX_WORKOUT_SLOTS).filter { isEnableLog(it) && !isFinishedForAppTrans(it) }
    }

    /**
     * Extracts transfer pointers and sizes from a 256-byte workout header (`cat = 30`).
     */
    data class ActLogHeaderPointerInfo(
        val slotBit: Int,
        val totalLogDataSize: Long,
        val totalLapDataSize: Long,
        val totalWalkOneMinuteLapDataSize: Long,
        val firstLogDataAddress: Int,
        val firstLapDataAddress: Int,
        val walkOneMinuteLapStartAddress: Int
    )

    fun parseHeaderPointers(slotBit: Int, headerBytes: ByteArray): ActLogHeaderPointerInfo {
        val totalLogSize = if (headerBytes.size > 13) readUint32Le(headerBytes, 10) else 0L
        val totalLapSize = if (headerBytes.size > 21) readUint32Le(headerBytes, 18) else 0L
        val totalWalkLapSize = if (headerBytes.size > 29) readUint32Le(headerBytes, 26) else 0L
        val firstLogAddr = if (headerBytes.size > 50) readUint32Le(headerBytes, 47).toInt() else 0
        val firstLapAddr = if (headerBytes.size > 54) readUint32Le(headerBytes, 51).toInt() else 0
        val firstWalkLapAddr = if (headerBytes.size > 58) readUint32Le(headerBytes, 55).toInt() else 0
        return ActLogHeaderPointerInfo(
            slotBit = slotBit,
            totalLogDataSize = totalLogSize,
            totalLapDataSize = totalLapSize,
            totalWalkOneMinuteLapDataSize = totalWalkLapSize,
            firstLogDataAddress = firstLogAddr,
            firstLapDataAddress = firstLapAddr,
            walkOneMinuteLapStartAddress = firstWalkLapAddr
        )
    }

    /**
     * Parses a 4096-byte flash block from `cat = 31` (telemetry) or `cat = 32` (laps).
     * Mirrors `WatchDataForQW3515LogReceiver.BlockDataParser`:
     * - `enabledSize = u16LE(block, 2)`
     * - `nextBlockAddress = u32LE(block, 7)` (present unless bytes `7..10` are all `0xFF`)
     * - enabled payload = `block[16 ..< 16 + enabledSize]`
     */
    class BlockDataParser(private val block: ByteArray) {
        val enabledSize: Int
            get() {
                if (block.size <= 3) return 0
                val raw = (block[2].toInt() and 0xFF) or ((block[3].toInt() and 0xFF) shl 8)
                val available = (block.size - 16).coerceAtLeast(0)
                return raw.coerceAtMost(available)
            }

        val hasNextBlock: Boolean
            get() {
                if (block.size <= 10) return false
                // Casio's BlockDataParser checks bytes 7..10 are not all 0xFF (and not 0xFFFFFFFF)
                val allFf = block[7] == (-1).toByte() &&
                    block[8] == (-1).toByte() &&
                    block[9] == (-1).toByte() &&
                    block[10] == (-1).toByte()
                return !allFf
            }

        val nextBlockAddress: Int
            get() {
                if (!hasNextBlock) return 0
                return readUint32Le(block, 7).toInt()
            }

        fun enabledData(): ByteArray {
            val len = enabledSize
            if (len <= 0 || block.size < 16 + len) return ByteArray(0)
            return block.copyOfRange(16, 16 + len)
        }
    }

    enum class ReceiveChunkResult {
        NEED_MORE_DATA,
        CRC_OK,
        CRC_NG,
        OVERFLOW
    }

    /**
     * Accumulates `CONVOY` `AIR_DATA` chunks for both non-sector (`cat=29,30`, `oneDataSize=256`)
     * and sector-mode (`cat=31,32`, `oneDataSize=512`, `sectorSize=4096`) transfers.
     * Mirrors `WatchDataForQW3515LogReceiver.ReceiveData`.
     */
    class ActivityLogReceiveAccumulator(
        private val totalLength: Int,
        private val sectorSize: Int,
        private val oneDataSize: Int,
        private val useSector: Boolean,
        private val crcCalculator: CrcCalculator
    ) {
        private val allData = ByteArray(totalLength)
        private var allDataIndex = 0
        private var sectorData: ByteArray? = null
        private var sectorDataIndex = 0
        private val chunkStream = ByteArrayOutputStream()

        val receivedBytesCount: Int
            get() = allDataIndex + sectorDataIndex

        val isSectorEnd: Boolean
            get() = sectorData == null

        val isReceivedAllData: Boolean
            get() = allDataIndex >= totalLength

        fun onAirDataFragment(fragmentWithoutKindByte: ByteArray): ReceiveChunkResult {
            chunkStream.write(fragmentWithoutKindByte)
            val raw = chunkStream.toByteArray()
            val payloadLength = raw.size - 2

            val effectiveSectorSize = if (useSector) sectorSize else totalLength
            val remainingInSector = (effectiveSectorSize - sectorDataIndex).coerceAtLeast(0)
            val remainingInAll = (totalLength - allDataIndex - sectorDataIndex).coerceAtLeast(0)
            val expectedChunkPayload = minOf(oneDataSize, remainingInSector, remainingInAll)

            if (payloadLength > oneDataSize || payloadLength > expectedChunkPayload) {
                chunkStream.reset()
                return ReceiveChunkResult.OVERFLOW
            }
            if (payloadLength < expectedChunkPayload) {
                return ReceiveChunkResult.NEED_MORE_DATA
            }

            val computedCrc = crcCalculator.crc(payloadLength, raw)
            val expectedLo = (computedCrc and 0xFF).toByte()
            val expectedHi = ((computedCrc ushr 8) and 0xFF).toByte()
            if (raw[payloadLength] != expectedLo || raw[payloadLength + 1] != expectedHi) {
                chunkStream.reset()
                return ReceiveChunkResult.CRC_NG
            }

            val targetSector = sectorData ?: ByteArray(effectiveSectorSize).also {
                sectorData = it
                sectorDataIndex = 0
            }
            val copyLen = minOf(payloadLength, targetSector.size - sectorDataIndex)
            for (i in 0 until copyLen) {
                targetSector[sectorDataIndex + i] = raw[i].inv()
            }
            sectorDataIndex += copyLen
            chunkStream.reset()

            if (!useSector && sectorDataIndex >= targetSector.size) {
                onSectorEnd()
            }
            return ReceiveChunkResult.CRC_OK
        }

        fun onSectorEnd(): Boolean {
            val current = sectorData ?: return false
            val remainingAll = totalLength - allDataIndex
            if (sectorDataIndex < current.size && sectorDataIndex < remainingAll) {
                return false
            }
            val copyLen = minOf(sectorDataIndex, remainingAll)
            System.arraycopy(current, 0, allData, allDataIndex, copyLen)
            allDataIndex += copyLen
            sectorData = null
            sectorDataIndex = 0
            chunkStream.reset()
            return true
        }

        fun onRestartSector() {
            sectorData = null
            sectorDataIndex = 0
            chunkStream.reset()
        }

        fun allData(): ByteArray = allData.copyOf(allDataIndex)
    }

    private fun readUint32Le(bytes: ByteArray, offset: Int): Long =
        (bytes[offset].toLong() and 0xFFL) or
            ((bytes[offset + 1].toLong() and 0xFFL) shl 8) or
            ((bytes[offset + 2].toLong() and 0xFFL) shl 16) or
            ((bytes[offset + 3].toLong() and 0xFFL) shl 24)
}
