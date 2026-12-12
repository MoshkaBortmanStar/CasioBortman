package com.example.casiobortman.protocol

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale
import kotlin.math.roundToInt

enum class WorkoutSportType(
    val apiCode: String,
    val titleRu: String,
    val badgeEn: String
) {
    GYM_WORKOUT("GYM_WORKOUT", "Тренировка в спортзале", "GYM WORKOUT"),
    RUNNING("RUNNING", "Бег", "RUNNING"),
    WALKING("WALKING", "Ходьба", "WALKING"),
    INTERVAL_TIMER("INTERVAL_TIMER", "Интервальный таймер", "INTERVAL TIMER"),
    OTHER("OTHER", "Тренировка", "WORKOUT");

    companion object {
        /**
         * Maps the Casio QW3515/3516 `ActivityType3515` summary byte at `header[69]`
         * (verified against `ActivityType3515Extension.fromSummary` in `libapp.so`).
         */
        fun fromRawCode(code: Int): WorkoutSportType = when (code) {
            0x81, 0x82, 0x83, 0x84 -> RUNNING
            0x85, 0x86, 0x87 -> WALKING
            0x8B -> GYM_WORKOUT
            0x8E -> INTERVAL_TIMER
            else -> OTHER
        }
    }
}

data class WorkoutHrZone(
    val zone: Int,          // 1..5 (1 VERY LIGHT .. 5 MAXIMUM)
    val label: String,      // e.g. "5 MAXIMUM", "1 VERY LIGHT"
    val minBpm: Int,
    val maxBpm: Int?,       // null for top zone ("169 - bpm")
    val durationSeconds: Int,
    val percentage: Int,
    val isTarget: Boolean = false
)

data class WorkoutHrPoint(
    val offsetSeconds: Int,
    val bpm: Int
)

data class WorkoutLap(
    val lapNumber: Int,
    val durationSeconds: Int,
    val distanceMeters: Int? = null,
    val avgPaceSecPerKm: Int? = null,
    val avgHrBpm: Int? = null,
    val maxHrBpm: Int? = null,
    val minHrBpm: Int? = null,
    val caloriesKcal: Int? = null
)

data class DecodedWorkout(
    val workoutUid: String,
    val slotBit: Int,
    val dumpId: String,
    val workoutDate: LocalDate,
    val startLocalTime: LocalDateTime,
    val endLocalTime: LocalDateTime,
    val timezoneOffsetMinutes: Int,
    val sportType: WorkoutSportType,
    val rawActivityTypeCode: Int,
    val title: String,
    val durationSeconds: Int,
    val caloriesKcal: Int,
    val distanceMeters: Int? = null,
    val avgPaceSecPerKm: Int? = null,
    val avgCadenceSpm: Int? = null,
    val steps: Int? = null,
    val hrMinBpm: Int? = null,
    val hrAvgBpm: Int? = null,
    val hrMaxBpm: Int? = null,
    val profileMaxHrBpm: Int = DEFAULT_MAX_HR_BPM,
    val cardioLoad: Int? = null,
    val cardioLoadStatus: String? = null,
    val carbsPct: Int? = null,
    val fatPct: Int? = null,
    val proteinPct: Int? = null,
    val hrZones: List<WorkoutHrZone> = emptyList(),
    val hrTimeline: List<WorkoutHrPoint> = emptyList(),
    val laps: List<WorkoutLap> = emptyList(),
    val declaredLogDataBytes: Long = 0L,
    val declaredLapDataBytes: Long = 0L,
    val rawHeaderHex: String = "",
    val rawHeaderBase64: String? = null,
    val isDemo: Boolean = false
) {
    val startTimeIso: String
        get() {
            val offset = ZoneOffset.ofTotalSeconds(timezoneOffsetMinutes * 60)
            return startLocalTime.atOffset(offset).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        }

    val endTimeIso: String
        get() {
            val offset = ZoneOffset.ofTotalSeconds(timezoneOffsetMinutes * 60)
            return endLocalTime.atOffset(offset).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        }

    companion object {
        const val DEFAULT_MAX_HR_BPM = 188
    }
}

/**
 * Pure Kotlin binary decoder for Casio G-SHOCK DW-H5600-1 (Module 3515/3516) Activity Logs.
 *
 * Byte layouts verified against `RawActivityLog3515Parser`, `GymWorkoutParser`,
 * `IntervalTimerParser`, `RunningParser`, `WalkingParser`, and `OtherActivityParser`
 * in Casio Watches `libapp.so`:
 *
 * - **Header (`cat = 30`, 256 bytes):**
 *   - `b[2..3]`: `dataFormatVersion` (u16 LE)
 *   - `b[10..13]`: `totalLogDataSize` (u32 LE)
 *   - `b[18..21]`: `totalLapDataSize` (u32 LE)
 *   - `b[26..29]`: `totalWalkOneMinuteLapDataSize` (u32 LE)
 *   - `b[32]`: `offsetForStartTimeUtc` (i8 quarters of an hour, e.g. `+12` = UTC+3)
 *   - `b[33..39]`: `startTimeUtc` (`year`: u16 LE BCD or binary, `month, day, hour, min, sec`: BCD or binary)
 *   - `b[40..46]`: `endTimeUtc`
 *   - `b[47..50]`: `firstLogDataAddress`, `b[51..54]`: `firstLapDataAddress`
 *   - `b[69]`: `activityType` (`0x81..0x84` Running, `0x85..0x87` Walking, `0x8B` Gym Workout, `0x8E` Interval Timer)
 *   - `b[70..72]`: `splitTime` / duration (`HH, MM, SS` BCD)
 *   - Summary body (`b[73..]`): sport-specific layout (Gym/Interval vs Running vs Walking)
 * - **Telemetry (`cat = 31`):**
 *   - Gym / Interval Timer: 22-byte records (`elapsedTime`, `splitTime`, `heartRate`, `hrReliability`, `carbs/protein/fat` floats)
 *   - Running / Walking: 54-byte records (`elapsedTime`, `splitTime`, `pace`, `heartRate`, `cadence`, ...)
 * - **Laps (`cat = 32`):**
 *   - Gym / Interval Timer: 11-byte records (`isManual`, `lapType`, `lapStart`, `lapDuration`, `avgHr`, `maxHr`, `minHr`)
 *   - Other: 27-byte records; Running / Walking: distance + pace + HR lap records
 *
 * Resilient by design: gracefully handles truncated/unknown payloads without crashing,
 * always preserving start time, declared sizes, raw hex summary, and base64 header.
 */
object ActivityLog3515Decoder {
    const val MIN_VALID_BPM = 25
    const val MAX_VALID_BPM = 250
    private const val INVALID_UINT8 = 0xFE
    private const val INVALID_INT8 = 0x7E
    private const val INVALID_UINT16 = 0xFEFE
    private const val INVALID_UINT32 = 0xFFFFFFFEL

    private const val SUMMARY_OFFSET = 69
    private const val GYM_DATA_RECORD_SIZE = 22
    private const val GYM_LAP_RECORD_SIZE = 11
    private const val OTHER_LAP_RECORD_SIZE = 27
    private const val RUN_DATA_BASE_RECORD_SIZE = 54
    private const val RUN_LAP_BASE_RECORD_SIZE = 32

    fun decode(
        slotBit: Int,
        headerBytes: ByteArray,
        dataBytes: ByteArray? = null,
        lapBytes: ByteArray? = null,
        dumpId: String = "slot_$slotBit",
        fallbackTimezoneOffsetMinutes: Int = ZoneOffset.systemDefault().rules.getOffset(java.time.Instant.now()).totalSeconds / 60,
        isDemo: Boolean = false
    ): DecodedWorkout {
        val pointers = ActivityLogProtocol.parseHeaderPointers(slotBit, headerBytes)
        val formatVersion = if (headerBytes.size >= 4) readUint16Le(headerBytes, 2) else 0

        val tzOffsetMinutes = parseTimezoneOffsetMinutes(headerBytes, fallbackTimezoneOffsetMinutes)
        val startUtc = parseHeaderDateTime7(headerBytes, 33)
        val endUtc = parseHeaderDateTime7(headerBytes, 40)

        val startLocal = (startUtc ?: LocalDateTime.now().minusMinutes(30))
            .plusMinutes(tzOffsetMinutes.toLong())

        val rawActivityCode = if (headerBytes.size > SUMMARY_OFFSET) {
            headerBytes[SUMMARY_OFFSET].toInt() and 0xFF
        } else {
            0
        }
        val sportType = WorkoutSportType.fromRawCode(rawActivityCode)
        val title = resolveTitleRu(rawActivityCode, sportType)

        val summaryDuration = if (headerBytes.size >= SUMMARY_OFFSET + 4) {
            parseBcdHmsSeconds(headerBytes, SUMMARY_OFFSET + 1)
        } else {
            null
        }

        val summary = parseSummaryFields(
            headerBytes = headerBytes,
            sportType = sportType,
            rawActivityCode = rawActivityCode,
            formatVersion = formatVersion
        )

        val hrTimelineResult = parseTelemetryData(
            sportType = sportType,
            dataBytes = dataBytes
        )
        val timeline = hrTimelineResult.hrPoints

        val computedDuration = summaryDuration
            ?.takeIf { it > 0 }
            ?: if (startUtc != null && endUtc != null && !endUtc.isBefore(startUtc)) {
                java.time.Duration.between(startUtc, endUtc).seconds.toInt()
            } else {
                timeline.maxOfOrNull { it.offsetSeconds } ?: 0
            }

        val endLocal = if (endUtc != null && startUtc != null && !endUtc.isBefore(startUtc)) {
            endUtc.plusMinutes(tzOffsetMinutes.toLong())
        } else {
            startLocal.plusSeconds(computedDuration.toLong().coerceAtLeast(0L))
        }

        val timelineBpms = timeline.map { it.bpm }
        val hrMin = summary.hrMinBpm ?: timelineBpms.minOrNull()
        val hrMax = summary.hrMaxBpm ?: timelineBpms.maxOrNull()
        val hrAvg = summary.hrAvgBpm ?: if (timelineBpms.isNotEmpty()) {
            timelineBpms.average().roundToInt()
        } else {
            null
        }

        val profileMaxHr = summary.profileMaxHrBpm
            ?.takeIf { it in 130..230 }
            ?: DecodedWorkout.DEFAULT_MAX_HR_BPM

        val parsedLaps = parseLaps(
            sportType = sportType,
            lapBytes = lapBytes,
            summaryDurationSeconds = computedDuration,
            summaryDistanceMeters = summary.distanceMeters,
            summaryAvgPace = summary.avgPaceSecPerKm,
            summaryAvgHr = hrAvg,
            summaryMaxHr = hrMax,
            summaryMinHr = hrMin,
            summaryCalories = summary.caloriesKcal
        )

        val hrZones = computeHrZones(
            timeline = timeline,
            totalDurationSeconds = computedDuration,
            profileMaxHrBpm = profileMaxHr,
            hrMin = hrMin,
            hrAvg = hrAvg,
            hrMax = hrMax
        )

        val avgCadence = summary.avgCadenceSpm ?: hrTimelineResult.avgCadenceSpm
        val estimatedSteps = summary.steps ?: if (avgCadence != null && avgCadence > 0 && computedDuration > 0) {
            ((avgCadence.toLong() * computedDuration.toLong()) / 60L).toInt()
        } else {
            null
        }

        val startIso = startLocal
            .atOffset(ZoneOffset.ofTotalSeconds(tzOffsetMinutes * 60))
            .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        val workoutUid = "DW-H5600-1_$startIso"

        val normalizedCarbs = summary.carbsPct
        val normalizedFat = summary.fatPct
        val normalizedProtein = summary.proteinPct

        val rawHex = HexFormat.toHexString(headerBytes.copyOf(minOf(headerBytes.size, 128)))
        val rawBase64 = if (headerBytes.isNotEmpty()) {
            Base64.getEncoder().encodeToString(headerBytes)
        } else {
            null
        }

        return DecodedWorkout(
            workoutUid = workoutUid,
            slotBit = slotBit,
            dumpId = dumpId,
            workoutDate = startLocal.toLocalDate(),
            startLocalTime = startLocal,
            endLocalTime = endLocal,
            timezoneOffsetMinutes = tzOffsetMinutes,
            sportType = sportType,
            rawActivityTypeCode = rawActivityCode,
            title = title,
            durationSeconds = computedDuration.coerceAtLeast(0),
            caloriesKcal = (summary.caloriesKcal ?: 0).coerceAtLeast(0),
            distanceMeters = summary.distanceMeters?.takeIf { it >= 0 },
            avgPaceSecPerKm = summary.avgPaceSecPerKm?.takeIf { it > 0 },
            avgCadenceSpm = avgCadence?.takeIf { it > 0 },
            steps = estimatedSteps?.takeIf { it >= 0 },
            hrMinBpm = sanitizeBpm(hrMin),
            hrAvgBpm = sanitizeBpm(hrAvg),
            hrMaxBpm = sanitizeBpm(hrMax),
            profileMaxHrBpm = profileMaxHr,
            cardioLoad = summary.cardioLoad?.takeIf { it >= 0 },
            cardioLoadStatus = summary.cardioLoadStatus,
            carbsPct = normalizedCarbs,
            fatPct = normalizedFat,
            proteinPct = normalizedProtein,
            hrZones = hrZones,
            hrTimeline = timeline,
            laps = parsedLaps,
            declaredLogDataBytes = pointers.totalLogDataSize,
            declaredLapDataBytes = pointers.totalLapDataSize,
            rawHeaderHex = rawHex,
            rawHeaderBase64 = rawBase64,
            isDemo = isDemo
        )
    }

    private data class SummaryFields(
        val caloriesKcal: Int? = null,
        val distanceMeters: Int? = null,
        val avgPaceSecPerKm: Int? = null,
        val avgCadenceSpm: Int? = null,
        val steps: Int? = null,
        val carbsPct: Int? = null,
        val fatPct: Int? = null,
        val proteinPct: Int? = null,
        val cardioLoad: Int? = null,
        val cardioLoadStatus: String? = null,
        val hrAvgBpm: Int? = null,
        val hrMaxBpm: Int? = null,
        val hrMinBpm: Int? = null,
        val profileMaxHrBpm: Int? = null
    )

    private fun parseSummaryFields(
        headerBytes: ByteArray,
        sportType: WorkoutSportType,
        rawActivityCode: Int,
        formatVersion: Int
    ): SummaryFields {
        if (headerBytes.size < SUMMARY_OFFSET + 17) return SummaryFields()

        return when (sportType) {
            WorkoutSportType.GYM_WORKOUT,
            WorkoutSportType.INTERVAL_TIMER -> parseGymOrIntervalSummary(headerBytes, formatVersion)

            WorkoutSportType.RUNNING -> parseRunningSummary(headerBytes, formatVersion)
            WorkoutSportType.WALKING -> parseWalkingSummary(headerBytes, formatVersion)
            WorkoutSportType.OTHER -> {
                // OtherActivityParser shares Gym/Interval summary layout on DW-H5600 when code is 0x8D or unknown
                if (rawActivityCode == 0x88 || rawActivityCode == 0x8C) {
                    parseWalkingSummary(headerBytes, formatVersion)
                } else {
                    parseGymOrIntervalSummary(headerBytes, formatVersion)
                }
            }
        }
    }

    /**
     * Exact byte offsets verified from `GymWorkoutParser.parseSummary` (`0x319ae50`)
     * and `IntervalTimerParser.parseSummary` (`0x319b158`) in `libapp.so`:
     * - `73..76`: calories (u32 LE)
     * - `77`: carbs%, `78`: protein%, `79`: fat%
     * - `80..81`: cardioLoad (u16 LE)
     * - `82`: cardioLoadFeedback (i8, 1..5)
     * - `83`: avgHr, `84`: maxHr, `85`: minHr
     * - `86..87`: lapNumberOfTimes (u16 LE)
     * - `88..98`: activityProfile (11 bytes)
     * - `99`: trainingBackground, `100..103`: preferredSleep
     * - `104`: maximumHR, `105`: restingHR, `106`: vo2Max
     * - `107..110`: cardioLoadFloat (f32 LE when formatVersion >= 4)
     */
    private fun parseGymOrIntervalSummary(bytes: ByteArray, formatVersion: Int): SummaryFields {
        val calories = readValidatedUint32(bytes, 73)?.toInt()
        val carbs = readValidatedPct(bytes, 77)
        val protein = readValidatedPct(bytes, 78)
        val fat = readValidatedPct(bytes, 79)
        val cardioLoadInt = readValidatedUint16(bytes, 80)
        val cardioFeedback = readValidatedInt8(bytes, 82)
        val hrAvg = readValidatedBpm(bytes, 83)
        val hrMax = readValidatedBpm(bytes, 84)
        val hrMin = readValidatedBpm(bytes, 85)
        val profileMaxHr = readValidatedBpm(bytes, 104)
        val cardioLoadFloat = if (formatVersion >= 4 && bytes.size >= 111) {
            readValidatedFloat(bytes, 107)?.takeIf { it >= 0f && it <= 5000f }?.roundToInt()
        } else {
            null
        }
        val effectiveCardio = cardioLoadFloat ?: cardioLoadInt
        return SummaryFields(
            caloriesKcal = calories,
            carbsPct = carbs,
            fatPct = fat,
            proteinPct = protein,
            cardioLoad = effectiveCardio,
            cardioLoadStatus = mapCardioLoadStatusRu(cardioFeedback, effectiveCardio),
            hrAvgBpm = hrAvg,
            hrMaxBpm = hrMax,
            hrMinBpm = hrMin,
            profileMaxHrBpm = profileMaxHr
        )
    }

    /**
     * Exact byte offsets verified from `RunningParser.parseSummary` (`0x319c0e8`):
     * - `73..76`: distance (f32 LE, km or m)
     * - `77..78`: avgPace (`MM:SS` BCD), `79..80`: maxPace, `81..82`: minPace
     * - `83..86`: calories (u32 LE)
     * - `87`: carbs%, `88`: protein%, `89`: fat%
     * - `90..91`: cardioLoad (u16 LE)
     * - `92`: cardioLoadFeedback (i8)
     * - `93..94`: runningIndexInput, runningIndexEval
     * - `95`: avgHr, `96`: maxHr, `97`: minHr
     * - `98..119`: altitude(4), ascent/descent(8), stride/vert/cadence/laps(10)
     * - `120..`: accelerationCalibration + activityProfile
     */
    private fun parseRunningSummary(bytes: ByteArray, formatVersion: Int): SummaryFields {
        val distanceMeters = parseDistanceMeters(readValidatedFloat(bytes, 73))
        val avgPace = parseBcdMsSeconds(bytes, 77)
        val calories = readValidatedUint32(bytes, 83)?.toInt()
        val carbs = readValidatedPct(bytes, 87)
        val protein = readValidatedPct(bytes, 88)
        val fat = readValidatedPct(bytes, 89)
        val cardioLoadInt = readValidatedUint16(bytes, 90)
        val cardioFeedback = readValidatedInt8(bytes, 92)
        val hrAvg = readValidatedBpm(bytes, 95)
        val hrMax = readValidatedBpm(bytes, 96)
        val hrMin = readValidatedBpm(bytes, 97)
        val profileMaxHr = findProfileMaxHrSafe(bytes, candidateOffsets = intArrayOf(152, 150, 148, 136))
        val cardioFloat = if (formatVersion >= 4) {
            findCardioFloatNearEnd(bytes, candidateOffsets = intArrayOf(155, 153, 151))
        } else {
            null
        }
        val effectiveCardio = cardioFloat ?: cardioLoadInt
        return SummaryFields(
            caloriesKcal = calories,
            distanceMeters = distanceMeters,
            avgPaceSecPerKm = avgPace,
            carbsPct = carbs,
            fatPct = fat,
            proteinPct = protein,
            cardioLoad = effectiveCardio,
            cardioLoadStatus = mapCardioLoadStatusRu(cardioFeedback, effectiveCardio),
            hrAvgBpm = hrAvg,
            hrMaxBpm = hrMax,
            hrMinBpm = hrMin,
            profileMaxHrBpm = profileMaxHr
        )
    }

    /**
     * Exact byte offsets verified from `WalkingParser.parseSummary` (`0x319d104`):
     * - `73..76`: distance (f32 LE)
     * - `77..82`: avgPace, maxPace, minPace (3 × 2B `MM:SS` BCD)
     * - `83..90`: avgSpeed, maxSpeed (2 × f32 LE)
     * - `91..94`: calories (u32 LE)
     * - `95`: carbs%, `96`: protein%, `97`: fat%
     * - `98..99`: cardioLoad (u16 LE)
     * - `100`: cardioLoadFeedback (i8)
     * - `101`: avgHr, `102`: maxHr, `103`: minHr
     */
    private fun parseWalkingSummary(bytes: ByteArray, formatVersion: Int): SummaryFields {
        val distanceMeters = parseDistanceMeters(readValidatedFloat(bytes, 73))
        val avgPace = parseBcdMsSeconds(bytes, 77)
        val calories = readValidatedUint32(bytes, 91)?.toInt()
        val carbs = readValidatedPct(bytes, 95)
        val protein = readValidatedPct(bytes, 96)
        val fat = readValidatedPct(bytes, 97)
        val cardioLoadInt = readValidatedUint16(bytes, 98)
        val cardioFeedback = readValidatedInt8(bytes, 100)
        val hrAvg = readValidatedBpm(bytes, 101)
        val hrMax = readValidatedBpm(bytes, 102)
        val hrMin = readValidatedBpm(bytes, 103)
        val profileMaxHr = findProfileMaxHrSafe(bytes, candidateOffsets = intArrayOf(156, 154, 152))
        val cardioFloat = if (formatVersion >= 4) {
            findCardioFloatNearEnd(bytes, candidateOffsets = intArrayOf(159, 157, 155))
        } else {
            null
        }
        val effectiveCardio = cardioFloat ?: cardioLoadInt
        return SummaryFields(
            caloriesKcal = calories,
            distanceMeters = distanceMeters,
            avgPaceSecPerKm = avgPace,
            carbsPct = carbs,
            fatPct = fat,
            proteinPct = protein,
            cardioLoad = effectiveCardio,
            cardioLoadStatus = mapCardioLoadStatusRu(cardioFeedback, effectiveCardio),
            hrAvgBpm = hrAvg,
            hrMaxBpm = hrMax,
            hrMinBpm = hrMin,
            profileMaxHrBpm = profileMaxHr
        )
    }

    private data class TelemetryParseResult(
        val hrPoints: List<WorkoutHrPoint>,
        val avgCadenceSpm: Int?
    )

    private fun parseTelemetryData(
        sportType: WorkoutSportType,
        dataBytes: ByteArray?
    ): TelemetryParseResult {
        if (dataBytes == null || dataBytes.isEmpty()) {
            return TelemetryParseResult(emptyList(), null)
        }

        val points = mutableListOf<WorkoutHrPoint>()
        val cadences = mutableListOf<Int>()

        when (sportType) {
            WorkoutSportType.GYM_WORKOUT,
            WorkoutSportType.INTERVAL_TIMER,
            WorkoutSportType.OTHER -> {
                var offset = 0
                while (offset + GYM_DATA_RECORD_SIZE <= dataBytes.size) {
                    val elapsedSec = parseHexHourBcdMsSeconds(dataBytes, offset + 1)
                    val splitSec = parseBcdHmsSeconds(dataBytes, offset + 5)
                    val hr = readValidatedBpm(dataBytes, offset + 8)
                    val effectiveSec = elapsedSec ?: splitSec ?: (offset / GYM_DATA_RECORD_SIZE)
                    if (hr != null) {
                        points.add(WorkoutHrPoint(offsetSeconds = effectiveSec, bpm = hr))
                    }
                    offset += GYM_DATA_RECORD_SIZE
                }
            }

            WorkoutSportType.RUNNING,
            WorkoutSportType.WALKING -> {
                val stride = detectRunningDataStride(dataBytes)
                var offset = 0
                while (offset + stride <= dataBytes.size) {
                    val elapsedSec = parseHexHourBcdMsSeconds(dataBytes, offset + 1)
                    val splitSec = parseBcdHmsSeconds(dataBytes, offset + 5)
                    val hr = readValidatedBpm(dataBytes, offset + 10)
                    val cadence = if (offset + 16 <= dataBytes.size) {
                        readValidatedUint16(dataBytes, offset + 14)?.takeIf { it in 30..250 }
                    } else {
                        null
                    }
                    val effectiveSec = elapsedSec ?: splitSec ?: (offset / stride)
                    if (hr != null) {
                        points.add(WorkoutHrPoint(offsetSeconds = effectiveSec, bpm = hr))
                    }
                    if (cadence != null) {
                        cadences.add(cadence)
                    }
                    offset += stride
                }
            }
        }

        val deduped = points
            .sortedBy { it.offsetSeconds }
            .distinctBy { it.offsetSeconds }
        val avgCadence = if (cadences.isNotEmpty()) cadences.average().roundToInt() else null
        return TelemetryParseResult(hrPoints = deduped, avgCadenceSpm = avgCadence)
    }

    private fun detectRunningDataStride(dataBytes: ByteArray): Int {
        // Standard DW-H5600 Running/Walking record is 54 bytes (or 50 without analysisTime, 84 with motion sensor)
        val candidates = intArrayOf(RUN_DATA_BASE_RECORD_SIZE, 50, 84, 82, 46, GYM_DATA_RECORD_SIZE)
        for (stride in candidates) {
            if (dataBytes.size >= stride && dataBytes.size % stride == 0) {
                return stride
            }
        }
        return RUN_DATA_BASE_RECORD_SIZE
    }

    private fun parseLaps(
        sportType: WorkoutSportType,
        lapBytes: ByteArray?,
        summaryDurationSeconds: Int,
        summaryDistanceMeters: Int?,
        summaryAvgPace: Int?,
        summaryAvgHr: Int?,
        summaryMaxHr: Int?,
        summaryMinHr: Int?,
        summaryCalories: Int?
    ): List<WorkoutLap> {
        val parsed = mutableListOf<WorkoutLap>()

        if (lapBytes != null && lapBytes.isNotEmpty()) {
            when (sportType) {
                WorkoutSportType.GYM_WORKOUT,
                WorkoutSportType.INTERVAL_TIMER -> {
                    var offset = 0
                    var lapIndex = 1
                    while (offset + GYM_LAP_RECORD_SIZE <= lapBytes.size) {
                        val lapDur = parseBcdHmsSeconds(lapBytes, offset + 5) ?: 0
                        val avgHr = readValidatedBpm(lapBytes, offset + 8)
                        val maxHr = readValidatedBpm(lapBytes, offset + 9)
                        val minHr = readValidatedBpm(lapBytes, offset + 10)
                        if (lapDur > 0 || avgHr != null || maxHr != null) {
                            parsed.add(
                                WorkoutLap(
                                    lapNumber = lapIndex++,
                                    durationSeconds = lapDur,
                                    avgHrBpm = avgHr,
                                    maxHrBpm = maxHr,
                                    minHrBpm = minHr
                                )
                            )
                        }
                        offset += GYM_LAP_RECORD_SIZE
                    }
                }

                WorkoutSportType.OTHER -> {
                    val stride = if (lapBytes.size % OTHER_LAP_RECORD_SIZE == 0) {
                        OTHER_LAP_RECORD_SIZE
                    } else {
                        GYM_LAP_RECORD_SIZE
                    }
                    var offset = 0
                    var lapIndex = 1
                    while (offset + stride <= lapBytes.size) {
                        val lapDur = parseBcdHmsSeconds(lapBytes, offset + 5) ?: 0
                        val dist = if (stride == OTHER_LAP_RECORD_SIZE) {
                            parseDistanceMeters(readValidatedFloat(lapBytes, offset + 8))
                        } else {
                            null
                        }
                        val hrOff = if (stride == OTHER_LAP_RECORD_SIZE) 16 else 8
                        val avgHr = readValidatedBpm(lapBytes, offset + hrOff)
                        val maxHr = readValidatedBpm(lapBytes, offset + hrOff + 1)
                        val minHr = readValidatedBpm(lapBytes, offset + hrOff + 2)
                        if (lapDur > 0 || avgHr != null || maxHr != null) {
                            parsed.add(
                                WorkoutLap(
                                    lapNumber = lapIndex++,
                                    durationSeconds = lapDur,
                                    distanceMeters = dist,
                                    avgHrBpm = avgHr,
                                    maxHrBpm = maxHr,
                                    minHrBpm = minHr
                                )
                            )
                        }
                        offset += stride
                    }
                }

                WorkoutSportType.RUNNING,
                WorkoutSportType.WALKING -> {
                    val stride = detectRunningLapStride(lapBytes)
                    var offset = 0
                    var lapIndex = 1
                    while (offset + stride <= lapBytes.size) {
                        val lapDur = parseBcdHmsSeconds(lapBytes, offset + 5) ?: 0
                        val dist = parseDistanceMeters(readValidatedFloat(lapBytes, offset + 8))
                        val pace = parseBcdMsSeconds(lapBytes, offset + 12)
                        val avgHr = readValidatedBpm(lapBytes, offset + 14)
                        val maxHr = readValidatedBpm(lapBytes, offset + 15)
                        val minHr = readValidatedBpm(lapBytes, offset + 16)
                        if (lapDur > 0 || dist != null || avgHr != null) {
                            parsed.add(
                                WorkoutLap(
                                    lapNumber = lapIndex++,
                                    durationSeconds = lapDur,
                                    distanceMeters = dist,
                                    avgPaceSecPerKm = pace,
                                    avgHrBpm = avgHr,
                                    maxHrBpm = maxHr,
                                    minHrBpm = minHr
                                )
                            )
                        }
                        offset += stride
                    }
                }
            }
        }

        if (parsed.isEmpty() && (summaryDurationSeconds > 0 || summaryAvgHr != null || summaryMaxHr != null)) {
            parsed.add(
                WorkoutLap(
                    lapNumber = 1,
                    durationSeconds = summaryDurationSeconds.coerceAtLeast(0),
                    distanceMeters = summaryDistanceMeters,
                    avgPaceSecPerKm = summaryAvgPace,
                    avgHrBpm = sanitizeBpm(summaryAvgHr),
                    maxHrBpm = sanitizeBpm(summaryMaxHr),
                    minHrBpm = sanitizeBpm(summaryMinHr),
                    caloriesKcal = summaryCalories
                )
            )
        }

        return parsed
    }

    private fun detectRunningLapStride(lapBytes: ByteArray): Int {
        // RunningParser.parseLap: 1(isManual)+1(type)+3(start)+3(dur)+4(dist)+2(pace)+3(hr)+8(asc/desc/cad/stride)+4(accDist)+1(pause)+... = 30..62B
        val candidates = intArrayOf(RUN_LAP_BASE_RECORD_SIZE, 30, 31, 60, 62, OTHER_LAP_RECORD_SIZE, GYM_LAP_RECORD_SIZE)
        for (stride in candidates) {
            if (lapBytes.size >= stride && lapBytes.size % stride == 0) {
                return stride
            }
        }
        return RUN_LAP_BASE_RECORD_SIZE.coerceAtMost(lapBytes.size)
    }

    /**
     * Computes the 5 Polar/Casio HR zones from `profileMaxHrBpm` (default 188 bpm ->
     * 1: 94-112, 2: 113-130, 3: 131-149, 4: 150-168, 5: 169+).
     * Returned ordered from Zone 5 (`5 MAXIMUM`) down to Zone 1 (`1 VERY LIGHT`) for display.
     */
    fun computeHrZones(
        timeline: List<WorkoutHrPoint>,
        totalDurationSeconds: Int,
        profileMaxHrBpm: Int = DecodedWorkout.DEFAULT_MAX_HR_BPM,
        hrMin: Int? = null,
        hrAvg: Int? = null,
        hrMax: Int? = null
    ): List<WorkoutHrZone> {
        val maxHr = profileMaxHrBpm.coerceIn(130, 230)
        val z1Min = (maxHr * 0.50).roundToInt()
        val z2Min = (maxHr * 0.60).roundToInt()
        val z3Min = (maxHr * 0.70).roundToInt()
        val z4Min = (maxHr * 0.80).roundToInt()
        val z5Min = (maxHr * 0.90).roundToInt()

        val bounds = listOf(
            Triple(5, "5 MAXIMUM", z5Min to null),
            Triple(4, "4 HARD", z4Min to (z5Min - 1)),
            Triple(3, "3 MODERATE", z3Min to (z4Min - 1)),
            Triple(2, "2 LIGHT", z2Min to (z3Min - 1)),
            Triple(1, "1 VERY LIGHT", z1Min to (z2Min - 1))
        )

        val durations = IntArray(6) // 1..5
        if (timeline.size >= 2) {
            for (i in timeline.indices) {
                val curr = timeline[i]
                val delta = if (i + 1 < timeline.size) {
                    (timeline[i + 1].offsetSeconds - curr.offsetSeconds).coerceIn(1, 30)
                } else {
                    1
                }
                val zone = zoneNumberForBpm(curr.bpm, z1Min, z2Min, z3Min, z4Min, z5Min)
                if (zone in 1..5) {
                    durations[zone] += delta
                }
            }
        } else if (timeline.size == 1 && totalDurationSeconds > 0) {
            val zone = zoneNumberForBpm(timeline.first().bpm, z1Min, z2Min, z3Min, z4Min, z5Min)
            if (zone in 1..5) {
                durations[zone] = totalDurationSeconds
            }
        } else if (totalDurationSeconds > 0 && hrAvg != null) {
            // Summary-only fallback when cat=31 telemetry was not present
            val avgZone = zoneNumberForBpm(hrAvg, z1Min, z2Min, z3Min, z4Min, z5Min)
            val maxZone = hrMax?.let { zoneNumberForBpm(it, z1Min, z2Min, z3Min, z4Min, z5Min) } ?: avgZone
            if (avgZone in 1..5) {
                if (maxZone > avgZone && maxZone in 1..5) {
                    val peakSec = (totalDurationSeconds * 0.18).roundToInt()
                    durations[maxZone] += peakSec
                    durations[avgZone] += (totalDurationSeconds - peakSec).coerceAtLeast(0)
                } else {
                    durations[avgZone] = totalDurationSeconds
                }
            }
        }

        val denom = totalDurationSeconds.coerceAtLeast(durations.sum()).coerceAtLeast(1)
        val dominantZone = (1..5).maxByOrNull { durations[it] }?.takeIf { durations[it] > 0 } ?: 1

        return bounds.map { (zoneNum, label, range) ->
            val sec = durations[zoneNum].coerceAtLeast(0)
            val pct = ((sec * 100.0) / denom).roundToInt().coerceIn(0, 100)
            WorkoutHrZone(
                zone = zoneNum,
                label = label,
                minBpm = range.first,
                maxBpm = range.second,
                durationSeconds = sec,
                percentage = pct,
                isTarget = zoneNum == dominantZone
            )
        }
    }

    fun zoneForBpm(bpm: Int?, profileMaxHrBpm: Int = DecodedWorkout.DEFAULT_MAX_HR_BPM): Int {
        if (bpm == null) return 1
        val maxHr = profileMaxHrBpm.coerceIn(130, 230)
        val z1Min = (maxHr * 0.50).roundToInt()
        val z2Min = (maxHr * 0.60).roundToInt()
        val z3Min = (maxHr * 0.70).roundToInt()
        val z4Min = (maxHr * 0.80).roundToInt()
        val z5Min = (maxHr * 0.90).roundToInt()
        return zoneNumberForBpm(bpm, z1Min, z2Min, z3Min, z4Min, z5Min).coerceIn(1, 5)
    }

    private fun zoneNumberForBpm(bpm: Int, z1: Int, z2: Int, z3: Int, z4: Int, z5: Int): Int = when {
        bpm >= z5 -> 5
        bpm >= z4 -> 4
        bpm >= z3 -> 3
        bpm >= z2 -> 2
        bpm >= z1 -> 1
        else -> 0 // Below Zone 1 (< 50% maxHR)
    }

    fun mapCardioLoadStatusRu(feedbackCode: Int?, cardioLoad: Int?): String? = when (feedbackCode) {
        1 -> "Очень низкий"
        2 -> "Низкий"
        3 -> "Средний"
        4 -> "Высокий"
        5 -> "Очень высокий"
        else -> when {
            cardioLoad == null -> null
            cardioLoad <= 25 -> "Очень низкий"
            cardioLoad <= 55 -> "Низкий"
            cardioLoad <= 95 -> "Средний"
            cardioLoad <= 140 -> "Высокий"
            else -> "Очень высокий"
        }
    }

    private fun resolveTitleRu(rawCode: Int, sportType: WorkoutSportType): String = when (rawCode) {
        0x84 -> "Трейлраннинг"
        0x88 -> "Велосипед"
        0x89 -> "Плавание в бассейне"
        0x8A -> "Плавание на открытой воде"
        0x8C -> "Треккинг"
        else -> sportType.titleRu
    }

    private fun parseTimezoneOffsetMinutes(headerBytes: ByteArray, fallbackMinutes: Int): Int {
        if (headerBytes.size <= 32) return fallbackMinutes
        val raw = headerBytes[32].toInt()
        if (raw == INVALID_INT8 || raw == -2 || raw == -128) return fallbackMinutes
        val minutes = raw * 15
        return if (minutes in -720..840) minutes else fallbackMinutes
    }

    internal fun parseHeaderDateTime7(bytes: ByteArray, offset: Int): LocalDateTime? {
        if (bytes.size < offset + 7) return null
        val rawYear = readUint16Le(bytes, offset)
        val year = decodeBcdOrBinaryYear(rawYear) ?: return null
        val month = decodeBcdOrBinaryByte(bytes[offset + 2]) ?: return null
        val day = decodeBcdOrBinaryByte(bytes[offset + 3]) ?: return null
        val hour = decodeBcdOrBinaryByte(bytes[offset + 4]) ?: return null
        val minute = decodeBcdOrBinaryByte(bytes[offset + 5]) ?: return null
        val second = decodeBcdOrBinaryByte(bytes[offset + 6]) ?: return null
        if (month !in 1..12 || day !in 1..31 || hour !in 0..23 || minute !in 0..59 || second !in 0..59) {
            return null
        }
        return runCatching { LocalDateTime.of(year, month, day, hour, minute, second) }.getOrNull()
    }

    private fun decodeBcdOrBinaryYear(raw: Int): Int? {
        if (raw in 2000..2100) return raw
        val bcd = decodeBcd16(raw)
        if (bcd != null && bcd in 2000..2100) return bcd
        return null
    }

    private fun decodeBcd16(raw: Int): Int? {
        val d0 = raw and 0x0F
        val d1 = (raw ushr 4) and 0x0F
        val d2 = (raw ushr 8) and 0x0F
        val d3 = (raw ushr 12) and 0x0F
        if (d0 > 9 || d1 > 9 || d2 > 9 || d3 > 9) return null
        return d3 * 1000 + d2 * 100 + d1 * 10 + d0
    }

    private fun decodeBcdByte(b: Byte): Int? {
        val u = b.toInt() and 0xFF
        val hi = (u ushr 4) and 0x0F
        val lo = u and 0x0F
        if (hi > 9 || lo > 9) return null
        return hi * 10 + lo
    }

    private fun decodeBcdOrBinaryByte(b: Byte): Int? {
        val u = b.toInt() and 0xFF
        if (u == INVALID_UINT8 || u == 0xFF) return null
        decodeBcdByte(b)?.let { return it }
        return if (u <= 99) u else null
    }

    private fun parseBcdHmsSeconds(bytes: ByteArray, offset: Int): Int? {
        if (bytes.size < offset + 3) return null
        val h = decodeBcdOrBinaryByte(bytes[offset]) ?: return null
        val m = decodeBcdOrBinaryByte(bytes[offset + 1]) ?: return null
        val s = decodeBcdOrBinaryByte(bytes[offset + 2]) ?: return null
        if (m > 59 || s > 59) return null
        return h * 3600 + m * 60 + s
    }

    private fun parseHexHourBcdMsSeconds(bytes: ByteArray, offset: Int): Int? {
        if (bytes.size < offset + 3) return null
        val hRaw = bytes[offset].toInt() and 0xFF
        if (hRaw == INVALID_UINT8 || hRaw == 0xFF) return null
        val m = decodeBcdOrBinaryByte(bytes[offset + 1]) ?: return null
        val s = decodeBcdOrBinaryByte(bytes[offset + 2]) ?: return null
        if (m > 59 || s > 59) return null
        return hRaw * 3600 + m * 60 + s
    }

    private fun parseBcdMsSeconds(bytes: ByteArray, offset: Int): Int? {
        if (bytes.size < offset + 2) return null
        val m = decodeBcdOrBinaryByte(bytes[offset]) ?: return null
        val s = decodeBcdOrBinaryByte(bytes[offset + 1]) ?: return null
        if (s > 59) return null
        val total = m * 60 + s
        return if (total in 60..3600) total else null
    }

    private fun parseDistanceMeters(rawFloat: Float?): Int? {
        if (rawFloat == null || !rawFloat.isFinite() || rawFloat <= 0f) return null
        // Casio 3515 stores distance as float in km (e.g. 5.12 km) or meters (>= 100) depending on FW;
        // a running/walking workout < 250 km stored as km has value < 250f, whereas meters >= 250f
        val meters = if (rawFloat < 250f) (rawFloat * 1000f).roundToInt() else rawFloat.roundToInt()
        return meters.takeIf { it in 10..500_000 }
    }

    private fun findProfileMaxHrSafe(bytes: ByteArray, candidateOffsets: IntArray): Int? {
        for (off in candidateOffsets) {
            val hr = readValidatedBpm(bytes, off)
            if (hr != null && hr in 140..220) return hr
        }
        return null
    }

    private fun findCardioFloatNearEnd(bytes: ByteArray, candidateOffsets: IntArray): Int? {
        for (off in candidateOffsets) {
            val v = readValidatedFloat(bytes, off)
            if (v != null && v > 0f && v <= 2000f) return v.roundToInt()
        }
        return null
    }

    private fun sanitizeBpm(bpm: Int?): Int? =
        bpm?.takeIf { it in MIN_VALID_BPM..MAX_VALID_BPM }

    private fun readValidatedBpm(bytes: ByteArray, offset: Int): Int? {
        if (bytes.size <= offset) return null
        val v = bytes[offset].toInt() and 0xFF
        if (v == INVALID_UINT8 || v == 0xFF) return null
        return sanitizeBpm(v)
    }

    private fun readValidatedPct(bytes: ByteArray, offset: Int): Int? {
        if (bytes.size <= offset) return null
        val v = bytes[offset].toInt() and 0xFF
        if (v == INVALID_UINT8 || v == 0xFF || v > 100) return null
        return v
    }

    private fun readValidatedInt8(bytes: ByteArray, offset: Int): Int? {
        if (bytes.size <= offset) return null
        val v = bytes[offset].toInt()
        return if (v == INVALID_INT8 || v == -2) null else v
    }

    private fun readValidatedUint16(bytes: ByteArray, offset: Int): Int? {
        if (bytes.size < offset + 2) return null
        val v = readUint16Le(bytes, offset)
        return if (v >= INVALID_UINT16) null else v
    }

    private fun readValidatedUint32(bytes: ByteArray, offset: Int): Long? {
        if (bytes.size < offset + 4) return null
        val v = readUint32Le(bytes, offset)
        return if (v >= INVALID_UINT32) null else v
    }

    private fun readValidatedFloat(bytes: ByteArray, offset: Int): Float? {
        if (bytes.size < offset + 4) return null
        val bits = readUint32Le(bytes, offset).toInt()
        if (bits == -1 || bits == 0xFEFEFEFE.toInt()) return null
        val f = ByteBuffer.wrap(bytes, offset, 4).order(ByteOrder.LITTLE_ENDIAN).float
        return if (f.isFinite()) f else null
    }

    private fun readUint16Le(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun readUint32Le(bytes: ByteArray, offset: Int): Long =
        (bytes[offset].toLong() and 0xFFL) or
            ((bytes[offset + 1].toLong() and 0xFFL) shl 8) or
            ((bytes[offset + 2].toLong() and 0xFFL) shl 16) or
            ((bytes[offset + 3].toLong() and 0xFFL) shl 24)

    fun formatDurationCasio(durationSeconds: Int): String {
        val safe = durationSeconds.coerceAtLeast(0)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val seconds = safe % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d'%02d\"", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d'%02d\"", minutes, seconds)
        }
    }

    fun formatDurationFullHms(durationSeconds: Int): String {
        val safe = durationSeconds.coerceAtLeast(0)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val seconds = safe % 60
        return String.format(Locale.US, "%d:%02d'%02d\"", hours, minutes, seconds)
    }

    fun formatPace(paceSecPerKm: Int): String {
        val safe = paceSecPerKm.coerceAtLeast(0)
        val min = safe / 60
        val sec = safe % 60
        return String.format(Locale.US, "%d'%02d\" /км", min, sec)
    }
}
