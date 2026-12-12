package com.example.casiobortman.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime

class TimeSyncCodecTest {

    @Test
    fun encodeAndDecodeCurrentTime_moscowWinterAfternoonMatchesCasioLayout() {
        val moscowDateTime = ZonedDateTime.of(
            2026, 12, 12, 15, 43, 30, 500_000_000,
            ZoneId.of("Europe/Moscow")
        )

        val packet = TimeSyncCodec.encodeCurrentTimePacket(
            dateTime = moscowDateTime,
            adjustReason = TimeSyncCodec.ADJUST_REASON_MANUAL_TIME_UPDATE
        )

        // 2026 = 0x07EA -> LE: EA 07; Dec=12; Day=12; 15:43:30; Saturday=6; 500ms*256/1000=128 (0x80)
        val expected = byteArrayOf(
            AllFeaturesOpcode.CURRENT_TIME,
            0xEA.toByte(), 0x07,
            12, 12,
            15, 43, 30,
            6,
            0x80.toByte(),
            TimeSyncCodec.ADJUST_REASON_MANUAL_TIME_UPDATE
        )
        assertArrayEquals(expected, packet)

        val decoded = TimeSyncCodec.decodeCurrentTimePayload(packet)
        assertEquals(2026, decoded.year)
        assertEquals(12, decoded.month)
        assertEquals(12, decoded.dayOfMonth)
        assertEquals(15, decoded.hour)
        assertEquals(43, decoded.minute)
        assertEquals(30, decoded.second)
        assertEquals(DayOfWeek.SATURDAY, decoded.dayOfWeek)
        assertEquals(128, decoded.fractions256)
        assertEquals(TimeSyncCodec.ADJUST_REASON_MANUAL_TIME_UPDATE, decoded.adjustReason)
    }

    @Test
    fun encodeCurrentTime_sundayMapsToSeven() {
        val sundayMorning = ZonedDateTime.of(
            2026, 12, 13, 9, 0, 0, 0,
            ZoneId.of("UTC")
        )

        val payload = TimeSyncCodec.encodeCurrentTimePayload(sundayMorning)

        assertEquals(7, payload[7].toInt())
    }

    @Test
    fun encodeLocalTimeInformation_encodesUtcOffsetAndDstInQuarterHours() {
        val moscowWinter = ZonedDateTime.of(2026, 12, 12, 15, 0, 0, 0, ZoneId.of("Europe/Moscow"))
        val berlinSummer = ZonedDateTime.of(2026, 7, 15, 12, 0, 0, 0, ZoneId.of("Europe/Berlin"))

        // Moscow UTC+3, no DST -> [12, 0]
        assertArrayEquals(byteArrayOf(12, 0), TimeSyncCodec.encodeLocalTimeInformation(moscowWinter))
        // Berlin standard UTC+1 (+4 quarters), summer DST +1h (+4 quarters) -> [4, 4]
        assertArrayEquals(byteArrayOf(4, 4), TimeSyncCodec.encodeLocalTimeInformation(berlinSummer))
    }

    @Test
    fun encodeAppInformation_appendsAndroidOsByteAndMatchesValidation() {
        val localAppId = HexFormat.fromHexString("01 23 45 67 89 ab cd ef 10 20")

        val payload = TimeSyncCodec.encodeAppInformationPayload(localAppId)

        assertEquals(11, payload.size)
        assertEquals(TimeSyncCodec.APP_INFO_OS_ANDROID, payload[10])
        assertTrue(TimeSyncCodec.isMatchingAppInformation(payload, localAppId))
        assertFalse(
            TimeSyncCodec.isMatchingAppInformation(
                payload,
                HexFormat.fromHexString("ff 23 45 67 89 ab cd ef 10 20")
            )
        )
    }

    @Test
    fun casioUuids_selectsCasioBaseFor26ebPrefixAndStandardSigBaseOtherwise() {
        assertEquals(
            "26eb000d-b012-49a8-b1f8-394fb2032b0f",
            CasioUuids.CASIO_WATCH_FEATURES_SERVICE.toString()
        )
        assertEquals(
            "26eb002c-b012-49a8-b1f8-394fb2032b0f",
            CasioUuids.CASIO_READ_REQUEST_FOR_ALL_FEATURES.toString()
        )
        assertEquals(
            "26eb002d-b012-49a8-b1f8-394fb2032b0f",
            CasioUuids.CASIO_ALL_FEATURES.toString()
        )
        assertEquals(
            "26eb0030-b012-49a8-b1f8-394fb2032b0f",
            CasioUuids.CASIO_NOTIFICATION.toString()
        )
        assertEquals(
            "00002902-0000-1000-8000-00805f9b34fb",
            CasioUuids.CLIENT_CHARACTERISTIC_CONFIG.toString()
        )
    }
}
