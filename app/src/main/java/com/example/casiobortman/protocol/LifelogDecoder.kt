package com.example.casiobortman.protocol

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale
import kotlin.math.roundToInt

enum class LifelogSleepStageType(val labelRu: String) {
    DEEP("Глубокий"),
    LIGHT("Лёгкий"),
    REM("Быстрый (REM)"),
    AWAKE("Пробуждение"),
    UNKNOWN("Неизвестно");

    companion object {
        /**
         * Maps Polar/Casio QW3515 signed int32 sleep stage codes (verified in `libapp.so`)
         * as well as legacy positive codes to [LifelogSleepStageType]:
         * - `-2` (or `1`): Awake / Interrupted
         * - `-3` (or `2`): REM
         * - `-5` (or `3`): Light
         * - `-6` (or `4`): Deep
         */
        fun fromRawCode(code: Int): LifelogSleepStageType = when (code) {
            -2, 1 -> AWAKE
            -3, 2 -> REM
            -5, 3 -> LIGHT
            -6, 4 -> DEEP
            else -> UNKNOWN
        }
    }
}

data class LifelogSectionSummary(
    val tag: Byte,
    val tagName: String,
    val offset: Int,
    val totalLength: Int,
    val recordCount: Int,
    val detail: String
)

data class LifelogStepSample(
    val utcTime: LocalDateTime,
    val localTime: LocalDateTime,
    val steps: Int,
    val timezoneOffsetMinutes: Int
)

data class LifelogCalorieSample(
    val utcTime: LocalDateTime,
    val localTime: LocalDateTime,
    val rawCalPerMin: Int,
    val kcalInSlot: Double,
    val timezoneOffsetMinutes: Int
)

data class LifelogHeartRateSample(
    val utcTime: LocalDateTime,
    val localTime: LocalDateTime,
    val bpm: Int?,
    val reliability: Int,
    val timezoneOffsetMinutes: Int
)

data class LifelogActivitySample(
    val utcTime: LocalDateTime,
    val localTime: LocalDateTime,
    val activityCode: Int,
    val labelRu: String,
    val timezoneOffsetMinutes: Int
)

data class LifelogActivityZoneDuration(
    val zoneIndex: Int,
    val labelRu: String,
    val durationSeconds: Long
)

data class LifelogCardioStatus(
    val cardioLoad: Float,
    val statusCode: Int,
    val strain: Int,
    val tolerance: Int
) {
    val statusLabelRu: String
        get() = when (statusCode) {
            1 -> "Снижение нагрузки"
            2 -> "Поддержание"
            3 -> "Продуктивная"
            4 -> "Перегрузка"
            else -> "Нет оценки ($statusCode)"
        }
}

data class LifelogSleepSegment(
    val stage: LifelogSleepStageType,
    val startOffsetSeconds: Long,
    val durationSeconds: Long
)

data class LifelogSleepSession(
    val date: LocalDate,
    val startLocalTime: LocalDateTime,
    val endLocalTime: LocalDateTime,
    val totalDurationMinutes: Int,
    val deepMinutes: Int,
    val lightMinutes: Int,
    val remMinutes: Int,
    val awakeMinutes: Int,
    val sleepScore: Int? = null,
    val segments: List<LifelogSleepSegment> = emptyList(),
    val actualSleepMinutes: Int = (totalDurationMinutes - awakeMinutes).coerceAtLeast(0),
    val transitionCount: Int = if (segments.isEmpty()) 0 else segments.size + 1,
    val sleepContinuity: Float? = null
)

data class LifelogNightlyRecharge(
    val date: LocalDate,
    val rechargeStatusCode: Int?,
    val ansStatusCode: Int?,
    val sleepChargeStatusCode: Int?,
    val ansCharge: Float?,
    val avgNightHeartRateBpm: Int?,
    val baselineHeartRateBpm: Int?,
    val avgHrIntervalMs: Int?,
    val baselineHrIntervalMs: Int?,
    val hrvRmssdMs: Int?,
    val baselineHrvMs: Int?,
    val breathingRate: Float?,
    val baselineBreathingRate: Float?,
    val sleepScore: Int?,
    val rechargeFeedbackCode: Int? = null,
    val ansChargeRaw: Float? = ansCharge,
    val sleepTotalMinutes: Int? = null,
    val sleepActualMinutes: Int? = null,
    val sleepContinuity: Float? = null,
    val sleepLongInterruptionsMinutes: Int? = null,
    val sleepRemMinutes: Int? = null,
    val sleepDeepMinutes: Int? = null,
    val sleepLightMinutes: Int? = null,
    val sleepStartLocalTime: LocalDateTime? = null,
    val sleepEndLocalTime: LocalDateTime? = null,
    val exerciseTipCode: Int? = null,
    val sleepTipCode: Int? = null,
    val vitalityTipCode: Int? = null
) {
    val rechargeStatusLabelRu: String
        get() = when (rechargeStatusCode) {
            1 -> "Очень плохое"
            2 -> "Плохое"
            3 -> "Компромиссное"
            4 -> "Хорошее"
            5 -> "Отличное"
            6 -> "Превосходное"
            else -> "Нет статуса"
        }

    val ansStatusLabelRu: String
        get() = when (ansStatusCode) {
            1 -> "Намного ниже нормы"
            2 -> "Ниже нормы"
            3 -> "В норме"
            4 -> "Выше нормы"
            5 -> "Намного выше нормы"
            else -> "Нет оценки"
        }
}

data class LifelogCurrentSnapshot(
    val totalSteps: Int,
    val totalCaloriesKcal: Int,
    val maxHeartRateBpm: Int?,
    val minHeartRateBpm: Int?,
    val restingHeartRateBpm: Int?,
    val cardioStatus: LifelogCardioStatus?,
    val zoneDurations: List<LifelogActivityZoneDuration>,
    val hourlyMinMaxHr: List<Pair<Int?, Int?>>
)

data class LifelogDailySummaryRecord(
    val date: LocalDate,
    val timezoneOffsetMinutes: Int,
    val totalSteps: Int,
    val totalCaloriesKcal: Int,
    val activeCaloriesKcal: Int?,
    val maxHeartRateBpm: Int?,
    val minHeartRateBpm: Int?,
    val restingHeartRateBpm: Int?,
    val zoneDurations: List<LifelogActivityZoneDuration>,
    val hourlyMinMaxHr: List<Pair<Int?, Int?>>
)

data class LifelogDailyDigest(
    val date: LocalDate,
    val totalSteps: Int,
    val totalCaloriesKcal: Int,
    val activeMinutes: Int,
    val minHeartRateBpm: Int?,
    val avgHeartRateBpm: Int?,
    val maxHeartRateBpm: Int?,
    val restingHeartRateBpm: Int?,
    val hourlySteps: List<Int>,
    val stepSamples: List<LifelogStepSample>,
    val calorieSamples: List<LifelogCalorieSample>,
    val heartRateSamples: List<LifelogHeartRateSample>,
    val activitySamples: List<LifelogActivitySample>,
    val zoneDurations: List<LifelogActivityZoneDuration>,
    val sleep: LifelogSleepSession?,
    val nightlyRecharge: LifelogNightlyRecharge?,
    val cardioStatus: LifelogCardioStatus?,
    val hourlyMinMaxHr: List<Pair<Int?, Int?>> = emptyList(),
    val activeCaloriesKcal: Int? = null,
    val stepGoal: Int? = null,
    val distanceMeters: Int? = null
)

data class DecodedLifelogDump(
    val formatVersion: Int,
    val headerUtcTime: LocalDateTime?,
    val headerLocalTime: LocalDateTime?,
    val timezoneOffsetMinutes: Int,
    val totalBytes: Int,
    val declaredBodyBytes: Int,
    val headerSteps: Int,
    val headerCaloriesKcal: Int,
    val currentSnapshot: LifelogCurrentSnapshot?,
    val days: List<LifelogDailyDigest>,
    val sections: List<LifelogSectionSummary>
)

/**
 * Pure Kotlin binary decoder for Casio G-SHOCK DW-H5600-1 (module 3516 / QW3515) Lifelog dumps.
 *
 * Binary structure verified against both live DW-H5600-1 dumps and `RawLifeLog3515Parser`:
 * - Header (20 bytes):
 *   - `[0]`: `0x00` magic
 *   - `[1..4]`: format version (uint32 LE, e.g. 15)
 *   - `[5..9]`: binary UTC timestamp `[yy, month, day, hour, minute]` (year = 2000 + yy)
 *   - `[10..13]`: declared payload body size (`totalBytes - 14`, uint32 LE)
 *   - `[14..17]`: running daily step count (uint32 LE)
 *   - `[18..19]`: running daily calories in kcal (uint16 LE)
 * - TLV records starting at byte 20 (`[tag: u8][totalRecordLength: u32 LE][payload]`):
 *   - `0x65`: Current day snapshot (sub-tags `0x5b` Cardio, `0x60`, `0x62` 7×HH:MM:SS zones, `0x61` 24h HR, `0x5e` HR max/min/rest)
 *   - `0x63`: Historical daily summary (BCD date + sub-tags `0x5d` steps, `0x5c` calories, `0x60`, `0x62`, `0x61`, `0x5e`, `0x64`)
 *   - `0x50`: Steps time-series (4B/record, 5-min intervals: `[steps: u16 LE, tzQuarters: i8, flags: u8]`)
 *   - `0x51`: Calories time-series (4B/record, 5-min intervals: `[calPerMin: u16 LE, tzQuarters: i8, flags: u8]`)
 *   - `0x52`: Heart Rate time-series (4B/record, 2-min intervals: `[bpm: u8, reliability: u8, tzQuarters: i8, flags: u8]`)
 *   - `0x53`: Sleep session (8B BCD start + tz/flags + up to 250 × 8B stage transitions)
 *   - `0x56`: Action/activity analysis (3B/record, 1-min intervals: `[activityCode: u8, tzQuarters: i8, flags: u8]`)
 *   - `0x5A`: Nightly Recharge / ANS / HRV / Sleep Score (55B/record)
 *   - `0x5B`: Cardio Load Status (14B/record)
 *   - `0x72`: Smart Alert / Activity trace (32B/record with 5B BCD UTC timestamp + tz + flags)
 */
object LifelogDecoder {
    const val HEADER_SIZE = 20
    const val INVALID_BYTE_SENTINEL = 0xFE
    const val INVALID_INT8_SENTINEL = 0x7E
    const val INVALID_UINT16_SENTINEL = 0xFEFE
    const val SLEEP_RECORD_STRIDE = 2016
    const val NIGHTLY_RECHARGE_STRIDE = 55
    const val SMART_ALERT_TRACE_STRIDE = 395

    const val TAG_STEPS: Byte = 0x50
    const val TAG_CALORIES: Byte = 0x51
    const val TAG_HEART_RATE: Byte = 0x52
    const val TAG_SLEEP: Byte = 0x53
    const val TAG_ACTION_ANALYSIS: Byte = 0x56
    const val TAG_STEP_REMINDER: Byte = 0x57
    const val TAG_BREATHING_EXERCISE: Byte = 0x58
    const val TAG_BLOOD_OXYGEN: Byte = 0x59
    const val TAG_NIGHTLY_RECHARGE: Byte = 0x5A
    const val TAG_CARDIO_STATUS: Byte = 0x5B
    const val TAG_DAILY_SUMMARY: Byte = 0x63
    const val TAG_CURRENT: Byte = 0x65
    const val TAG_TRACE_32: Byte = 0x72
    const val TAG_TRACE_395: Byte = 0x73

    private const val SUBTAG_CARDIO: Byte = 0x5B
    private const val SUBTAG_CALORIES_SUMMARY: Byte = 0x5C
    private const val SUBTAG_STEPS_SUMMARY: Byte = 0x5D
    private const val SUBTAG_HR_SUMMARY: Byte = 0x5E
    private const val SUBTAG_UP_DOWN: Byte = 0x60
    private const val SUBTAG_HOURLY_HR: Byte = 0x61
    private const val SUBTAG_ACTIVITY_ZONES: Byte = 0x62
    private const val SUBTAG_RESERVED_64: Byte = 0x64

    fun decode(bytes: ByteArray): DecodedLifelogDump {
        if (bytes.size < HEADER_SIZE) {
            return DecodedLifelogDump(
                formatVersion = 0,
                headerUtcTime = null,
                headerLocalTime = null,
                timezoneOffsetMinutes = 0,
                totalBytes = bytes.size,
                declaredBodyBytes = 0,
                headerSteps = 0,
                headerCaloriesKcal = 0,
                currentSnapshot = null,
                days = emptyList(),
                sections = emptyList()
            )
        }

        val formatVersion = readUint32Le(bytes, 1).toInt()
        val headerUtcTime = parseBinaryDateTime5(bytes, 5)
        val declaredBodyBytes = readUint32Le(bytes, 10).toInt()
        val headerSteps = readUint32Le(bytes, 14).toInt()
        val headerCaloriesKcal = readUint16Le(bytes, 18)

        val sections = mutableListOf<LifelogSectionSummary>()
        var currentSnapshot: LifelogCurrentSnapshot? = null
        val dailySummaries = mutableListOf<LifelogDailySummaryRecord>()
        val stepSamples = mutableListOf<LifelogStepSample>()
        val calorieSamples = mutableListOf<LifelogCalorieSample>()
        val heartRateSamples = mutableListOf<LifelogHeartRateSample>()
        val activitySamples = mutableListOf<LifelogActivitySample>()
        val sleepSessions = mutableListOf<LifelogSleepSession>()
        val nightlyRecharges = mutableListOf<LifelogNightlyRecharge>()
        var standaloneCardio: LifelogCardioStatus? = null
        var detectedTzMinutes: Int? = null
        var traceAnchorUtc: LocalDateTime? = null

        // First quick pass to capture timezone & trace anchor if present (0x72/0x50/0x51/0x52/0x56)
        val rawRecords = mutableListOf<RawTlvRecord>()
        var cursor = HEADER_SIZE
        while (cursor + 5 <= bytes.size) {
            val tag = bytes[cursor]
            val totalLen = readUint32Le(bytes, cursor + 1).toInt()
            if (totalLen < 5 || cursor + totalLen > bytes.size) {
                sections.add(
                    LifelogSectionSummary(
                        tag = tag,
                        tagName = "Нераспознанный хвост (0x${hexByte(tag)})",
                        offset = cursor,
                        totalLength = bytes.size - cursor,
                        recordCount = 0,
                        detail = "Некорректная длина TLV=$totalLen"
                    )
                )
                break
            }
            val payload = bytes.copyOfRange(cursor + 5, cursor + totalLen)
            rawRecords.add(RawTlvRecord(tag, cursor, totalLen, payload))
            if (detectedTzMinutes == null) {
                detectedTzMinutes = sniffTimezoneOffsetMinutes(tag, payload)
            }
            if (tag == TAG_TRACE_32 && payload.size >= 7 && traceAnchorUtc == null) {
                traceAnchorUtc = parseBcdDateTime5(payload, 0)
            }
            cursor += totalLen
        }

        val tzMinutes = detectedTzMinutes ?: 0
        val anchorUtc = traceAnchorUtc ?: headerUtcTime ?: LocalDateTime.of(2026, 1, 1, 0, 0)
        val headerLocalTime = headerUtcTime?.plusMinutes(tzMinutes.toLong())

        for (rec in rawRecords) {
            when (rec.tag) {
                TAG_CURRENT -> {
                    val parsed = parseCurrentRecord(rec.payload, headerSteps, headerCaloriesKcal)
                    currentSnapshot = parsed
                    val hrSummary = if (parsed.minHeartRateBpm != null && parsed.maxHeartRateBpm != null) {
                        "пульс ${parsed.minHeartRateBpm}–${parsed.maxHeartRateBpm} (покой ${parsed.restingHeartRateBpm ?: "—"})"
                    } else {
                        "пульс н/д"
                    }
                    sections.add(
                        LifelogSectionSummary(
                            tag = rec.tag,
                            tagName = "Текущий день (Current 0x65)",
                            offset = rec.offset,
                            totalLength = rec.totalLength,
                            recordCount = 1,
                            detail = "шаги=$headerSteps, ккал=$headerCaloriesKcal, $hrSummary"
                        )
                    )
                }

                TAG_STEPS -> {
                    val count = rec.payload.size / 4
                    val list = parseStepSeries(rec.payload, anchorUtc, tzMinutes)
                    stepSamples.addAll(list)
                    val sumSteps = list.sumOf { it.steps }
                    sections.add(
                        LifelogSectionSummary(
                            tag = rec.tag,
                            tagName = "Шаги по 5 мин (0x50)",
                            offset = rec.offset,
                            totalLength = rec.totalLength,
                            recordCount = count,
                            detail = "$count слотов, сумма=$sumSteps шаг."
                        )
                    )
                }

                TAG_CALORIES -> {
                    val count = rec.payload.size / 4
                    val list = parseCalorieSeries(rec.payload, anchorUtc, tzMinutes)
                    calorieSamples.addAll(list)
                    val sumKcal = list.sumOf { it.kcalInSlot }.roundToInt()
                    sections.add(
                        LifelogSectionSummary(
                            tag = rec.tag,
                            tagName = "Калории по 5 мин (0x51)",
                            offset = rec.offset,
                            totalLength = rec.totalLength,
                            recordCount = count,
                            detail = "$count слотов, ~${sumKcal} ккал за окно"
                        )
                    )
                }

                TAG_HEART_RATE -> {
                    val count = rec.payload.size / 4
                    val list = parseHeartRateSeries(rec.payload, anchorUtc, tzMinutes)
                    heartRateSamples.addAll(list)
                    val validBpms = list.mapNotNull { it.bpm }
                    val hrDetail = if (validBpms.isNotEmpty()) {
                        "валидных ${validBpms.size}/$count, ${validBpms.min()}–${validBpms.max()} уд/мин"
                    } else {
                        "нет валидных замеров из $count"
                    }
                    sections.add(
                        LifelogSectionSummary(
                            tag = rec.tag,
                            tagName = "Пульс по 2 мин (0x52)",
                            offset = rec.offset,
                            totalLength = rec.totalLength,
                            recordCount = count,
                            detail = hrDetail
                        )
                    )
                }

                TAG_SLEEP -> {
                    val parsedList = parseSleepRecords(rec.payload, tzMinutes)
                    sleepSessions.addAll(parsedList)
                    val firstSleep = parsedList.firstOrNull()
                    sections.add(
                        LifelogSectionSummary(
                            tag = rec.tag,
                            tagName = "Сон и фазы (0x53)",
                            offset = rec.offset,
                            totalLength = rec.totalLength,
                            recordCount = parsedList.size,
                            detail = firstSleep?.let {
                                "${it.totalDurationMinutes / 60}ч ${it.totalDurationMinutes % 60}м (${it.transitionCount} перех., ${it.segments.size} сегм.)"
                            } ?: "пустой блок сна"
                        )
                    )
                }

                TAG_ACTION_ANALYSIS -> {
                    val count = rec.payload.size / 3
                    val list = parseActionAnalysisSeries(rec.payload, anchorUtc, tzMinutes)
                    activitySamples.addAll(list)
                    val activeCount = list.count { it.activityCode >= 0x20 && it.activityCode < 0xFE }
                    sections.add(
                        LifelogSectionSummary(
                            tag = rec.tag,
                            tagName = "Анализ активности по 1 мин (0x56)",
                            offset = rec.offset,
                            totalLength = rec.totalLength,
                            recordCount = count,
                            detail = "$count мин (активных: $activeCount мин)"
                        )
                    )
                }

                TAG_NIGHTLY_RECHARGE -> {
                    val parsedList = parseNightlyRechargeRecords(rec.payload, tzMinutes)
                    nightlyRecharges.addAll(parsedList)
                    sections.add(
                        LifelogSectionSummary(
                            tag = rec.tag,
                            tagName = "Восстановление Nightly Recharge (0x5A)",
                            offset = rec.offset,
                            totalLength = rec.totalLength,
                            recordCount = parsedList.size,
                            detail = parsedList.firstOrNull()?.let { nr ->
                                val ansText = nr.ansCharge?.let { formatSignedOneDecimal(it) } ?: "—"
                                "ВНС=$ansText, оценка сна=${nr.sleepScore ?: "—"}, ВСР=${nr.hrvRmssdMs ?: "—"} мс"
                            } ?: "нет записей"
                        )
                    )
                }

                TAG_CARDIO_STATUS -> {
                    val parsedList = parseCardioStatusRecords(rec.payload)
                    standaloneCardio = parsedList.lastOrNull()
                    sections.add(
                        LifelogSectionSummary(
                            tag = rec.tag,
                            tagName = "Кардионагрузка (0x5B)",
                            offset = rec.offset,
                            totalLength = rec.totalLength,
                            recordCount = parsedList.size,
                            detail = standaloneCardio?.statusLabelRu ?: "нет данных"
                        )
                    )
                }

                TAG_DAILY_SUMMARY -> {
                    val parsedList = parseDailySummaryRecords(rec.payload)
                    dailySummaries.addAll(parsedList)
                    sections.add(
                        LifelogSectionSummary(
                            tag = rec.tag,
                            tagName = "Дневная сводка (0x63)",
                            offset = rec.offset,
                            totalLength = rec.totalLength,
                            recordCount = parsedList.size,
                            detail = "${parsedList.size} дн."
                        )
                    )
                }

                TAG_TRACE_32 -> {
                    val count = rec.payload.size / 32
                    val firstTs = if (rec.payload.size >= 7) {
                        parseBcdDateTime5(rec.payload, 0)?.plusMinutes(tzMinutes.toLong())
                    } else null
                    val lastTs = if (count > 0) {
                        parseBcdDateTime5(rec.payload, (count - 1) * 32)?.plusMinutes(tzMinutes.toLong())
                    } else null
                    sections.add(
                        LifelogSectionSummary(
                            tag = rec.tag,
                            tagName = "Трассировка 5-мин окон (0x72)",
                            offset = rec.offset,
                            totalLength = rec.totalLength,
                            recordCount = count,
                            detail = if (firstTs != null && lastTs != null) {
                                "${formatTime(lastTs)}–${formatTime(firstTs)} ($count записей)"
                            } else {
                                "$count записей по 32 Б"
                            }
                        )
                    )
                }

                TAG_TRACE_395 -> {
                    val count = rec.payload.size / SMART_ALERT_TRACE_STRIDE
                    val firstTs = if (rec.payload.size >= 7) {
                        val recTz = validTimezoneMinutesOrNull(rec.payload[6]) ?: tzMinutes
                        parseBcdDateTime6(rec.payload, 0)?.plusMinutes(recTz.toLong())
                    } else null
                    sections.add(
                        LifelogSectionSummary(
                            tag = rec.tag,
                            tagName = "Трассировка Smart Alert (0x73)",
                            offset = rec.offset,
                            totalLength = rec.totalLength,
                            recordCount = count.coerceAtLeast(if (rec.payload.isNotEmpty()) 1 else 0),
                            detail = if (firstTs != null) {
                                "${formatTime(firstTs)} ($count зап. × ${SMART_ALERT_TRACE_STRIDE} Б)"
                            } else {
                                "${rec.payload.size} байт"
                            }
                        )
                    )
                }

                else -> {
                    val name = when (rec.tag) {
                        TAG_STEP_REMINDER -> "Напоминания о шагах (0x57)"
                        TAG_BREATHING_EXERCISE -> "Дыхательные упражнения (0x58)"
                        TAG_BLOOD_OXYGEN -> "Уровень кислорода SpO2 (0x59)"
                        else -> "Блок 0x${hexByte(rec.tag)}"
                    }
                    sections.add(
                        LifelogSectionSummary(
                            tag = rec.tag,
                            tagName = name,
                            offset = rec.offset,
                            totalLength = rec.totalLength,
                            recordCount = 1,
                            detail = "${rec.payload.size} байт"
                        )
                    )
                }
            }
        }

        val pairedSleepSessions = pairSleepSessionsWithNightlyRecharges(sleepSessions, nightlyRecharges)

        val digests = buildDailyDigests(
            headerLocalTime = headerLocalTime,
            headerSteps = headerSteps,
            headerCaloriesKcal = headerCaloriesKcal,
            currentSnapshot = currentSnapshot,
            dailySummaries = dailySummaries,
            stepSamples = stepSamples,
            calorieSamples = calorieSamples,
            heartRateSamples = heartRateSamples,
            activitySamples = activitySamples,
            sleepSessions = pairedSleepSessions,
            nightlyRecharges = nightlyRecharges,
            standaloneCardio = standaloneCardio
        )

        return DecodedLifelogDump(
            formatVersion = formatVersion,
            headerUtcTime = headerUtcTime,
            headerLocalTime = headerLocalTime,
            timezoneOffsetMinutes = tzMinutes,
            totalBytes = bytes.size,
            declaredBodyBytes = declaredBodyBytes,
            headerSteps = headerSteps,
            headerCaloriesKcal = headerCaloriesKcal,
            currentSnapshot = currentSnapshot,
            days = digests,
            sections = sections
        )
    }

    /**
     * Merges multiple [LifelogDailyDigest] snapshots for the same calendar day (ordered from oldest
     * to newest) into a single complete daily report.
     *
     * Because DW-H5600-1 sends delta sectors over CONVOY on each sync, an afternoon/evening dump
     * contains updated steps/calories/HR without repeating the morning Sleep (`0x53`) and
     * Nightly Recharge (`0x5A`) blocks. Merging preserves earlier non-null sleep/recovery sections
     * while combining time-series and taking the latest/maximum cumulative daily metrics.
     */
    fun mergeDailyReports(reportsForSameDay: List<LifelogDailyDigest>): LifelogDailyDigest? {
        if (reportsForSameDay.isEmpty()) return null
        if (reportsForSameDay.size == 1) return reportsForSameDay.first()

        val targetDate = reportsForSameDay.first().date
        val sameDay = reportsForSameDay.filter { it.date == targetDate }

        // Merge 5-min step samples by UTC timestamp, keeping max steps on overlap
        val mergedStepMap = LinkedHashMap<LocalDateTime, LifelogStepSample>()
        for (report in sameDay) {
            for (sample in report.stepSamples) {
                val existing = mergedStepMap[sample.utcTime]
                if (existing == null || sample.steps > existing.steps) {
                    mergedStepMap[sample.utcTime] = sample
                }
            }
        }
        val mergedSteps = mergedStepMap.values.sortedBy { it.utcTime }

        val mergedHourlySteps = IntArray(24)
        for (sample in mergedSteps) {
            mergedHourlySteps[sample.localTime.hour] += sample.steps
        }
        for (hour in 0 until 24) {
            val maxFromReports = sameDay.maxOf { it.hourlySteps.getOrElse(hour) { 0 } }
            if (maxFromReports > mergedHourlySteps[hour]) {
                mergedHourlySteps[hour] = maxFromReports
            }
        }

        // Merge 5-min calorie samples by UTC timestamp
        val mergedCalorieMap = LinkedHashMap<LocalDateTime, LifelogCalorieSample>()
        for (report in sameDay) {
            for (sample in report.calorieSamples) {
                val existing = mergedCalorieMap[sample.utcTime]
                if (existing == null || sample.rawCalPerMin > existing.rawCalPerMin) {
                    mergedCalorieMap[sample.utcTime] = sample
                }
            }
        }
        val mergedCalories = mergedCalorieMap.values.sortedBy { it.utcTime }

        // Merge 2-min HR samples by UTC timestamp, preferring valid BPM and higher reliability
        val mergedHrMap = LinkedHashMap<LocalDateTime, LifelogHeartRateSample>()
        for (report in sameDay) {
            for (sample in report.heartRateSamples) {
                val existing = mergedHrMap[sample.utcTime]
                val shouldReplace = when {
                    existing == null -> true
                    existing.bpm == null && sample.bpm != null -> true
                    existing.bpm != null && sample.bpm != null && sample.reliability >= existing.reliability -> true
                    else -> false
                }
                if (shouldReplace) {
                    mergedHrMap[sample.utcTime] = sample
                }
            }
        }
        val mergedHr = mergedHrMap.values.sortedBy { it.utcTime }

        // Merge 1-min activity samples by UTC timestamp
        val mergedActivityMap = LinkedHashMap<LocalDateTime, LifelogActivitySample>()
        for (report in sameDay) {
            for (sample in report.activitySamples) {
                val existing = mergedActivityMap[sample.utcTime]
                if (existing == null || (sample.activityCode != 0 && sample.activityCode < 0xFE)) {
                    mergedActivityMap[sample.utcTime] = sample
                }
            }
        }
        val mergedActivity = mergedActivityMap.values.sortedBy { it.utcTime }

        // Merge 7 activity zone durations by taking the max cumulative duration per zone
        val zoneByIndex = LinkedHashMap<Int, LifelogActivityZoneDuration>()
        for (report in sameDay) {
            for (zone in report.zoneDurations) {
                val existing = zoneByIndex[zone.zoneIndex]
                if (existing == null || zone.durationSeconds >= existing.durationSeconds) {
                    zoneByIndex[zone.zoneIndex] = zone
                }
            }
        }
        val mergedZones = zoneByIndex.values.sortedBy { it.zoneIndex }

        // Preserve non-null Sleep (0x53) and Nightly Recharge (0x5A) from earlier dumps of the same day
        val mergedRecharge = sameDay.lastOrNull { it.nightlyRecharge != null }?.nightlyRecharge
        val rawMergedSleep = sameDay
            .mapNotNull { it.sleep }
            .maxWithOrNull(compareBy<LifelogSleepSession> { it.segments.size }.thenBy { it.totalDurationMinutes })
        val mergedSleep = rawMergedSleep?.let { session ->
            if (mergedRecharge != null) {
                enrichSleepWithNightlyRecharge(session, mergedRecharge)
            } else {
                session
            }
        }
        val mergedCardio = sameDay.lastOrNull { it.cardioStatus != null }?.cardioStatus

        val totalSteps = maxOf(
            sameDay.maxOf { it.totalSteps },
            mergedSteps.sumOf { it.steps },
            mergedHourlySteps.sum()
        )
        val totalCaloriesKcal = maxOf(
            sameDay.maxOf { it.totalCaloriesKcal },
            mergedCalories.sumOf { it.kcalInSlot }.roundToInt()
        )

        val activeFromZones = mergedZones
            .filter { it.zoneIndex in 0..4 }
            .sumOf { it.durationSeconds }
            .let { (it / 60L).toInt() }
        val activeFromSamples = mergedActivity.count { it.activityCode in 0x20 until 0xFE }
        val activeMinutes = maxOf(
            sameDay.maxOf { it.activeMinutes },
            activeFromZones,
            activeFromSamples
        )

        val validHrValues = mergedHr.mapNotNull { it.bpm }
        val minHr = (sameDay.mapNotNull { it.minHeartRateBpm } + validHrValues).minOrNull()
        val maxHr = (sameDay.mapNotNull { it.maxHeartRateBpm } + validHrValues).maxOrNull()
        val restingHr = sameDay.lastOrNull { it.restingHeartRateBpm != null }?.restingHeartRateBpm
        val avgHr = when {
            validHrValues.isNotEmpty() -> validHrValues.average().roundToInt()
            else -> sameDay.lastOrNull { it.avgHeartRateBpm != null }?.avgHeartRateBpm
        }

        val mergedHourlyMinMaxHr = (0 until 24).map { hour ->
            val mins = sameDay.mapNotNull { it.hourlyMinMaxHr.getOrNull(hour)?.first }
            val maxs = sameDay.mapNotNull { it.hourlyMinMaxHr.getOrNull(hour)?.second }
            mins.minOrNull() to maxs.maxOrNull()
        }
        val mergedActiveCalories = sameDay.mapNotNull { it.activeCaloriesKcal }.maxOrNull()
        val mergedStepGoal = sameDay.lastOrNull { it.stepGoal != null }?.stepGoal
        val mergedDistanceMeters = sameDay.mapNotNull { it.distanceMeters }.maxOrNull()

        return LifelogDailyDigest(
            date = targetDate,
            totalSteps = totalSteps,
            totalCaloriesKcal = totalCaloriesKcal,
            activeMinutes = activeMinutes,
            minHeartRateBpm = minHr,
            avgHeartRateBpm = avgHr,
            maxHeartRateBpm = maxHr,
            restingHeartRateBpm = restingHr,
            hourlySteps = mergedHourlySteps.toList(),
            stepSamples = mergedSteps,
            calorieSamples = mergedCalories,
            heartRateSamples = mergedHr,
            activitySamples = mergedActivity,
            zoneDurations = mergedZones,
            sleep = mergedSleep,
            nightlyRecharge = mergedRecharge,
            cardioStatus = mergedCardio,
            hourlyMinMaxHr = mergedHourlyMinMaxHr,
            activeCaloriesKcal = mergedActiveCalories,
            stepGoal = mergedStepGoal,
            distanceMeters = mergedDistanceMeters
        )
    }

    private fun parseCurrentRecord(
        payload: ByteArray,
        headerSteps: Int,
        headerCaloriesKcal: Int
    ): LifelogCurrentSnapshot {
        var pos = 0
        var cardio: LifelogCardioStatus? = null
        var zoneDurations = emptyList<LifelogActivityZoneDuration>()
        var hourlyHr = emptyList<Pair<Int?, Int?>>()
        var maxHr: Int? = null
        var minHr: Int? = null
        var restingHr: Int? = null

        while (pos < payload.size) {
            val subTag = payload[pos++]
            when (subTag) {
                SUBTAG_CARDIO -> {
                    if (pos + 9 <= payload.size) {
                        val load = readFloat32Le(payload, pos)
                        val status = payload[pos + 4].toInt() and 0xFF
                        val strain = readUint16Le(payload, pos + 5)
                        val tolerance = readUint16Le(payload, pos + 7)
                        cardio = LifelogCardioStatus(
                            cardioLoad = if (load.isFinite()) load else 0f,
                            statusCode = status,
                            strain = if (strain <= 999) strain else 0,
                            tolerance = if (tolerance <= 999) tolerance else 0
                        )
                        pos += 9
                    } else {
                        break
                    }
                }

                SUBTAG_UP_DOWN -> {
                    if (pos + 4 <= payload.size) {
                        pos += 4
                    } else {
                        break
                    }
                }

                SUBTAG_ACTIVITY_ZONES -> {
                    if (pos + 21 <= payload.size) {
                        zoneDurations = parseSevenActivityZones(payload, pos)
                        pos += 21
                    } else {
                        break
                    }
                }

                SUBTAG_HOURLY_HR -> {
                    if (pos + 49 <= payload.size) {
                        hourlyHr = parseHourlyHr24(payload, pos)
                        pos += 49
                    } else {
                        break
                    }
                }

                SUBTAG_HR_SUMMARY -> {
                    if (pos + 6 <= payload.size) {
                        val v0 = readUint16Le(payload, pos)
                        val v1 = readUint16Le(payload, pos + 2)
                        val v2 = readUint16Le(payload, pos + 4)
                        maxHr = validHeartRateOrNull(v0)
                        minHr = validHeartRateOrNull(v1)
                        restingHr = validHeartRateOrNull(v2)
                        pos += 6
                    } else {
                        break
                    }
                }

                else -> break
            }
        }

        return LifelogCurrentSnapshot(
            totalSteps = headerSteps,
            totalCaloriesKcal = headerCaloriesKcal,
            maxHeartRateBpm = maxHr,
            minHeartRateBpm = minHr,
            restingHeartRateBpm = restingHr,
            cardioStatus = cardio,
            zoneDurations = zoneDurations,
            hourlyMinMaxHr = hourlyHr
        )
    }

    private fun parseDailySummaryRecords(payload: ByteArray): List<LifelogDailySummaryRecord> {
        val result = mutableListOf<LifelogDailySummaryRecord>()
        val stride = 109
        var base = 0
        while (base + stride <= payload.size) {
            val year = 2000 + bcdToInt(payload[base])
            val month = bcdToInt(payload[base + 1]).coerceIn(1, 12)
            val day = bcdToInt(payload[base + 2]).coerceIn(1, 31)
            val tzMinutes = payload[base + 3].toInt() * 15
            var pos = base + 5

            var steps = 0
            var totalCal = 0
            var activeCal: Int? = null
            var zones = emptyList<LifelogActivityZoneDuration>()
            var hourlyHr = emptyList<Pair<Int?, Int?>>()
            var maxHr: Int? = null
            var minHr: Int? = null
            var restingHr: Int? = null

            val end = base + stride
            while (pos < end) {
                val subTag = payload[pos++]
                when (subTag) {
                    SUBTAG_STEPS_SUMMARY -> {
                        if (pos + 4 <= end) {
                            steps = readUint32Le(payload, pos).toInt()
                            pos += 4
                        } else break
                    }

                    SUBTAG_CALORIES_SUMMARY -> {
                        if (pos + 10 <= end) {
                            totalCal = readUint32Le(payload, pos).toInt()
                            activeCal = readUint32Le(payload, pos + 4).toInt()
                            pos += 10
                        } else break
                    }

                    SUBTAG_UP_DOWN -> {
                        if (pos + 4 <= end) pos += 4 else break
                    }

                    SUBTAG_ACTIVITY_ZONES -> {
                        if (pos + 22 <= end) {
                            zones = parseSevenActivityZones(payload, pos)
                            pos += 22 // 7x3B + 1B tail in 0x63
                        } else break
                    }

                    SUBTAG_HOURLY_HR -> {
                        if (pos + 49 <= end) {
                            hourlyHr = parseHourlyHr24(payload, pos)
                            pos += 49
                        } else break
                    }

                    SUBTAG_HR_SUMMARY -> {
                        if (pos + 6 <= end) {
                            maxHr = validHeartRateOrNull(readUint16Le(payload, pos))
                            minHr = validHeartRateOrNull(readUint16Le(payload, pos + 2))
                            restingHr = validHeartRateOrNull(readUint16Le(payload, pos + 4))
                            pos += 6
                        } else break
                    }

                    SUBTAG_RESERVED_64 -> {
                        pos += 2
                    }

                    else -> break
                }
            }

            runCatching { LocalDate.of(year, month, day) }.getOrNull()?.let { date ->
                result.add(
                    LifelogDailySummaryRecord(
                        date = date,
                        timezoneOffsetMinutes = tzMinutes,
                        totalSteps = steps,
                        totalCaloriesKcal = totalCal,
                        activeCaloriesKcal = activeCal,
                        maxHeartRateBpm = maxHr,
                        minHeartRateBpm = minHr,
                        restingHeartRateBpm = restingHr,
                        zoneDurations = zones,
                        hourlyMinMaxHr = hourlyHr
                    )
                )
            }
            base += stride
        }
        return result
    }

    private fun parseStepSeries(
        payload: ByteArray,
        anchorUtc: LocalDateTime,
        defaultTzMinutes: Int
    ): List<LifelogStepSample> {
        val count = payload.size / 4
        if (count == 0) return emptyList()
        val alignedAnchor = alignDownMinutes(anchorUtc, 5)
        return (0 until count).map { idx ->
            val off = idx * 4
            val raw = readUint16Le(payload, off)
            val steps = if (raw == INVALID_UINT16_SENTINEL || raw == 0xFFFF) 0 else raw
            val tz = validTimezoneMinutesOrNull(payload[off + 2]) ?: defaultTzMinutes
            // Index 0 is the most-recent slot, stepping backwards in 5-min increments
            val utc = alignedAnchor.minusMinutes((idx * 5).toLong())
            LifelogStepSample(
                utcTime = utc,
                localTime = utc.plusMinutes(tz.toLong()),
                steps = steps,
                timezoneOffsetMinutes = tz
            )
        }.reversed()
    }

    private fun parseCalorieSeries(
        payload: ByteArray,
        anchorUtc: LocalDateTime,
        defaultTzMinutes: Int
    ): List<LifelogCalorieSample> {
        val count = payload.size / 4
        if (count == 0) return emptyList()
        val alignedAnchor = alignDownMinutes(anchorUtc, 5)
        return (0 until count).map { idx ->
            val off = idx * 4
            val raw = readUint16Le(payload, off)
            val validRaw = if (raw == INVALID_UINT16_SENTINEL || raw == 0xFFFF) 0 else raw
            val tz = validTimezoneMinutesOrNull(payload[off + 2]) ?: defaultTzMinutes
            val utc = alignedAnchor.minusMinutes((idx * 5).toLong())
            LifelogCalorieSample(
                utcTime = utc,
                localTime = utc.plusMinutes(tz.toLong()),
                rawCalPerMin = validRaw,
                kcalInSlot = validRaw * 5.0 / 1000.0,
                timezoneOffsetMinutes = tz
            )
        }.reversed()
    }

    private fun parseHeartRateSeries(
        payload: ByteArray,
        anchorUtc: LocalDateTime,
        defaultTzMinutes: Int
    ): List<LifelogHeartRateSample> {
        val count = payload.size / 4
        if (count == 0) return emptyList()
        val alignedAnchor = alignDownMinutes(anchorUtc, 2)
        return (0 until count).map { idx ->
            val off = idx * 4
            val rawBpm = payload[off].toInt() and 0xFF
            val reliability = payload[off + 1].toInt() and 0xFF
            val bpm = if (rawBpm in 25..240 && rawBpm != INVALID_BYTE_SENTINEL) rawBpm else null
            val tz = validTimezoneMinutesOrNull(payload[off + 2]) ?: defaultTzMinutes
            val utc = alignedAnchor.minusMinutes((idx * 2).toLong())
            LifelogHeartRateSample(
                utcTime = utc,
                localTime = utc.plusMinutes(tz.toLong()),
                bpm = bpm,
                reliability = if (reliability == INVALID_BYTE_SENTINEL) 0 else reliability,
                timezoneOffsetMinutes = tz
            )
        }.reversed()
    }

    private fun parseActionAnalysisSeries(
        payload: ByteArray,
        anchorUtc: LocalDateTime,
        defaultTzMinutes: Int
    ): List<LifelogActivitySample> {
        val count = payload.size / 3
        if (count == 0) return emptyList()
        return (0 until count).map { idx ->
            val off = idx * 3
            val code = payload[off].toInt() and 0xFF
            val tz = validTimezoneMinutesOrNull(payload[off + 1]) ?: defaultTzMinutes
            val utc = anchorUtc.minusMinutes(idx.toLong())
            LifelogActivitySample(
                utcTime = utc,
                localTime = utc.plusMinutes(tz.toLong()),
                activityCode = code,
                labelRu = describeActivityCode(code),
                timezoneOffsetMinutes = tz
            )
        }.reversed()
    }

    private fun parseSleepRecords(
        payload: ByteArray,
        defaultTzMinutes: Int
    ): List<LifelogSleepSession> {
        if (payload.size < 16) return emptyList()
        if (payload.size < SLEEP_RECORD_STRIDE) {
            return listOfNotNull(parseSingleSleepRecord(payload, 0, payload.size, defaultTzMinutes))
        }
        val result = mutableListOf<LifelogSleepSession>()
        var base = 0
        while (base + SLEEP_RECORD_STRIDE <= payload.size) {
            parseSingleSleepRecord(payload, base, SLEEP_RECORD_STRIDE, defaultTzMinutes)?.let {
                result.add(it)
            }
            base += SLEEP_RECORD_STRIDE
        }
        return result
    }

    private fun parseSingleSleepRecord(
        payload: ByteArray,
        base: Int,
        recordLength: Int,
        defaultTzMinutes: Int
    ): LifelogSleepSession? {
        if (recordLength < 16 || base + recordLength > payload.size) return null
        val startUtc = parseBcdDateTime6(payload, base) ?: return null
        val tzMinutes = validTimezoneMinutesOrNull(payload[base + 6]) ?: defaultTzMinutes
        val startLocal = startUtc.plusMinutes(tzMinutes.toLong())

        val rawTransitions = mutableListOf<Pair<Long, LifelogSleepStageType>>()
        // Fixed 2016-byte records contain 8-byte header + 250 * 8-byte transitions + 8-byte trailing sentinel
        val transitionsEnd = base + minOf(recordLength, 8 + 250 * 8)
        var pos = base + 8
        var entriesRead = 0
        while (pos + 8 <= transitionsEnd && entriesRead < 250) {
            val offsetSeconds = readUint32Le(payload, pos)
            val stageRaw = readInt32Le(payload, pos + 4)
            pos += 8
            entriesRead++

            // End-of-table / invalid sentinels verified in RawLifeLog3515Parser._parseSleep
            if (offsetSeconds == 0xFFFFFFFFL || offsetSeconds == 0xFFFFFFFEL || offsetSeconds == 0xFEFEFEFEL) {
                break
            }
            if (stageRaw == 0x7FFFFFFE || stageRaw == -1) {
                break
            }
            // Unused zero-padded slots after the final wake transition
            if (rawTransitions.isNotEmpty() && offsetSeconds == 0L && stageRaw == 0) {
                break
            }

            val stage = LifelogSleepStageType.fromRawCode(stageRaw)
            if (stage == LifelogSleepStageType.UNKNOWN && rawTransitions.isNotEmpty()) {
                if (offsetSeconds > rawTransitions.last().first) {
                    rawTransitions.add(offsetSeconds to stage)
                }
                break
            }
            if (rawTransitions.isNotEmpty() && offsetSeconds < rawTransitions.last().first) {
                break
            }
            rawTransitions.add(offsetSeconds to stage)
        }

        if (rawTransitions.size < 2) return null

        val segments = mutableListOf<LifelogSleepSegment>()
        var deepSec = 0L
        var lightSec = 0L
        var remSec = 0L
        var awakeSec = 0L

        for (i in 0 until rawTransitions.lastIndex) {
            val (startSec, stage) = rawTransitions[i]
            val endSec = rawTransitions[i + 1].first
            val dur = (endSec - startSec).coerceAtLeast(0L)
            if (dur == 0L) continue
            segments.add(LifelogSleepSegment(stage, startSec, dur))
            when (stage) {
                LifelogSleepStageType.DEEP -> deepSec += dur
                LifelogSleepStageType.LIGHT -> lightSec += dur
                LifelogSleepStageType.REM -> remSec += dur
                LifelogSleepStageType.AWAKE -> awakeSec += dur
                LifelogSleepStageType.UNKNOWN -> Unit
            }
        }

        if (segments.isEmpty()) return null

        val lastOffsetSec = rawTransitions.last().first.coerceAtLeast(deepSec + lightSec + remSec + awakeSec)
        val leadingPreSleepAwakeSec = if (
            segments.size >= 2 &&
            segments.first().stage == LifelogSleepStageType.AWAKE &&
            segments.first().startOffsetSeconds == 0L
        ) {
            segments.first().durationSeconds
        } else {
            0L
        }

        val totalSleepSpanSec = (lastOffsetSec - leadingPreSleepAwakeSec).coerceAtLeast(0L)
        val actualSleepSec = deepSec + lightSec + remSec
        val totalMinutes = (totalSleepSpanSec / 60L).toInt()
        val actualMinutes = (actualSleepSec / 60L).toInt()
        val interruptedMinutes = (totalMinutes - actualMinutes).coerceAtLeast(0)
        val endLocal = startLocal.plusSeconds(lastOffsetSec)

        return LifelogSleepSession(
            date = endLocal.toLocalDate(),
            startLocalTime = startLocal,
            endLocalTime = endLocal,
            totalDurationMinutes = totalMinutes,
            deepMinutes = (deepSec / 60L).toInt(),
            lightMinutes = (lightSec / 60L).toInt(),
            remMinutes = (remSec / 60L).toInt(),
            awakeMinutes = interruptedMinutes,
            segments = segments,
            actualSleepMinutes = actualMinutes,
            transitionCount = rawTransitions.size
        )
    }

    private fun parseNightlyRechargeRecords(
        payload: ByteArray,
        defaultTzMinutes: Int
    ): List<LifelogNightlyRecharge> {
        val result = mutableListOf<LifelogNightlyRecharge>()
        var base = 0
        while (base + NIGHTLY_RECHARGE_STRIDE <= payload.size) {
            val year = 2000 + bcdToInt(payload[base])
            val month = bcdToInt(payload[base + 1]).coerceIn(1, 12)
            val day = bcdToInt(payload[base + 2]).coerceIn(1, 31)
            val baseDate = runCatching { LocalDate.of(year, month, day) }.getOrNull()
            if (baseDate != null) {
                val tzMinutes = validTimezoneMinutesOrNull(payload[base + 3]) ?: defaultTzMinutes
                val rechargeStatus = validByteOrNull(payload[base + 5])
                val rechargeFeedback = validByteOrNull(payload[base + 6])
                val ansFeedback = validByteOrNull(payload[base + 7])
                val ansChargeRaw = readFloat32Le(payload, base + 8)
                    .takeIf { it.isFinite() && it >= -20f && it <= 20f }
                val ansChargeTruncated = ansChargeRaw?.let { truncateToOneDecimal(it) }
                val avgNightHr = validHeartRateOrNull(payload[base + 12].toInt() and 0xFF)
                val baseHr = validHeartRateOrNull(payload[base + 13].toInt() and 0xFF)
                val avgHrInterval = validUint16OrNull(readUint16Le(payload, base + 14))
                val baseHrInterval = validUint16OrNull(readUint16Le(payload, base + 16))
                val hrv = validUint16OrNull(readUint16Le(payload, base + 18))
                val baseHrv = validUint16OrNull(readUint16Le(payload, base + 20))
                val breath = readFloat32Le(payload, base + 22).takeIf { it.isFinite() && it in 4f..45f }
                val baseBreath = readFloat32Le(payload, base + 26).takeIf { it.isFinite() && it in 4f..45f }
                val sleepScoreRaw = payload[base + 30].toInt() and 0xFF
                val sleepScore = if (sleepScoreRaw in 1..100) sleepScoreRaw else null
                val sleepFeedback = validByteOrNull(payload[base + 31])

                val sleepTotalMinutes = parseHoursMinutesOrNull(payload[base + 32], payload[base + 33])
                val sleepActualMinutes = parseHoursMinutesOrNull(payload[base + 34], payload[base + 35])
                val sleepContinuity = readFloat32Le(payload, base + 36)
                    .takeIf { it.isFinite() && it in 0.5f..5.5f }
                    ?.let { truncateToOneDecimal(it) }
                val sleepLongInterruptions = validNullableUint8(payload[base + 40])
                val sleepRemMinutes = parseHoursMinutesOrNull(payload[base + 42], payload[base + 43])
                val sleepDeepMinutes = parseHoursMinutesOrNull(payload[base + 44], payload[base + 45])
                val sleepLightMinutes = parseHoursMinutesOrNull(payload[base + 46], payload[base + 47])

                val startHour = validHourOrNull(payload[base + 48])
                val startMinute = validMinuteOrNull(payload[base + 49])
                val endHour = validHourOrNull(payload[base + 50])
                val endMinute = validMinuteOrNull(payload[base + 51])

                val hasExplicitSleepClock = startHour != null && startMinute != null &&
                    endHour != null && endMinute != null &&
                    !(startHour == 0 && startMinute == 0 && endHour == 0 && endMinute == 0)

                val sleepStartUtc = if (hasExplicitSleepClock) {
                    LocalDateTime.of(baseDate.year, baseDate.monthValue, baseDate.dayOfMonth, startHour!!, startMinute!!)
                } else {
                    null
                }
                val sleepEndUtc = if (hasExplicitSleepClock) {
                    val rawEnd = LocalDateTime.of(baseDate.year, baseDate.monthValue, baseDate.dayOfMonth, endHour!!, endMinute!!)
                    if (startHour!! * 60 + startMinute!! > endHour * 60 + endMinute) {
                        rawEnd.plusDays(1)
                    } else {
                        rawEnd
                    }
                } else {
                    null
                }
                val sleepStartLocal = sleepStartUtc?.plusMinutes(tzMinutes.toLong())
                val sleepEndLocal = sleepEndUtc?.plusMinutes(tzMinutes.toLong())
                // Matches RawLifeLog3515ToWacsLifeLog (0x19f3984): report date is the local wake-up date
                val reportDate = sleepEndLocal?.toLocalDate() ?: baseDate

                val exerciseTip = validSignedTipCodeOrNull(payload[base + 52])
                val sleepTip = validSignedTipCodeOrNull(payload[base + 53])
                val vitalityTip = validSignedTipCodeOrNull(payload[base + 54])

                result.add(
                    LifelogNightlyRecharge(
                        date = reportDate,
                        rechargeStatusCode = rechargeStatus,
                        ansStatusCode = ansFeedback,
                        sleepChargeStatusCode = sleepFeedback,
                        ansCharge = ansChargeTruncated,
                        avgNightHeartRateBpm = avgNightHr,
                        baselineHeartRateBpm = baseHr,
                        avgHrIntervalMs = avgHrInterval,
                        baselineHrIntervalMs = baseHrInterval,
                        hrvRmssdMs = hrv,
                        baselineHrvMs = baseHrv,
                        breathingRate = breath,
                        baselineBreathingRate = baseBreath,
                        sleepScore = sleepScore,
                        rechargeFeedbackCode = rechargeFeedback,
                        ansChargeRaw = ansChargeRaw,
                        sleepTotalMinutes = sleepTotalMinutes,
                        sleepActualMinutes = sleepActualMinutes,
                        sleepContinuity = sleepContinuity,
                        sleepLongInterruptionsMinutes = sleepLongInterruptions,
                        sleepRemMinutes = sleepRemMinutes,
                        sleepDeepMinutes = sleepDeepMinutes,
                        sleepLightMinutes = sleepLightMinutes,
                        sleepStartLocalTime = sleepStartLocal,
                        sleepEndLocalTime = sleepEndLocal,
                        exerciseTipCode = exerciseTip,
                        sleepTipCode = sleepTip,
                        vitalityTipCode = vitalityTip
                    )
                )
            }
            base += NIGHTLY_RECHARGE_STRIDE
        }
        return result
    }

    /**
     * Pairs `0x53` Sleep sessions with `0x5A` Nightly Recharge records by record index,
     * matching `RawLifeLog3515ToWacsLifeLog` (`0x19f3160` in `libapp.so`), so sleep onset/wake
     * local wall-clock times, wake-up report date, and stage/duration totals stay 100% aligned
     * with the DW-H5600-1 display.
     */
    private fun pairSleepSessionsWithNightlyRecharges(
        sleepSessions: List<LifelogSleepSession>,
        nightlyRecharges: List<LifelogNightlyRecharge>
    ): List<LifelogSleepSession> {
        if (sleepSessions.isEmpty() || nightlyRecharges.isEmpty()) return sleepSessions
        return sleepSessions.mapIndexed { idx, session ->
            val nr = nightlyRecharges.getOrNull(idx)
                ?: nightlyRecharges.firstOrNull { it.date == session.date }
            if (nr != null) {
                enrichSleepWithNightlyRecharge(session, nr)
            } else {
                session
            }
        }
    }

    private fun enrichSleepWithNightlyRecharge(
        session: LifelogSleepSession,
        nr: LifelogNightlyRecharge
    ): LifelogSleepSession {
        val totalMin = nr.sleepTotalMinutes ?: session.totalDurationMinutes
        val actualMin = nr.sleepActualMinutes ?: session.actualSleepMinutes
        val awakeMin = if (nr.sleepTotalMinutes != null && nr.sleepActualMinutes != null) {
            (totalMin - actualMin).coerceAtLeast(0)
        } else {
            session.awakeMinutes
        }
        return session.copy(
            date = nr.date,
            startLocalTime = nr.sleepStartLocalTime ?: session.startLocalTime,
            endLocalTime = nr.sleepEndLocalTime ?: session.endLocalTime,
            totalDurationMinutes = totalMin,
            deepMinutes = nr.sleepDeepMinutes ?: session.deepMinutes,
            lightMinutes = nr.sleepLightMinutes ?: session.lightMinutes,
            remMinutes = nr.sleepRemMinutes ?: session.remMinutes,
            awakeMinutes = awakeMin,
            sleepScore = session.sleepScore ?: nr.sleepScore,
            actualSleepMinutes = actualMin,
            sleepContinuity = session.sleepContinuity ?: nr.sleepContinuity
        )
    }

    /**
     * Truncates a float value toward zero to 1 decimal place (matching DW-H5600-1 screen display,
     * e.g. `-6.057f -> -6.0f`, while guarding IEEE-754 binary representations like `4.2f -> 4.2f`).
     */
    fun truncateToOneDecimal(value: Float): Float {
        val scaled = value.toDouble() * 10.0
        val adjusted = if (scaled >= 0.0) scaled + 1e-5 else scaled - 1e-5
        val truncated = adjusted.toInt() / 10.0f
        return if (truncated == 0.0f) 0.0f else truncated
    }

    fun formatSignedOneDecimal(value: Float): String {
        val truncated = truncateToOneDecimal(value)
        return String.format(Locale.US, "%+.1f", truncated)
    }

    private fun parseCardioStatusRecords(payload: ByteArray): List<LifelogCardioStatus> {
        val result = mutableListOf<LifelogCardioStatus>()
        val stride = 14
        var base = 0
        while (base + stride <= payload.size) {
            val load = readFloat32Le(payload, base + 5)
            val status = payload[base + 9].toInt() and 0xFF
            val strain = readUint16Le(payload, base + 10)
            val tolerance = readUint16Le(payload, base + 12)
            result.add(
                LifelogCardioStatus(
                    cardioLoad = if (load.isFinite()) load else 0f,
                    statusCode = status,
                    strain = if (strain <= 999) strain else 0,
                    tolerance = if (tolerance <= 999) tolerance else 0
                )
            )
            base += stride
        }
        return result
    }

    private fun parseSevenActivityZones(payload: ByteArray, offset: Int): List<LifelogActivityZoneDuration> {
        val labels = listOf(
            "Высокая интенсивность",
            "Ходьба / умеренная",
            "Бег / кардио",
            "Вело / прочее",
            "Лёгкая активность",
            "Покой / ношение",
            "Без ношения / сон"
        )
        return (0 until 7).map { idx ->
            val p = offset + idx * 3
            val h = (payload[p].toInt() and 0xFF).takeIf { it != INVALID_BYTE_SENTINEL } ?: 0
            val m = (payload[p + 1].toInt() and 0xFF).takeIf { it != INVALID_BYTE_SENTINEL } ?: 0
            val s = (payload[p + 2].toInt() and 0xFF).takeIf { it != INVALID_BYTE_SENTINEL } ?: 0
            LifelogActivityZoneDuration(
                zoneIndex = idx,
                labelRu = labels.getOrElse(idx) { "Зона ${idx + 1}" },
                durationSeconds = h * 3600L + m * 60L + s
            )
        }
    }

    private fun parseHourlyHr24(payload: ByteArray, offset: Int): List<Pair<Int?, Int?>> {
        return (0 until 24).map { hour ->
            val p = offset + hour * 2
            val a = validHeartRateOrNull(payload[p].toInt() and 0xFF)
            val b = validHeartRateOrNull(payload[p + 1].toInt() and 0xFF)
            if (a != null && b != null) {
                minOf(a, b) to maxOf(a, b)
            } else {
                a to b
            }
        }
    }

    private fun buildDailyDigests(
        headerLocalTime: LocalDateTime?,
        headerSteps: Int,
        headerCaloriesKcal: Int,
        currentSnapshot: LifelogCurrentSnapshot?,
        dailySummaries: List<LifelogDailySummaryRecord>,
        stepSamples: List<LifelogStepSample>,
        calorieSamples: List<LifelogCalorieSample>,
        heartRateSamples: List<LifelogHeartRateSample>,
        activitySamples: List<LifelogActivitySample>,
        sleepSessions: List<LifelogSleepSession>,
        nightlyRecharges: List<LifelogNightlyRecharge>,
        standaloneCardio: LifelogCardioStatus?
    ): List<LifelogDailyDigest> {
        val dates = linkedSetOf<LocalDate>()
        headerLocalTime?.toLocalDate()?.let { dates.add(it) }
        dailySummaries.forEach { dates.add(it.date) }
        stepSamples.forEach { dates.add(it.localTime.toLocalDate()) }
        heartRateSamples.forEach { dates.add(it.localTime.toLocalDate()) }
        sleepSessions.forEach { dates.add(it.date) }
        nightlyRecharges.forEach { dates.add(it.date) }

        val currentDate = headerLocalTime?.toLocalDate()
        return dates.sortedDescending().map { date ->
            val daySummary = dailySummaries.firstOrNull { it.date == date }
            val daySteps = stepSamples.filter { it.localTime.toLocalDate() == date }
            val dayCalories = calorieSamples.filter { it.localTime.toLocalDate() == date }
            val dayHr = heartRateSamples.filter { it.localTime.toLocalDate() == date }
            val dayActivity = activitySamples.filter { it.localTime.toLocalDate() == date }
            val dayRecharge = nightlyRecharges.firstOrNull { it.date == date }
            val daySleep = sleepSessions.firstOrNull { it.date == date }?.let { session ->
                if (session.sleepScore == null && dayRecharge?.sleepScore != null) {
                    session.copy(sleepScore = dayRecharge.sleepScore)
                } else {
                    session
                }
            }
            val isCurrentDay = (date == currentDate)

            val hourlySteps = IntArray(24)
            for (sample in daySteps) {
                hourlySteps[sample.localTime.hour] += sample.steps
            }
            val sampleStepsSum = daySteps.sumOf { it.steps }
            val totalSteps = when {
                isCurrentDay && currentSnapshot != null -> maxOf(currentSnapshot.totalSteps, sampleStepsSum)
                isCurrentDay && headerSteps > 0 -> maxOf(headerSteps, sampleStepsSum)
                daySummary != null -> maxOf(daySummary.totalSteps, sampleStepsSum)
                else -> sampleStepsSum
            }

            val sampleKcalSum = dayCalories.sumOf { it.kcalInSlot }.roundToInt()
            val totalCalories = when {
                isCurrentDay && currentSnapshot != null -> maxOf(currentSnapshot.totalCaloriesKcal, sampleKcalSum)
                isCurrentDay && headerCaloriesKcal > 0 -> maxOf(headerCaloriesKcal, sampleKcalSum)
                daySummary != null -> maxOf(daySummary.totalCaloriesKcal, sampleKcalSum)
                else -> sampleKcalSum
            }

            val zones = when {
                isCurrentDay && currentSnapshot != null && currentSnapshot.zoneDurations.isNotEmpty() ->
                    currentSnapshot.zoneDurations
                daySummary != null && daySummary.zoneDurations.isNotEmpty() ->
                    daySummary.zoneDurations
                else -> emptyList()
            }

            val activeMinutesFromZones = zones
                .filter { it.zoneIndex in 0..4 }
                .sumOf { it.durationSeconds }
                .let { (it / 60L).toInt() }
            val activeMinutesFromSamples = dayActivity.count { it.activityCode >= 0x20 && it.activityCode < 0xFE }
            val activeMinutes = maxOf(activeMinutesFromZones, activeMinutesFromSamples)

            val validHrValues = dayHr.mapNotNull { it.bpm }
            val snapMinHr = if (isCurrentDay) currentSnapshot?.minHeartRateBpm else daySummary?.minHeartRateBpm
            val snapMaxHr = if (isCurrentDay) currentSnapshot?.maxHeartRateBpm else daySummary?.maxHeartRateBpm
            val snapRestHr = if (isCurrentDay) currentSnapshot?.restingHeartRateBpm else daySummary?.restingHeartRateBpm

            val minHr = listOfNotNull(snapMinHr, validHrValues.minOrNull()).minOrNull()
            val maxHr = listOfNotNull(snapMaxHr, validHrValues.maxOrNull()).maxOrNull()
            val avgHr = when {
                validHrValues.isNotEmpty() -> validHrValues.average().roundToInt()
                minHr != null && maxHr != null -> (minHr + maxHr) / 2
                else -> snapRestHr
            }

            val hourlyHr = when {
                isCurrentDay && currentSnapshot != null && currentSnapshot.hourlyMinMaxHr.isNotEmpty() ->
                    currentSnapshot.hourlyMinMaxHr
                daySummary != null && daySummary.hourlyMinMaxHr.isNotEmpty() ->
                    daySummary.hourlyMinMaxHr
                else -> emptyList()
            }

            LifelogDailyDigest(
                date = date,
                totalSteps = totalSteps,
                totalCaloriesKcal = totalCalories,
                activeMinutes = activeMinutes,
                minHeartRateBpm = minHr,
                avgHeartRateBpm = avgHr,
                maxHeartRateBpm = maxHr,
                restingHeartRateBpm = snapRestHr,
                hourlySteps = hourlySteps.toList(),
                stepSamples = daySteps,
                calorieSamples = dayCalories,
                heartRateSamples = dayHr,
                activitySamples = dayActivity,
                zoneDurations = zones,
                sleep = daySleep,
                nightlyRecharge = dayRecharge,
                cardioStatus = if (isCurrentDay) currentSnapshot?.cardioStatus ?: standaloneCardio else null,
                hourlyMinMaxHr = hourlyHr,
                activeCaloriesKcal = daySummary?.activeCaloriesKcal
            )
        }
    }

    private fun sniffTimezoneOffsetMinutes(tag: Byte, payload: ByteArray): Int? {
        return when (tag) {
            TAG_STEPS, TAG_CALORIES, TAG_HEART_RATE ->
                if (payload.size >= 4) validTimezoneMinutesOrNull(payload[2]) else null
            TAG_ACTION_ANALYSIS ->
                if (payload.size >= 3) validTimezoneMinutesOrNull(payload[1]) else null
            TAG_TRACE_32 ->
                if (payload.size >= 7) validTimezoneMinutesOrNull(payload[5]) else null
            TAG_SLEEP, TAG_TRACE_395 ->
                if (payload.size >= 8) validTimezoneMinutesOrNull(payload[6]) else null
            TAG_DAILY_SUMMARY, TAG_NIGHTLY_RECHARGE, TAG_CARDIO_STATUS ->
                if (payload.size >= 5) validTimezoneMinutesOrNull(payload[3]) else null
            else -> null
        }
    }

    private fun describeActivityCode(code: Int): String = when (code) {
        0x00 -> "Не надето"
        0x10 -> "Покой"
        0x20 -> "Лёгкая активность"
        0x30 -> "Ходьба"
        0x40 -> "Бег / спорт"
        0x50 -> "Сон"
        else -> "Состояние 0x${String.format(Locale.US, "%02x", code)}"
    }

    private fun parseBinaryDateTime5(bytes: ByteArray, offset: Int): LocalDateTime? {
        if (offset + 5 > bytes.size) return null
        val year = 2000 + (bytes[offset].toInt() and 0xFF)
        val month = bytes[offset + 1].toInt() and 0xFF
        val day = bytes[offset + 2].toInt() and 0xFF
        val hour = bytes[offset + 3].toInt() and 0xFF
        val minute = bytes[offset + 4].toInt() and 0xFF
        return runCatching { LocalDateTime.of(year, month, day, hour, minute) }.getOrNull()
    }

    private fun parseBcdDateTime5(bytes: ByteArray, offset: Int): LocalDateTime? {
        if (offset + 5 > bytes.size) return null
        val year = 2000 + bcdToInt(bytes[offset])
        val month = bcdToInt(bytes[offset + 1])
        val day = bcdToInt(bytes[offset + 2])
        val hour = bcdToInt(bytes[offset + 3])
        val minute = bcdToInt(bytes[offset + 4])
        return runCatching { LocalDateTime.of(year, month, day, hour, minute) }.getOrNull()
    }

    private fun parseBcdDateTime6(bytes: ByteArray, offset: Int): LocalDateTime? {
        if (offset + 6 > bytes.size) return null
        val year = 2000 + bcdToInt(bytes[offset])
        val month = bcdToInt(bytes[offset + 1])
        val day = bcdToInt(bytes[offset + 2])
        val hour = bcdToInt(bytes[offset + 3])
        val minute = bcdToInt(bytes[offset + 4])
        val second = bcdToInt(bytes[offset + 5])
        return runCatching { LocalDateTime.of(year, month, day, hour, minute, second) }.getOrNull()
    }

    private fun alignDownMinutes(time: LocalDateTime, intervalMinutes: Int): LocalDateTime {
        val alignedMinute = (time.minute / intervalMinutes) * intervalMinutes
        return time.withMinute(alignedMinute).withSecond(0).withNano(0)
    }

    private fun bcdToInt(byte: Byte): Int {
        val u = byte.toInt() and 0xFF
        return ((u ushr 4) * 10) + (u and 0x0F)
    }

    private fun readUint16Le(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8)
    }

    private fun readUint32Le(bytes: ByteArray, offset: Int): Long {
        return (bytes[offset].toLong() and 0xFFL) or
            ((bytes[offset + 1].toLong() and 0xFFL) shl 8) or
            ((bytes[offset + 2].toLong() and 0xFFL) shl 16) or
            ((bytes[offset + 3].toLong() and 0xFFL) shl 24)
    }

    private fun readInt32Le(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
    }

    private fun readFloat32Le(bytes: ByteArray, offset: Int): Float {
        return ByteBuffer.wrap(bytes, offset, 4).order(ByteOrder.LITTLE_ENDIAN).float
    }

    private fun validTimezoneMinutesOrNull(byte: Byte): Int? {
        val quarters = byte.toInt()
        if (quarters == INVALID_INT8_SENTINEL || quarters !in -48..56) return null
        return quarters * 15
    }

    private fun validHeartRateOrNull(value: Int): Int? =
        if (value in 25..240 && value != INVALID_BYTE_SENTINEL) value else null

    private fun validByteOrNull(byte: Byte): Int? {
        val v = byte.toInt() and 0xFF
        return if (v == 0 || v == INVALID_BYTE_SENTINEL || v == 0xFF) null else v
    }

    private fun validNullableUint8(byte: Byte): Int? {
        val v = byte.toInt() and 0xFF
        return if (v == INVALID_BYTE_SENTINEL || v == 0xFF) null else v
    }

    private fun validHourOrNull(byte: Byte): Int? {
        val v = byte.toInt() and 0xFF
        return if (v in 0..23) v else null
    }

    private fun validMinuteOrNull(byte: Byte): Int? {
        val v = byte.toInt() and 0xFF
        return if (v in 0..59) v else null
    }

    private fun parseHoursMinutesOrNull(hoursByte: Byte, minutesByte: Byte): Int? {
        val h = validHourOrNull(hoursByte) ?: return null
        val m = validMinuteOrNull(minutesByte) ?: return null
        val total = h * 60 + m
        return if (total > 0) total else null
    }

    private fun validSignedTipCodeOrNull(byte: Byte): Int? {
        val v = byte.toInt()
        return if (v == INVALID_INT8_SENTINEL || v < 0) null else v
    }

    private fun validUint16OrNull(value: Int): Int? =
        if (value == 0 || value == INVALID_UINT16_SENTINEL || value == 0xFFFF) null else value

    private fun hexByte(byte: Byte): String = String.format(Locale.US, "%02x", byte.toInt() and 0xFF)

    private fun formatTime(dt: LocalDateTime): String =
        String.format(Locale.US, "%02d:%02d", dt.hour, dt.minute)

    private data class RawTlvRecord(
        val tag: Byte,
        val offset: Int,
        val totalLength: Int,
        val payload: ByteArray
    )
}
