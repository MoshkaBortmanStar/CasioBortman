package com.example.casiobortman.protocol

import java.time.DayOfWeek
import java.time.ZonedDateTime

data class DecodedWatchTime(
    val year: Int,
    val month: Int,
    val dayOfMonth: Int,
    val hour: Int,
    val minute: Int,
    val second: Int,
    val dayOfWeek: DayOfWeek,
    val fractions256: Int,
    val adjustReason: Byte
)

data class WatchConditionInfo(
    val batteryLevel: Int,
    val temperatureCelsius: Int,
    val flashStatus: Int,
    val watchMtu: Int,
    val hasActivityLogData: Boolean,
    val hasLifelogData: Boolean
)

/**
 * Encodes current time (`0x09`), local time zone / DST offset, app info (`0x22`),
 * and parses watch condition (`0x28`) and BLE feature (`0x10`) packets.
 */
object TimeSyncCodec {
    const val CURRENT_TIME_PAYLOAD_SIZE = 10
    const val LOCAL_TIME_INFO_PAYLOAD_SIZE = 2
    const val APP_ID_BYTE_LENGTH = 10
    const val APP_INFO_OS_ANDROID: Byte = 0x02

    const val ADJUST_REASON_NONE: Byte = 0x00
    const val ADJUST_REASON_MANUAL_TIME_UPDATE: Byte = 0x01
    const val ADJUST_REASON_CHANGE_OF_TIMEZONE: Byte = 0x04
    const val ADJUST_REASON_DAYLIGHT_SAVINGS_TIME: Byte = 0x08

    // CURRENT_TIME_MANAGER (0x39) commands from RemoteCasioWatchFeaturesService
    const val CTM_PREPARE: Byte = 0x00
    const val CTM_CHECK: Byte = 0x01
    const val CTM_WRITE: Byte = 0x02
    const val CTM_UPDATE_CONNECTION_INTERVAL: Byte = 0x03
    const val CTM_NOT_NEED_CHANGE: Byte = 0x04
    const val CTM_FAIL: Byte = 0x05
    const val CTM_FORCED_TIME_ADJUST_FROM_APP: Byte = 0x06
    const val CTM_OS_TIME_ADJUST_REQUEST: Byte = 0x07

    /**
     * Builds the 10-byte `CURRENT_TIME` payload matching `RemoteCasioCurrentTimeService.createCurrentTimeValue`.
     *
     * Byte layout:
     * - `[0..1]`: year (uint16 LE)
     * - `[2]`: month (1..12)
     * - `[3]`: day of month (1..31)
     * - `[4]`: hour (0..23)
     * - `[5]`: minute (0..59)
     * - `[6]`: second (0..59)
     * - `[7]`: day of week (Monday = 1 .. Sunday = 7)
     * - `[8]`: fractions256 = `(millis * 256) / 1000`
     * - `[9]`: adjustReason
     */
    fun encodeCurrentTimePayload(
        dateTime: ZonedDateTime,
        adjustReason: Byte = ADJUST_REASON_MANUAL_TIME_UPDATE
    ): ByteArray {
        val year = dateTime.year
        val millis = dateTime.nano / 1_000_000
        val fractions256 = (millis * 256) / 1000
        return byteArrayOf(
            (year and 0xFF).toByte(),
            ((year ushr 8) and 0xFF).toByte(),
            dateTime.monthValue.toByte(),
            dateTime.dayOfMonth.toByte(),
            dateTime.hour.toByte(),
            dateTime.minute.toByte(),
            dateTime.second.toByte(),
            dateTime.dayOfWeek.value.toByte(), // ISO-8601 Mon=1..Sun=7 matches Casio mapping
            (fractions256 and 0xFF).toByte(),
            adjustReason
        )
    }

    /**
     * Builds the 11-byte All-Features write packet (`0x09` + 10-byte current time payload).
     */
    fun encodeCurrentTimePacket(
        dateTime: ZonedDateTime,
        adjustReason: Byte = ADJUST_REASON_MANUAL_TIME_UPDATE
    ): ByteArray {
        return byteArrayOf(AllFeaturesOpcode.CURRENT_TIME) +
            encodeCurrentTimePayload(dateTime, adjustReason)
    }

    fun decodeCurrentTimePayload(bytes: ByteArray): DecodedWatchTime {
        val payload = if (bytes.size == CURRENT_TIME_PAYLOAD_SIZE + 1 &&
            bytes[0] == AllFeaturesOpcode.CURRENT_TIME
        ) {
            bytes.copyOfRange(1, bytes.size)
        } else {
            bytes
        }
        require(payload.size == CURRENT_TIME_PAYLOAD_SIZE) {
            "Expected $CURRENT_TIME_PAYLOAD_SIZE bytes for CURRENT_TIME, got ${payload.size}"
        }
        val year = (payload[0].toInt() and 0xFF) or ((payload[1].toInt() and 0xFF) shl 8)
        val dowValue = (payload[7].toInt() and 0xFF).coerceIn(1, 7)
        return DecodedWatchTime(
            year = year,
            month = payload[2].toInt() and 0xFF,
            dayOfMonth = payload[3].toInt() and 0xFF,
            hour = payload[4].toInt() and 0xFF,
            minute = payload[5].toInt() and 0xFF,
            second = payload[6].toInt() and 0xFF,
            dayOfWeek = DayOfWeek.of(dowValue),
            fractions256 = payload[8].toInt() and 0xFF,
            adjustReason = payload[9]
        )
    }

    /**
     * Builds the 2-byte `LOCAL_TIME_INFORMATION` payload:
     * - `[0]`: standard (non-DST) UTC offset in 15-minute increments (signed byte)
     * - `[1]`: active DST offset in 15-minute increments (0 or +4 for +60 min)
     */
    fun encodeLocalTimeInformation(dateTime: ZonedDateTime): ByteArray {
        val rules = dateTime.zone.rules
        val instant = dateTime.toInstant()
        val standardOffsetMinutes = rules.getStandardOffset(instant).totalSeconds / 60
        val dstOffsetMinutes = (rules.getDaylightSavings(instant).seconds / 60).toInt()
        return byteArrayOf(
            (standardOffsetMinutes / 15).toByte(),
            (dstOffsetMinutes / 15).toByte()
        )
    }

    /**
     * Builds the 11-byte `CASIO_APP_INFORMATION` (`0x22`) payload:
     * 10 random local AppId bytes followed by `0x02` (Android).
     */
    fun encodeAppInformationPayload(appId10Bytes: ByteArray): ByteArray {
        require(appId10Bytes.size == APP_ID_BYTE_LENGTH) {
            "AppId must be exactly $APP_ID_BYTE_LENGTH bytes, got ${appId10Bytes.size}"
        }
        return appId10Bytes + byteArrayOf(APP_INFO_OS_ANDROID)
    }

    fun isMatchingAppInformation(payload: ByteArray, expectedAppId10Bytes: ByteArray): Boolean {
        if (payload.size < APP_ID_BYTE_LENGTH + 1 || expectedAppId10Bytes.size != APP_ID_BYTE_LENGTH) {
            return false
        }
        if (payload[APP_ID_BYTE_LENGTH] != APP_INFO_OS_ANDROID) return false
        for (i in 0 until APP_ID_BYTE_LENGTH) {
            if (payload[i] != expectedAppId10Bytes[i]) return false
        }
        return true
    }

    fun decodeWatchCondition(payload: ByteArray): WatchConditionInfo {
        val battery = if (payload.isNotEmpty()) payload[0].toInt() and 0xFF else -1
        val temp = if (payload.size > 1) payload[1].toInt() else -1
        val flash = if (payload.size > 2) payload[2].toInt() and 0xFF else -1
        val mtu = if (payload.size > 5) {
            (payload[4].toInt() and 0xFF) or ((payload[5].toInt() and 0xFF) shl 8)
        } else {
            -1
        }
        val logFlags = if (payload.size > 6) payload[6].toInt() and 0xFF else 0
        return WatchConditionInfo(
            batteryLevel = battery,
            temperatureCelsius = temp,
            flashStatus = flash,
            watchMtu = mtu,
            hasActivityLogData = (logFlags and 0x01) != 0,
            hasLifelogData = (logFlags and 0x02) != 0 || logFlags != 0
        )
    }
}
