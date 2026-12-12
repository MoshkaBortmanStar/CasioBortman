package com.example.casiobortman.protocol

import jp.co.casio.crc.CrcCalculator
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDate
import kotlin.experimental.inv

class ActivityLog3515DecoderTest {

    private val testXorCrcCalculator = object : CrcCalculator {
        override fun crc(length: Int, data: ByteArray): Int {
            var acc = 0x1234
            for (i in 0 until length) {
                acc = ((acc shl 1) xor (data[i].toInt() and 0xFF)) and 0xFFFF
            }
            return acc
        }
    }

    @Test
    fun groupHeaderParser_decodesActiveLowSlotBitmapsCorrectly() {
        val groupHeaderBytes = ByteArray(ActivityLogProtocol.GROUP_HEADER_TOTAL_SIZE) { 0xFF.toByte() }
        // Enable slots 0, 5, and 12 (clear bits in bytes 0..12)
        groupHeaderBytes[0] = (groupHeaderBytes[0].toInt() and (1 shl 0).inv()).toByte()
        groupHeaderBytes[0] = (groupHeaderBytes[0].toInt() and (1 shl 5).inv()).toByte()
        groupHeaderBytes[1] = (groupHeaderBytes[1].toInt() and (1 shl 4).inv()).toByte()
        // Mark slot 0 as already transferred (clear bit 0 at byte 525)
        groupHeaderBytes[525] = (groupHeaderBytes[525].toInt() and (1 shl 0).inv()).toByte()

        val parser = ActivityLogProtocol.ActLogGroupHeaderParser(groupHeaderBytes)

        assertTrue(parser.isEnableLog(0))
        assertTrue(parser.isEnableLog(5))
        assertTrue(parser.isEnableLog(12))
        assertFalse(parser.isEnableLog(1))
        assertTrue(parser.isFinishedForAppTrans(0))
        assertFalse(parser.isFinishedForAppTrans(5))
        assertEquals(listOf(0, 5, 12), parser.enabledSlots())
        assertEquals(listOf(5, 12), parser.newSlots())
    }

    @Test
    fun blockDataParser_extractsEnabledPayloadAndNextFlashBlockAddress() {
        val linkedBlock = ByteArray(ActivityLogProtocol.FLASH_BLOCK_LENGTH) { 0xFF.toByte() }
        val payloadBytes = byteArrayOf(0x11, 0x22, 0x33, 0x44, 0x55)
        linkedBlock[2] = payloadBytes.size.toByte()
        linkedBlock[3] = 0x00
        // Next block address = 0x00024000 (little-endian at bytes 7..10)
        linkedBlock[7] = 0x00
        linkedBlock[8] = 0x40
        linkedBlock[9] = 0x02
        linkedBlock[10] = 0x00
        System.arraycopy(payloadBytes, 0, linkedBlock, 16, payloadBytes.size)

        val linkedParser = ActivityLogProtocol.BlockDataParser(linkedBlock)
        assertTrue(linkedParser.hasNextBlock)
        assertEquals(0x00024000, linkedParser.nextBlockAddress)
        assertArrayEquals(payloadBytes, linkedParser.enabledData())

        val terminalBlock = linkedBlock.copyOf()
        terminalBlock[7] = 0xFF.toByte()
        terminalBlock[8] = 0xFF.toByte()
        terminalBlock[9] = 0xFF.toByte()
        terminalBlock[10] = 0xFF.toByte()

        val terminalParser = ActivityLogProtocol.BlockDataParser(terminalBlock)
        assertFalse(terminalParser.hasNextBlock)
        assertEquals(0, terminalParser.nextBlockAddress)
    }

    @Test
    fun activityLogReceiveAccumulator_verifiesCrcAndInvertsNonSectorHeader() {
        val expectedPlain = ByteArray(ActivityLogProtocol.HEADER_LENGTH) { i -> (i * 3 + 7).toByte() }
        val wirePayload = ByteArray(expectedPlain.size + 2)
        for (i in expectedPlain.indices) {
            wirePayload[i] = expectedPlain[i].inv()
        }
        val crc = testXorCrcCalculator.crc(expectedPlain.size, wirePayload)
        wirePayload[expectedPlain.size] = (crc and 0xFF).toByte()
        wirePayload[expectedPlain.size + 1] = ((crc ushr 8) and 0xFF).toByte()

        val accumulator = ActivityLogProtocol.ActivityLogReceiveAccumulator(
            totalLength = ActivityLogProtocol.HEADER_LENGTH,
            sectorSize = ActivityLogProtocol.HEADER_LENGTH,
            oneDataSize = ActivityLogProtocol.ONE_DATA_SIZE_HEADER,
            useSector = false,
            crcCalculator = testXorCrcCalculator
        )

        val firstHalf = wirePayload.copyOfRange(0, 120)
        val secondHalf = wirePayload.copyOfRange(120, wirePayload.size)

        assertEquals(
            ActivityLogProtocol.ReceiveChunkResult.NEED_MORE_DATA,
            accumulator.onAirDataFragment(firstHalf)
        )
        assertEquals(
            ActivityLogProtocol.ReceiveChunkResult.CRC_OK,
            accumulator.onAirDataFragment(secondHalf)
        )
        assertTrue(accumulator.isReceivedAllData)
        assertArrayEquals(expectedPlain, accumulator.allData())
    }

    @Test
    fun decodeGymWorkout_parsesSummaryTelemetryZonesAndLapsAccurately() {
        val gymDurationSec = 42 * 60 + 24
        val header = ByteArray(ActivityLogProtocol.HEADER_LENGTH) { 0xFF.toByte() }
        writeUint16Le(header, 2, 4) // dataFormatVersion = 4
        writeUint32Le(header, 10, 66L) // 3 telemetry samples x 22B
        writeUint32Le(header, 18, 11L) // 1 lap x 11B
        header[32] = MOSCOW_UTC_PLUS_THREE_QUARTERS.toByte()
        // Start UTC: 2026-12-03 18:45:00 -> Local 21:45:00
        writeHeaderDateTime(header, 33, 2026, 12, 3, 18, 45, 0)
        writeHeaderDateTime(header, 40, 2026, 12, 3, 19, 27, 24)
        header[69] = 0x8B.toByte() // GYM_WORKOUT
        writeBcdHms(header, 70, gymDurationSec)
        writeUint32Le(header, 73, 224L)
        header[77] = 33.toByte() // carbs %
        header[78] = 2.toByte()  // protein %
        header[79] = 65.toByte() // fat %
        writeUint16Le(header, 80, 19)
        header[82] = 1.toByte() // Очень низкий
        header[83] = 97.toByte()
        header[84] = 130.toByte()
        header[85] = 57.toByte()
        header[104] = 188.toByte() // profileMaxHr
        writeFloatLe(header, 107, 19.0f)

        val telemetry = ByteArray(3 * 22)
        writeGymTelemetrySample(telemetry, 0, elapsedSec = 0, bpm = 57)
        writeGymTelemetrySample(telemetry, 22, elapsedSec = 600, bpm = 104)
        writeGymTelemetrySample(telemetry, 44, elapsedSec = 1200, bpm = 130)

        val laps = ByteArray(11)
        laps[0] = 0x01
        laps[1] = 0x8B.toByte()
        writeBcdHms(laps, 5, gymDurationSec)
        laps[8] = 97.toByte()
        laps[9] = 130.toByte()
        laps[10] = 57.toByte()

        val decoded = ActivityLog3515Decoder.decode(
            slotBit = 3,
            headerBytes = header,
            dataBytes = telemetry,
            lapBytes = laps,
            dumpId = "slot_3_20261203_184500"
        )

        assertEquals(WorkoutSportType.GYM_WORKOUT, decoded.sportType)
        assertEquals("Тренировка в спортзале", decoded.title)
        assertEquals(LocalDate.of(2026, 12, 3), decoded.workoutDate)
        assertEquals(21, decoded.startLocalTime.hour)
        assertEquals(45, decoded.startLocalTime.minute)
        assertEquals(gymDurationSec, decoded.durationSeconds)
        assertEquals(224, decoded.caloriesKcal)
        assertEquals(33, decoded.carbsPct)
        assertEquals(65, decoded.fatPct)
        assertEquals(2, decoded.proteinPct)
        assertEquals(19, decoded.cardioLoad)
        assertEquals("Очень низкий", decoded.cardioLoadStatus)
        assertEquals(57, decoded.hrMinBpm)
        assertEquals(97, decoded.hrAvgBpm)
        assertEquals(130, decoded.hrMaxBpm)
        assertEquals(3, decoded.hrTimeline.size)
        assertEquals(1, decoded.laps.size)
        assertEquals(gymDurationSec, decoded.laps.first().durationSeconds)
        assertEquals(5, decoded.hrZones.size)
        assertEquals(169, decoded.hrZones.first { it.zone == 5 }.minBpm)
        assertEquals(94, decoded.hrZones.first { it.zone == 1 }.minBpm)
        assertNotNull(decoded.rawHeaderBase64)
    }

    @Test
    fun decodeRunningWorkout_parsesDistancePaceCadenceAndSplits() {
        val runDurationSec = RUNNING_DURATION_SECONDS
        val telemetry = ByteArray(RUNNING_TELEMETRY_SAMPLES * RUNNING_TELEMETRY_STRIDE_BYTES)
        writeRunningTelemetrySample(telemetry, 0, elapsedSec = 0, bpm = 118, paceSec = RUNNING_AVG_PACE_SEC, cadenceSpm = RUNNING_CADENCE_SPM)
        writeRunningTelemetrySample(telemetry, RUNNING_TELEMETRY_STRIDE_BYTES, elapsedSec = 600, bpm = 154, paceSec = RUNNING_AVG_PACE_SEC, cadenceSpm = RUNNING_CADENCE_SPM)
        writeRunningTelemetrySample(telemetry, RUNNING_TELEMETRY_STRIDE_BYTES * 2, elapsedSec = 1200, bpm = 174, paceSec = RUNNING_AVG_PACE_SEC, cadenceSpm = RUNNING_CADENCE_SPM)

        val lapSpecs = listOf(
            intArrayOf(342, 1000, 342, 144, 155, 118),
            intArrayOf(332, 1000, 332, 152, 161, 146),
            intArrayOf(328, 1000, 328, 156, 165, 150),
            intArrayOf(325, 1000, 325, 160, 169, 153),
            intArrayOf(368, 1120, 328, 164, 174, 157)
        )
        val lapBytes = ByteArray(lapSpecs.size * RUNNING_LAP_STRIDE_BYTES)
        var elapsedAcc = 0
        lapSpecs.forEachIndexed { idx, spec ->
            val off = idx * RUNNING_LAP_STRIDE_BYTES
            lapBytes[off] = 0x00
            lapBytes[off + 1] = RUNNING_ACTIVITY_TYPE_CODE.toByte()
            writeHexHourBcdMs(lapBytes, off + 2, elapsedAcc)
            writeBcdHms(lapBytes, off + 5, spec[0])
            writeFloatLe(lapBytes, off + 8, spec[1] / 1000f)
            writeBcdMs(lapBytes, off + 12, spec[2])
            lapBytes[off + 14] = spec[3].toByte()
            lapBytes[off + 15] = spec[4].toByte()
            lapBytes[off + 16] = spec[5].toByte()
            elapsedAcc += spec[0]
        }

        val header = ByteArray(ActivityLogProtocol.HEADER_LENGTH) { 0xFF.toByte() }
        writeUint16Le(header, 2, 4)
        writeUint32Le(header, 10, telemetry.size.toLong())
        writeUint32Le(header, 18, lapBytes.size.toLong())
        header[32] = MOSCOW_UTC_PLUS_THREE_QUARTERS.toByte()
        writeHeaderDateTime(header, 33, 2026, 12, 12, 4, 30, 0)
        writeHeaderDateTime(header, 40, 2026, 12, 12, 4, 58, 15)
        header[69] = RUNNING_ACTIVITY_TYPE_CODE.toByte()
        writeBcdHms(header, 70, runDurationSec)
        writeFloatLe(header, 73, RUNNING_DISTANCE_METERS / 1000f)
        writeBcdMs(header, 77, RUNNING_AVG_PACE_SEC)
        writeBcdMs(header, 79, 305)
        writeBcdMs(header, 81, 362)
        writeUint32Le(header, 83, RUNNING_CALORIES_KCAL.toLong())
        header[87] = 56.toByte()
        header[88] = 4.toByte()
        header[89] = 40.toByte()
        writeUint16Le(header, 90, 64)
        header[92] = 3.toByte()
        header[95] = 154.toByte()
        header[96] = 174.toByte()
        header[97] = 118.toByte()
        header[152] = 188.toByte()

        val decoded = ActivityLog3515Decoder.decode(
            slotBit = 1,
            headerBytes = header,
            dataBytes = telemetry,
            lapBytes = lapBytes,
            dumpId = "slot_1_20261212_043000"
        )

        assertEquals(WorkoutSportType.RUNNING, decoded.sportType)
        assertEquals("Бег", decoded.title)
        assertEquals(LocalDate.of(2026, 12, 12), decoded.workoutDate)
        assertEquals(runDurationSec, decoded.durationSeconds)
        assertEquals(RUNNING_CALORIES_KCAL, decoded.caloriesKcal)
        assertEquals(RUNNING_DISTANCE_METERS, decoded.distanceMeters)
        assertEquals(RUNNING_AVG_PACE_SEC, decoded.avgPaceSecPerKm)
        assertEquals(RUNNING_CADENCE_SPM, decoded.avgCadenceSpm)
        assertEquals(5, decoded.laps.size)
        assertEquals(174, decoded.hrMaxBpm)
        assertFalse(decoded.isDemo)
    }

    @Test
    fun decodeTruncatedUnknownHeader_doesNotCrashAndPreservesRawHex() {
        val truncatedHeader = ByteArray(48) { 0xFF.toByte() }
        writeUint32Le(truncatedHeader, 10, 128L)
        truncatedHeader[32] = MOSCOW_UTC_PLUS_THREE_QUARTERS.toByte()
        writeHeaderDateTime(truncatedHeader, 33, 2026, 12, 10, 9, 15, 30)

        val decoded = ActivityLog3515Decoder.decode(
            slotBit = 7,
            headerBytes = truncatedHeader,
            dataBytes = null,
            lapBytes = null,
            dumpId = "slot_7_truncated"
        )

        assertEquals(7, decoded.slotBit)
        assertEquals(LocalDate.of(2026, 12, 10), decoded.workoutDate)
        assertEquals(12, decoded.startLocalTime.hour)
        assertEquals(15, decoded.startLocalTime.minute)
        assertEquals(128L, decoded.declaredLogDataBytes)
        assertEquals(WorkoutSportType.OTHER, decoded.sportType)
        assertTrue(decoded.rawHeaderHex.isNotBlank())
        assertNotNull(decoded.rawHeaderBase64)
    }

    @Test
    fun planWorkoutDownloads_sortsNewestFirstAndSkipsCachedSlotsInAllSlotsMode() {
        val oldest2025 = makeHeaderEntry(slotBit = 98, year = 2025, month = 9, day = 26, hour = 11, minute = 0)
        val mid2026 = makeHeaderEntry(slotBit = 42, year = 2026, month = 6, day = 15, hour = 14, minute = 0)
        val todayGym = makeHeaderEntry(slotBit = 18, year = 2026, month = 12, day = 12, hour = 15, minute = 30)
        val todayRun = makeHeaderEntry(slotBit = 19, year = 2026, month = 12, day = 12, hour = 18, minute = 10)

        val cachedSlotBits = setOf(98)
        val planned = ActivityLogProtocol.planWorkoutDownloads(
            headers = listOf(oldest2025, mid2026, todayGym, todayRun),
            downloadAllSlots = true,
            isAlreadyCached = { it.slotBit in cachedSlotBits }
        )

        assertEquals(listOf(19, 18, 42), planned.map { it.slotBit })
    }

    @Test
    fun planWorkoutDownloads_capsToTenNewestSlotsAndSkipsCachedWhenNotDownloadingAll() {
        val entries = (1..15).map { day ->
            makeHeaderEntry(
                slotBit = day,
                year = 2026,
                month = 12,
                day = day,
                hour = 10,
                minute = 0
            )
        }
        val alreadyCachedSlots = setOf(15, 13)

        val planned = ActivityLogProtocol.planWorkoutDownloads(
            headers = entries,
            downloadAllSlots = false,
            isAlreadyCached = { it.slotBit in alreadyCachedSlots }
        )

        // Top 10 newest are days 15..6; skipping cached 15 & 13 leaves 14, 12, 11, 10, 9, 8, 7, 6
        assertEquals(listOf(14, 12, 11, 10, 9, 8, 7, 6), planned.map { it.slotBit })
    }

    private fun makeHeaderEntry(
        slotBit: Int,
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int
    ): ActivityLogProtocol.WorkoutSlotHeaderEntry {
        val header = ByteArray(ActivityLogProtocol.HEADER_LENGTH) { 0xFF.toByte() }
        writeHeaderDateTime(header, 33, year, month, day, hour, minute, 0)
        return ActivityLogProtocol.WorkoutSlotHeaderEntry(
            slotBit = slotBit,
            headerBytes = header,
            pointers = ActivityLogProtocol.parseHeaderPointers(slotBit, header),
            sortKey = ActivityLogProtocol.headerSortKey(slotBit, header)
        )
    }

    private fun writeRunningTelemetrySample(
        dst: ByteArray,
        offset: Int,
        elapsedSec: Int,
        bpm: Int,
        paceSec: Int,
        cadenceSpm: Int
    ) {
        dst[offset] = 0x00
        writeHexHourBcdMs(dst, offset + 1, elapsedSec)
        dst[offset + 4] = 0x00
        writeBcdHms(dst, offset + 5, elapsedSec)
        writeBcdMs(dst, offset + 8, paceSec)
        dst[offset + 10] = bpm.toByte()
        dst[offset + 11] = 98.toByte()
        writeUint16Le(dst, offset + 14, cadenceSpm)
    }

    private fun writeHexHourBcdMs(dst: ByteArray, offset: Int, totalSeconds: Int) {
        dst[offset] = (totalSeconds / 3600).toByte()
        dst[offset + 1] = toBcd((totalSeconds % 3600) / 60)
        dst[offset + 2] = toBcd(totalSeconds % 60)
    }

    private fun writeBcdMs(dst: ByteArray, offset: Int, totalSeconds: Int) {
        dst[offset] = toBcd(totalSeconds / 60)
        dst[offset + 1] = toBcd(totalSeconds % 60)
    }

    private fun writeGymTelemetrySample(dst: ByteArray, offset: Int, elapsedSec: Int, bpm: Int) {
        dst[offset] = 0x00
        dst[offset + 1] = (elapsedSec / 3600).toByte()
        dst[offset + 2] = toBcd((elapsedSec % 3600) / 60)
        dst[offset + 3] = toBcd(elapsedSec % 60)
        dst[offset + 4] = 0x00
        writeBcdHms(dst, offset + 5, elapsedSec)
        dst[offset + 8] = bpm.toByte()
        dst[offset + 9] = 95.toByte()
    }

    private fun writeHeaderDateTime(
        dst: ByteArray,
        offset: Int,
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        second: Int
    ) {
        writeUint16Le(dst, offset, year)
        dst[offset + 2] = toBcd(month)
        dst[offset + 3] = toBcd(day)
        dst[offset + 4] = toBcd(hour)
        dst[offset + 5] = toBcd(minute)
        dst[offset + 6] = toBcd(second)
    }

    private fun writeBcdHms(dst: ByteArray, offset: Int, totalSeconds: Int) {
        dst[offset] = toBcd(totalSeconds / 3600)
        dst[offset + 1] = toBcd((totalSeconds % 3600) / 60)
        dst[offset + 2] = toBcd(totalSeconds % 60)
    }

    private fun toBcd(value: Int): Byte = (((value / 10) shl 4) or (value % 10)).toByte()

    private fun writeUint16Le(dst: ByteArray, offset: Int, value: Int) {
        dst[offset] = (value and 0xFF).toByte()
        dst[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    }

    private fun writeUint32Le(dst: ByteArray, offset: Int, value: Long) {
        dst[offset] = (value and 0xFFL).toByte()
        dst[offset + 1] = ((value ushr 8) and 0xFFL).toByte()
        dst[offset + 2] = ((value ushr 16) and 0xFFL).toByte()
        dst[offset + 3] = ((value ushr 24) and 0xFFL).toByte()
    }

    private fun writeFloatLe(dst: ByteArray, offset: Int, value: Float) {
        val bytes = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(value).array()
        System.arraycopy(bytes, 0, dst, offset, 4)
    }

    companion object {
        private const val MOSCOW_UTC_PLUS_THREE_QUARTERS = 12
        private const val RUNNING_ACTIVITY_TYPE_CODE = 0x81
        private const val RUNNING_DURATION_SECONDS = 28 * 60 + 15
        private const val RUNNING_CALORIES_KCAL = 340
        private const val RUNNING_DISTANCE_METERS = 5120
        private const val RUNNING_AVG_PACE_SEC = 331
        private const val RUNNING_CADENCE_SPM = 172
        private const val RUNNING_TELEMETRY_SAMPLES = 3
        private const val RUNNING_TELEMETRY_STRIDE_BYTES = 54
        private const val RUNNING_LAP_STRIDE_BYTES = 32
    }
}
