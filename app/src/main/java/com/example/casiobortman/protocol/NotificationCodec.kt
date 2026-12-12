package com.example.casiobortman.protocol

import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.experimental.inv

enum class NotificationCategory(val code: Byte) {
    OTHER(0),
    INCOMING_CALL(1),
    MISSED_CALL(2),
    VOICEMAIL(3),
    SNS(4),
    SCHEDULE_AND_ALARM(5),
    EMAIL(6),
    NEWS(7),
    HEALTH_AND_FITNESS(8),
    BUSINESS(9),
    LOCATION(10),
    ENTERTAINMENT(11),
    CONDITION(12),
    ADVERTISEMENT(13);

    companion object {
        fun fromCode(code: Byte): NotificationCategory =
            entries.firstOrNull { it.code == code } ?: OTHER
    }
}

enum class NotificationTurningSetting {
    ENABLE,
    DISABLE_DURING_ACTIVITY,
    OFF
}

data class NotificationManagerStatus(
    val command: Byte,
    val turningSetting: NotificationTurningSetting,
    val appNameMaxBytes: Int,
    val titleMaxBytes: Int,
    val subtitleMaxBytes: Int = -1,
    val messageMaxBytes: Int
) {
    val isActiveOnWatch: Boolean
        get() = turningSetting != NotificationTurningSetting.OFF &&
            command in setOf<Byte>(0, 1, 2, 48)
}

data class WatchNotification(
    val id: Int,
    val appName: String,
    val title: String,
    val subtitle: String = "",
    val message: String,
    val category: NotificationCategory = NotificationCategory.OTHER,
    val cutIn: Boolean = true,
    val event: Byte = NotificationCodec.EVENT_ADDED,
    val timestampMillis: Long = System.currentTimeMillis(),
    val timeZone: TimeZone = TimeZone.getDefault()
)

data class DecodedWatchNotification(
    val id: Int,
    val event: Byte,
    val eventFlag: Byte,
    val cutIn: Boolean,
    val category: NotificationCategory,
    val dateString: String,
    val appName: String,
    val title: String,
    val subtitle: String,
    val message: String
)

/**
 * Encodes and decodes notification cards for Casio characteristic `CASIO_NOTIFICATION` (`26eb0030`).
 *
 * Binary layout (before bitwise inversion), matching `NotificationManagerServer.NotificationValueBuilder`:
 * - `[0..3]`: notificationId (int32 LE)
 * - `[4]`: event (`0x00` = ADDED, `0x02` = DELETED)
 * - `[5]`: eventFlag (bit 0 = cut-in popup + vibration/sound on watch display)
 * - `[6]`: category (`NotificationCategory.code`)
 * - `[7..21]`: 15 ASCII bytes formatted as `yyyyMMdd'T'HHmmss` (or 15 zero bytes for deletion)
 * - 4 UTF-8 strings (`appName`, `title`, `subtitle`, `message`), each prefixed with `uint16 LE` byte length
 *
 * Wire transmission splits the raw packet into chunks of `max(mtu - 4, 1)` bytes
 * and bitwise-inverts (`~byte`) every byte.
 */
object NotificationCodec {
    const val HEADER_SIZE = 22
    const val DELETE_PACKET_SIZE = 30
    const val DATE_FIELD_OFFSET = 7
    const val DATE_FIELD_LENGTH = 15
    const val EVENT_ADDED: Byte = 0x00
    const val EVENT_DELETED: Byte = 0x02
    const val EVENT_FLAG_CUT_IN: Byte = 0x01
    const val NOTIFICATION_MANAGER_READ_ARG: Byte = 0x30
    const val WATCH_NOTIFICATION_SLOT_CAPACITY = 10
    private const val DATE_FORMAT_PATTERN = "yyyyMMdd'T'HHmmss"

    fun encodeRaw(
        notification: WatchNotification,
        appNameMaxBytes: Int = -1,
        titleMaxBytes: Int = -1,
        subtitleMaxBytes: Int = -1,
        messageMaxBytes: Int = -1
    ): ByteArray {
        val output = ByteArrayOutputStream()

        // 4-byte notificationId LE
        val id = notification.id
        output.write(id and 0xFF)
        output.write((id ushr 8) and 0xFF)
        output.write((id ushr 16) and 0xFF)
        output.write((id ushr 24) and 0xFF)

        // event, eventFlag, category
        output.write(notification.event.toInt() and 0xFF)
        val eventFlag = if (notification.cutIn) EVENT_FLAG_CUT_IN.toInt() else 0
        output.write(eventFlag and 0xFF)
        output.write(notification.category.code.toInt() and 0xFF)

        // 15-byte timestamp yyyyMMdd'T'HHmmss (all zeros when timestampMillis <= 0)
        val dateBytes = ByteArray(DATE_FIELD_LENGTH)
        if (notification.timestampMillis > 0L) {
            val formatted = formatDate(notification.timestampMillis, notification.timeZone)
            val ascii = formatted.toByteArray(StandardCharsets.UTF_8)
            System.arraycopy(ascii, 0, dateBytes, 0, minOf(ascii.size, DATE_FIELD_LENGTH))
        }
        output.write(dateBytes)

        writeLengthPrefixedUtf8(output, notification.appName, appNameMaxBytes)
        writeLengthPrefixedUtf8(output, notification.title, titleMaxBytes)
        writeLengthPrefixedUtf8(output, notification.subtitle, subtitleMaxBytes)
        writeLengthPrefixedUtf8(output, notification.message, messageMaxBytes)

        return output.toByteArray()
    }

    /**
     * Builds the exact 30-byte raw deletion packet matching
     * `NotificationManagerServer.NotificationValueBuilder.createDeleteNotification(id).build()`:
     * `[id LE (4B), event=0x02, eventFlag=0x00, category=0x00, 15 zero date bytes, 4x uint16(0)]`.
     */
    fun encodeDeleteRaw(notificationId: Int): ByteArray {
        val deleteNotification = WatchNotification(
            id = notificationId,
            appName = "",
            title = "",
            subtitle = "",
            message = "",
            category = NotificationCategory.OTHER,
            cutIn = false,
            event = EVENT_DELETED,
            timestampMillis = 0L
        )
        return encodeRaw(deleteNotification)
    }

    /**
     * Encodes a deletion command (`event = 2`) into bitwise-inverted MTU chunks.
     */
    fun encodeDeleteChunks(notificationId: Int, mtu: Int = 517): List<ByteArray> {
        return splitAndInvert(encodeDeleteRaw(notificationId), mtu)
    }

    /**
     * Splits the raw notification payload into MTU-sized chunks (`max(mtu - 4, 1)`)
     * and bitwise-inverts every byte for transmission over `CASIO_NOTIFICATION`.
     */
    fun encodeChunks(
        notification: WatchNotification,
        mtu: Int = 517,
        appNameMaxBytes: Int = -1,
        titleMaxBytes: Int = -1,
        subtitleMaxBytes: Int = -1,
        messageMaxBytes: Int = -1
    ): List<ByteArray> {
        val raw = encodeRaw(
            notification = notification,
            appNameMaxBytes = appNameMaxBytes,
            titleMaxBytes = titleMaxBytes,
            subtitleMaxBytes = subtitleMaxBytes,
            messageMaxBytes = messageMaxBytes
        )
        return splitAndInvert(raw, mtu)
    }

    /**
     * Reassembles bitwise-inverted wire chunks back into a [DecodedWatchNotification].
     */
    fun decodeFromChunks(invertedChunks: List<ByteArray>): DecodedWatchNotification {
        val totalSize = invertedChunks.sumOf { it.size }
        val raw = ByteArray(totalSize)
        var cursor = 0
        for (chunk in invertedChunks) {
            for (b in chunk) {
                raw[cursor++] = b.inv()
            }
        }
        return decodeRaw(raw)
    }

    fun decodeRaw(raw: ByteArray): DecodedWatchNotification {
        require(raw.size >= HEADER_SIZE + 8) {
            "Notification payload too short: ${raw.size} bytes"
        }
        val id = (raw[0].toInt() and 0xFF) or
            ((raw[1].toInt() and 0xFF) shl 8) or
            ((raw[2].toInt() and 0xFF) shl 16) or
            ((raw[3].toInt() and 0xFF) shl 24)
        val event = raw[4]
        val eventFlag = raw[5]
        val cutIn = (eventFlag.toInt() and EVENT_FLAG_CUT_IN.toInt()) != 0
        val category = NotificationCategory.fromCode(raw[6])

        val dateSlice = raw.copyOfRange(DATE_FIELD_OFFSET, DATE_FIELD_OFFSET + DATE_FIELD_LENGTH)
        val dateString = if (dateSlice.all { it == 0.toByte() }) {
            ""
        } else {
            String(dateSlice, StandardCharsets.UTF_8).trimEnd('\u0000')
        }

        var offset = HEADER_SIZE
        val (appName, afterApp) = readLengthPrefixedUtf8(raw, offset)
        offset = afterApp
        val (title, afterTitle) = readLengthPrefixedUtf8(raw, offset)
        offset = afterTitle
        val (subtitle, afterSubtitle) = readLengthPrefixedUtf8(raw, offset)
        offset = afterSubtitle
        val (message, _) = readLengthPrefixedUtf8(raw, offset)

        return DecodedWatchNotification(
            id = id,
            event = event,
            eventFlag = eventFlag,
            cutIn = cutIn,
            category = category,
            dateString = dateString,
            appName = appName,
            title = title,
            subtitle = subtitle,
            message = message
        )
    }

    fun parseNotificationManagerPayload(payload: ByteArray): NotificationManagerStatus {
        val command = if (payload.isNotEmpty()) payload[0] else (-1).toByte()
        val turning = if (payload.size >= 7) {
            val flag = payload[6].toInt() and 0xFF
            when {
                (flag and 1) != 0 -> NotificationTurningSetting.OFF
                (flag and 2) != 0 -> NotificationTurningSetting.DISABLE_DURING_ACTIVITY
                else -> NotificationTurningSetting.ENABLE
            }
        } else {
            NotificationTurningSetting.ENABLE
        }
        // Offsets from RemoteCasioWatchFeaturesService.NotificationManagerNotificationItem:
        // APP_NAME=8, TITLE=10, SUBTITLE=12, MASSAGE=14
        val appNameMax = readUint16OrDefault(payload, 8)
        val titleMax = readUint16OrDefault(payload, 10)
        val subtitleMax = readUint16OrDefault(payload, 12)
        val messageMax = readUint16OrDefault(payload, 14)
        return NotificationManagerStatus(
            command = command,
            turningSetting = turning,
            appNameMaxBytes = appNameMax,
            titleMaxBytes = titleMax,
            subtitleMaxBytes = subtitleMax,
            messageMaxBytes = messageMax
        )
    }

    /**
     * Truncates a string to at most [maxBytes] UTF-8 bytes without splitting multi-byte characters.
     */
    fun utf8BytesWithLimit(value: String, maxBytes: Int): ByteArray {
        val full = value.toByteArray(StandardCharsets.UTF_8)
        if (maxBytes < 0 || full.size <= maxBytes) return full
        var byteCount = 0
        var charIndex = 0
        while (charIndex < value.length) {
            val cp = value.codePointAt(charIndex)
            val charCount = Character.charCount(cp)
            val cpBytes = value.substring(charIndex, charIndex + charCount)
                .toByteArray(StandardCharsets.UTF_8).size
            if (byteCount + cpBytes > maxBytes) break
            byteCount += cpBytes
            charIndex += charCount
        }
        return full.copyOfRange(0, byteCount)
    }

    private fun splitAndInvert(raw: ByteArray, mtu: Int): List<ByteArray> {
        val chunkSize = (mtu - 4).coerceAtLeast(1)
        val chunks = mutableListOf<ByteArray>()
        var offset = 0
        while (offset < raw.size) {
            val end = minOf(offset + chunkSize, raw.size)
            val chunk = ByteArray(end - offset) { idx -> raw[offset + idx].inv() }
            chunks.add(chunk)
            offset = end
        }
        return chunks
    }

    private fun formatDate(timestampMillis: Long, timeZone: TimeZone): String {
        val formatter = SimpleDateFormat(DATE_FORMAT_PATTERN, Locale.ENGLISH)
        formatter.timeZone = timeZone
        return formatter.format(Date(timestampMillis))
    }

    private fun writeLengthPrefixedUtf8(output: ByteArrayOutputStream, text: String, maxBytes: Int) {
        val bytes = utf8BytesWithLimit(text, maxBytes)
        output.write(bytes.size and 0xFF)
        output.write((bytes.size ushr 8) and 0xFF)
        if (bytes.isNotEmpty()) {
            output.write(bytes)
        }
    }

    private fun readLengthPrefixedUtf8(raw: ByteArray, startOffset: Int): Pair<String, Int> {
        require(startOffset + 2 <= raw.size) {
            "Unexpected end of notification payload reading string length at offset $startOffset"
        }
        val length = (raw[startOffset].toInt() and 0xFF) or
            ((raw[startOffset + 1].toInt() and 0xFF) shl 8)
        val contentStart = startOffset + 2
        val contentEnd = contentStart + length
        require(contentEnd <= raw.size) {
            "Notification string length $length exceeds payload size ${raw.size} at offset $contentStart"
        }
        val text = if (length == 0) {
            ""
        } else {
            String(raw, contentStart, length, StandardCharsets.UTF_8)
        }
        return text to contentEnd
    }

    private fun readUint16OrDefault(payload: ByteArray, offset: Int): Int {
        if (payload.size < offset + 2) return -1
        val value = (payload[offset].toInt() and 0xFF) or ((payload[offset + 1].toInt() and 0xFF) shl 8)
        return if (value > 0) value else -1
    }
}
