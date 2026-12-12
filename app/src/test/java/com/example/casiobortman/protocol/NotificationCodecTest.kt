package com.example.casiobortman.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime
import java.util.TimeZone
import kotlin.experimental.inv

class NotificationCodecTest {

    @Test
    fun encodeAndDecode_cyrillicMathFormulaCardPreservesAllFieldsAndBitwiseInversion() {
        val moscowZone = TimeZone.getTimeZone("Europe/Moscow")
        val sentAtMillis = ZonedDateTime.parse("2026-12-12T15:30:45+03:00").toInstant().toEpochMilli()

        val mathCard = WatchNotification(
            id = 42,
            appName = MATH_SOURCE_TITLE,
            title = DERIVATIVE_CARD_TITLE,
            subtitle = CALCULUS_SUBTITLE,
            message = DERIVATIVE_FORMULA_BODY,
            category = NotificationCategory.OTHER,
            cutIn = true,
            timestampMillis = sentAtMillis,
            timeZone = moscowZone
        )

        val rawBytes = NotificationCodec.encodeRaw(mathCard)
        val invertedChunks = NotificationCodec.encodeChunks(mathCard, mtu = 517)

        assertEquals(1, invertedChunks.size)
        assertEquals(rawBytes.size, invertedChunks.first().size)
        for (i in rawBytes.indices) {
            assertEquals(rawBytes[i].inv(), invertedChunks.first()[i])
        }

        val decoded = NotificationCodec.decodeFromChunks(invertedChunks)
        assertEquals(42, decoded.id)
        assertEquals(NotificationCodec.EVENT_ADDED, decoded.event)
        assertTrue(decoded.cutIn)
        assertEquals(NotificationCategory.OTHER, decoded.category)
        assertEquals("20261212T153045", decoded.dateString)
        assertEquals(MATH_SOURCE_TITLE, decoded.appName)
        assertEquals(DERIVATIVE_CARD_TITLE, decoded.title)
        assertEquals(CALCULUS_SUBTITLE, decoded.subtitle)
        assertEquals(DERIVATIVE_FORMULA_BODY, decoded.message)
    }

    @Test
    fun encodeChunks_splitsLongNotificationAcrossSmallMtuWithoutDataLoss() {
        val utcZone = TimeZone.getTimeZone("UTC")
        val sentAtMillis = ZonedDateTime.parse("2026-12-12T10:00:00Z").toInstant().toEpochMilli()

        val integralCard = WatchNotification(
            id = 7,
            appName = MATH_SOURCE_TITLE,
            title = INTEGRAL_CARD_TITLE,
            message = INTEGRAL_FORMULA_BODY,
            category = NotificationCategory.SCHEDULE_AND_ALARM,
            cutIn = true,
            timestampMillis = sentAtMillis,
            timeZone = utcZone
        )

        val chunks = NotificationCodec.encodeChunks(integralCard, mtu = 23)

        assertTrue("Expected multiple BLE chunks for default MTU 23", chunks.size > 2)
        assertTrue(chunks.all { it.size <= 19 })

        val decoded = NotificationCodec.decodeFromChunks(chunks)
        assertEquals(7, decoded.id)
        assertEquals(MATH_SOURCE_TITLE, decoded.appName)
        assertEquals(INTEGRAL_CARD_TITLE, decoded.title)
        assertEquals(INTEGRAL_FORMULA_BODY, decoded.message)
        assertEquals(NotificationCategory.SCHEDULE_AND_ALARM, decoded.category)
    }

    @Test
    fun utf8BytesWithLimit_neverSplitsMultiByteCyrillicCharacters() {
        val truncated = NotificationCodec.utf8BytesWithLimit(MATH_SOURCE_TITLE, maxBytes = 7)
        val restored = String(truncated, Charsets.UTF_8)

        assertTrue(truncated.size <= 7)
        assertEquals("Мат", restored)
    }

    @Test
    fun encodeDeleteChunks_buildsInverted30ByteEventDeletedPacketMatchingNotificationId() {
        val deletedCardId = 0x00010203
        val rawDelete = NotificationCodec.encodeDeleteRaw(deletedCardId)
        val invertedChunks = NotificationCodec.encodeDeleteChunks(deletedCardId, mtu = 517)

        assertEquals(NotificationCodec.DELETE_PACKET_SIZE, rawDelete.size)
        assertEquals(0x03.toByte(), rawDelete[0])
        assertEquals(0x02.toByte(), rawDelete[1])
        assertEquals(0x01.toByte(), rawDelete[2])
        assertEquals(0x00.toByte(), rawDelete[3])
        assertEquals(NotificationCodec.EVENT_DELETED, rawDelete[4])
        assertEquals(0x00.toByte(), rawDelete[5]) // eventFlag = 0
        assertEquals(0x00.toByte(), rawDelete[6]) // category = 0

        assertEquals(1, invertedChunks.size)
        for (i in rawDelete.indices) {
            assertEquals(rawDelete[i].inv(), invertedChunks.first()[i])
        }

        val decoded = NotificationCodec.decodeFromChunks(invertedChunks)
        assertEquals(deletedCardId, decoded.id)
        assertEquals(NotificationCodec.EVENT_DELETED, decoded.event)
        assertEquals("", decoded.dateString)
        assertEquals("", decoded.appName)
        assertEquals("", decoded.title)
        assertEquals("", decoded.subtitle)
        assertEquals("", decoded.message)
    }

    @Test
    fun parseNotificationManagerPayload_readsTurningSettingAndAllFourMaxTextSizes() {
        val watchNotificationManagerResponse = byteArrayOf(
            0x00, // command = START_BY_USER
            0x00, 0x00, 0x00, 0x00, 0x00, // language settings
            0x00, // turningSetting = ENABLE
            0x00, // required items bitmask
            0x20, 0x00, // appNameMax = 32
            0x40, 0x00, // titleMax = 64
            0x30, 0x00, // subtitleMax = 48
            0x00, 0x01  // messageMax = 256
        )

        val status = NotificationCodec.parseNotificationManagerPayload(watchNotificationManagerResponse)

        assertTrue(status.isActiveOnWatch)
        assertEquals(NotificationTurningSetting.ENABLE, status.turningSetting)
        assertEquals(32, status.appNameMaxBytes)
        assertEquals(64, status.titleMaxBytes)
        assertEquals(48, status.subtitleMaxBytes)
        assertEquals(256, status.messageMaxBytes)
    }

    companion object {
        private const val MATH_SOURCE_TITLE = "Математика"
        private const val DERIVATIVE_CARD_TITLE = "Производная сложной функции"
        private const val CALCULUS_SUBTITLE = "Матанализ"
        private const val DERIVATIVE_FORMULA_BODY = "(ln(sin x))' = cot(x)"
        private const val INTEGRAL_CARD_TITLE = "Интегрирование по частям"
        private const val INTEGRAL_FORMULA_BODY = "∫ x·e^x dx = (x-1)e^x + C"
    }
}
