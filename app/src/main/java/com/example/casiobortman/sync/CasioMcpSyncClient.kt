package com.example.casiobortman.sync

import com.example.casiobortman.protocol.DecodedWorkout
import com.example.casiobortman.protocol.LifelogDailyDigest
import com.example.casiobortman.protocol.LifelogDecoder
import com.example.casiobortman.protocol.LifelogNightlyRecharge
import com.example.casiobortman.protocol.LifelogSleepSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale
import kotlin.math.round

data class CasioMcpHealthResponse(
    val status: String,
    val storedDays: Int?,
    val httpCode: Int,
    val rawBody: String
)

data class CasioMcpSyncResponse(
    val reportDate: String,
    val httpCode: Int,
    val message: String,
    val rawBody: String
)

data class CasioMcpWorkoutsSyncResponse(
    val receivedCount: Int,
    val insertedCount: Int,
    val updatedCount: Int,
    val httpCode: Int,
    val rawBody: String
)

/**
 * Pure-stdlib outbound HTTPS client for syncing decoded DW-H5600-1 lifelog reports to `casio-mcp`.
 *
 * Uses [HttpURLConnection] on [Dispatchers.IO] and pure Kotlin JSON serialization so serialization
 * and validation rules remain 100% unit-testable on the JVM without Android framework mocks.
 */
class CasioMcpSyncClient(
    private val connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
    private val readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS
) {

    suspend fun checkHealth(baseUrl: String): Result<CasioMcpHealthResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedBase = normalizeBaseUrl(baseUrl)
            val endpoint = "$normalizedBase/api/v1/health"
            val connection = openConnection(endpoint, method = "GET")
            try {
                val code = connection.responseCode
                val body = readResponseBody(connection, code)
                if (code !in 200..299) {
                    throw IOException("HTTP $code: ${body.take(240).ifBlank { connection.responseMessage.orEmpty() }}")
                }
                val parsedStatus = extractJsonString(body, "status") ?: "ok"
                val parsedDays = extractJsonInt(body, "storedDays")
                CasioMcpHealthResponse(
                    status = parsedStatus,
                    storedDays = parsedDays,
                    httpCode = code,
                    rawBody = body
                )
            } finally {
                connection.disconnect()
            }
        }
    }

    suspend fun syncLifelogDay(
        config: CasioMcpSyncConfig,
        digest: LifelogDailyDigest,
        timezoneOffsetMinutes: Int,
        capturedLocalTime: LocalDateTime?,
        rawDumpBytes: ByteArray?,
        isDemoData: Boolean
    ): Result<CasioMcpSyncResponse> = withContext(Dispatchers.IO) {
        runCatching {
            if (isDemoData) {
                throw IllegalArgumentException("Демо-данные запрещено отправлять на сервер casio-mcp")
            }
            val token = config.bearerToken.trim()
            if (token.isEmpty()) {
                throw IllegalArgumentException("Укажите Bearer-токен для отправки на сервер")
            }
            val normalizedBase = normalizeBaseUrl(config.baseUrl)
            val payloadJson = buildSyncPayloadJson(
                digest = digest,
                timezoneOffsetMinutes = timezoneOffsetMinutes,
                capturedLocalTime = capturedLocalTime,
                rawDumpBytes = rawDumpBytes,
                isDemoData = false
            )
            val endpoint = "$normalizedBase/api/v1/sync/lifelog"
            val connection = openConnection(endpoint, method = "POST").apply {
                doOutput = true
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            try {
                val payloadBytes = payloadJson.toByteArray(StandardCharsets.UTF_8)
                connection.setFixedLengthStreamingMode(payloadBytes.size)
                connection.outputStream.use { out ->
                    out.write(payloadBytes)
                    out.flush()
                }
                val code = connection.responseCode
                val body = readResponseBody(connection, code)
                if (code !in 200..299) {
                    val serverError = extractJsonString(body, "error")
                        ?: extractJsonString(body, "message")
                        ?: body.take(240)
                    throw IOException("HTTP $code: ${serverError.ifBlank { connection.responseMessage.orEmpty() }}")
                }
                val statusMsg = extractJsonString(body, "status")
                    ?: extractJsonString(body, "message")
                    ?: "synced"
                CasioMcpSyncResponse(
                    reportDate = digest.date.format(DateTimeFormatter.ISO_LOCAL_DATE),
                    httpCode = code,
                    message = statusMsg,
                    rawBody = body
                )
            } finally {
                connection.disconnect()
            }
        }
    }

    suspend fun syncWorkouts(
        config: CasioMcpSyncConfig,
        workouts: List<DecodedWorkout>
    ): Result<CasioMcpWorkoutsSyncResponse> = withContext(Dispatchers.IO) {
        runCatching {
            if (workouts.isEmpty()) {
                throw IllegalArgumentException("Нет реальных тренировок для отправки")
            }
            if (workouts.any { it.isDemo }) {
                throw IllegalArgumentException("Демо-тренировки запрещено отправлять на сервер casio-mcp")
            }
            val token = config.bearerToken.trim()
            if (token.isEmpty()) {
                throw IllegalArgumentException("Укажите Bearer-токен для отправки на сервер")
            }
            val normalizedBase = normalizeBaseUrl(config.baseUrl)
            val payloadJson = buildWorkoutsSyncPayloadJson(workouts)
            val endpoint = "$normalizedBase/api/v1/sync/workouts"
            val connection = openConnection(endpoint, method = "POST").apply {
                doOutput = true
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            try {
                val payloadBytes = payloadJson.toByteArray(StandardCharsets.UTF_8)
                connection.setFixedLengthStreamingMode(payloadBytes.size)
                connection.outputStream.use { out ->
                    out.write(payloadBytes)
                    out.flush()
                }
                val code = connection.responseCode
                val body = readResponseBody(connection, code)
                if (code !in 200..299) {
                    val serverError = extractJsonString(body, "error")
                        ?: extractJsonString(body, "message")
                        ?: body.take(240)
                    throw IOException("HTTP $code: ${serverError.ifBlank { connection.responseMessage.orEmpty() }}")
                }
                CasioMcpWorkoutsSyncResponse(
                    receivedCount = extractJsonInt(body, "receivedCount") ?: workouts.size,
                    insertedCount = extractJsonInt(body, "insertedCount") ?: 0,
                    updatedCount = extractJsonInt(body, "updatedCount") ?: 0,
                    httpCode = code,
                    rawBody = body
                )
            } finally {
                connection.disconnect()
            }
        }
    }

    private fun openConnection(endpoint: String, method: String): HttpURLConnection {
        val url = URL(endpoint)
        return (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            useCaches = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "CasioBortman-Android/1.0")
        }
    }

    private fun readResponseBody(connection: HttpURLConnection, responseCode: Int): String {
        val stream = if (responseCode in 200..299) connection.inputStream else connection.errorStream
        if (stream == null) return ""
        return BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).use { it.readText() }
    }

    companion object {
        const val WATCH_MODEL = "DW-H5600-1"
        const val MIN_VALID_BPM = 25
        const val MAX_VALID_BPM = 250
        private const val DEFAULT_CONNECT_TIMEOUT_MS = 10_000
        private const val DEFAULT_READ_TIMEOUT_MS = 15_000

        fun normalizeBaseUrl(rawUrl: String): String {
            val trimmed = rawUrl.trim().trimEnd('/')
            require(trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                "URL сервера должен начинаться с https:// или http://"
            }
            return trimmed
        }

        /**
         * Serializes a real [LifelogDailyDigest] into `casio-mcp`'s `LifelogSyncRequest` JSON contract.
         * Throws [IllegalArgumentException] if [isDemoData] is true.
         */
        fun buildSyncPayloadJson(
            digest: LifelogDailyDigest,
            timezoneOffsetMinutes: Int,
            capturedLocalTime: LocalDateTime?,
            rawDumpBytes: ByteArray?,
            isDemoData: Boolean,
            fallbackCapturedAt: Instant = Instant.now()
        ): String {
            require(!isDemoData) { "Synthetic demo data must never be serialized for casio-mcp upload" }

            val offset = ZoneOffset.ofTotalSeconds(timezoneOffsetMinutes * 60)
            val reportDate = digest.date.format(DateTimeFormatter.ISO_LOCAL_DATE)
            val capturedAtIso = if (capturedLocalTime != null) {
                capturedLocalTime.atOffset(offset).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
            } else {
                fallbackCapturedAt.atOffset(offset).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
            }

            val normalizedHourlySteps = List(24) { hour ->
                digest.hourlySteps.getOrElse(hour) { 0 }.coerceAtLeast(0)
            }

            val hrMin = sanitizeBpm(digest.minHeartRateBpm)
            val hrAvg = sanitizeBpm(digest.avgHeartRateBpm)
            val hrMax = sanitizeBpm(digest.maxHeartRateBpm)
            val restingHr = sanitizeBpm(digest.restingHeartRateBpm)

            val rawBase64 = rawDumpBytes
                ?.takeIf { it.isNotEmpty() }
                ?.let { Base64.getEncoder().encodeToString(it) }

            val validHrSamples = digest.heartRateSamples.mapNotNull { sample ->
                val bpm = sanitizeBpm(sample.bpm) ?: return@mapNotNull null
                val sampleOffset = ZoneOffset.ofTotalSeconds(sample.timezoneOffsetMinutes * 60)
                val sampleIso = sample.localTime.atOffset(sampleOffset)
                    .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                sampleIso to bpm
            }

            val normalizedZones = digest.zoneDurations
                .filter { it.zoneIndex in 0..6 }
                .sortedBy { it.zoneIndex }

            val sb = StringBuilder(2048)
            sb.append('{')
            var first = true

            fun appendField(name: String, rawJsonValue: String) {
                if (!first) sb.append(',')
                first = false
                sb.append(jsonString(name)).append(':').append(rawJsonValue)
            }

            appendField("reportDate", jsonString(reportDate))
            appendField("capturedAt", jsonString(capturedAtIso))
            appendField("timezoneOffsetMinutes", timezoneOffsetMinutes.toString())
            appendField("watchModel", jsonString(WATCH_MODEL))
            appendField("rawBase64", rawBase64?.let(::jsonString) ?: "null")
            appendField("steps", digest.totalSteps.coerceAtLeast(0).toString())
            appendField("stepGoal", digest.stepGoal?.takeIf { it > 0 }?.toString() ?: "null")
            appendField("distanceMeters", digest.distanceMeters?.takeIf { it >= 0 }?.toString() ?: "null")
            appendField("caloriesKcal", digest.totalCaloriesKcal.coerceAtLeast(0).toString())
            appendField("activeCaloriesKcal", digest.activeCaloriesKcal?.takeIf { it >= 0 }?.toString() ?: "null")
            appendField("hrMinBpm", hrMin?.toString() ?: "null")
            appendField("hrAvgBpm", hrAvg?.toString() ?: "null")
            appendField("hrMaxBpm", hrMax?.toString() ?: "null")
            appendField("restingHrBpm", restingHr?.toString() ?: "null")
            appendField(
                "cardioLoad",
                digest.cardioStatus?.cardioLoad
                    ?.takeIf { it.isFinite() && it >= 0f }
                    ?.let { formatDecimal(it.toDouble()) }
                    ?: "null"
            )
            appendField(
                "cardioLoadStatus",
                digest.cardioStatus?.statusLabelRu?.let(::jsonString) ?: "null"
            )
            appendField(
                "hourlySteps",
                normalizedHourlySteps.joinToString(prefix = "[", postfix = "]") { it.toString() }
            )
            appendField(
                "activityZones",
                normalizedZones.joinToString(prefix = "[", postfix = "]") { zone ->
                    buildString {
                        append('{')
                        append("\"zoneIndex\":").append(zone.zoneIndex)
                        append(",\"label\":").append(jsonString(zone.labelRu))
                        append(",\"durationSeconds\":").append(zone.durationSeconds.coerceAtLeast(0L))
                        append(",\"steps\":null")
                        append('}')
                    }
                }
            )
            appendField(
                "heartRateSamples",
                validHrSamples.joinToString(prefix = "[", postfix = "]") { (sampleTime, bpm) ->
                    "{\"sampleTime\":${jsonString(sampleTime)},\"bpm\":$bpm}"
                }
            )
            appendField("sleep", serializeSleep(digest.sleep, offset))
            appendField("recovery", serializeRecovery(digest.nightlyRecharge))

            sb.append('}')
            return sb.toString()
        }

        /**
         * Serializes real [DecodedWorkout] instances into `casio-mcp`'s `WorkoutBatchSyncRequest`
         * JSON contract (`{"workouts":[...]}`). Rejects empty lists or any synthetic demo workouts.
         */
        fun buildWorkoutsSyncPayloadJson(workouts: List<DecodedWorkout>): String {
            require(workouts.isNotEmpty()) { "Workouts batch must not be empty" }
            require(workouts.none { it.isDemo }) {
                "Synthetic demo workouts must never be serialized for casio-mcp upload"
            }

            return buildString(workouts.size * 1024 + 32) {
                append("{\"workouts\":[")
                workouts.forEachIndexed { index, workout ->
                    if (index > 0) append(',')
                    append(serializeWorkout(workout))
                }
                append("]}")
            }
        }

        private fun serializeWorkout(workout: DecodedWorkout): String {
            val startIso = workout.startTimeIso
            val endIso = workout.endTimeIso
            val workoutDate = workout.workoutDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
            val workoutUid = workout.workoutUid.ifBlank { "${WATCH_MODEL}_$startIso" }
            val safeTitle = workout.title.ifBlank { workout.sportType.titleRu }

            val hrZonesJson = workout.hrZones
                .filter { it.zone in 1..5 }
                .sortedBy { it.zone }
                .joinToString(prefix = "[", postfix = "]") { zone ->
                    buildString {
                        append('{')
                        append("\"zone\":").append(zone.zone)
                        append(",\"label\":").append(jsonString(zone.label))
                        append(",\"minBpm\":").append(sanitizeBpm(zone.minBpm)?.toString() ?: "null")
                        append(",\"maxBpm\":").append(sanitizeBpm(zone.maxBpm)?.toString() ?: "null")
                        append(",\"durationSeconds\":").append(zone.durationSeconds.coerceAtLeast(0))
                        append(",\"percentage\":").append(zone.percentage.coerceIn(0, 100))
                        append('}')
                    }
                }

            val hrTimelineJson = workout.hrTimeline
                .mapNotNull { pt ->
                    val bpm = sanitizeBpm(pt.bpm) ?: return@mapNotNull null
                    pt.offsetSeconds.coerceAtLeast(0) to bpm
                }
                .joinToString(prefix = "[", postfix = "]") { (offsetSec, bpm) ->
                    "{\"offsetSeconds\":$offsetSec,\"bpm\":$bpm}"
                }

            val lapsJson = workout.laps
                .filter { it.lapNumber >= 1 }
                .sortedBy { it.lapNumber }
                .joinToString(prefix = "[", postfix = "]") { lap ->
                    buildString {
                        append('{')
                        append("\"lapNumber\":").append(lap.lapNumber)
                        append(",\"durationSeconds\":").append(lap.durationSeconds.coerceAtLeast(0))
                        append(",\"distanceMeters\":").append(lap.distanceMeters?.takeIf { it >= 0 }?.toString() ?: "null")
                        append(",\"avgPaceSecPerKm\":").append(lap.avgPaceSecPerKm?.takeIf { it >= 0 }?.toString() ?: "null")
                        append(",\"avgHrBpm\":").append(sanitizeBpm(lap.avgHrBpm)?.toString() ?: "null")
                        append(",\"maxHrBpm\":").append(sanitizeBpm(lap.maxHrBpm)?.toString() ?: "null")
                        append(",\"caloriesKcal\":").append(lap.caloriesKcal?.takeIf { it >= 0 }?.toString() ?: "null")
                        append('}')
                    }
                }

            return buildString(1024) {
                append('{')
                append("\"workoutUid\":").append(jsonString(workoutUid))
                append(",\"workoutDate\":").append(jsonString(workoutDate))
                append(",\"startTime\":").append(jsonString(startIso))
                append(",\"endTime\":").append(jsonString(endIso))
                append(",\"sportType\":").append(jsonString(workout.sportType.apiCode))
                append(",\"title\":").append(jsonString(safeTitle))
                append(",\"durationSeconds\":").append(workout.durationSeconds.coerceAtLeast(0))
                append(",\"caloriesKcal\":").append(workout.caloriesKcal.coerceAtLeast(0))
                append(",\"distanceMeters\":").append(workout.distanceMeters?.takeIf { it >= 0 }?.toString() ?: "null")
                append(",\"avgPaceSecPerKm\":").append(workout.avgPaceSecPerKm?.takeIf { it >= 0 }?.toString() ?: "null")
                append(",\"avgCadenceSpm\":").append(workout.avgCadenceSpm?.takeIf { it >= 0 }?.toString() ?: "null")
                append(",\"steps\":").append(workout.steps?.takeIf { it >= 0 }?.toString() ?: "null")
                append(",\"hrMinBpm\":").append(sanitizeBpm(workout.hrMinBpm)?.toString() ?: "null")
                append(",\"hrAvgBpm\":").append(sanitizeBpm(workout.hrAvgBpm)?.toString() ?: "null")
                append(",\"hrMaxBpm\":").append(sanitizeBpm(workout.hrMaxBpm)?.toString() ?: "null")
                append(",\"cardioLoad\":").append(workout.cardioLoad?.takeIf { it >= 0 }?.toString() ?: "null")
                append(",\"cardioLoadStatus\":").append(workout.cardioLoadStatus?.let(::jsonString) ?: "null")
                append(",\"carbsPct\":").append(workout.carbsPct?.coerceIn(0, 100)?.toString() ?: "null")
                append(",\"fatPct\":").append(workout.fatPct?.coerceIn(0, 100)?.toString() ?: "null")
                append(",\"proteinPct\":").append(workout.proteinPct?.coerceIn(0, 100)?.toString() ?: "null")
                append(",\"hrZones\":").append(hrZonesJson)
                append(",\"hrTimeline\":").append(hrTimelineJson)
                append(",\"laps\":").append(lapsJson)
                append(",\"rawHeaderBase64\":").append(workout.rawHeaderBase64?.takeIf { it.isNotBlank() }?.let(::jsonString) ?: "null")
                append('}')
            }
        }

        internal fun sanitizeBpm(bpm: Int?): Int? {
            if (bpm == null) return null
            if (bpm < MIN_VALID_BPM || bpm > MAX_VALID_BPM) return null
            return bpm
        }

        private fun serializeSleep(sleep: LifelogSleepSession?, offset: ZoneOffset): String {
            if (sleep == null) return "null"
            val startIso = sleep.startLocalTime.atOffset(offset).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
            val endIso = sleep.endLocalTime.atOffset(offset).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
            val segmentsJson = sleep.segments.joinToString(prefix = "[", postfix = "]") { seg ->
                buildString {
                    append('{')
                    append("\"stage\":").append(jsonString(seg.stage.name))
                    append(",\"startOffsetSeconds\":").append(seg.startOffsetSeconds.coerceAtLeast(0L))
                    append(",\"durationSeconds\":").append(seg.durationSeconds.coerceAtLeast(0L))
                    append('}')
                }
            }
            return buildString {
                append('{')
                append("\"sleepStart\":").append(jsonString(startIso))
                append(",\"sleepEnd\":").append(jsonString(endIso))
                append(",\"durationMinutes\":").append(sleep.totalDurationMinutes.coerceAtLeast(0))
                append(",\"sleepScore\":").append(sleep.sleepScore?.coerceIn(0, 100)?.toString() ?: "null")
                append(",\"deepMinutes\":").append(sleep.deepMinutes.coerceAtLeast(0))
                append(",\"lightMinutes\":").append(sleep.lightMinutes.coerceAtLeast(0))
                append(",\"remMinutes\":").append(sleep.remMinutes.coerceAtLeast(0))
                append(",\"awakeMinutes\":").append(sleep.awakeMinutes.coerceAtLeast(0))
                append(",\"segments\":").append(segmentsJson)
                append('}')
            }
        }

        private fun serializeRecovery(recovery: LifelogNightlyRecharge?): String {
            if (recovery == null) return "null"
            val sleepHr = sanitizeBpm(recovery.avgNightHeartRateBpm)
            return buildString {
                append('{')
                append("\"rechargeStatus\":").append(jsonString(recovery.rechargeStatusLabelRu))
                append(",\"rechargeScore\":").append(recovery.rechargeStatusCode?.toString() ?: "null")
                append(",\"ansCharge\":")
                append(
                    recovery.ansCharge
                        ?.takeIf { it.isFinite() }
                        ?.let { formatDecimal(LifelogDecoder.truncateToOneDecimal(it).toDouble()) }
                        ?: "null"
                )
                append(",\"ansStatus\":").append(jsonString(recovery.ansStatusLabelRu))
                append(",\"sleepCharge\":").append(recovery.sleepScore?.coerceIn(0, 100)?.toString() ?: "null")
                append(",\"hrAvgSleepBpm\":").append(sleepHr?.toString() ?: "null")
                append(",\"hrvRmssdMs\":").append(recovery.hrvRmssdMs?.takeIf { it > 0 }?.toString() ?: "null")
                append(",\"breathingRatePerMin\":")
                append(
                    recovery.breathingRate
                        ?.takeIf { it.isFinite() && it > 0f }
                        ?.let { formatDecimal(it.toDouble()) }
                        ?: "null"
                )
                append('}')
            }
        }

        private fun formatDecimal(value: Double): String {
            val rounded = round(value * 100.0) / 100.0
            return String.format(Locale.US, "%.2f", rounded)
                .trimEnd('0')
                .trimEnd('.')
        }

        private fun jsonString(value: String): String {
            val sb = StringBuilder(value.length + 2)
            sb.append('"')
            for (ch in value) {
                when (ch) {
                    '"' -> sb.append("\\\"")
                    '\\' -> sb.append("\\\\")
                    '\b' -> sb.append("\\b")
                    '\u000C' -> sb.append("\\f")
                    '\n' -> sb.append("\\n")
                    '\r' -> sb.append("\\r")
                    '\t' -> sb.append("\\t")
                    else -> {
                        if (ch.code < 0x20) {
                            sb.append(String.format(Locale.US, "\\u%04x", ch.code))
                        } else {
                            sb.append(ch)
                        }
                    }
                }
            }
            sb.append('"')
            return sb.toString()
        }

        internal fun extractJsonString(json: String, field: String): String? {
            val regex = Regex("\"${Regex.escape(field)}\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
            return regex.find(json)?.groupValues?.getOrNull(1)
                ?.replace("\\\"", "\"")
                ?.replace("\\\\", "\\")
        }

        internal fun extractJsonInt(json: String, field: String): Int? {
            val regex = Regex("\"${Regex.escape(field)}\"\\s*:\\s*(-?\\d+)")
            return regex.find(json)?.groupValues?.getOrNull(1)?.toIntOrNull()
        }
    }
}
