package com.example.casiobortman.protocol

import java.util.Locale
import java.util.UUID

/**
 * BLE GATT UUID table derived from `BleConstants.GattUuid`.
 * Prefix values whose upper 16 bits equal `0x26eb` (9963) use Casio's proprietary 128-bit base UUID;
 * all other values use the standard Bluetooth SIG base UUID.
 */
object CasioUuids {
    private const val CASIO_BASE_PREFIX = 0x26EB
    private const val CASIO_UUID_SUFFIX = "-b012-49a8-b1f8-394fb2032b0f"
    private const val STANDARD_BLE_UUID_SUFFIX = "-0000-1000-8000-00805f9b34fb"

    fun fromPrefix(prefix: Int): UUID {
        val hex = String.format(Locale.US, "%08x", prefix)
        val suffix = if ((prefix ushr 16) == CASIO_BASE_PREFIX) {
            CASIO_UUID_SUFFIX
        } else {
            STANDARD_BLE_UUID_SUFFIX
        }
        return UUID.fromString(hex + suffix)
    }

    // Primary Casio service on DW-H5600-1 (module 3516)
    val CASIO_WATCH_FEATURES_SERVICE: UUID = fromPrefix(0x26EB000D)

    // Watch Features Service characteristics
    val CASIO_DATA_REQUEST_SP: UUID = fromPrefix(0x26EB0023)
    val CASIO_CONVOY: UUID = fromPrefix(0x26EB0024)
    val CASIO_READ_REQUEST_FOR_ALL_FEATURES: UUID = fromPrefix(0x26EB002C)
    val CASIO_ALL_FEATURES: UUID = fromPrefix(0x26EB002D)
    val CASIO_MULTIPLE_READ_REQUEST_FOR_ALL_FEATURES: UUID = fromPrefix(0x26EB002E)
    val CASIO_MULTIPLE_ALL_FEATURES: UUID = fromPrefix(0x26EB002F)
    val CASIO_NOTIFICATION: UUID = fromPrefix(0x26EB0030)

    // Standard Client Characteristic Configuration Descriptor (0x2902)
    val CLIENT_CHARACTERISTIC_CONFIG: UUID = fromPrefix(0x00002902)
}

/**
 * Multiplexer class opcodes used on `CASIO_READ_REQUEST_FOR_ALL_FEATURES` (`26eb002c`)
 * and `CASIO_ALL_FEATURES` (`26eb002d`).
 */
object AllFeaturesOpcode {
    const val LINK_LOSS_ALERT_LEVEL: Byte = 0x00
    const val IMMEDIATE_ALERT_LEVEL: Byte = 0x01
    const val CURRENT_TIME: Byte = 0x09
    const val BLE_FEATURE: Byte = 0x10
    const val SETTING_FOR_BLE: Byte = 0x11
    const val SETTING_FOR_BASIC: Byte = 0x13
    const val SETTING_FOR_ALM_1: Byte = 0x15
    const val SETTING_FOR_ALM_2: Byte = 0x16
    const val SETTING_FOR_TMR: Byte = 0x18
    const val DST_WATCH_STATE: Byte = 0x1D
    const val DST_SETTING: Byte = 0x1E
    const val CITY_NAME: Byte = 0x1F
    const val VERSION_INFORMATION: Byte = 0x20
    const val APP_INFORMATION: Byte = 0x22
    const val WATCH_NAME: Byte = 0x23
    const val LEAP_SECOND_INFORMATION: Byte = 0x25
    const val MODULE_ID: Byte = 0x26
    const val WATCH_CONDITION: Byte = 0x28
    const val CURRENT_TIME_MANAGER: Byte = 0x39
    const val CONNECTION_PARAMETER_MANAGER: Byte = 0x3A
    const val ADVERTISE_PARAMETER_MANAGER: Byte = 0x3B
    const val NOTIFICATION_MANAGER: Byte = 0x3D
    const val SETTING_FOR_USER_PROFILE: Byte = 0x45
    const val SERVICE_DISCOVERY_MANAGER: Byte = 0x47
    const val CONNECTION_CHECK: Byte = 0x49
    const val PHYSICAL_SETTINGS: Byte = 0x4F
    const val ERROR_RESPONSE: Byte = 0xFF.toByte()
}

object HexFormat {
    private val HEX_CHARS = "0123456789abcdef".toCharArray()

    fun toHexString(bytes: ByteArray, separator: String = " "): String {
        if (bytes.isEmpty()) return ""
        val sb = StringBuilder(bytes.size * (2 + separator.length))
        for (i in bytes.indices) {
            if (i > 0 && separator.isNotEmpty()) sb.append(separator)
            val v = bytes[i].toInt() and 0xFF
            sb.append(HEX_CHARS[v ushr 4])
            sb.append(HEX_CHARS[v and 0x0F])
        }
        return sb.toString()
    }

    fun fromHexString(hex: String): ByteArray {
        val cleaned = hex.replace(" ", "").replace(":", "").replace("-", "").trim()
        require(cleaned.length % 2 == 0) { "Hex string must have even length: '$hex'" }
        return ByteArray(cleaned.length / 2) { index ->
            cleaned.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
    }
}
