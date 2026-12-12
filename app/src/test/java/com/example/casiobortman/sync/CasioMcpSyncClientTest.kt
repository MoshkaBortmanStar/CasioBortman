package com.example.casiobortman.sync

import com.example.casiobortman.protocol.DecodedWorkout
import com.example.casiobortman.protocol.LifelogActivityZoneDuration
import com.example.casiobortman.protocol.LifelogCardioStatus
import com.example.casiobortman.protocol.LifelogDailyDigest
import com.example.casiobortman.protocol.LifelogHeartRateSample
import com.example.casiobortman.protocol.LifelogNightlyRecharge
import com.example.casiobortman.protocol.LifelogSleepSegment
import com.example.casiobortman.protocol.LifelogSleepSession
import com.example.casiobortman.protocol.LifelogSleepStageType
import com.example.casiobortman.protocol.WorkoutHrPoint
import com.example.casiobortman.protocol.WorkoutHrZone
import com.example.casiobortman.protocol.WorkoutLap
import com.example.casiobortman.protocol.WorkoutSportType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class CasioMcpSyncClientTest {

    @Test
    fun buildSyncPayloadJson_serializesCompleteDailyReportWithSleepAndRecovery() {
        val sampleDate = LocalDate.of(2026, 12, 12)
        val capturedLocal = LocalDateTime.of(2026, 12, 12, 18, 30, 0)
        val rawDumpHeader = byteArrayOf(0x00, 0x0F, 0x00, 0x00, 0x00)
        val hourlyDistribution = List(24) { hour -> if (hour == 10) 1420 else 0 }

        val sleepSession = LifelogSleepSession(
            date = sampleDate,
            startLocalTime = LocalDateTime.of(2026, 12, 11, 23, 35, 0),
            endLocalTime = LocalDateTime.of(2026, 12, 12, 7, 0, 0),
            totalDurationMinutes = 445,
            deepMinutes = 130,
            lightMinutes = 195,
            remMinutes = 105,
            awakeMinutes = 15,
            sleepScore = 86,
            segments = listOf(
                LifelogSleepSegment(LifelogSleepStageType.LIGHT, startOffsetSeconds = 0L, durationSeconds = 900L),
                LifelogSleepSegment(LifelogSleepStageType.DEEP, startOffsetSeconds = 900L, durationSeconds = 3300L),
                LifelogSleepSegment(LifelogSleepStageType.AWAKE, startOffsetSeconds = 4200L, durationSeconds = 300L)
            )
        )

        val nightlyRecharge = LifelogNightlyRecharge(
            date = sampleDate,
            rechargeStatusCode = 5,
            ansStatusCode = 4,
            sleepChargeStatusCode = 4,
            ansCharge = 3.8f,
            avgNightHeartRateBpm = 52,
            baselineHeartRateBpm = 55,
            avgHrIntervalMs = 1154,
            baselineHrIntervalMs = 1091,
            hrvRmssdMs = 72,
            baselineHrvMs = 61,
            breathingRate = 13.4f,
            baselineBreathingRate = 13.9f,
            sleepScore = 86
        )

        val dailyReport = LifelogDailyDigest(
            date = sampleDate,
            totalSteps = 8420,
            totalCaloriesKcal = 2340,
            activeMinutes = 74,
            minHeartRateBpm = 48,
            avgHeartRateBpm = 71,
            maxHeartRateBpm = 148,
            restingHeartRateBpm = 52,
            hourlySteps = hourlyDistribution,
            stepSamples = emptyList(),
            calorieSamples = emptyList(),
            heartRateSamples = listOf(
                LifelogHeartRateSample(
                    utcTime = LocalDateTime.of(2026, 12, 12, 5, 0),
                    localTime = LocalDateTime.of(2026, 12, 12, 10, 0),
                    bpm = 84,
                    reliability = 90,
                    timezoneOffsetMinutes = UTC_PLUS_FIVE_MINUTES
                )
            ),
            activitySamples = emptyList(),
            zoneDurations = listOf(
                LifelogActivityZoneDuration(zoneIndex = 1, labelRu = "Ходьба / умеренная", durationSeconds = 2700L)
            ),
            sleep = sleepSession,
            nightlyRecharge = nightlyRecharge,
            cardioStatus = LifelogCardioStatus(cardioLoad = 58.4f, statusCode = 3, strain = 42, tolerance = 38),
            activeCaloriesKcal = 610,
            stepGoal = 10000,
            distanceMeters = 6200
        )

        val json = CasioMcpSyncClient.buildSyncPayloadJson(
            digest = dailyReport,
            timezoneOffsetMinutes = UTC_PLUS_FIVE_MINUTES,
            capturedLocalTime = capturedLocal,
            rawDumpBytes = rawDumpHeader,
            isDemoData = false
        )

        assertTrue(json.contains("\"reportDate\":\"2026-12-12\""))
        assertTrue(json.contains("\"capturedAt\":\"2026-12-12T18:30:00+05:00\""))
        assertTrue(json.contains("\"timezoneOffsetMinutes\":300"))
        assertTrue(json.contains("\"watchModel\":\"DW-H5600-1\""))
        assertTrue(json.contains("\"rawBase64\":\"AA8AAAA=\""))
        assertTrue(json.contains("\"steps\":8420"))
        assertTrue(json.contains("\"stepGoal\":10000"))
        assertTrue(json.contains("\"distanceMeters\":6200"))
        assertTrue(json.contains("\"caloriesKcal\":2340"))
        assertTrue(json.contains("\"activeCaloriesKcal\":610"))
        assertTrue(json.contains("\"hrMinBpm\":48"))
        assertTrue(json.contains("\"hrAvgBpm\":71"))
        assertTrue(json.contains("\"hrMaxBpm\":148"))
        assertTrue(json.contains("\"restingHrBpm\":52"))
        assertTrue(json.contains("\"cardioLoad\":58.4"))
        assertTrue(json.contains("\"cardioLoadStatus\":\"Продуктивная\""))
        assertTrue(json.contains("\"zoneIndex\":1,\"label\":\"Ходьба / умеренная\",\"durationSeconds\":2700"))
        assertTrue(json.contains("\"sampleTime\":\"2026-12-12T10:00:00+05:00\",\"bpm\":84"))
        assertTrue(json.contains("\"sleepStart\":\"2026-12-11T23:35:00+05:00\""))
        assertTrue(json.contains("\"sleepEnd\":\"2026-12-12T07:00:00+05:00\""))
        assertTrue(json.contains("\"durationMinutes\":445,\"sleepScore\":86"))
        assertTrue(json.contains("\"stage\":\"DEEP\",\"startOffsetSeconds\":900,\"durationSeconds\":3300"))
        assertTrue(json.contains("\"rechargeStatus\":\"Отличное\",\"rechargeScore\":5"))
        assertTrue(json.contains("\"ansCharge\":3.8,\"ansStatus\":\"Выше нормы\",\"sleepCharge\":86"))
        assertTrue(json.contains("\"hrAvgSleepBpm\":52,\"hrvRmssdMs\":72,\"breathingRatePerMin\":13.4"))
    }

    @Test
    fun buildSyncPayloadJson_clampsAndFiltersOutOfRangeHeartRateReadings() {
        val sampleDate = LocalDate.of(2026, 12, 12)
        val reportWithInvalidBpm = LifelogDailyDigest(
            date = sampleDate,
            totalSteps = 1200,
            totalCaloriesKcal = 1500,
            activeMinutes = 20,
            minHeartRateBpm = 18,
            avgHeartRateBpm = 24,
            maxHeartRateBpm = 265,
            restingHeartRateBpm = 0,
            hourlySteps = List(24) { 0 },
            stepSamples = emptyList(),
            calorieSamples = emptyList(),
            heartRateSamples = listOf(
                LifelogHeartRateSample(
                    utcTime = LocalDateTime.of(2026, 12, 12, 6, 0),
                    localTime = LocalDateTime.of(2026, 12, 12, 11, 0),
                    bpm = 20,
                    reliability = 10,
                    timezoneOffsetMinutes = UTC_PLUS_FIVE_MINUTES
                ),
                LifelogHeartRateSample(
                    utcTime = LocalDateTime.of(2026, 12, 12, 6, 2),
                    localTime = LocalDateTime.of(2026, 12, 12, 11, 2),
                    bpm = 68,
                    reliability = 90,
                    timezoneOffsetMinutes = UTC_PLUS_FIVE_MINUTES
                ),
                LifelogHeartRateSample(
                    utcTime = LocalDateTime.of(2026, 12, 12, 6, 4),
                    localTime = LocalDateTime.of(2026, 12, 12, 11, 4),
                    bpm = 254,
                    reliability = 10,
                    timezoneOffsetMinutes = UTC_PLUS_FIVE_MINUTES
                ),
                LifelogHeartRateSample(
                    utcTime = LocalDateTime.of(2026, 12, 12, 6, 6),
                    localTime = LocalDateTime.of(2026, 12, 12, 11, 6),
                    bpm = null,
                    reliability = 0,
                    timezoneOffsetMinutes = UTC_PLUS_FIVE_MINUTES
                )
            ),
            activitySamples = emptyList(),
            zoneDurations = emptyList(),
            sleep = null,
            nightlyRecharge = null,
            cardioStatus = null
        )

        val json = CasioMcpSyncClient.buildSyncPayloadJson(
            digest = reportWithInvalidBpm,
            timezoneOffsetMinutes = UTC_PLUS_FIVE_MINUTES,
            capturedLocalTime = LocalDateTime.of(2026, 12, 12, 12, 0),
            rawDumpBytes = null,
            isDemoData = false
        )

        assertTrue(json.contains("\"hrMinBpm\":null"))
        assertTrue(json.contains("\"hrAvgBpm\":null"))
        assertTrue(json.contains("\"hrMaxBpm\":null"))
        assertTrue(json.contains("\"restingHrBpm\":null"))
        assertTrue(json.contains("\"bpm\":68"))
        assertFalse(json.contains("\"bpm\":20"))
        assertFalse(json.contains("\"bpm\":254"))
        assertTrue(json.contains("\"sleep\":null"))
        assertTrue(json.contains("\"recovery\":null"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun buildSyncPayloadJson_rejectsSyntheticDemoDataUpload() {
        val demoDay = LifelogDailyDigest(
            date = LocalDate.of(2026, 12, 12),
            totalSteps = 5000,
            totalCaloriesKcal = 2000,
            activeMinutes = 60,
            minHeartRateBpm = 50,
            avgHeartRateBpm = 72,
            maxHeartRateBpm = 140,
            restingHeartRateBpm = 54,
            hourlySteps = List(24) { 0 },
            stepSamples = emptyList(),
            calorieSamples = emptyList(),
            heartRateSamples = emptyList(),
            activitySamples = emptyList(),
            zoneDurations = emptyList(),
            sleep = null,
            nightlyRecharge = null,
            cardioStatus = null
        )

        CasioMcpSyncClient.buildSyncPayloadJson(
            digest = demoDay,
            timezoneOffsetMinutes = UTC_PLUS_FIVE_MINUTES,
            capturedLocalTime = LocalDateTime.of(2026, 12, 12, 18, 0),
            rawDumpBytes = null,
            isDemoData = true
        )
    }

    @Test
    fun helperExtractors_parseHealthResponseJsonCleanly() {
        val healthPayload = """{"status":"ok","storedDays":14,"version":"1.2.0"}"""

        assertEquals("ok", CasioMcpSyncClient.extractJsonString(healthPayload, "status"))
        assertEquals(14, CasioMcpSyncClient.extractJsonInt(healthPayload, "storedDays"))
        assertNull(CasioMcpSyncClient.extractJsonInt(healthPayload, "missingField"))
        assertEquals("https://sync.moshkabortman.dev:8443/casio", CasioMcpSyncClient.normalizeBaseUrl(" https://sync.moshkabortman.dev:8443/casio/// "))
    }

    @Test
    fun buildWorkoutsSyncPayloadJson_serializesRealWorkoutBatchMatchingCasioMcpContract() {
        val gymSession = DecodedWorkout(
            workoutUid = "DW-H5600-1_2026-12-03T21:45:00+03:00",
            slotBit = 2,
            dumpId = "slot_2_20261203_184500",
            workoutDate = LocalDate.of(2026, 12, 3),
            startLocalTime = LocalDateTime.of(2026, 12, 3, 21, 45, 0),
            endLocalTime = LocalDateTime.of(2026, 12, 3, 22, 27, 24),
            timezoneOffsetMinutes = MOSCOW_UTC_PLUS_THREE_MINUTES,
            sportType = WorkoutSportType.GYM_WORKOUT,
            rawActivityTypeCode = 0x8B,
            title = "Тренировка в спортзале",
            durationSeconds = 2544,
            caloriesKcal = 224,
            hrMinBpm = 57,
            hrAvgBpm = 97,
            hrMaxBpm = 130,
            cardioLoad = 19,
            cardioLoadStatus = "Очень низкий",
            carbsPct = 33,
            fatPct = 65,
            proteinPct = 2,
            hrZones = listOf(
                WorkoutHrZone(zone = 1, label = "1 VERY LIGHT", minBpm = 94, maxBpm = 112, durationSeconds = 1068, percentage = 42, isTarget = true),
                WorkoutHrZone(zone = 2, label = "2 LIGHT", minBpm = 113, maxBpm = 130, durationSeconds = 360, percentage = 14)
            ),
            hrTimeline = listOf(
                WorkoutHrPoint(offsetSeconds = 0, bpm = 57),
                WorkoutHrPoint(offsetSeconds = 1272, bpm = 72),
                WorkoutHrPoint(offsetSeconds = 2000, bpm = 260) // out-of-range BPM should be filtered out
            ),
            laps = listOf(
                WorkoutLap(lapNumber = 1, durationSeconds = 2544, avgHrBpm = 97, maxHrBpm = 130, caloriesKcal = 224)
            ),
            rawHeaderBase64 = "AAECAw==",
            isDemo = false
        )

        val json = CasioMcpSyncClient.buildWorkoutsSyncPayloadJson(listOf(gymSession))

        assertTrue(json.startsWith("{\"workouts\":["))
        assertTrue(json.contains("\"workoutUid\":\"DW-H5600-1_2026-12-03T21:45:00+03:00\""))
        assertTrue(json.contains("\"workoutDate\":\"2026-12-03\""))
        assertTrue(json.contains("\"startTime\":\"2026-12-03T21:45:00+03:00\""))
        assertTrue(json.contains("\"endTime\":\"2026-12-03T22:27:24+03:00\""))
        assertTrue(json.contains("\"sportType\":\"GYM_WORKOUT\""))
        assertTrue(json.contains("\"title\":\"Тренировка в спортзале\""))
        assertTrue(json.contains("\"durationSeconds\":2544"))
        assertTrue(json.contains("\"caloriesKcal\":224"))
        assertTrue(json.contains("\"hrMinBpm\":57,\"hrAvgBpm\":97,\"hrMaxBpm\":130"))
        assertTrue(json.contains("\"cardioLoad\":19,\"cardioLoadStatus\":\"Очень низкий\""))
        assertTrue(json.contains("\"carbsPct\":33,\"fatPct\":65,\"proteinPct\":2"))
        assertTrue(json.contains("\"zone\":1,\"label\":\"1 VERY LIGHT\",\"minBpm\":94,\"maxBpm\":112,\"durationSeconds\":1068,\"percentage\":42"))
        assertTrue(json.contains("{\"offsetSeconds\":1272,\"bpm\":72}"))
        assertFalse(json.contains("\"bpm\":260"))
        assertTrue(json.contains("\"lapNumber\":1,\"durationSeconds\":2544"))
        assertTrue(json.contains("\"rawHeaderBase64\":\"AAECAw==\""))
    }

    @Test(expected = IllegalArgumentException::class)
    fun buildWorkoutsSyncPayloadJson_rejectsSyntheticDemoWorkouts() {
        val demoWorkout = DecodedWorkout(
            workoutUid = "DW-H5600-1_demo",
            slotBit = 0,
            dumpId = "demo_gym",
            workoutDate = LocalDate.of(2026, 12, 12),
            startLocalTime = LocalDateTime.of(2026, 12, 12, 10, 0),
            endLocalTime = LocalDateTime.of(2026, 12, 12, 10, 42),
            timezoneOffsetMinutes = MOSCOW_UTC_PLUS_THREE_MINUTES,
            sportType = WorkoutSportType.GYM_WORKOUT,
            rawActivityTypeCode = 0x8B,
            title = "Тренировка в спортзале",
            durationSeconds = 2520,
            caloriesKcal = 220,
            isDemo = true
        )

        CasioMcpSyncClient.buildWorkoutsSyncPayloadJson(listOf(demoWorkout))
    }

    companion object {
        private const val UTC_PLUS_FIVE_MINUTES = 300
        private const val MOSCOW_UTC_PLUS_THREE_MINUTES = 180
    }
}
