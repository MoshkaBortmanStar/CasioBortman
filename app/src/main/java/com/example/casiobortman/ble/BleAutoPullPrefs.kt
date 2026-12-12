package com.example.casiobortman.ble

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class BleAutoPullConfig(
    val autoPullOnOpenEnabled: Boolean = BleAutoPullPrefs.DEFAULT_AUTO_PULL_ON_OPEN_ENABLED,
    val lastBlePullEpochMs: Long = BleAutoPullPrefs.DEFAULT_LAST_BLE_PULL_EPOCH_MS
)

/**
 * Persists foreground BLE auto-pull preferences (`autoPullOnOpenEnabled` default `true`,
 * `lastBlePullEpochMs` default `0L`) and the last successfully synced workouts fingerprint
 * in [SharedPreferences].
 */
class BleAutoPullPrefs(private val prefs: SharedPreferences) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

    private val _config = MutableStateFlow(readConfig())
    val config: StateFlow<BleAutoPullConfig> = _config.asStateFlow()

    val autoPullOnOpenEnabled: Boolean
        get() = _config.value.autoPullOnOpenEnabled

    val lastBlePullEpochMs: Long
        get() = _config.value.lastBlePullEpochMs

    fun setAutoPullOnOpenEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_PULL_ON_OPEN_ENABLED, enabled).apply()
        _config.value = readConfig()
    }

    fun recordBlePullCompleted(epochMs: Long) {
        val safeEpochMs = epochMs.coerceAtLeast(0L)
        prefs.edit().putLong(KEY_LAST_BLE_PULL_EPOCH_MS, safeEpochMs).apply()
        _config.value = readConfig()
    }

    fun getLastSyncedWorkoutsSignature(): String =
        prefs.getString(KEY_LAST_SYNCED_WORKOUTS_SIGNATURE, "").orEmpty()

    fun setLastSyncedWorkoutsSignature(signature: String) {
        prefs.edit().putString(KEY_LAST_SYNCED_WORKOUTS_SIGNATURE, signature).apply()
    }

    private fun readConfig(): BleAutoPullConfig = BleAutoPullConfig(
        autoPullOnOpenEnabled = prefs.getBoolean(
            KEY_AUTO_PULL_ON_OPEN_ENABLED,
            DEFAULT_AUTO_PULL_ON_OPEN_ENABLED
        ),
        lastBlePullEpochMs = prefs.getLong(
            KEY_LAST_BLE_PULL_EPOCH_MS,
            DEFAULT_LAST_BLE_PULL_EPOCH_MS
        )
    )

    companion object {
        const val PREFS_NAME = "casio_ble_auto_pull_prefs"
        const val KEY_AUTO_PULL_ON_OPEN_ENABLED = "auto_pull_on_open_enabled"
        const val KEY_LAST_BLE_PULL_EPOCH_MS = "last_ble_pull_epoch_ms"
        const val KEY_LAST_SYNCED_WORKOUTS_SIGNATURE = "last_synced_workouts_signature"
        const val DEFAULT_AUTO_PULL_ON_OPEN_ENABLED = true
        const val DEFAULT_LAST_BLE_PULL_EPOCH_MS = 0L
    }
}
