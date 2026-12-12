package com.example.casiobortman.protocol

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Generates a valid synthetic DW-H5600-1 (QW3515 / module 3516) binary Lifelog dump matching
 * `RawLifeLog3515Parser` byte-for-byte, including hourly activity, heart rate time-series,
 * Sleep Plus Stages (`0x53`), Nightly Recharge (`0x5A`), and Cardio Load (`0x5B`).
 *
 * Used strictly in-memory for the Dashboard "Демо-предпросмотр" mode (never written to disk)
 * and for end-to-end binary decoding tests.
 */
object LifelogDemoPayloadBuilder {
    private const val FORMAT_VERSION = 15
    private const val DEMO_TIMEZONE_QUARTERS = 20 // UTC+05:00
    private const val DEMO_TIMEZONE_OFFSET_MINUTES = DEMO_TIMEZONE_QUARTERS * 15
    private const val DEMO_FLAGS: Byte = 0x09

    fun buildDemoPayload(
        date: LocalDate = LocalDate.now(),
        snapshotHourLocal: Int = 18
    ): ByteArray {
        val localAnchor = LocalDateTime.of(date.year, date.monthValue, date.dayOfMonth, snapshotHourLocal.coerceIn(8, 22), 0)
        val utcAnchor = localAnchor.minusMinutes(DEMO_TIMEZONE_OFFSET_MINUTES.toLong())

        val stepSlotsOldestToNewest = buildDemoFiveMinuteSteps(localAnchor)
        val totalDemoSteps = stepSlotsOldestToNewest.sum()
        val totalDemoCaloriesKcal = 2480

        val body = ByteArrayOutputStream()

        // 0x65 Current snapshot (Cardio 0x5B + UpDown 0x60 + 7 Zones 0x62 + 24h HR 0x61 + HR summary 0x5E)
        writeTlv(body, LifelogDecoder.TAG_CURRENT, buildCurrentPayload())

        // 0x50 Steps (5-min slots, newest-first as produced by watch)
        val stepsPayload = ByteArrayOutputStream()
        for (steps in stepSlotsOldestToNewest.asReversed()) {
            stepsPayload.write(uint16Le(steps))
            stepsPayload.write(DEMO_TIMEZONE_QUARTERS)
            stepsPayload.write(DEMO_FLAGS.toInt())
        }
        writeTlv(body, LifelogDecoder.TAG_STEPS, stepsPayload.toByteArray())

        // 0x51 Calories (5-min slots, newest-first)
        val calPayload = ByteArrayOutputStream()
        for (steps in stepSlotsOldestToNewest.asReversed()) {
            val calPerMin = 1220 + (steps * 18).coerceAtMost(7200)
            calPayload.write(uint16Le(calPerMin))
            calPayload.write(DEMO_TIMEZONE_QUARTERS)
            calPayload.write(DEMO_FLAGS.toInt())
        }
        writeTlv(body, LifelogDecoder.TAG_CALORIES, calPayload.toByteArray())

        // 0x52 Heart Rate (2-min slots over the last 6 hours = 180 points, newest-first)
        val hrPayload = ByteArrayOutputStream()
        val hrSeriesOldestToNewest = buildDemoHeartRateCurve(slotCount = 180)
        for (bpm in hrSeriesOldestToNewest.asReversed()) {
            hrPayload.write(bpm and 0xFF)
            hrPayload.write(90) // high optical sensor reliability
            hrPayload.write(DEMO_TIMEZONE_QUARTERS)
            hrPayload.write(DEMO_FLAGS.toInt())
        }
        writeTlv(body, LifelogDecoder.TAG_HEART_RATE, hrPayload.toByteArray())

        // 0x56 Action analysis (1-min slots over last 60 minutes, newest-first)
        val actionPayload = ByteArrayOutputStream()
        for (minuteIdx in 0 until 60) {
            val code = when {
                minuteIdx in 8..22 -> 0x30 // Ходьба
                minuteIdx in 23..32 -> 0x20 // Лёгкая активность
                else -> 0x10 // Покой
            }
            actionPayload.write(code)
            actionPayload.write(DEMO_TIMEZONE_QUARTERS)
            actionPayload.write(DEMO_FLAGS.toInt())
        }
        writeTlv(body, LifelogDecoder.TAG_ACTION_ANALYSIS, actionPayload.toByteArray())

        // 0x53 Sleep Plus Stages: 23:35 previous night -> 07:00 today (7h 25m = 445 min, 14 stage segments)
        writeTlv(body, LifelogDecoder.TAG_SLEEP, buildDemoSleepPayload(date))

        // 0x5A Nightly Recharge (55-byte record for today)
        writeTlv(body, LifelogDecoder.TAG_NIGHTLY_RECHARGE, buildDemoNightlyRechargePayload(date))

        // 0x72 Trace anchor (1 × 32B record at utcAnchor)
        writeTlv(body, LifelogDecoder.TAG_TRACE_32, buildTraceAnchorPayload(utcAnchor))

        val bodyBytes = body.toByteArray()
        val totalBytes = LifelogDecoder.HEADER_SIZE + bodyBytes.size
        val declaredBodyBytes = totalBytes - 14

        val fullDump = ByteArrayOutputStream(totalBytes)
        fullDump.write(0x00) // magic
        fullDump.write(uint32Le(FORMAT_VERSION))
        fullDump.write(
            byteArrayOf(
                (utcAnchor.year - 2000).toByte(),
                utcAnchor.monthValue.toByte(),
                utcAnchor.dayOfMonth.toByte(),
                utcAnchor.hour.toByte(),
                utcAnchor.minute.toByte()
            )
        )
        fullDump.write(uint32Le(declaredBodyBytes))
        fullDump.write(uint32Le(totalDemoSteps))
        fullDump.write(uint16Le(totalDemoCaloriesKcal))
        fullDump.write(bodyBytes)
        return fullDump.toByteArray()
    }

    private fun buildCurrentPayload(): ByteArray {
        val out = ByteArrayOutputStream()
        // 0x5B Cardio Load: load=58.4, status=3 (Продуктивная), strain=42, tolerance=38
        out.write(0x5B)
        out.write(float32Le(58.4f))
        out.write(3)
        out.write(uint16Le(42))
        out.write(uint16Le(38))

        // 0x60 Up/Down (4 bytes)
        out.write(0x60)
        out.write(ByteArray(4))

        // 0x62 Seven activity zones (7 × HH:MM:SS)
        out.write(0x62)
        val zones = listOf(
            Triple(0, 14, 20), // Высокая интенсивность
            Triple(0, 48, 15), // Ходьба / умеренная
            Triple(0, 26, 40), // Бег / кардио
            Triple(0, 0, 0),   // Вело / прочее
            Triple(1, 35, 10), // Лёгкая активность
            Triple(12, 40, 0), // Покой / ношение
            Triple(7, 25, 0)   // Без ношения / сон
        )
        zones.forEach { (h, m, s) ->
            out.write(h)
            out.write(m)
            out.write(s)
        }

        // 0x61 24-hour min/max HR table (48 bytes + 1 tail byte)
        out.write(0x61)
        for (hour in 0 until 24) {
            val (minHr, maxHr) = when (hour) {
                in 0..6 -> 46 to 58
                in 7..9 -> 58 to 96
                in 10..12 -> 64 to 108
                in 13..14 -> 72 to 156
                in 15..18 -> 60 to 112
                else -> LifelogDecoder.INVALID_BYTE_SENTINEL to LifelogDecoder.INVALID_BYTE_SENTINEL
            }
            out.write(minHr)
            out.write(maxHr)
        }
        out.write(0x00)

        // 0x5E Daily HR summary (max=156, min=46, resting=52)
        out.write(0x5E)
        out.write(uint16Le(156))
        out.write(uint16Le(46))
        out.write(uint16Le(52))
        return out.toByteArray()
    }

    private fun buildDemoFiveMinuteSteps(localAnchor: LocalDateTime): List<Int> {
        // Cover from 07:00 local up to localAnchor in 5-min slots
        val startLocal = LocalDateTime.of(localAnchor.toLocalDate(), java.time.LocalTime.of(7, 0))
        val slotCount = (((localAnchor.hour - startLocal.hour) * 60 + localAnchor.minute) / 5 + 1).coerceAtLeast(12)
        return (0 until slotCount).map { idx ->
            val slotTime = startLocal.plusMinutes((idx * 5).toLong())
            when (slotTime.hour) {
                7 -> if (slotTime.minute >= 15) 65 else 20
                8 -> 145
                9 -> 85
                10 -> 45
                11 -> 60
                12 -> 130
                13 -> 210 // midday brisk walk / run
                14 -> 90
                15 -> 40
                16 -> 55
                17 -> 115
                else -> 35
            }
        }
    }

    private fun buildDemoHeartRateCurve(slotCount: Int): List<Int> {
        return (0 until slotCount).map { idx ->
            val progress = idx.toDouble() / (slotCount - 1).coerceAtLeast(1)
            val base = 66.0 + sin(progress * Math.PI * 3.0) * 8.0
            val workoutPeak = when {
                idx in 25..42 -> 72.0 * sin(((idx - 25).toDouble() / 17.0) * Math.PI) // peak ~146-156 BPM
                idx in 115..135 -> 28.0 * sin(((idx - 115).toDouble() / 20.0) * Math.PI) // evening walk ~102 BPM
                else -> 0.0
            }
            (base + workoutPeak).roundToInt().coerceIn(48, 156)
        }
    }

    private fun buildDemoSleepPayload(date: LocalDate): ByteArray {
        val startLocal = LocalDateTime.of(date.minusDays(1), java.time.LocalTime.of(23, 35, 0))
        val startUtc = startLocal.minusMinutes(DEMO_TIMEZONE_OFFSET_MINUTES.toLong())

        val out = ByteArrayOutputStream()
        out.write(toBcd(startUtc.year - 2000))
        out.write(toBcd(startUtc.monthValue))
        out.write(toBcd(startUtc.dayOfMonth))
        out.write(toBcd(startUtc.hour))
        out.write(toBcd(startUtc.minute))
        out.write(toBcd(startUtc.second))
        out.write(DEMO_TIMEZONE_QUARTERS)
        out.write(DEMO_FLAGS.toInt())

        // Stage codes: 1=Awake, 2=REM, 3=Light, 4=Deep, 0=End
        // Total duration: 445 min (7h 25m): Deep=130m, Light=195m, REM=105m, Awake=15m
        val transitionsMinutes = listOf(
            0 to 3,     // 0..15: Light (15m)
            15 to 4,    // 15..70: Deep (55m)
            70 to 3,    // 70..105: Light (35m)
            105 to 2,   // 105..130: REM (25m)
            130 to 1,   // 130..135: Awake (5m)
            135 to 3,   // 135..175: Light (40m)
            175 to 4,   // 175..225: Deep (50m)
            225 to 3,   // 225..265: Light (40m)
            265 to 2,   // 265..305: REM (40m)
            305 to 1,   // 305..315: Awake (10m)
            315 to 3,   // 315..365: Light (50m)
            365 to 4,   // 365..390: Deep (25m)
            390 to 2,   // 390..430: REM (40m)
            430 to 3,   // 430..445: Light (15m)
            445 to 0    // End
        )
        for ((minutes, stageCode) in transitionsMinutes) {
            out.write(uint32Le(minutes * 60))
            out.write(uint32Le(stageCode))
        }
        return out.toByteArray()
    }

    private fun buildDemoNightlyRechargePayload(date: LocalDate): ByteArray {
        val payload = ByteArray(55)
        payload[0] = toBcd(date.year - 2000).toByte()
        payload[1] = toBcd(date.monthValue).toByte()
        payload[2] = toBcd(date.dayOfMonth).toByte()
        payload[3] = DEMO_TIMEZONE_QUARTERS.toByte()
        payload[4] = DEMO_FLAGS
        payload[5] = 5  // rechargeStatus: Отличное
        payload[6] = 4  // ansStatus: Выше нормы
        payload[7] = 4  // sleepChargeStatus
        putFloat32Le(payload, 8, 3.8f)     // ansCharge +3.8
        payload[12] = 52                   // avg night HR 52 BPM
        payload[13] = 55                   // baseline HR 55 BPM
        putUint16Le(payload, 14, 1154)     // avg HR interval ms
        putUint16Le(payload, 16, 1091)     // baseline HR interval ms
        putUint16Le(payload, 18, 72)       // HRV RMSSD 72 ms
        putUint16Le(payload, 20, 61)       // baseline HRV 61 ms
        putFloat32Le(payload, 22, 13.4f)   // breathing rate 13.4/min
        putFloat32Le(payload, 26, 13.9f)   // baseline breathing rate 13.9/min
        payload[30] = 86                   // sleep score 86/100
        return payload
    }

    private fun buildTraceAnchorPayload(utcAnchor: LocalDateTime): ByteArray {
        val record = ByteArray(32)
        record[0] = toBcd(utcAnchor.year - 2000).toByte()
        record[1] = toBcd(utcAnchor.monthValue).toByte()
        record[2] = toBcd(utcAnchor.dayOfMonth).toByte()
        record[3] = toBcd(utcAnchor.hour).toByte()
        record[4] = toBcd(utcAnchor.minute).toByte()
        record[5] = DEMO_TIMEZONE_QUARTERS.toByte()
        record[6] = DEMO_FLAGS
        return record
    }

    private fun writeTlv(out: ByteArrayOutputStream, tag: Byte, payload: ByteArray) {
        out.write(tag.toInt() and 0xFF)
        out.write(uint32Le(payload.size + 5))
        out.write(payload)
    }

    private fun toBcd(value: Int): Int = ((value / 10) shl 4) or (value % 10)

    private fun uint16Le(value: Int): ByteArray =
        byteArrayOf((value and 0xFF).toByte(), ((value ushr 8) and 0xFF).toByte())

    private fun uint32Le(value: Int): ByteArray = byteArrayOf(
        (value and 0xFF).toByte(),
        ((value ushr 8) and 0xFF).toByte(),
        ((value ushr 16) and 0xFF).toByte(),
        ((value ushr 24) and 0xFF).toByte()
    )

    private fun float32Le(value: Float): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(value).array()

    private fun putUint16Le(target: ByteArray, offset: Int, value: Int) {
        target[offset] = (value and 0xFF).toByte()
        target[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    }

    private fun putFloat32Le(target: ByteArray, offset: Int, value: Float) {
        val bytes = float32Le(value)
        System.arraycopy(bytes, 0, target, offset, 4)
    }
}
