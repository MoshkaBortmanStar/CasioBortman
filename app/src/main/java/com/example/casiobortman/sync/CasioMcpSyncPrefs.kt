package com.example.casiobortman.sync

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CasioMcpSyncConfig(
    val baseUrl: String = CasioMcpSyncPrefs.DEFAULT_BASE_URL,
    val bearerToken: String = "",
    val autoSyncAfterBleDownload: Boolean = false
) {
    val trimmedBaseUrl: String
        get() = baseUrl.trim().trimEnd('/')

    val hasToken: Boolean
        get() = bearerToken.trim().isNotEmpty()
}

/**
 * Persists outbound `casio-mcp` server URL, bearer token, and auto-sync toggle in SharedPreferences.
 */
class CasioMcpSyncPrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(readConfig())
    val config: StateFlow<CasioMcpSyncConfig> = _config.asStateFlow()

    fun updateBaseUrl(url: String) {
        prefs.edit().putString(KEY_BASE_URL, url).apply()
        _config.value = readConfig()
    }

    fun updateBearerToken(token: String) {
        val trimmed = token.trim()
        val editor = prefs.edit().putString(KEY_BEARER_TOKEN, trimmed)
        if (trimmed.isEmpty()) {
            editor.putBoolean(KEY_AUTO_SYNC, false)
        }
        editor.apply()
        _config.value = readConfig()
    }

    fun updateAutoSyncAfterBleDownload(enabled: Boolean) {
        val effective = enabled && _config.value.hasToken
        prefs.edit().putBoolean(KEY_AUTO_SYNC, effective).apply()
        _config.value = readConfig()
    }

    private fun readConfig(): CasioMcpSyncConfig {
        val savedUrl = prefs.getString(KEY_BASE_URL, DEFAULT_BASE_URL).orEmpty()
        val savedToken = prefs.getString(KEY_BEARER_TOKEN, "").orEmpty()
        val savedAutoSync = prefs.getBoolean(KEY_AUTO_SYNC, false) && savedToken.isNotBlank()
        return CasioMcpSyncConfig(
            baseUrl = savedUrl.ifBlank { DEFAULT_BASE_URL },
            bearerToken = savedToken,
            autoSyncAfterBleDownload = savedAutoSync
        )
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://sync.moshkabortman.dev:8443/casio"
        private const val PREFS_NAME = "casio_mcp_sync_prefs"
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_BEARER_TOKEN = "bearer_token"
        private const val KEY_AUTO_SYNC = "auto_sync_after_ble_download"
    }
}
