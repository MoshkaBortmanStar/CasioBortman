package com.example.casiobortman.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDate

class LifelogDecoderTest {

    @Test
    fun decode_liveCapturedDwH5600DumpExtractsRealStepsCaloriesHeartRateAndZones() {
        val capturedBytes = HexFormat.fromHexString(CAPTURED_LIVE_DWH5600_DUMP_HEX)

        val decoded = LifelogDecoder.decode(capturedBytes)

        assertEquals(534, decoded.totalBytes)
        assertEquals(15, decoded.formatVersion)
        assertEquals(300, decoded.timezoneOffsetMinutes) // UTC+5
        assertEquals(2124, decoded.headerSteps)
        assertEquals(2037, decoded.headerCaloriesKcal)
        assertEquals(6, decoded.sections.size)

        val today = decoded.days.single()
        assertEquals(LocalDate.of(2026, 12, 12), today.date)
        assertEquals(2124, today.totalSteps)
        assertEquals(2037, today.totalCaloriesKcal)

        // Daily HR bounds from 0x65/0x5e + valid 62 BPM reading from 0x52
        assertEquals(38, today.minHeartRateBpm)
        assertEquals(125, today.maxHeartRateBpm)
        assertEquals(50, today.restingHeartRateBpm)
        assertEquals(62, today.avgHeartRateBpm)
        assertEquals(15, today.heartRateSamples.size)
        assertEquals(listOf(62), today.heartRateSamples.mapNotNull { it.bpm })

        // 7 activity zone durations from 0x65/0x62
        assertEquals(7, today.zoneDurations.size)
        assertEquals(15L, today.zoneDurations[0].durationSeconds)
        assertEquals(22L * 60L + 43L, today.zoneDurations[1].durationSeconds)
        assertEquals(10L * 3600L + 27L * 60L + 9L, today.zoneDurations[5].durationSeconds)
        assertEquals(26L * 60L + 50L, today.zoneDurations[6].durationSeconds)

        // Cardio Load from 0x65/0x5b
        val cardio = today.cardioStatus
        assertNotNull(cardio)
        assertEquals(1, cardio!!.statusCode)
        assertEquals(0, cardio.strain)
        assertEquals(12, cardio.tolerance)

        // Sleep and Nightly Recharge blocks were not present in this afternoon dump
        assertNull(today.sleep)
        assertNull(today.nightlyRecharge)
    }

    @Test
    fun decode_sleepAndNightlyRechargeBlocksProduceFullSleepStagesAndRecoveryMetrics() {
        val stream = ByteArrayOutputStream()
        // 20-byte file header: 2026-12-12 05:00 UTC, steps=5400, calories=1850
        stream.write(0x00)
        stream.write(uint32Le(15))
        stream.write(byteArrayOf(26, 12, 12, 5, 0))
        stream.write(uint32Le(0)) // filled not strictly enforced by TLV walker
        stream.write(uint32Le(5400))
        stream.write(uint16Le(1850))

        // Sleep block (0x53): start 2026-12-11 21:00 UTC (+03:00 -> 2026-12-12 00:00 local)
        val sleepPayload = ByteArrayOutputStream().apply {
            // BCD yy, mm, dd, hh, mm, ss + tz (+3h = 12 quarters) + flags
            write(byteArrayOf(0x26, 0x12, 0x11, 0x21, 0x00, 0x00, 12, 0x09))
            // Transitions: (offsetSec, stageCode): 0->Light, 3600->Deep, 10800->REM, 16200->Awake, 17100->Light, 25200->End
            write(uint32Le(0)); write(uint32Le(3))       // Light: 60 min
            write(uint32Le(3600)); write(uint32Le(4))    // Deep: 120 min
            write(uint32Le(10800)); write(uint32Le(2))   // REM: 90 min
            write(uint32Le(16200)); write(uint32Le(1))   // Awake: 15 min
            write(uint32Le(17100)); write(uint32Le(3))   // Light: 135 min
            write(uint32Le(25200)); write(uint32Le(0))   // End: total 420 min (7h 00m)
        }.toByteArray()
        writeTlvRecord(stream, LifelogDecoder.TAG_SLEEP, sleepPayload)

        // Nightly Recharge block (0x5A, 55 bytes): date 2026-12-12
        val rechargePayload = ByteArray(55)
        rechargePayload[0] = 0x26 // BCD 26
        rechargePayload[1] = 0x12 // BCD 12
        rechargePayload[2] = 0x12 // BCD 12
        rechargePayload[3] = 12   // UTC+3
        rechargePayload[4] = 0x09
        rechargePayload[5] = 5    // rechargeStatus = Отличное
        rechargePayload[6] = 4    // ansStatus = Выше нормы
        rechargePayload[7] = 3    // sleepChargeStatus
        putFloat32Le(rechargePayload, 8, 4.2f)   // ansCharge
        rechargePayload[12] = 52  // avg night HR 52 BPM
        rechargePayload[13] = 55  // baseline HR 55 BPM
        putUint16Le(rechargePayload, 14, 1150)   // avg HR interval ms
        putUint16Le(rechargePayload, 16, 1090)   // baseline HR interval ms
        putUint16Le(rechargePayload, 18, 68)     // HRV RMSSD 68 ms
        putUint16Le(rechargePayload, 20, 58)     // baseline HRV 58 ms
        putFloat32Le(rechargePayload, 22, 13.5f) // breathing rate
        putFloat32Le(rechargePayload, 26, 14.0f) // baseline breathing rate
        rechargePayload[30] = 84                 // sleep score 84/100
        writeTlvRecord(stream, LifelogDecoder.TAG_NIGHTLY_RECHARGE, rechargePayload)

        val decoded = LifelogDecoder.decode(stream.toByteArray())
        val digest = decoded.days.first { it.date == LocalDate.of(2026, 12, 12) }

        val sleep = digest.sleep
        assertNotNull(sleep)
        assertEquals(420, sleep!!.totalDurationMinutes)
        assertEquals(120, sleep.deepMinutes)
        assertEquals(195, sleep.lightMinutes)
        assertEquals(90, sleep.remMinutes)
        assertEquals(15, sleep.awakeMinutes)
        assertEquals(84, sleep.sleepScore)
        assertEquals(5, sleep.segments.size)

        val recharge = digest.nightlyRecharge
        assertNotNull(recharge)
        assertEquals(5, recharge!!.rechargeStatusCode)
        assertEquals(4, recharge.ansStatusCode)
        assertEquals(4.2f, recharge.ansCharge!!, 0.01f)
        assertEquals(52, recharge.avgNightHeartRateBpm)
        assertEquals(68, recharge.hrvRmssdMs)
        assertEquals(13.5f, recharge.breathingRate!!, 0.01f)
        assertEquals(84, recharge.sleepScore)
    }

    @Test
    fun decode_demoBinaryPayloadDecodesCompleteSleepRecoveryStepsAndHeartRatePipeline() {
        val demoBinary = LifelogDemoPayloadBuilder.buildDemoPayload(
            date = DEMO_PREVIEW_DATE,
            snapshotHourLocal = DEMO_SNAPSHOT_HOUR_LOCAL
        )

        val decoded = LifelogDecoder.decode(demoBinary)

        assertEquals(demoBinary.size - 14, decoded.declaredBodyBytes)
        assertEquals(15, decoded.formatVersion)
        assertEquals(DEMO_TIMEZONE_OFFSET_MINUTES, decoded.timezoneOffsetMinutes)
        assertEquals(8, decoded.sections.size)

        val day = decoded.days.first { it.date == DEMO_PREVIEW_DATE }
        assertTrue(day.totalSteps > 5_000)
        assertEquals(DEMO_CALORIES_KCAL, day.totalCaloriesKcal)
        assertTrue(day.hourlySteps.count { it > 0 } >= 10)
        assertEquals(180, day.heartRateSamples.size)
        assertEquals(46, day.minHeartRateBpm)
        assertEquals(156, day.maxHeartRateBpm)
        assertEquals(52, day.restingHeartRateBpm)
        assertEquals(7, day.zoneDurations.size)

        val sleep = day.sleep
        assertNotNull(sleep)
        assertEquals(DEMO_SLEEP_TOTAL_MINUTES, sleep!!.totalDurationMinutes)
        assertEquals(DEMO_SLEEP_DEEP_MINUTES, sleep.deepMinutes)
        assertEquals(DEMO_SLEEP_LIGHT_MINUTES, sleep.lightMinutes)
        assertEquals(DEMO_SLEEP_REM_MINUTES, sleep.remMinutes)
        assertEquals(DEMO_SLEEP_AWAKE_MINUTES, sleep.awakeMinutes)
        assertEquals(DEMO_SLEEP_SCORE, sleep.sleepScore)
        assertEquals(DEMO_SLEEP_SEGMENT_COUNT, sleep.segments.size)

        val recharge = day.nightlyRecharge
        assertNotNull(recharge)
        assertEquals(5, recharge!!.rechargeStatusCode)
        assertEquals(4, recharge.ansStatusCode)
        assertEquals(3.8f, recharge.ansCharge!!, 0.01f)
        assertEquals(52, recharge.avgNightHeartRateBpm)
        assertEquals(72, recharge.hrvRmssdMs)
        assertEquals(13.4f, recharge.breathingRate!!, 0.01f)
        assertEquals(DEMO_SLEEP_SCORE, recharge.sleepScore)

        val cardio = day.cardioStatus
        assertNotNull(cardio)
        assertEquals(3, cardio!!.statusCode)
        assertEquals(42, cardio.strain)
        assertEquals(38, cardio.tolerance)
    }

    @Test
    fun mergeDailyReports_preservesMorningSleepAndRecoveryWhenEveningDeltaDumpLacksThem() {
        val morningDumpBytes = buildMorningDumpWithSleepAndRecovery()
        val eveningDumpBytes = HexFormat.fromHexString(CAPTURED_LIVE_DWH5600_DUMP_HEX)

        val morningDigest = LifelogDecoder.decode(morningDumpBytes)
            .days.first { it.date == MERGE_TEST_DATE }
        val eveningDigest = LifelogDecoder.decode(eveningDumpBytes)
            .days.first { it.date == MERGE_TEST_DATE }

        // Sanity preconditions: morning has sleep/recovery, evening live dump does not
        assertNotNull(morningDigest.sleep)
        assertNotNull(morningDigest.nightlyRecharge)
        assertNull(eveningDigest.sleep)
        assertNull(eveningDigest.nightlyRecharge)

        val merged = LifelogDecoder.mergeDailyReports(listOf(morningDigest, eveningDigest))
        assertNotNull(merged)
        val dailyReport = merged!!

        assertEquals(MERGE_TEST_DATE, dailyReport.date)
        // Evening cumulative steps, calories, and activity zones are preserved
        assertEquals(EVENING_TOTAL_STEPS, dailyReport.totalSteps)
        assertEquals(EVENING_TOTAL_CALORIES_KCAL, dailyReport.totalCaloriesKcal)
        assertEquals(7, dailyReport.zoneDurations.size)
        assertEquals(10L * 3600L + 27L * 60L + 9L, dailyReport.zoneDurations[5].durationSeconds)

        // Morning hourly steps are preserved in the combined day chart
        assertEquals(MORNING_EIGHT_AM_STEPS, dailyReport.hourlySteps[8])

        // Morning & evening valid HR readings are merged chronologically
        val validMergedBpms = dailyReport.heartRateSamples.mapNotNull { it.bpm }
        assertEquals(listOf(MORNING_HEART_RATE_BPM, EVENING_HEART_RATE_BPM), validMergedBpms)
        assertEquals(38, dailyReport.minHeartRateBpm)
        assertEquals(125, dailyReport.maxHeartRateBpm)
        assertEquals(50, dailyReport.restingHeartRateBpm)
        assertEquals((MORNING_HEART_RATE_BPM + EVENING_HEART_RATE_BPM) / 2, dailyReport.avgHeartRateBpm)

        // Morning Sleep (0x53) and Nightly Recharge (0x5A) are NOT lost by the afternoon/evening delta sync
        assertNotNull(dailyReport.sleep)
        assertEquals(420, dailyReport.sleep!!.totalDurationMinutes)
        assertEquals(84, dailyReport.sleep!!.sleepScore)
        assertNotNull(dailyReport.nightlyRecharge)
        assertEquals(68, dailyReport.nightlyRecharge!!.hrvRmssdMs)
        assertEquals(52, dailyReport.nightlyRecharge!!.avgNightHeartRateBpm)
    }

    @Test
    fun decode_truncatedInputReturnsEmptyDumpWithoutThrowing() {
        val decoded = LifelogDecoder.decode(byteArrayOf(0x00, 0x0f, 0x00))

        assertTrue(decoded.days.isEmpty())
        assertTrue(decoded.sections.isEmpty())
    }

    private fun buildMorningDumpWithSleepAndRecovery(): ByteArray {
        val stream = ByteArrayOutputStream()
        // 20-byte header: 2026-12-12 03:55 UTC (08:55 +05:00), steps=650, calories=520
        stream.write(0x00)
        stream.write(uint32Le(15))
        stream.write(byteArrayOf(26, 12, 12, 3, 55))
        stream.write(uint32Le(0))
        stream.write(uint32Le(MORNING_TOTAL_STEPS))
        stream.write(uint16Le(MORNING_TOTAL_CALORIES_KCAL))

        // 0x50 Steps: single 5-min slot at 08:55 local with 420 steps (UTC+5 = 20 quarters)
        val stepsPayload = ByteArrayOutputStream().apply {
            write(uint16Le(MORNING_EIGHT_AM_STEPS))
            write(20)
            write(0x09)
        }.toByteArray()
        writeTlvRecord(stream, LifelogDecoder.TAG_STEPS, stepsPayload)

        // 0x52 Heart Rate: morning 58 BPM reading at 08:54 local
        val hrPayload = byteArrayOf(MORNING_HEART_RATE_BPM.toByte(), 85, 20, 0x09)
        writeTlvRecord(stream, LifelogDecoder.TAG_HEART_RATE, hrPayload)

        // 0x53 Sleep: 2026-12-11 19:00 UTC (+05:00 -> 2026-12-12 00:00 local), 420 min total
        val sleepPayload = ByteArrayOutputStream().apply {
            write(byteArrayOf(0x26, 0x12, 0x11, 0x19, 0x00, 0x00, 20, 0x09))
            write(uint32Le(0)); write(uint32Le(3))
            write(uint32Le(3600)); write(uint32Le(4))
            write(uint32Le(10800)); write(uint32Le(2))
            write(uint32Le(16200)); write(uint32Le(1))
            write(uint32Le(17100)); write(uint32Le(3))
            write(uint32Le(25200)); write(uint32Le(0))
        }.toByteArray()
        writeTlvRecord(stream, LifelogDecoder.TAG_SLEEP, sleepPayload)

        // 0x5A Nightly Recharge for 2026-12-12
        val rechargePayload = ByteArray(55)
        rechargePayload[0] = 0x26
        rechargePayload[1] = 0x12
        rechargePayload[2] = 0x12
        rechargePayload[3] = 20
        rechargePayload[4] = 0x09
        rechargePayload[5] = 5
        rechargePayload[6] = 4
        rechargePayload[7] = 3
        putFloat32Le(rechargePayload, 8, 4.2f)
        rechargePayload[12] = 52
        rechargePayload[13] = 55
        putUint16Le(rechargePayload, 14, 1150)
        putUint16Le(rechargePayload, 16, 1090)
        putUint16Le(rechargePayload, 18, 68)
        putUint16Le(rechargePayload, 20, 58)
        putFloat32Le(rechargePayload, 22, 13.5f)
        putFloat32Le(rechargePayload, 26, 14.0f)
        rechargePayload[30] = 84
        writeTlvRecord(stream, LifelogDecoder.TAG_NIGHTLY_RECHARGE, rechargePayload)

        return stream.toByteArray()
    }

    private fun writeTlvRecord(out: ByteArrayOutputStream, tag: Byte, payload: ByteArray) {
        out.write(tag.toInt() and 0xFF)
        out.write(uint32Le(payload.size + 5))
        out.write(payload)
    }

    private fun uint16Le(value: Int): ByteArray =
        byteArrayOf((value and 0xFF).toByte(), ((value ushr 8) and 0xFF).toByte())

    private fun uint32Le(value: Int): ByteArray = byteArrayOf(
        (value and 0xFF).toByte(),
        ((value ushr 8) and 0xFF).toByte(),
        ((value ushr 16) and 0xFF).toByte(),
        ((value ushr 24) and 0xFF).toByte()
    )

    private fun putUint16Le(target: ByteArray, offset: Int, value: Int) {
        target[offset] = (value and 0xFF).toByte()
        target[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    }

    private fun putFloat32Le(target: ByteArray, offset: Int, value: Float) {
        val buf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(value).array()
        System.arraycopy(buf, 0, target, offset, 4)
    }

    companion object {
        private val DEMO_PREVIEW_DATE: LocalDate = LocalDate.of(2026, 12, 12)
        private const val DEMO_SNAPSHOT_HOUR_LOCAL = 18
        private const val DEMO_TIMEZONE_OFFSET_MINUTES = 300
        private const val DEMO_CALORIES_KCAL = 2480
        private const val DEMO_SLEEP_TOTAL_MINUTES = 445
        private const val DEMO_SLEEP_DEEP_MINUTES = 130
        private const val DEMO_SLEEP_LIGHT_MINUTES = 195
        private const val DEMO_SLEEP_REM_MINUTES = 105
        private const val DEMO_SLEEP_AWAKE_MINUTES = 15
        private const val DEMO_SLEEP_SCORE = 86
        private const val DEMO_SLEEP_SEGMENT_COUNT = 14

        private val MERGE_TEST_DATE: LocalDate = LocalDate.of(2026, 12, 12)
        private const val MORNING_TOTAL_STEPS = 650
        private const val MORNING_EIGHT_AM_STEPS = 420
        private const val MORNING_TOTAL_CALORIES_KCAL = 520
        private const val MORNING_HEART_RATE_BPM = 58
        private const val EVENING_TOTAL_STEPS = 2124
        private const val EVENING_TOTAL_CALORIES_KCAL = 2037
        private const val EVENING_HEART_RATE_BPM = 62

        // Real 534-byte Lifelog dump downloaded from Casio G-SHOCK DW-H5600-1 on 2026-12-12 17:59 (+05:00)
        private const val CAPTURED_LIVE_DWH5600_DUMP_HEX =
            "00 0f 00 00 00 1a 0c 0c 0c 3a 08 02 00 00 4c 08 " +
                "00 00 f5 07 65 63 00 00 00 5b 00 00 00 00 01 00 " +
                "00 0c 00 60 00 00 00 00 62 00 00 0f 00 16 2b 00 " +
                "00 1b 00 00 00 00 03 19 0a 1b 09 00 1a 32 61 fe " +
                "fe fe fe fe fe fe fe fe fe fe fe fe fe fe fe fe " +
                "fe fe fe fe fe fe fe fe fe fe fe fe fe fe fe fe " +
                "fe fe fe fe fe fe fe fe fe fe fe fe fe fe fe 00 " +
                "5e 7d 00 26 00 32 00 50 1d 00 00 00 00 00 14 09 " +
                "00 00 14 09 00 00 14 09 00 00 14 09 00 00 14 09 " +
                "00 00 14 09 51 1d 00 00 00 74 04 14 09 74 04 14 " +
                "09 74 04 14 09 74 04 14 09 74 04 14 09 74 04 14 " +
                "09 52 41 00 00 00 3e 19 14 09 fe fe 14 09 fe fe " +
                "14 09 fe fe 14 09 fe fe 14 09 fe fe 14 09 fe fe " +
                "14 09 fe fe 14 09 fe fe 14 09 fe fe 14 09 fe fe " +
                "14 09 fe fe 14 09 fe fe 14 09 fe fe 14 09 fe fe " +
                "14 09 56 5f 00 00 00 10 14 09 10 14 09 10 14 09 " +
                "10 14 09 10 14 09 10 14 09 10 14 09 10 14 09 10 " +
                "14 09 10 14 09 10 14 09 10 14 09 20 14 09 20 14 " +
                "09 20 14 09 10 14 09 10 14 09 10 14 09 10 14 09 " +
                "10 14 09 10 14 09 10 14 09 10 14 09 10 14 09 10 " +
                "14 09 10 14 09 10 14 09 10 14 09 20 14 09 20 14 " +
                "09 72 c5 00 00 00 26 12 12 12 55 14 09 80 80 80 " +
                "80 80 80 80 80 80 ff ff ff 00 00 00 00 ff ff ff " +
                "ff ff ff ff ff ff 26 12 12 12 50 14 09 80 80 80 " +
                "80 80 80 80 80 80 ff ff ff 00 00 00 00 ff ff ff " +
                "ff ff ff ff ff ff 26 12 12 12 45 14 09 e4 00 06 " +
                "00 00 00 13 06 3d 00 00 00 00 fe 08 00 00 66 00 " +
                "00 00 00 ff 04 00 26 12 12 12 40 14 09 80 80 80 " +
                "80 80 80 80 80 80 ff ff ff 00 00 00 00 ff ff ff " +
                "ff ff ff ff ff ff 26 12 12 12 35 14 09 80 80 80 " +
                "80 80 80 80 80 80 ff ff ff 00 00 00 00 ff ff ff " +
                "ff ff ff ff ff ff 26 12 12 12 30 14 09 1e 00 04 " +
                "00 00 00 40 3a 12 00 00 00 00 fe 0c 00 00 66 00 " +
                "00 00 00 ff 08 00"
    }
}
