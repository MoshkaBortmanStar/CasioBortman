package com.example.casiobortman.notifications

import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * SharedPreferences-backed toggle for forwarding phone notifications to the watch,
 * shared between the Compose UI and [CasioNotificationListenerService].
 */
class NotificationForwardingPrefs(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _isEnabled = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, true))
    val isEnabled: StateFlow<Boolean> = _isEnabled.asStateFlow()

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        _isEnabled.value = enabled
    }

    companion object {
        private const val PREFS_NAME = "casio_bortman_notification_forwarding"
        private const val KEY_ENABLED = "forwarding_enabled"
        private const val OFFICIAL_CASIO_PACKAGE = "com.casio.wac_app"

        fun isNotificationListenerAccessGranted(context: Context): Boolean {
            val enabledListeners = readEnabledListenersRaw(context)
            if (enabledListeners.isEmpty()) return false
            val target = ComponentName(context.applicationContext, CasioNotificationListenerService::class.java)
            val flattened = target.flattenToString()
            val shortFlattened = target.flattenToShortString()
            return enabledListeners.split(":").any { entry ->
                entry.equals(flattened, ignoreCase = true) ||
                    entry.equals(shortFlattened, ignoreCase = true) ||
                    ComponentName.unflattenFromString(entry) == target
            }
        }

        fun isOfficialCasioListenerEnabled(context: Context): Boolean {
            val enabledListeners = readEnabledListenersRaw(context)
            if (enabledListeners.isEmpty()) return false
            return enabledListeners.split(":").any { entry ->
                ComponentName.unflattenFromString(entry)?.packageName == OFFICIAL_CASIO_PACKAGE
            }
        }

        private fun readEnabledListenersRaw(context: Context): String {
            return runCatching {
                Settings.Secure.getString(
                    context.applicationContext.contentResolver,
                    "enabled_notification_listeners"
                ).orEmpty()
            }.getOrDefault("")
        }
    }
}
