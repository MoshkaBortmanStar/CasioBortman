package com.example.casiobortman.protocol

import java.util.Locale

/**
 * Represents one of the 5 alarms on Casio G-SHOCK DW-H5600-1.
 *
 * Slot format (4 bytes): `[stateFlags, writeMask, hour, minute]`
 * - Bit 6 (`0x40`) of `stateFlags`: alarm enabled (`WFS_ALM_ALARM_BITMASK_ON_CONDITION`)
 * - Bit 5 (`0x20`) of `stateFlags`: one-time mode when enabled (`WFS_ALM_ONE_TIME_BITMASK_ON_CONDITION`)
 * - `writeMask`: `0x00` on watch read; `0x40` on write to commit the slot update
 */
data class WatchAlarm(
    val index: Int,
    val enabled: Boolean,
    val oneTime: Boolean,
    val hour: Int,
    val minute: Int,
    val preservedFlags: Byte = 0x00
) {
    init {
        require(index in 1..AlarmCodec.TOTAL_ALARM_COUNT) {
            "Alarm index must be in 1..${AlarmCodec.TOTAL_ALARM_COUNT}, got $index"
        }
        require(hour in 0..23) { "Alarm hour must be in 0..23, got $hour" }
        require(minute in 0..59) { "Alarm minute must be in 0..59, got $minute" }
    }

    fun formattedTime(): String = String.format(Locale.US, "%02d:%02d", hour, minute)
}

object AlarmCodec {
    const val TOTAL_ALARM_COUNT = 5
    const val ALARM_SLOT_SIZE = 4
    const val ALM_1_PAYLOAD_SIZE = ALARM_SLOT_SIZE
    const val ALM_2_PAYLOAD_SIZE = ALARM_SLOT_SIZE * 4

    const val FLAG_ALARM_ENABLED: Int = 0x40
    const val FLAG_ONE_TIME: Int = 0x20
    const val CLEAR_ALARM_CONDITION_MASK: Int = 0x9F // ~(0x40 | 0x20) == (byte) -97
    const val WRITE_MASK_APPLY: Byte = 0x40
    const val WRITE_MASK_UNCHANGED: Byte = 0x00

    fun defaultAlarms(): List<WatchAlarm> = (1..TOTAL_ALARM_COUNT).map { index ->
        WatchAlarm(index = index, enabled = false, oneTime = false, hour = 7, minute = 0)
    }

    /**
     * Decodes Alarm 1 from either a 4-byte payload (`40 00 07 14`)
     * or a 5-byte All-Features packet prefixed with `0x15` (`15 40 00 07 14`).
     */
    fun decodeAlarm1(bytes: ByteArray): WatchAlarm {
        val payload = stripOptionalOpcode(bytes, AllFeaturesOpcode.SETTING_FOR_ALM_1, ALM_1_PAYLOAD_SIZE)
        return decodeSlot(payload, offset = 0, index = 1)
    }

    /**
     * Decodes Alarms 2..5 from either a 16-byte payload
     * or a 17-byte All-Features packet prefixed with `0x16`.
     */
    fun decodeAlarm2(bytes: ByteArray): List<WatchAlarm> {
        val payload = stripOptionalOpcode(bytes, AllFeaturesOpcode.SETTING_FOR_ALM_2, ALM_2_PAYLOAD_SIZE)
        return (0 until 4).map { slot ->
            decodeSlot(payload, offset = slot * ALARM_SLOT_SIZE, index = slot + 2)
        }
    }

    fun decodeAllAlarms(alm1Bytes: ByteArray, alm2Bytes: ByteArray): List<WatchAlarm> {
        return listOf(decodeAlarm1(alm1Bytes)) + decodeAlarm2(alm2Bytes)
    }

    /**
     * Encodes Alarm 1 as a 4-byte payload `[stateFlags, writeMask, hour, minute]`.
     */
    fun encodeAlarm1Payload(alarm: WatchAlarm, applyChange: Boolean = true): ByteArray {
        require(alarm.index == 1) { "Expected Alarm 1, got index ${alarm.index}" }
        return encodeSlot(alarm, applyChange)
    }

    /**
     * Encodes Alarm 1 as a 5-byte All-Features write packet (`0x15` + 4-byte payload).
     */
    fun encodeAlarm1Packet(alarm: WatchAlarm, applyChange: Boolean = true): ByteArray {
        val payload = encodeAlarm1Payload(alarm, applyChange)
        return byteArrayOf(AllFeaturesOpcode.SETTING_FOR_ALM_1) + payload
    }

    /**
     * Encodes Alarms 2..5 as a 16-byte payload.
     * Slots whose index is in [changedIndices] receive `writeMask = 0x40`; others receive `0x00`.
     */
    fun encodeAlarm2Payload(
        alarms2To5: List<WatchAlarm>,
        changedIndices: Set<Int> = setOf(2, 3, 4, 5)
    ): ByteArray {
        require(alarms2To5.size == 4) { "Expected 4 alarms (indices 2..5), got ${alarms2To5.size}" }
        val sorted = alarms2To5.sortedBy { it.index }
        require(sorted.map { it.index } == listOf(2, 3, 4, 5)) {
            "Alarms must cover indices 2..5, got ${sorted.map { it.index }}"
        }
        val result = ByteArray(ALM_2_PAYLOAD_SIZE)
        sorted.forEachIndexed { slot, alarm ->
            val encoded = encodeSlot(alarm, applyChange = alarm.index in changedIndices)
            System.arraycopy(encoded, 0, result, slot * ALARM_SLOT_SIZE, ALARM_SLOT_SIZE)
        }
        return result
    }

    /**
     * Encodes Alarms 2..5 as a 17-byte All-Features write packet (`0x16` + 16-byte payload).
     */
    fun encodeAlarm2Packet(
        alarms2To5: List<WatchAlarm>,
        changedIndices: Set<Int> = setOf(2, 3, 4, 5)
    ): ByteArray {
        val payload = encodeAlarm2Payload(alarms2To5, changedIndices)
        return byteArrayOf(AllFeaturesOpcode.SETTING_FOR_ALM_2) + payload
    }

    private fun decodeSlot(payload: ByteArray, offset: Int, index: Int): WatchAlarm {
        val stateFlags = payload[offset].toInt() and 0xFF
        val enabled = (stateFlags and FLAG_ALARM_ENABLED) == FLAG_ALARM_ENABLED
        val oneTime = enabled && (stateFlags and FLAG_ONE_TIME) == FLAG_ONE_TIME
        val preserved = (stateFlags and CLEAR_ALARM_CONDITION_MASK).toByte()
        val hour = (payload[offset + 2].toInt() and 0xFF).coerceIn(0, 23)
        val minute = (payload[offset + 3].toInt() and 0xFF).coerceIn(0, 59)
        return WatchAlarm(
            index = index,
            enabled = enabled,
            oneTime = oneTime,
            hour = hour,
            minute = minute,
            preservedFlags = preserved
        )
    }

    private fun encodeSlot(alarm: WatchAlarm, applyChange: Boolean): ByteArray {
        var stateFlags = alarm.preservedFlags.toInt() and CLEAR_ALARM_CONDITION_MASK
        if (alarm.enabled) {
            stateFlags = stateFlags or FLAG_ALARM_ENABLED
            if (alarm.oneTime) {
                stateFlags = stateFlags or FLAG_ONE_TIME
            }
        }
        val writeMask = if (applyChange) WRITE_MASK_APPLY else WRITE_MASK_UNCHANGED
        return byteArrayOf(
            stateFlags.toByte(),
            writeMask,
            alarm.hour.toByte(),
            alarm.minute.toByte()
        )
    }

    private fun stripOptionalOpcode(bytes: ByteArray, expectedOpcode: Byte, payloadSize: Int): ByteArray {
        return when {
            bytes.size == payloadSize -> bytes
            bytes.size == payloadSize + 1 && bytes[0] == expectedOpcode ->
                bytes.copyOfRange(1, bytes.size)
            else -> throw IllegalArgumentException(
                "Invalid alarm packet length ${bytes.size} (expected $payloadSize or ${payloadSize + 1} with opcode 0x${
                    String.format(Locale.US, "%02x", expectedOpcode)
                })"
            )
        }
    }
}
