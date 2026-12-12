package com.example.casiobortman.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmCodecTest {

    @Test
    fun decodeAlarm1_fromCapturedEnabledMorningPacket() {
        val decoded = AlarmCodec.decodeAlarm1(HexFormat.fromHexString(CAPTURED_ALARM1_ENABLED_0720))

        assertEquals(1, decoded.index)
        assertTrue(decoded.enabled)
        assertFalse(decoded.oneTime)
        assertEquals(7, decoded.hour)
        assertEquals(20, decoded.minute)
        assertEquals("07:20", decoded.formattedTime())
    }

    @Test
    fun encodeAlarm1_turningOffMorningAlarmMatchesCapturedWritePacket() {
        val morningAlarmDisabled = WatchAlarm(
            index = 1,
            enabled = false,
            oneTime = false,
            hour = 7,
            minute = 20
        )

        val encodedPacket = AlarmCodec.encodeAlarm1Packet(morningAlarmDisabled, applyChange = true)

        assertArrayEquals(
            HexFormat.fromHexString(CAPTURED_ALARM1_DISABLE_WRITE_0720),
            encodedPacket
        )
    }

    @Test
    fun encodeAlarm2_enablingNoonAlarmMatchesCapturedWriteHeader() {
        val alarmsTwoThroughFive = listOf(
            WatchAlarm(index = 2, enabled = true, oneTime = false, hour = 12, minute = 0),
            WatchAlarm(index = 3, enabled = false, oneTime = false, hour = 0, minute = 0),
            WatchAlarm(index = 4, enabled = false, oneTime = false, hour = 0, minute = 0),
            WatchAlarm(index = 5, enabled = false, oneTime = false, hour = 0, minute = 0)
        )

        val encodedPacket = AlarmCodec.encodeAlarm2Packet(
            alarms2To5 = alarmsTwoThroughFive,
            changedIndices = setOf(2)
        )

        assertArrayEquals(
            HexFormat.fromHexString(CAPTURED_ALARM2_ENABLE_NOON_WRITE),
            encodedPacket
        )
    }

    @Test
    fun encodeAndDecode_oneTimeAlarmSetsBothConditionBits() {
        val oneTimeWorkoutAlarm = WatchAlarm(
            index = 1,
            enabled = true,
            oneTime = true,
            hour = 18,
            minute = 45
        )

        val payload = AlarmCodec.encodeAlarm1Payload(oneTimeWorkoutAlarm, applyChange = true)

        assertArrayEquals(
            byteArrayOf(0x60, 0x40, 18, 45),
            payload
        )
        val roundTripped = AlarmCodec.decodeAlarm1(payload)
        assertTrue(roundTripped.enabled)
        assertTrue(roundTripped.oneTime)
        assertEquals(18, roundTripped.hour)
        assertEquals(45, roundTripped.minute)
    }

    @Test
    fun decodeAllAlarms_combinesAlm1AndAlm2IntoFiveOrderedSlots() {
        val alm1Payload = HexFormat.fromHexString("40 00 07 14")
        val alm2Payload = HexFormat.fromHexString(
            "60 00 08 1e " + // Alarm 2: 08:30 one-time
                "40 00 0c 00 " + // Alarm 3: 12:00 daily
                "00 00 15 0f " + // Alarm 4: 21:15 off
                "40 00 17 3b"    // Alarm 5: 23:59 daily
        )

        val alarms = AlarmCodec.decodeAllAlarms(alm1Payload, alm2Payload)

        assertEquals(5, alarms.size)
        assertEquals("07:20", alarms[0].formattedTime())
        assertTrue(alarms[0].enabled && !alarms[0].oneTime)

        assertEquals("08:30", alarms[1].formattedTime())
        assertTrue(alarms[1].enabled && alarms[1].oneTime)

        assertEquals("12:00", alarms[2].formattedTime())
        assertTrue(alarms[2].enabled && !alarms[2].oneTime)

        assertEquals("21:15", alarms[3].formattedTime())
        assertFalse(alarms[3].enabled)

        assertEquals("23:59", alarms[4].formattedTime())
        assertTrue(alarms[4].enabled && !alarms[4].oneTime)
    }

    companion object {
        private const val CAPTURED_ALARM1_ENABLED_0720 = "15 40 00 07 14"
        private const val CAPTURED_ALARM1_DISABLE_WRITE_0720 = "15 00 40 07 14"
        private const val CAPTURED_ALARM2_ENABLE_NOON_WRITE =
            "16 40 40 0c 00 00 00 00 00 00 00 00 00 00 00 00 00"
    }
}
