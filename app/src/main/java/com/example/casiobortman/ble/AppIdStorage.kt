package com.example.casiobortman.ble

import android.content.Context
import android.content.SharedPreferences
import com.example.casiobortman.protocol.HexFormat
import com.example.casiobortman.protocol.TimeSyncCodec
import java.security.SecureRandom

/**
 * Persists the 10-byte local Casio AppId (`CASIO_APP_INFORMATION`, opcode `0x22`),
 * the last selected watch address/name, and the IDs of notification cards sent by this app
 * so they can be replaced or deleted (`event = 2`) even after an app restart.
 */
class AppIdStorage(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getOrCreateAppId(): ByteArray {
        val storedHex = prefs.getString(KEY_APP_ID_HEX, null)
        if (storedHex != null && storedHex.length == TimeSyncCodec.APP_ID_BYTE_LENGTH * 2) {
            return runCatching { HexFormat.fromHexString(storedHex) }
                .getOrElse { generateAndSaveAppId() }
        }
        return generateAndSaveAppId()
    }

    fun getLastWatchAddress(): String? = prefs.getString(KEY_LAST_WATCH_ADDRESS, null)

    fun getLastWatchName(): String? = prefs.getString(KEY_LAST_WATCH_NAME, null)

    fun saveLastWatch(address: String, name: String) {
        prefs.edit()
            .putString(KEY_LAST_WATCH_ADDRESS, address)
            .putString(KEY_LAST_WATCH_NAME, name)
            .apply()
    }

    fun allocateNextNotificationId(): Int {
        val next = prefs.getInt(KEY_NEXT_NOTIFICATION_ID, 1).coerceAtLeast(1)
        prefs.edit().putInt(KEY_NEXT_NOTIFICATION_ID, next + 1).apply()
        return next
    }

    fun getSentNotificationIds(): List<Int> {
        val raw = prefs.getString(KEY_SENT_NOTIFICATION_IDS, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(",").mapNotNull { it.trim().toIntOrNull() }
    }

    fun saveSentNotificationIds(ids: List<Int>) {
        val serialized = ids.distinct().joinToString(",")
        prefs.edit().putString(KEY_SENT_NOTIFICATION_IDS, serialized).apply()
    }

    private fun generateAndSaveAppId(): ByteArray {
        val bytes = ByteArray(TimeSyncCodec.APP_ID_BYTE_LENGTH)
        SecureRandom().nextBytes(bytes)
        prefs.edit()
            .putString(KEY_APP_ID_HEX, HexFormat.toHexString(bytes, separator = ""))
            .apply()
        return bytes
    }

    companion object {
        private const val PREFS_NAME = "casio_bortman_ble_prefs"
        private const val KEY_APP_ID_HEX = "casio_app_id_hex"
        private const val KEY_LAST_WATCH_ADDRESS = "last_watch_address"
        private const val KEY_LAST_WATCH_NAME = "last_watch_name"
        private const val KEY_NEXT_NOTIFICATION_ID = "next_notification_id"
        private const val KEY_SENT_NOTIFICATION_IDS = "sent_notification_ids"
    }
}
