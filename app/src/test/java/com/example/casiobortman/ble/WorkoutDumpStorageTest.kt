package com.example.casiobortman.ble

import com.example.casiobortman.protocol.ActivityLogProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class WorkoutDumpStorageTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun hasCompleteBundle_returnsTrueWhenHeaderDataAndLapFilesExist() {
        val dumpDir = tempFolder.newFolder("workout_dumps_complete")
        val storage = WorkoutDumpStorage(dumpDir)
        val headerBytes = buildWorkoutHeaderWithUtcStart(2026, 12, 12, 16, 30, 0)

        storage.saveWorkoutBundle(
            slotBit = SLOT_TODAY_GYM,
            headerBytes = headerBytes,
            dataBytes = ByteArray(EXPECTED_TELEMETRY_BYTES.toInt()) { 0x42 },
            lapBytes = ByteArray(EXPECTED_LAP_BYTES.toInt()) { 0x24 }
        )

        assertTrue(
            storage.hasCompleteBundle(
                slotBit = SLOT_TODAY_GYM,
                headerBytes = headerBytes,
                expectedLogBytes = EXPECTED_TELEMETRY_BYTES,
                expectedLapBytes = EXPECTED_LAP_BYTES
            )
        )
    }

    @Test
    fun hasCompleteBundle_returnsFalseWhenDataFileMissingOrEmpty() {
        val dumpDir = tempFolder.newFolder("workout_dumps_missing_data")
        val storage = WorkoutDumpStorage(dumpDir)
        val headerBytes = buildWorkoutHeaderWithUtcStart(2026, 12, 12, 17, 15, 0)

        storage.saveWorkoutBundle(
            slotBit = SLOT_TODAY_RUN,
            headerBytes = headerBytes,
            dataBytes = null,
            lapBytes = ByteArray(EXPECTED_LAP_BYTES.toInt()) { 0x11 }
        )

        assertFalse(
            storage.hasCompleteBundle(
                slotBit = SLOT_TODAY_RUN,
                headerBytes = headerBytes,
                expectedLogBytes = EXPECTED_TELEMETRY_BYTES,
                expectedLapBytes = EXPECTED_LAP_BYTES
            )
        )

        // Create a 0-byte _data.bin file to verify empty files are rejected as incomplete
        val dumpId = storage.resolveDumpId(SLOT_TODAY_RUN, headerBytes)!!
        File(dumpDir, "${dumpId}_data.bin").writeBytes(ByteArray(0))

        assertFalse(
            storage.hasCompleteBundle(
                slotBit = SLOT_TODAY_RUN,
                headerBytes = headerBytes,
                expectedLogBytes = EXPECTED_TELEMETRY_BYTES,
                expectedLapBytes = EXPECTED_LAP_BYTES
            )
        )
    }

    @Test
    fun hasCompleteBundle_returnsFalseWhenLapMissingForNonZeroExpectedLap() {
        val dumpDir = tempFolder.newFolder("workout_dumps_missing_lap")
        val storage = WorkoutDumpStorage(dumpDir)
        val headerBytes = buildWorkoutHeaderWithUtcStart(2026, 12, 12, 18, 0, 0)

        storage.saveWorkoutBundle(
            slotBit = SLOT_TODAY_RUN,
            headerBytes = headerBytes,
            dataBytes = ByteArray(EXPECTED_TELEMETRY_BYTES.toInt()) { 0x55 },
            lapBytes = null
        )

        assertFalse(
            storage.hasCompleteBundle(
                slotBit = SLOT_TODAY_RUN,
                headerBytes = headerBytes,
                expectedLogBytes = EXPECTED_TELEMETRY_BYTES,
                expectedLapBytes = EXPECTED_LAP_BYTES
            )
        )
        assertTrue(
            storage.hasCompleteBundle(
                slotBit = SLOT_TODAY_RUN,
                headerBytes = headerBytes,
                expectedLogBytes = EXPECTED_TELEMETRY_BYTES,
                expectedLapBytes = 0L
            )
        )
    }

    @Test
    fun hasCompleteBundle_allowsHeaderOnlyWhenExpectedLogAndLapAreZero() {
        val dumpDir = tempFolder.newFolder("workout_dumps_header_only")
        val storage = WorkoutDumpStorage(dumpDir)
        val headerBytes = buildWorkoutHeaderWithUtcStart(2026, 12, 11, 9, 0, 0)

        storage.saveWorkoutBundle(
            slotBit = SLOT_SHORT_SESSION,
            headerBytes = headerBytes,
            dataBytes = null,
            lapBytes = null
        )

        assertTrue(
            storage.hasCompleteBundle(
                slotBit = SLOT_SHORT_SESSION,
                headerBytes = headerBytes,
                expectedLogBytes = 0L,
                expectedLapBytes = 0L
            )
        )
    }

    @Test
    fun hasCompleteBundle_distinguishesRecycledCircularSlotByTimestamp() {
        val dumpDir = tempFolder.newFolder("workout_dumps_recycled_slot")
        val storage = WorkoutDumpStorage(dumpDir)
        val oldHeader = buildWorkoutHeaderWithUtcStart(2025, 9, 26, 14, 0, 0)
        val newHeader = buildWorkoutHeaderWithUtcStart(2026, 12, 12, 14, 0, 0)

        storage.saveWorkoutBundle(
            slotBit = SLOT_RECYCLED_RING_SLOT,
            headerBytes = oldHeader,
            dataBytes = ByteArray(EXPECTED_TELEMETRY_BYTES.toInt()) { 0x33 },
            lapBytes = null
        )

        assertTrue(
            storage.hasCompleteBundle(
                slotBit = SLOT_RECYCLED_RING_SLOT,
                headerBytes = oldHeader,
                expectedLogBytes = EXPECTED_TELEMETRY_BYTES,
                expectedLapBytes = 0L
            )
        )
        assertFalse(
            storage.hasCompleteBundle(
                slotBit = SLOT_RECYCLED_RING_SLOT,
                headerBytes = newHeader,
                expectedLogBytes = EXPECTED_TELEMETRY_BYTES,
                expectedLapBytes = 0L
            )
        )
    }

    @Test
    fun listBundles_sortsNewestWorkoutTimestampFirst() {
        val dumpDir = tempFolder.newFolder("workout_dumps_order")
        val storage = WorkoutDumpStorage(dumpDir)

        storage.saveWorkoutBundle(
            slotBit = 98,
            headerBytes = buildWorkoutHeaderWithUtcStart(2025, 9, 26, 10, 0, 0),
            dataBytes = byteArrayOf(0x01),
            lapBytes = null
        )
        storage.saveWorkoutBundle(
            slotBit = 2,
            headerBytes = buildWorkoutHeaderWithUtcStart(2026, 12, 12, 19, 15, 0),
            dataBytes = byteArrayOf(0x02),
            lapBytes = null
        )
        storage.saveWorkoutBundle(
            slotBit = 1,
            headerBytes = buildWorkoutHeaderWithUtcStart(2026, 12, 12, 17, 45, 0),
            dataBytes = byteArrayOf(0x03),
            lapBytes = null
        )

        val bundles = storage.listBundles()
        assertEquals(
            listOf(
                "slot_2_20261212_191500",
                "slot_1_20261212_174500",
                "slot_98_20250926_100000"
            ),
            bundles.map { it.dumpId }
        )
    }

    private fun buildWorkoutHeaderWithUtcStart(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        second: Int
    ): ByteArray {
        val header = ByteArray(ActivityLogProtocol.HEADER_LENGTH) { 0xFF.toByte() }
        header[33] = (year and 0xFF).toByte()
        header[34] = ((year ushr 8) and 0xFF).toByte()
        header[35] = toBcd(month)
        header[36] = toBcd(day)
        header[37] = toBcd(hour)
        header[38] = toBcd(minute)
        header[39] = toBcd(second)
        return header
    }

    private fun toBcd(value: Int): Byte = (((value / 10) shl 4) or (value % 10)).toByte()

    companion object {
        private const val SLOT_TODAY_GYM = 18
        private const val SLOT_TODAY_RUN = 19
        private const val SLOT_SHORT_SESSION = 20
        private const val SLOT_RECYCLED_RING_SLOT = 0
        private const val EXPECTED_TELEMETRY_BYTES = 128L
        private const val EXPECTED_LAP_BYTES = 22L
    }
}
